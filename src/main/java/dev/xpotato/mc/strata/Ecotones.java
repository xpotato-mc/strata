package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

final class Ecotones {
    private static TagKey<Biome> tag(String id) {
        return TagKey.create(Registries.BIOME,ResourceLocation.parse("strata:"+id));
    }
    static final TagKey<Biome> BANK=tag("riparian"), OPEN=tag("forest_margin"), ROCK=tag("rocky_ground");
    static int line(Holder<Biome> biome) {
        float t=biome.value().getBaseTemperature();
        return t<.2f?48:t<=.30f?68:88;
    }
    static double canopyChance(Holder<Biome> biome,int h) {
        return Math.clamp((line(biome)-h)/24.0,0,1);
    }
    // Four local probes, never resolve a chunk on the other side of an edge.
    static boolean nearbyCrown(WorldGenLevel w,BlockPos p) {
        for(int i=0;i<4;i++) {
            var q=p.relative(ForestFloor.direction(i),4);
            if(!ForestFloor.sameChunk(p,q)) continue;
            int top=w.getHeight(Heightmap.Types.OCEAN_FLOOR,q.getX(),q.getZ())-1;
            if(top>=p.getY()+1 && top<=p.getY()+19
                    && w.getBlockState(new BlockPos(q.getX(),top,q.getZ())).is(BlockTags.LEAVES)) return true;
        }
        return false;
    }
    static boolean eligible(Holder<Biome> biome,boolean wet,boolean crown) {
        if(biome.is(BANK)) return wet;
        if(biome.is(OPEN)) return wet || crown;
        return biome.is(RegionalTrees.HABITAT);
    }
}
