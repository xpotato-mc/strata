package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import static dev.xpotato.mc.strata.Landform.*;

/** Layout 32. No neighbouring chunks are loaded or modified. */
final class TerrainIntegrity {
    // A sea-level inlet can straddle a dry aquifer. Restore only open, shallow
    // marine columns before decoration. Do not follow voids into deep caves.
    static void inlet(ChunkAccess chunk,Landform grid,int sea) {
        var cp=chunk.getPos();
        var p=new BlockPos.MutableBlockPos();
        for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
            int a=cp.getMinBlockX()+x,b=cp.getMinBlockZ()+z;
            if(!chunk.getBlockState(p.set(a,sea,b)).isAir()) continue;
            var point=grid.at(x,z);
            if(point.coast()>-.085 || point.coast()<-.49) continue;
            int top=chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,a,b);
            if(top>=sea || top<sea-32) continue;
            var expected=grid.column(x,z,sea+10,sea);
            if(expected.kind()!=Kind.SEA || expected.form()!=Erosion.Form.SHELF) continue;
            var base=chunk.getBlockState(p.setY(top));
            if(!rock(base) && !base.is(Blocks.WATER) && !base.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)) continue;
            for(int y=top+1;y<=sea;y++) chunk.setBlockState(p.setY(y),Blocks.WATER.defaultBlockState(),false);
        }
    }
    // Carvers and surface rules can change the actual bank after the profile pass.
    // Check the final terrain before placing structures. Ignore deep caves and open water.
    static void anchorShallows(ChunkAccess chunk,int sea) {
        var p=new BlockPos.MutableBlockPos();
        var origin=chunk.getPos();
        for(int x=origin.getMinBlockX();x<=origin.getMaxBlockX();x++)
            for(int z=origin.getMinBlockZ();z<=origin.getMaxBlockZ();z++) {
                int top=chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG,x,z);
                if(top<sea || top>sea+6 || !rock(chunk.getBlockState(p.set(x,top,z)))) continue;
                int y=top-1;
                while(y>=sea-3 && chunk.getBlockState(p.setY(y)).blocksMotion()) y--;
                if(y<sea-3) continue;
                int gap=y;
                boolean wet=false;
                while(y>=sea-9) {
                    var b=chunk.getBlockState(p.setY(y));
                    if(b.is(Blocks.WATER)) wet=true;
                    else if(!b.isAir()) break;
                    y--;
                }
                if(y<sea-9) {
                    // A very thin lip above deep water would require a tall pier.
                    // Erode just the lip; never drain a dry cave or remove a thick bank.
                    if(wet && top<=sea+2 && top-gap<=2 && chunk.getBlockState(p.setY(sea-1)).is(Blocks.WATER)) {
                        boolean natural=true;
                        for(int k=gap+1;k<=top;k++) natural&=rock(chunk.getBlockState(p.setY(k)));
                        if(natural) for(int k=gap+1;k<=top;k++)
                            chunk.setBlockState(p.setY(k),(k<=sea?Blocks.WATER:Blocks.AIR).defaultBlockState(),false);
                    }
                    continue;
                }
                if(!chunk.getBlockState(p.setY(y)).blocksMotion()) continue;
                boolean falling=chunk.getBlockState(p.setY(gap+1)).getBlock() instanceof net.minecraft.world.level.block.FallingBlock;
                if(!wet && (gap<sea-1 || gap-y>(falling?6:3))) continue;
                for(int k=y+1;k<=gap;k++) chunk.setBlockState(p.setY(k),Blocks.STONE.defaultBlockState(),false);
            }
    }
    // Wet banks already follow this taper. Do not build a dam across a deeper seabed.
    static Shape mouth(Point p,Shape s,int ground,int sea) {
        if(s.kind()!=Kind.RIVER || s.water()!=sea || ground>=s.floor() || p.coast()>=-.10) return s;
        int bed=(int)Math.round(s.floor()+(ground-s.floor())*ramp(-.10,-.22,p.coast()));
        return bed==s.floor()?s:new Shape(s.kind(),bed,sea,s.form());
    }

    // Only use the outer band of a padded start. Keep the full protection over all pieces.
    static Shape blend(Shape s,Shape protectedShape,int ground,int sea,int x,int z,BoundingBox box) {
        if(s==protectedShape || protectedShape.kind()!=Kind.BASE ||
                (s.kind()!=Kind.SEA && s.kind()!=Kind.SHORE) || s.floor()>=ground) return protectedShape;
        int margin=Math.min(Math.min(x-box.minX(),box.maxX()-x),Math.min(z-box.minZ(),box.maxZ()-z));
        if(margin<=0) return s;
        if(margin>=9) return protectedShape;
        int y=s.floor()+(int)Math.round((ground-s.floor())*ramp(0,9,margin));
        if(y==ground) return protectedShape;
        return y<sea?new Shape(Kind.SEA,y,sea,s.form()):new Shape(Kind.SHORE,y,y,Erosion.Form.CLIFF);
    }

    // The padded reference is at least 12 cells wider than every piece.
    // Fade to untouched Strata terrain before that reference can disappear.
    static Shape apron(Shape s,Shape safe,int ground,int sea,double distance) {
        if(distance>=12) return s;
        if(distance<=1) return safe;
        double f=ramp(1,12,distance);
        int bed=(int)Math.round(safe.floor()+(s.floor()-safe.floor())*f);
        // Interpolate the bank, never a series of perched lake surfaces against the road.
        if(s.kind()==Kind.LAKE && s.wet() && safe.kind()==Kind.BASE) {
            if(ground<s.water()) {
                double rim=ramp(1,6,distance);
                int crest=Math.max(ground,s.water());
                bed=distance<=6?(int)Math.round(ground+(crest-ground)*rim)
                        :(int)Math.round(crest+(s.floor()-crest)*ramp(6,12,distance));
                if(distance<=6) return new Shape(Kind.BANK,bed,bed);
            }
            return bed>=s.water()?new Shape(Kind.BANK,bed,bed):new Shape(Kind.LAKE,bed,s.water(),s.form());
        }
        int start=safe.kind()==Kind.BASE?Math.max(ground,sea):safe.water();
        int water=Math.max(bed,(int)Math.round(start+(s.water()-start)*f));
        if(!s.wet() && start<=safe.floor()) water=bed;
        if(bed==ground && water==start && safe.kind()==Kind.BASE) return safe;
        if(bed==water) return new Shape(Kind.BANK,bed,bed);
        return new Shape(s.channel()?s.kind():Kind.SEA,bed,water,s.form());
    }

    // A bank cut through a shallow aquifer can leave a thin roof. Connect only
    // shallow pockets to the existing bed, never extend piers into a cavern.
    static void rootBar(Shape s,int sea,java.util.function.IntFunction<BlockState> read,Continents.Writer write) {
        if(s.kind()!=Kind.BANK || s.floor()<sea-2 || s.floor()>sea+5) return;
        int top=s.floor()-1, bottom=s.floor()-10;
        int y=top;
        while(y>=s.floor()-4 && read.apply(y).blocksMotion()) y--;
        if(y<s.floor()-4) return;
        int first=y;
        while(y>=bottom && (read.apply(y).isAir() || read.apply(y).is(Blocks.WATER))) y--;
        if(y<bottom || !read.apply(y).blocksMotion()) return;
        for(int k=y+1;k<=first;k++) write.set(k,Blocks.STONE.defaultBlockState());
    }

    // Raised rivers are built above the vanilla aquifer. A later ravine must
    // not open the elevated bed or the shallow bank into that lower aquifer.
    static void seal(net.minecraft.world.level.chunk.ProtoChunk chunk,Shape[] shapes,int sea,boolean protectWetBanks) {
        var mask=chunk.getOrCreateCarvingMask(net.minecraft.world.level.levelgen.GenerationStep.Carving.AIR);
        for(int i=0;i<256;i++) {
            var s=shapes[i];
            if(s.water()<sea || !(s.channel() || s.kind()==Kind.BANK)) continue;
            // A submerged bank needs the same bed protection as a channel.
            int depth=(s.channel() || protectWetBanks && s.wet())?4:Math.min(12,s.floor()-sea+3);
            for(int y=s.floor()-depth+1;y<=s.water();y++) mask.set(i&15,y,i>>4);
        }
    }

    // A rigid piece can create a thin shelf over water. Taper its submerged
    // foundation over the same padded area, without filling air or cutting solid rock.
    static int toe(BoundingBox q,int x,int z,int sea) {
        int dx=Math.max(0,Math.max(q.minX()-x,x-q.maxX()));
        int dz=Math.max(0,Math.max(q.minZ()-z,z-q.maxZ()));
        double distance=Math.hypot(dx,dz);
        if(distance>=12) return Integer.MIN_VALUE;
        // The noise beard extends several columns past a rigid piece. Support
        // that apron too, then taper to zero before the reference boundary.
        double drop=2*Math.max(0,distance-3)+Math.max(0,distance-6);
        return sea-1-(int)Math.ceil(drop);
    }

    static void support(ChunkAccess chunk,java.util.List<BoundingBox> pieces,Shape[] shapes,int sea) {
        var pos=new BlockPos.MutableBlockPos();
        int x0=chunk.getPos().getMinBlockX(),z0=chunk.getPos().getMinBlockZ();
        for(int i=0;i<256;i++) {
            if(shapes[i].channel() || shapes[i].form()==Erosion.Form.BRAID) continue;
            int x=x0+(i&15),z=z0+(i>>4),cap=Integer.MIN_VALUE;
            for(var q:pieces) cap=Math.max(cap,toe(q,x,z,sea));
            if(cap==Integer.MIN_VALUE) continue;
            // Preserve every sea-level water block. Bridge only a continuous
            // water pocket with a solid base, never an open cavern or deep ocean.
            int y=cap;
            while(y>sea-26 && chunk.getBlockState(pos.set(x,y,z)).blocksMotion()) y--;
            int first=y;
            while(y>sea-26 && chunk.getBlockState(pos.set(x,y,z)).is(Blocks.WATER)) y--;
            if(y<=sea-26 || !chunk.getBlockState(pos.set(x,y,z)).blocksMotion()) continue;
            for(int k=y+1;k<=first;k++) chunk.setBlockState(pos.set(x,k,z),Blocks.STONE.defaultBlockState(),false);
        }
    }

    static boolean rock(BlockState b) {
        return b.is(Blocks.STONE) || b.is(Blocks.DIRT) || b.is(Blocks.GRASS_BLOCK)
                || b.is(Blocks.SANDSTONE) || b.is(Blocks.SAND) || b.is(Blocks.GRAVEL)
                || b.is(Blocks.ANDESITE) || b.is(Blocks.GRANITE) || b.is(Blocks.DIORITE);
    }

    // Six-face isolation only. A ledge with even one solid neighbour is retained.
    private static final Direction[] SIDES={Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST};
    static void clean(ChunkAccess chunk,Continents gen,RandomState state) {
        var origin=chunk.getPos();
        int x0=origin.getMinBlockX(),z0=origin.getMinBlockZ();
        var pos=new BlockPos.MutableBlockPos();
        for(int sy=32;sy<96;sy+=16) {
            var section=chunk.getSection(chunk.getSectionIndex(sy));
            if(section.hasOnlyAir() || !section.maybeHas(b->!b.blocksMotion())) continue;
            for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
                int a=x0+x,b=z0+z;
                boolean below=chunk.getBlockState(pos.set(a,sy-1,b)).blocksMotion();
                for(int k=0;k<16;k++) {
                    var block=section.getBlockState(x,k,z);
                    boolean candidate=!below && rock(block);
                    below=block.blocksMotion();
                    if(!candidate) continue;
                    int y=sy+k;
                    if(y<=32 || y>=95 || chunk.getBlockState(pos.set(a,y+1,b)).blocksMotion()) continue;
                    boolean supported=false;
                    boolean water=chunk.getBlockState(pos.set(a,y+1,b)).is(Blocks.WATER);
                    for(var dir:SIDES) {
                        int u=a+dir.getStepX(),v=b+dir.getStepZ();
                        if((u>>4)!=origin.x || (v>>4)!=origin.z) continue;
                        if(chunk.getBlockState(pos.set(u,y,v)).blocksMotion()) { supported=true; break; }
                    }
                    if(supported) continue;
                    if(x==0 || z==0 || x==15 || z==15) for(var dir:SIDES) {
                        int u=a+dir.getStepX(),v=b+dir.getStepZ();
                        if((u>>4)==origin.x && (v>>4)==origin.z) continue;
                        if(gen.getBaseColumn(u,v,chunk,state).getBlock(y).blocksMotion()) { supported=true; break; }
                    }
                    if(!supported) {
                        chunk.setBlockState(pos.set(a,y,b),(water?Blocks.WATER:Blocks.AIR).defaultBlockState(),false);
                        below=false;
                    }
                }
            }
        }
    }
}
