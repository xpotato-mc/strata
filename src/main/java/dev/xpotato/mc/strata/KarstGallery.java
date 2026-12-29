package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/** One origin per five-by-five cell. A single feature owns both river crossings. */
record KarstGallery(BlockPos origin,Direction axis,int bend) {
    static boolean owner(long seed,int x,int z) {
        long hash=Cavern.sample(seed,Math.floorDiv(x,5),Math.floorDiv(z,5));
        return Math.floorMod(x,5)==1+Long.remainderUnsigned(hash,3)
                && Math.floorMod(z,5)==1+Long.remainderUnsigned(hash>>>12,3);
    }

    static KarstGallery plan(ChunkAccess center,long seed) {
        var pos=center.getPos();
        if(!owner(seed,pos.x,pos.z)) return null;
        var p=pos.getMiddleBlockPosition(0);
        int y=center.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,p.getX(),p.getZ());
        if(y<74 || y>192 || y-22<center.getMinBuildHeight() || y+11>=center.getMaxBuildHeight()) return null;
        if(!center.getBlockState(p.atY(y-5)).is(Geology.KARST.block.get())
                || !center.getBlockState(p.atY(y-6)).is(Geology.KARST.block.get())) return null;
        long hash=Cavern.sample(seed,pos.x,pos.z);
        return new KarstGallery(p.atY(y-4),Direction.from2DDataValue((int)(hash>>>16)&3),(hash&1)==0?1:-1);
    }

    static boolean generate(WorldGenLevel world,ChunkAccess center) {
        if(!(world instanceof WorldGenRegion region)) return false;
        var plan=plan(center,world.getSeed());
        if(plan==null) return false;
        if(Boolean.getBoolean("strata.traceGallery")) com.mojang.logging.LogUtils.getLogger().info("KARST_PLAN {}",plan);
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
        return origin.relative(axis,t).relative(axis.getClockWise(),s).above(h);
    }
    int meander(int t) { return (int)Math.round(bend*1.5*Math.sin(t*.29)); }
    private int halfWidth(int t) {
        return Math.abs(t)<=10 ? 6-t*t/25 : t>=14 && t<=19?3:2;
    }
    private int waterWidth(int t) {
        return Math.abs(t)<=9?4-t*t/24:t>=15 && t<=18?2:1;
    }
    private int floor(int t,int s) {
        int d=Math.abs(s-meander(t));
        if(d>waterWidth(t)) return -11;
        return -12-(int)Math.round(3*Landform.ramp(10,0,Math.abs(t))*Landform.ramp(5,0,d));
    }
    private int roof(int t,int s) {
        if((t-17)*(t-17)+(s-meander(t))*(s-meander(t))<=5) return 10;
        return -8+(int)Math.round(5*Landform.ramp(12,0,Math.abs(t)))-Math.abs(s)/3;
    }

    private boolean skip(String reason) {
        if(Boolean.getBoolean("strata.traceGallery")) com.mojang.logging.LogUtils.getLogger().info("KARST_SKIP {} {}",axis,reason);
        return false;
    }

    boolean place(Access access) {
        // Resolve the complete footprint before any write. The one-block shell also fits.
        ChunkAccess[] parts=new ChunkAccess[3];
        for(int i=0;i<3;i++) {
            var p=at(16*(i-1),0,0);
            var chunk=access.get(p.getX()>>4,p.getZ()>>4);
            if(chunk==null || chunk.isUpgrading() || chunk.getPersistedStatus().isAfter(ChunkStatus.FEATURES)
                    || !chunk.getPos().equals(new net.minecraft.world.level.ChunkPos(p))
                    || !chunk.getAllReferences().isEmpty() || chunk.getAllStarts().values().stream().anyMatch(start->start.isValid())) return skip("chunk "+i);
            parts[i]=chunk;
        }
        // Retain mineral inclusions outside the navigation corridor as solid pillars.
        boolean[] pillar=new boolean[41*13];
        for(int t=-20;t<=20;t++) {
            var p=at(t,0,0);
            var chunk=part(parts,p);
            for(int s=-halfWidth(t);s<=halfWidth(t);s++) {
                int base=floor(t,s),cap=roof(t,s);
                var col=at(t,s,0);
                if(!access.writable(col.above(base+1)) || !access.writable(col.above(cap))) return skip("bounds");
                int surface=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,col.getX(),col.getZ())-origin.getY();
                if(cap>0 && (surface< -3 || surface>8)) return skip("altitude "+surface);
                for(int h=base;h<=cap;h++) {
                    var q=col.above(h);
                    var block=chunk.getBlockState(q);
                    if(block.is(MineTimbers.ORES)) {
                        if(s==meander(t) || t> -20 && s==meander(t-1) || cap>0) return skip("ore in channel");
                        pillar[(t+20)*13+s+6]=true;
                        continue;
                    }
                    if(!block.is(Blocks.DIRT) && !block.is(Blocks.GRAVEL) && !Underground.host(block) && !(cap>0 && h>=surface-5 && ((block.isAir() && h>surface) || block.is(Blocks.GRASS_BLOCK)
                            || block.is(Blocks.DIRT) || block.is(Blocks.SHORT_GRASS) || block.is(Blocks.SNOW) || block.is(Blocks.SNOW_BLOCK)))) return skip("obstacle "+block+" h="+h);
                    if(h==base) continue;
                    if((block.is(Blocks.GRANITE) && chunk.getBlockState(q.below()).is(Blocks.ANDESITE))
                            || (block.is(Blocks.ANDESITE) && chunk.getBlockState(q.above()).is(Blocks.GRANITE))) return skip("marker");
                    if(h==cap) {
                        var above=chunk.getBlockState(q.above());
                        if(!above.getFluidState().isEmpty() || above.getBlock() instanceof FallingBlock || cap<0 && !above.blocksMotion()) return skip("cap");
                    }
                    for(Direction d:Direction.Plane.HORIZONTAL) {
                        var adj=q.relative(d);
                        var b=part(parts,adj).getBlockState(adj);
                        if(!b.getFluidState().isEmpty() || h<=-11 && !b.blocksMotion()
                                || b.getBlock() instanceof FallingBlock && !part(parts,adj).getBlockState(adj.below()).blocksMotion()) return skip("side "+b);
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
        int index=((p.getX()>>4)-(origin.getX()>>4))*axis.getStepX()
                +((p.getZ()>>4)-(origin.getZ()>>4))*axis.getStepZ();
        return parts[1+index];
    }
}
