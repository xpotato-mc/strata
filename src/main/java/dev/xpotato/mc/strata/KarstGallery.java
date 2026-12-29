package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/** One origin per five-by-five cell. The first of four chunks evaluates the whole site. */
record KarstGallery(BlockPos origin,Direction axis,int bend) {
    static boolean owner(long seed,int x,int z) {
        long hash=Cavern.sample(seed,Math.floorDiv(x,5),Math.floorDiv(z,5));
        return Math.floorMod(x,5)==1+Long.remainderUnsigned(hash,3)
                && Math.floorMod(z,5)==1+Long.remainderUnsigned(hash>>>12,3);
    }

    static KarstGallery plan(ChunkAccess center,long seed) {
        var pos=center.getPos();
        if(!owner(seed,pos.x,pos.z)) return null;
        var p=new BlockPos(pos.getMinBlockX(),0,pos.getMinBlockZ());
        int y=center.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,p.getX(),p.getZ());
        if(y<74 || y>192 || y-22<center.getMinBuildHeight() || y+11>=center.getMaxBuildHeight()) return null;
        if(!center.getBlockState(p.atY(y-5)).is(Geology.KARST.block.get())
                || !center.getBlockState(p.atY(y-6)).is(Geology.KARST.block.get())) return null;
        long hash=Cavern.sample(seed,pos.x,pos.z);
        return new KarstGallery(p.atY(y-4),Direction.from2DDataValue((int)(hash>>>16)&3),(hash&1)==0?1:-1);
    }

    // All four members can read the same anchor during FEATURES. Recognize the
    // central pool without persisting a new marker block or holding chunk references.
    private static ChunkAccess anchor(WorldGenRegion region) {
        var pos=region.getCenter();
        for(int x=pos.x;x<=pos.x+1;x++) for(int z=pos.z;z<=pos.z+1;z++)
            if(owner(region.getSeed(),x,z) && region.hasChunk(x,z))
                return region.getChunk(x,z,ChunkStatus.CARVERS,false);
        return null;
    }

    static boolean occupied(ChunkAccess chunk) {
        return poolHeight(chunk)!=Integer.MIN_VALUE;
    }

    private static int poolHeight(ChunkAccess chunk) {
        if(chunk==null) return Integer.MIN_VALUE;
        var pos=chunk.getPos();
        var p=new BlockPos.MutableBlockPos(pos.getMinBlockX(),0,pos.getMinBlockZ());
        // The outlet can alter heightmaps, and WG maps expire after decoration.
        // Surface 74..192, origin -4 ±3, water -11. Check the pool profile
        // (solid bottom, four water blocks, eight dry blocks, solid ceiling).
        int top=Math.min(180,chunk.getMaxBuildHeight()-10);
        candidate: for(int y=Math.max(56,chunk.getMinBuildHeight()+4);y<=top;y++) {
            for(int i=0;i<=3;i++) {
                var fluid=chunk.getBlockState(p.setY(y-i)).getFluidState();
                if(!fluid.isSource() || !fluid.is(FluidTags.WATER)) continue candidate;
            }
            if(!chunk.getBlockState(p.setY(y-4)).blocksMotion()) continue;
            for(int i=1;i<=8;i++) {
                var state=chunk.getBlockState(p.setY(y+i));
                if(!state.getFluidState().isEmpty() || state.blocksMotion() && !state.is(Blocks.POINTED_DRIPSTONE))
                    continue candidate;
            }
            if(chunk.getBlockState(p.setY(y+9)).blocksMotion()) return y;
        }
        return Integer.MIN_VALUE;
    }

    // FEATURES can write one chunk outward. A later neighbour may therefore
    // re-cover a shaft. Never ask the region for a dependency beyond radius 1.
    static void skylight(WorldGenLevel world,ChunkAccess chunk,boolean gallery) {
        if(!(world instanceof WorldGenRegion region) || chunk.isUpgrading()) return;
        var center=chunk.getPos();
        long seed=world.getSeed();
        for(int x=center.x-1;x<=center.x+2;x++) for(int z=center.z-1;z<=center.z+2;z++) {
            if(!owner(seed,x,z)) continue;
            int bend=(Cavern.sample(seed,x,z)&1)==0?1:-1;
            boolean local=Math.abs(x-center.x)<=1 && Math.abs(z-center.z)<=1;
            int water=local?poolHeight(region.getChunk(x,z,ChunkStatus.CARVERS,false)):Integer.MIN_VALUE;
            if(local && water==Integer.MIN_VALUE) continue;
            for(var dir:Direction.Plane.HORIZONTAL) {
                var probe=new KarstGallery(new BlockPos(x*16,0,z*16),dir,bend);
                var outlet=probe.at(17,probe.meander(17),0);
                int cx=outlet.getX()>>4,cz=outlet.getZ()>>4;
                if(Math.abs(cx-center.x)>1 || Math.abs(cz-center.z)>1) continue;
                boolean self=cx==center.x && cz==center.z;
                if(self && !gallery) continue;
                var target=self?chunk:region.getChunk(cx,cz,ChunkStatus.CARVERS,false);
                if(target.isUpgrading() || target.getPersistedStatus().isOrAfter(ChunkStatus.LIGHT)) continue;
                // A member still awaiting its own decoration will handle this itself.
                if(!self && !target.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES)) continue;
                var site=probe.identify(target,water);
                if(site!=null) site.trim(target,(p,s)->{ if(region.ensureCanWrite(p)) region.setBlock(p,s,2); });
            }
        }
    }

    // On the far side of the outlet the pool may be outside the write region.
    // Match the winding source channel and its roof transition inside the member.
    KarstGallery identify(ChunkAccess target,int water) {
        int low=water==Integer.MIN_VALUE?Math.max(56,target.getMinBuildHeight()+4):water;
        int high=water==Integer.MIN_VALUE?Math.min(180,target.getMaxBuildHeight()-22):water;
        var sample=at(17,meander(17),0).mutable();
        candidate: for(int y=low;y<=high;y++) {
            if(!target.getFluidState(sample.setY(y)).is(FluidTags.WATER)) continue;
            var site=new KarstGallery(origin.atY(y+11),axis,bend);
            for(int t=12;t<=19;t++) {
                var q=site.at(t,site.meander(t),-11);
                var fluid=target.getFluidState(q);
                if(!fluid.isSource() || !fluid.is(FluidTags.WATER)
                        || !target.getBlockState(q.below()).blocksMotion()
                        || !target.getBlockState(q.above()).isAir()) continue candidate;
            }
            if(!target.getBlockState(site.at(12,site.meander(12),-7)).blocksMotion()) continue;
            return site;
        }
        return null;
    }

    void trim(ChunkAccess member,java.util.function.BiConsumer<BlockPos,BlockState> set) {
        for(int t=15;t<=19;t++) for(int v=-halfWidth(t);v<=halfWidth(t);v++) {
            int cap=roof(t,v);
            if(cap<=0) continue;
            var col=at(t,v,0);
            if(!member.getPos().equals(new net.minecraft.world.level.ChunkPos(col))) continue;
            for(int dy=-2;dy<=cap;dy++) {
                var p=col.above(dy);
                var s=member.getBlockState(p);
                if(s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock
                        && !s.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)
                        && s.getFluidState().isEmpty() && !s.hasBlockEntity())
                    set.accept(p,Blocks.AIR.defaultBlockState());
            }
        }
    }

    static boolean occupied(WorldGenLevel world) {
        return world instanceof WorldGenRegion region && occupied(anchor(region));
    }

    static boolean generate(WorldGenLevel world,ChunkAccess center) {
        if(!(world instanceof WorldGenRegion region) || !region.getCenter().equals(center.getPos())) return false;
        var anchor=anchor(region);
        if(anchor==null) return false;
        if(occupied(anchor)) return true;
        if(anchor.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES)) return false;
        var plan=plan(anchor,world.getSeed());
        if(plan==null) return false;
        var area=new Access() {
            public ChunkAccess get(int x,int z) {
                if(!region.hasChunk(x,z)) return null;
                return region.getChunk(x,z,ChunkStatus.CARVERS,false);
            }
            public boolean writable(BlockPos p) { return region.ensureCanWrite(p); }
            public void set(BlockPos p,BlockState b) { region.setBlock(p,b,2); }
        };
        return plan.tryDirections(area)!=null;
    }

    KarstGallery tryDirections(Access area) {
        for(int shift:new int[]{0,3,-3}) {
            Direction d=axis;
            for(int i=0;i<4;i++,d=d.getClockWise()) {
                var trial=new KarstGallery(origin.above(shift),d,bend);
                if(trial.place(area)) return trial;
            }
        }
        return null;
    }

    interface Access {
        ChunkAccess get(int x,int z);
        boolean writable(BlockPos p);
        void set(BlockPos p,BlockState b);
    }

    BlockPos at(int t,int s,int h) {
        // Integer diagonal coordinates. Each longitudinal step advances one cardinal
        // block. Together t and s cover every block in the diamond exactly once.
        int run=Math.floorDiv(t,2);
        return origin.relative(axis,run-s).relative(axis.getClockWise(),t-run+s).above(h);
    }
    int meander(int t) { return (int)Math.round(bend*1.25*Math.sin(t*.29)); }
    int halfWidth(int t) {
        return Math.abs(t)<=10 ? 6-t*t/25 : t>=14 && t<=19?3:2;
    }
    private int waterWidth(int t) {
        return Math.abs(t)<=9?4-t*t/24:t>=15 && t<=18?2:1;
    }
    int floor(int t,int s) {
        int d=Math.abs(s-meander(t));
        if(d>waterWidth(t)) return -11;
        return -12-(int)Math.round(3*Landform.ramp(10,0,Math.abs(t))*Landform.ramp(5,0,d));
    }
    int roof(int t,int s) {
        if((t-17)*(t-17)+(s-meander(t))*(s-meander(t))<=5) return 10;
        return -8+(int)Math.round(5*Landform.ramp(12,0,Math.abs(t)))-Math.abs(s)/3;
    }

    boolean place(Access access) {
        // Resolve the complete footprint before any write. The one-block shell also fits.
        ChunkAccess[] parts=new ChunkAccess[4];
        int ax=origin.getX()>>4,az=origin.getZ()>>4;
        if((origin.getX()&15)!=0 || (origin.getZ()&15)!=0) return false;
        for(int i=0;i<4;i++) {
            int x=ax-(i&1),z=az-(i>>1);
            var chunk=access.get(x,z);
            if(chunk==null || chunk.isUpgrading() || chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES)
                    || chunk.getPos().x!=x || chunk.getPos().z!=z || !chunk.getAllReferences().isEmpty()
                    || chunk.getAllStarts().values().stream().anyMatch(start->start.isValid())) return false;
            parts[i]=chunk;
        }
        // Retain mineral inclusions outside the navigation corridor as solid pillars.
        boolean[] pillar=new boolean[41*13];
        for(int t=-20;t<=20;t++) {
            for(int s=-halfWidth(t);s<=halfWidth(t);s++) {
                int base=floor(t,s),cap=roof(t,s);
                var col=at(t,s,0);
                var chunk=part(parts,col);
                if(!access.writable(col.above(base+1)) || !access.writable(col.above(cap))) return false;
                int surface=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,col.getX(),col.getZ())-origin.getY();
                if(cap>0 && (surface< -3 || surface>8)) return false;
                for(int h=base;h<=cap;h++) {
                    var q=col.above(h);
                    var block=chunk.getBlockState(q);
                    if(block.is(MineTimbers.ORES)) {
                        if(s==0 || s==meander(t) || cap>0) return false;
                        pillar[(t+20)*13+s+6]=true;
                        continue;
                    }
                    if(!block.is(Blocks.DIRT) && !block.is(Blocks.GRAVEL) && !Underground.host(block) && !(cap>0 && h>=surface-5 && ((block.isAir() && h>surface) || block.is(Blocks.GRASS_BLOCK)
                            || block.is(Blocks.DIRT) || block.is(Blocks.SHORT_GRASS) || block.is(Blocks.SNOW) || block.is(Blocks.SNOW_BLOCK)))) return false;
                    if(h==base) continue;
                    if((block.is(Blocks.GRANITE) && chunk.getBlockState(q.below()).is(Blocks.ANDESITE))
                            || (block.is(Blocks.ANDESITE) && chunk.getBlockState(q.above()).is(Blocks.GRANITE))) return false;
                    if(h==cap) {
                        var above=chunk.getBlockState(q.above());
                        if(!above.getFluidState().isEmpty() || above.getBlock() instanceof FallingBlock || cap<0 && !above.blocksMotion()) return false;
                    }
                    for(Direction d:Direction.Plane.HORIZONTAL) {
                        var adj=q.relative(d);
                        var b=part(parts,adj).getBlockState(adj);
                        if(!b.getFluidState().isEmpty() || h<=-11 && !b.blocksMotion()
                                || b.getBlock() instanceof FallingBlock && !part(parts,adj).getBlockState(adj.below()).blocksMotion()) return false;
                    }
                }
            }
        }
        for(int t=-20;t<=20;t++) for(int s=-halfWidth(t);s<=halfWidth(t);s++) {
            if(pillar[(t+20)*13+s+6]) continue;
            int base=floor(t,s),cap=roof(t,s);
            var col=at(t,s,0);
            boolean spire=cap<0 && base==-11 && cap-base>=6 && (t*7+s*3)%5==0;
            for(int h=base+1;h<=cap;h++) {
                var b=(h<=-11?Blocks.WATER:cap>0?Blocks.AIR:Blocks.CAVE_AIR).defaultBlockState();
                if(spire && (h==base+1 || h==cap)) b=Blocks.DRIPSTONE_BLOCK.defaultBlockState();
                if(spire && (h==base+2 || h==cap-1)) b=Blocks.POINTED_DRIPSTONE.defaultBlockState()
                        .setValue(PointedDripstoneBlock.TIP_DIRECTION,h==base+2?Direction.UP:Direction.DOWN);
                var q=col.above(h);
                if(!part(parts,q).getBlockState(q).isAir()) access.set(q,b);
            }
        }
        return true;
    }

    private ChunkAccess part(ChunkAccess[] parts,BlockPos p) {
        int dx=(origin.getX()>>4)-(p.getX()>>4);
        int dz=(origin.getZ()>>4)-(p.getZ()>>4);
        return parts[dx+2*dz];
    }
}
