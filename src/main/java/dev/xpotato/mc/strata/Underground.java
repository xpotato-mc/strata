package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// One bounded rock survey per selected chunk. No ore, loot or block entities. Water sources require a sealed floor.
final class Underground extends Feature<NoneFeatureConfiguration> {
    Underground() { super(NoneFeatureConfiguration.CODEC); }
    static boolean host(BlockState b) {
        return b.is(Blocks.STONE) || b.is(Blocks.GRANITE) || b.is(Blocks.DIORITE) || b.is(Blocks.ANDESITE)
                || b.is(Blocks.TUFF) || b.is(Blocks.DEEPSLATE) || b.is(Blocks.CALCITE) || Geology.rock(b);
    }
    static boolean carve(WorldGenLevel w,BlockPos p,Direction dir,boolean mine) {
        // Start at an existing dry opening. Check the whole shell before the first write.
        Direction side=dir.getClockWise();
        int length=mine?9:6,width=mine?1:2;
        for(int v=-1;v<=length;v++) for(int u=-width-1;u<=width+1;u++) {
            var col=p.relative(dir,v).relative(side,u);
            if(!ForestFloor.sameChunk(p,col)) return false;
            for(int y=-1;y<=(mine?3:4);y++) {
                var at=col.above(y);
                var b=w.getBlockState(at);
                if(v==-1 && y>=0 && y<=1 && u==0) {
                    if(!b.isAir()) return false;
                } else if(!host(b) && !(v<=0 && y>=0 && b.isAir())) return false;
            }
        }
        for(int v=0;v<length;v++) for(int u=-width;u<=width;u++) {
            var col=p.relative(dir,v).relative(side,u);
            boolean frame=mine && v%4==0;
            for(int y=0;y<(mine?3:4);y++) {
                if(!mine && Math.abs(u)*2+Math.abs(y-1)+Math.abs(v-3)>7) continue;
                var block=Blocks.CAVE_AIR;
                if(frame && (Math.abs(u)==1 || y==2)) block=Blocks.DARK_OAK_LOG;
                if(!mine && y==3 && (v+u)%3==0) block=Blocks.DRIPSTONE_BLOCK;
                w.setBlock(col.above(y),block.defaultBlockState(),2);
            }
            if(!mine) w.setBlock(col.below(),Blocks.CALCITE.defaultBlockState(),2);
            else if(u==0 && v>0 && v<7) w.setBlock(col,rail(dir),2);
        }
        return true;
    }
    private static BlockState rail(Direction dir) {
        return Blocks.RAIL.defaultBlockState().setValue(
                    net.minecraft.world.level.block.RailBlock.SHAPE,dir.getAxis()==Direction.Axis.X?
                    net.minecraft.world.level.block.state.properties.RailShape.EAST_WEST:
                    net.minecraft.world.level.block.state.properties.RailShape.NORTH_SOUTH);
    }
    // A narrow entrance leads into a vaulted room. Validate its shell before carving.
    static boolean hall(WorldGenLevel w,BlockPos p,Direction dir,boolean mine) {
        Direction side=dir.getClockWise();
        for(int v=-1;v<=10;v++) {
            int radius=v<2?2:5;
            for(int u=-radius;u<=radius;u++) {
                var col=p.relative(dir,v).relative(side,u);
                if(!ForestFloor.sameChunk(p,col)) return false;
                for(int y=-1;y<=(v<2?3:6);y++) {
                    var state=w.getBlockState(col.above(y));
                    if(v==-1 && u==0 && (y==0 || y==1)) {
                        if(!state.isAir()) return false;
                    } else if(!host(state) && !(v<=0 && y>=0 && state.isAir())) return false;
                }
            }
        }
        for(int v=0;v<10;v++) {
            int radius=v<3?1:4;
            for(int u=-radius;u<=radius;u++) {
                var col=p.relative(dir,v).relative(side,u);
                int height=v<3?3:6-Math.max(0,Math.abs(u)-2);
                boolean truss=mine && (v==3 || v==6 || v==9);
                for(int y=0;y<height;y++) {
                    var block=Blocks.CAVE_AIR;
                    if(truss && (Math.abs(u)==4 || y==height-1)) block=Blocks.DARK_OAK_LOG;
                    if(!mine && y==height-1 && v>=3 && (u+v)%4==0) block=Blocks.DRIPSTONE_BLOCK;
                    w.setBlock(col.above(y),block.defaultBlockState(),2);
                }
                if(!mine) w.setBlock(col.below(),Blocks.CALCITE.defaultBlockState(),2);
                else if(u==0 && v<9) w.setBlock(col,rail(dir),2);
            }
        }
        return true;
    }
    // A failed extension leaves the verified dry hall as it was.
    static boolean annex(WorldGenLevel w,BlockPos p,Direction dir,boolean mine) {
        var side=dir.getClockWise();
        var center=p.relative(dir,7);
        int bottom=mine?-6:-2;
        for(int u=-2;u<=2;u++) for(int v=-2;v<=2;v++) {
            var col=center.relative(dir,v).relative(side,u);
            if(!ForestFloor.sameChunk(p,col)) return false;
            for(int y=bottom;y<=-2;y++) if(!host(w.getBlockState(col.above(y)))) return false;
            if(!host(w.getBlockState(col.below()))) return false;
        }
        if(!mine) {
            for(int u=-1;u<=1;u++) for(int v=-1;v<=1;v++)
                w.setBlock(center.relative(dir,v).relative(side,u).below(),Blocks.WATER.defaultBlockState(),2);
            return true;
        }
        // Bottom landing and a ladder along the side, clear of the rail.
        for(int u=-1;u<=1;u++) for(int v=-1;v<=1;v++) for(int y=-5;y<=-3;y++)
            w.setBlock(center.relative(dir,v).relative(side,u).above(y),Blocks.CAVE_AIR.defaultBlockState(),2);
        for(int y=-5;y<=-1;y++) w.setBlock(center.relative(side).above(y),Blocks.LADDER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LadderBlock.FACING,side.getOpposite()),2);
        return true;
    }
    // Extend the landing back under the entry. Retain the rock between both levels.
    static boolean lowerLevel(WorldGenLevel w,BlockPos p,Direction dir) {
        var side=dir.getClockWise();
        if(!w.getBlockState(p.relative(dir,7).relative(side).below(5)).is(Blocks.LADDER)) return false;
        for(int v=0;v<=5;v++) for(int u=-2;u<=2;u++) {
            var col=p.relative(dir,v).relative(side,u);
            if(!ForestFloor.sameChunk(p,col)) return false;
            for(int y=-6;y<=-2;y++) if(!host(w.getBlockState(col.above(y)))) return false;
        }
        for(int v=1;v<=5;v++) for(int u=-1;u<=1;u++) {
            var foot=p.relative(dir,v).relative(side,u).below(5);
            for(int h=0;h<=2;h++) {
                boolean frame=(v==2||v==5) && (h==2||u!=0);
                var state=frame?Blocks.DARK_OAK_LOG.defaultBlockState():
                        u==0 && h==0?rail(dir):Blocks.CAVE_AIR.defaultBlockState();
                w.setBlock(foot.above(h),state,2);
            }
        }
        return true;
    }
    static void decorate(WorldGenLevel w,BlockPos p,Direction dir,boolean volcanic) {
        var side=dir.getClockWise();
        for(int sign:new int[]{-1,1}) for(int v=4;v<=8;v+=2) {
            var foot=p.relative(dir,v).relative(side,3*sign);
            if(!w.getBlockState(foot.below()).is(Blocks.CALCITE) || !w.getBlockState(foot).isAir()) continue;
            if(volcanic) {
                if(!w.getBlockState(foot.above()).isAir()) continue;
                w.setBlock(foot.below(),Blocks.BLACKSTONE.defaultBlockState(),2);
                for(int y=0;y<(v==6?2:1);y++) w.setBlock(foot.above(y),Blocks.BASALT.defaultBlockState(),2);
            } else {
                var ceiling=w.getBlockState(foot.above(4));
                if(!w.getBlockState(foot.above(3)).isAir() || !(ceiling.isAir() || ceiling.is(Blocks.DRIPSTONE_BLOCK))) continue;
                w.setBlock(foot.above(4),Blocks.DRIPSTONE_BLOCK.defaultBlockState(),2);
                w.setBlock(foot.above(3),Blocks.POINTED_DRIPSTONE.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.PointedDripstoneBlock.TIP_DIRECTION,Direction.DOWN),2);
            }
        }
    }
    static boolean chimney(WorldGenLevel w,BlockPos p) {
        return chimney(w,p,SmokerVent.SULFIDES);
    }
    static boolean chimney(WorldGenLevel w,BlockPos p,net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> sulfides) {
        if(!SmokerVent.clear(w,p)) return false;
        var cap=switch(SmokerVent.sample(w,p,sulfides)) {
            case DORMANT -> Blocks.BLACKSTONE;
            case THERMAL -> Strata.THERMAL.get();
            case SULFIDE -> Strata.SMOKER.get();
        };
        for(int i=0;i<3;i++) w.setBlock(p.above(i),Blocks.BASALT.defaultBlockState(),2);
        w.setBlock(p.above(3),cap.defaultBlockState(),2);
        if(RiverNavigation.marineLife()) SmokerVent.colonize(w,p);
        return true;
    }
    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if(!(ctx.chunkGenerator() instanceof Continents g) || g.layout<7 || !RiverNavigation.outcrops()) return false;
        var w=ctx.level();
        if(g.layout>=20 && RiverNavigation.caverns() && RiverNavigation.groundwater() && KarstGallery.occupied(w)) return false;
        var p=ctx.origin();
        int x=(p.getX()&~15)+8,z=(p.getZ()&~15)+8;
        int floor=w.getHeight(Heightmap.Types.OCEAN_FLOOR,x,z);
        if(floor<=23) {
            var bed=new BlockPos(x,floor,z);
            if(!w.getBiome(bed).is(Region.VENT)) return false;
            bed=SmokerVent.select(w,bed);
            boolean made=chimney(w,bed);
            for(Direction d:Direction.Plane.HORIZONTAL) {
                var q=bed.relative(d,2);
                if(!ctx.random().nextBoolean()) continue;
                q=q.atY(w.getHeight(Heightmap.Types.OCEAN_FLOOR,q.getX(),q.getZ()));
                if(q.getY()>=-47 && q.getY()<=23 && w.getBiome(q).is(Region.VENT)) made|=chimney(w,q);
            }
            return made;
        }
        if(floor<68 || !ctx.random().nextBoolean()) return false;
        var pt=Landform.single(w.getLevel().getChunkSource().randomState().sampler(),x,z);
        boolean mine=Landform.fault(pt)>.18 || ctx.random().nextInt(4)==0;
        var rock=w.getBlockState(new BlockPos(x,floor-6,z));
        boolean karst=g.layout>=12 && rock.is(Geology.KARST.block.get());
        boolean volcanic=g.layout>=12 && rock.is(Geology.VOLCANIC.block.get());
        if(karst || volcanic) mine=false;
        if(g.layout>=12 && rock.is(Geology.CONTACT.block.get())) mine=true;
        Direction dir=Direction.from2DDataValue(ctx.random().nextInt(4));
        var start=new BlockPos(x,Math.min(floor-9,105),z).relative(dir.getOpposite(),4);
        boolean tryHall=karst || volcanic || g.layout>=14 && mine || g.layout>=8 && ctx.random().nextInt(3)==0;
        for(int n=0;n<56;n++) {
            var q=start.below(n);
            if(!w.getBlockState(q).isAir() || !host(w.getBlockState(q.below()))) continue;
            if(tryHall && hall(w,q.relative(dir),dir,mine)) {
                var origin=q.relative(dir);
                if(g.layout>=11 && annex(w,origin,dir,mine) && g.layout>=14) {
                    if(mine) lowerLevel(w,origin,dir);
                    else if(karst && Springs.runnel(w,origin,dir) && g.layout>=18
                            && RiverNavigation.groundwater() && w.getChunk(origin).getAllReferences().isEmpty())
                        Springs.karst(w,origin,dir);
                }
                if(karst || volcanic) decorate(w,origin,dir,volcanic);
                return true;
            }
            tryHall=false;
            if(carve(w,q.relative(dir),dir,mine)) return true;
        }
        return false;
    }
}
