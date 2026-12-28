package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class SurfaceRocks extends Feature<NoneFeatureConfiguration> {
    SurfaceRocks() { super(NoneFeatureConfiguration.CODEC); }

    static boolean placeRock(WorldGenLevel world,BlockPos p,boolean moss) {
        var ground=world.getBlockState(p.below());
        if(!world.ensureCanWrite(p) || !world.isEmptyBlock(p)
                || !(ground.is(Blocks.STONE) || ground.is(Blocks.GRAVEL) || ground.is(Blocks.ANDESITE))) return false;
        return world.setBlock(p,(moss?Blocks.MOSSY_COBBLESTONE:ground.is(Blocks.GRAVEL)
                ?Blocks.COBBLESTONE:ground.getBlock()).defaultBlockState(),2);
    }
    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        var w=ctx.level();
        if(!RiverNavigation.rocks() || w.getLevel().dimension()!=Level.OVERWORLD) return false;
        var rng=ctx.random();
        int x=(ctx.origin().getX()&~15)+rng.nextInt(16);
        int z=(ctx.origin().getZ()&~15)+rng.nextInt(16);
        int y=w.getHeight(Heightmap.Types.OCEAN_FLOOR,x,z);
        if(y<ctx.chunkGenerator().getSeaLevel() || y+2>=w.getMaxBuildHeight()) return false;
        var p=new BlockPos(x,y,z);
        var b=w.getBiome(p);
        if(!b.is(Ecotones.ROCK)) return false;
        boolean damp=WildPlants.waterside(w,p.below()) || (b.value().hasPrecipitation() && rng.nextInt(4)==0);
        if(!placeRock(w,p,damp)) return false;
        if(rng.nextBoolean()) {
            int start=rng.nextInt(4);
            for(int i=0;i<2;i++) {
                var q=p.relative(ForestFloor.direction((start+i)&3));
                if(ForestFloor.sameChunk(p,q)) placeRock(w,q,damp && rng.nextBoolean());
            }
            if(rng.nextBoolean()) placeRock(w,p.above(),false);
        }
        return true;
    }
}
