package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;

final class ForestFloor {
    private static final Direction[] CARDINAL={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};
    static Direction direction(int roll) { return CARDINAL[roll]; }
    private static double sample(long seed,int x,int z) {
        long h=seed ^ (x*0x632be59bd9b4e019L) ^ (z*0x9e3779b97f4a7c15L);
        h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;
        h=(h^(h>>>27))*0x94d049bb133111ebL;
        return ((h^(h>>>31))>>>11)*0x1.0p-53;
    }
    // Smooth interpolation across 128-block cells, including negative coordinates.
    private static double weight(int v) {
        double t=(v&127)/128.0;
        return t*t*(3-2*t);
    }
    static double density(long seed,int x,int z) {
        int i=x>>7,j=z>>7;
        double u=weight(x),v=weight(z);
        double a=(1-u)*sample(seed,i,j)+u*sample(seed,i+1,j);
        double b=(1-u)*sample(seed,i,j+1)+u*sample(seed,i+1,j+1);
        double d=a+(b-a)*v;
        return .06+.90*d*d;
    }
    static boolean sameChunk(BlockPos p,BlockPos q) {
        return (p.getX()>>4)==(q.getX()>>4) && (p.getZ()>>4)==(q.getZ()>>4);
    }
    private static boolean clear(WorldGenLevel world,BlockPos q) {
        return world.ensureCanWrite(q) && world.getBlockState(q).isAir()
                && world.getBlockState(q.below()).is(BlockTags.DIRT);
    }
    static boolean cover(WorldGenLevel world,BlockPos q,Block block) {
        var state=block.defaultBlockState();
        return clear(world,q) && state.canSurvive(world,q) && world.setBlock(q,state,2);
    }
    static boolean fall(WorldGenLevel world,BlockPos p,Block log,Direction dir,int length) {
        if(!sameChunk(p,p.relative(dir,length-1))) return false;
        for(int i=0;i<length;i++) if(!clear(world,p.relative(dir,i))) return false;
        var state=log.defaultBlockState().setValue(RotatedPillarBlock.AXIS,dir.getAxis());
        for(int i=0;i<length;i++) world.setBlock(p.relative(dir,i),state,2);
        return true;
    }
}
