package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap;
import static net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG;

final class ShelfTests {
    static void check(GameTestHelper h,Continents gen,RandomState state) {
        var src=(TropicalShelf)gen.getBiomeSource();
        var sampler=state.sampler();
        var rng=new java.util.Random(8271);
        var sand=Strata.CORAL_SAND.get().defaultBlockState();
        h.assertTrue(sand.is(BlockTags.SAND) && sand.is(BlockTags.MINEABLE_WITH_SHOVEL)
                && Strata.BED.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_SHOVEL),"sand and riverbed tags");
        var regions=src.regions.orElseThrow();
        h.assertTrue(regions.woods().is(RegionalTrees.HABITAT) && regions.woods().is(WildPlants.HABITAT),"forest generation tags");
        var remaining=new java.util.HashSet<>(regions.all().toList());
        // The rare gorge has a separate deterministic catchment survey in CataractTests.
        var gorge=regions.gorge().orElseThrow();
        h.assertTrue(src.possibleBiomes().contains(gorge),"registered mist gorge");
        remaining.remove(gorge);
        var sites=new java.util.Random(7753);
        for(int n=0;n<60000 && !remaining.isEmpty();n++) {
            int x=sites.nextInt(-65536,65536),z=sites.nextInt(-65536,65536);
            for(int y:new int[]{0,15,19,24}) {
                var b=src.getNoiseBiome(x,y,z,sampler);
                if(remaining.remove(b)) {
                    h.assertTrue(src.possibleBiomes().contains(b),"registered region");
                    com.mojang.logging.LogUtils.getLogger().info("STRATA_REGION_SITE {} x={} y={} z={}",
                            b.unwrapKey().orElseThrow().location(),x*4,y*4,z*4);
                }
            }
        }
        h.assertTrue(remaining.isEmpty(),"missing regions "+remaining);
        int lagoon=0,reef=0,changed=0;
        for(int i=0;i<65536 && (lagoon==0 || reef==0);i++) {
            int x=rng.nextInt(-65536,65536),z=rng.nextInt(-65536,65536);
            var original=src.base.getNoiseBiome(x,15,z,sampler);
            var b=src.getNoiseBiome(x,15,z,sampler);
            var deep=src.getNoiseBiome(x,0,z,sampler);
            var below=src.base.getNoiseBiome(x,0,z,sampler);
            if(!deep.equals(below) && !CaveFeatures.member(src.caves.orElseThrow(),deep)) {
                var point=Landform.single(sampler,x*4,z*4);
                h.assertTrue(deep.is(Region.VENT) && below.is(BiomeTags.IS_DEEP_OCEAN) && point.coast()<-.56
                        && Landform.oceanRidge(point)>.38,"deep ocean ridge only");
            }
            h.assertTrue(src.getNoiseBiome(x,-13,z,sampler).equals(src.base.getNoiseBiome(x,-13,z,sampler)),"bedrock biome");
            if(b.equals(original) || src.regions.orElseThrow().all().anyMatch(b::equals)) continue;
            if(!b.equals(src.lagoon) && !b.equals(src.reef)) {
                var iwater=src.inland.orElseThrow();
                h.assertTrue(b.equals(iwater.delta()) || b.equals(iwater.stream()) || b.equals(iwater.lake()),"unexpected override");
                continue;
            }
            h.assertTrue(original.is(Biomes.WARM_OCEAN) && b.is(BiomeTags.IS_OCEAN)
                    && b.is(ReefGarden.REEF) && src.possibleBiomes().contains(b),"shelf membership");
            var pt=Landform.single(sampler,x*4,z*4);
            h.assertTrue(pt.coast()<-.22 && pt.coast()>=-.30 &&
                    b.equals(pt.coast()>-.255?src.lagoon:src.reef),"shelf band");
            if((b.equals(src.lagoon)?lagoon:reef)>0 || ++changed>16) continue;
            var chunk=TerrainProbe.run(h,gen,state,x*4,z*4,Landform.Kind.SEA);
            int y=chunk.getHeight(OCEAN_FLOOR_WG,x*4,z*4);
            var pos=new BlockPos(x*4,y,z*4);
            if(!chunk.getBlockState(pos).is(Strata.CORAL_SAND.get())) continue;
            h.assertTrue(y>=44 && y<=59 && chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x*4,z*4)==62,"shelf water");
            if(b.equals(src.lagoon)) lagoon++; else reef++;
            com.mojang.logging.LogUtils.getLogger().info("STRATA_SHELF_SITE {} x={} z={} depth={}",
                    b.unwrapKey().orElseThrow().location(),x*4,z*4,62-y);
        }
        h.assertTrue(lagoon>0 && reef>0,"missing reef or lagoon sand "+reef+"/"+lagoon);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_SHELF_OK attempts={}",changed);
    }
}
