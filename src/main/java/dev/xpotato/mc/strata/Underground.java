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

// One bounded rock survey per selected chunk. No ore, loot, fluid sources or block entities.
final class Underground extends Feature<NoneFeatureConfiguration> {
    Underground() { super(NoneFeatureConfiguration.CODEC); }
    static boolean host(BlockState b) {
        return b.is(Blocks.STONE) || b.is(Blocks.GRANITE) || b.is(Blocks.DIORITE) || b.is(Blocks.ANDESITE)
                || b.is(Blocks.TUFF) || b.is(Blocks.DEEPSLATE) || b.is(Blocks.CALCITE);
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
            else if(u==0 && v>0 && v<7) w.setBlock(col,Blocks.RAIL.defaultBlockState().setValue(
                    net.minecraft.world.level.block.RailBlock.SHAPE,dir.getAxis()==Direction.Axis.X?
                    net.minecraft.world.level.block.state.properties.RailShape.EAST_WEST:
                    net.minecraft.world.level.block.state.properties.RailShape.NORTH_SOUTH),2);
        }
        return true;
    }
    static boolean chimney(WorldGenLevel w,BlockPos p) {
        if(!host(w.getBlockState(p.below())) && !w.getBlockState(p.below()).is(Blocks.GRAVEL)) return false;
        for(int i=0;i<5;i++) if(!w.getBlockState(p.above(i)).is(Blocks.WATER)) return false;
        for(int i=0;i<3;i++) w.setBlock(p.above(i),Blocks.BASALT.defaultBlockState(),2);
        w.setBlock(p.above(3),Blocks.BLACKSTONE.defaultBlockState(),2);
        return true;
    }
    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if(!(ctx.chunkGenerator() instanceof Continents g) || g.layout<7 || !RiverNavigation.outcrops()) return false;
        var w=ctx.level();
        var p=ctx.origin();
        int x=(p.getX()&~15)+8,z=(p.getZ()&~15)+8;
        int floor=w.getHeight(Heightmap.Types.OCEAN_FLOOR,x,z);
        if(floor<22) {
            var bed=new BlockPos(x,floor,z);
            if(!w.getBiome(bed).is(Region.VENT)) return false;
            boolean made=chimney(w,bed);
            for(Direction d:Direction.Plane.HORIZONTAL) {
                var q=bed.relative(d,2);
                if(ctx.random().nextBoolean()) made|=chimney(w,q.atY(w.getHeight(Heightmap.Types.OCEAN_FLOOR,q.getX(),q.getZ())));
            }
            return made;
        }
        if(floor<68 || !ctx.random().nextBoolean()) return false;
        var pt=Landform.single(w.getLevel().getChunkSource().randomState().sampler(),x,z);
        boolean mine=Landform.fault(pt)>.18 || ctx.random().nextInt(4)==0;
        Direction dir=Direction.from2DDataValue(ctx.random().nextInt(4));
        var start=new BlockPos(x,Math.min(floor-9,105),z).relative(dir.getOpposite(),4);
        for(int n=0;n<56;n++) {
            var q=start.below(n);
            if(w.getBlockState(q).isAir() && host(w.getBlockState(q.below())) && carve(w,q.relative(dir),dir,mine)) return true;
        }
        return false;
    }
}
