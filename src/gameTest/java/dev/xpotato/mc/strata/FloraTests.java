package dev.xpotato.mc.strata;

import static dev.xpotato.mc.strata.WildPlants.*;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class FloraTests {
    private record Site(ResourceKey<Biome> biome,int height,Block ground,boolean wet,boolean shade,Species expected) {}

    @GameTest(templateNamespace="strata",template="channel")
    public static void flora(GameTestHelper h) {
        var world=h.getLevel();
        var biomes=world.registryAccess().registryOrThrow(Registries.BIOME);
        var feature=world.registryAccess().registryOrThrow(Registries.PLACED_FEATURE)
                .get(ResourceLocation.parse("strata:wild_plants"));
        h.assertTrue(RiverNavigation.wildPlants() && feature!=null,"flora setup");
        var covered=EnumSet.noneOf(Species.class);
        var p=h.absolutePos(new BlockPos(4,3,3));
        for(var site:java.util.List.of(
            new Site(Biomes.STONY_PEAKS,115,Blocks.STONE,false,false,Species.KOMAKUSA),
            new Site(Biomes.SNOWY_PLAINS,5,Blocks.CLAY,true,false,Species.COTTONGRASS),
            new Site(Biomes.TAIGA,16,Blocks.PODZOL,false,true,Species.LINGONBERRY),
            new Site(Biomes.FOREST,18,Blocks.DIRT,false,true,Species.WOOD_VIOLET),
            new Site(Biomes.FOREST,18,Blocks.GRASS_BLOCK,false,false,Species.YARROW),
            new Site(Biomes.SWAMP,1,Blocks.MUD,true,true,Species.OSTRICH_FERN),
            new Site(Biomes.JUNGLE,22,Blocks.DIRT,false,true,Species.BIRDS_NEST_FERN),
            new Site(Biomes.JUNGLE,22,Blocks.DIRT,false,false,Species.HELICONIA),
            new Site(Biomes.SAVANNA,11,Blocks.GRASS_BLOCK,false,false,Species.RED_OAT_GRASS),
            new Site(Biomes.DESERT,100,Blocks.SAND,false,false,Species.AGAVE),
            new Site(Biomes.DESERT,4,Blocks.SAND,false,false,Species.AGAVE),
            new Site(Region.MARSH,1,Blocks.CLAY,true,false,Species.REED),
            new Site(Biomes.RIVER,1,Blocks.CLAY,true,false,Species.CATTAIL),
            new Site(Biomes.BEACH,1,Blocks.SAND,true,false,Species.BEACH_MORNING_GLORY),
            new Site(Biomes.SNOWY_BEACH,1,Blocks.GRAVEL,true,false,Species.SEA_THRIFT))) {
            var b=biomes.getHolderOrThrow(site.biome);
            h.assertTrue(b.value().getGenerationSettings().hasFeature(feature),"missing biome "+site.biome);
            var ground=site.ground.defaultBlockState();
            var species=choose(b,site.height,soil(ground),site.wet,site.shade);
            h.assertTrue(species==site.expected,"habitat "+site.expected+" got "+species);
            for(int roll=0;roll<4;roll++) {
                var variant=patch(species,42,-12,10,roll);
                h.assertTrue(variant.habitat==species,"wrong community");
                covered.add(variant);
                world.setBlock(p.below(2),Blocks.STONE.defaultBlockState(),2);
                world.setBlock(p.below(),ground,2);
                world.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                h.assertTrue(plant(world,p,variant) && !plant(world,p,variant),"occupied "+variant);
                var state=world.getBlockState(p);
                var drops=Block.getDrops(state,world,p,null,null,ItemStack.EMPTY);
                h.assertTrue(drops.size()==1 && drops.getFirst().is(PLANTS.get(variant).get().asItem()),"loot "+variant);
                world.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            }
            h.assertTrue(patch(species,42,-1,15,7)==patch(species,42,-64,63,12),"patch seam");
        }
        h.assertTrue(covered.size()==Species.values().length,"unreachable species");
        h.assertTrue(choose(biomes.getHolderOrThrow(Biomes.PLAINS),160,Soil.EARTH,false,false)==null,"alpine ceiling");
        h.assertTrue(choose(biomes.getHolderOrThrow(Biomes.NETHER_WASTES),5,Soil.SAND,false,false)==null,"nether");
        h.assertTrue(choose(biomes.getHolderOrThrow(Biomes.JUNGLE),5,Soil.SAND,false,false)==null,"wrong soil");
        world.setBlock(p.below(),Blocks.OAK_PLANKS.defaultBlockState(),2);
        h.assertTrue(!plant(world,p,Species.YARROW),"building protection");
        var side=(p.getX()&15)<8?net.minecraft.core.Direction.EAST:net.minecraft.core.Direction.WEST;
        h.assertTrue(!waterside(world,p),"dry baseline");
        var far=p.relative(side,4);
        world.setBlock(far,Blocks.WATER.defaultBlockState(),2);
        h.assertTrue(!waterside(world,p),"outside shore radius");
        world.setBlock(far,Blocks.AIR.defaultBlockState(),2);
        var water=p.relative(side,3);
        world.setBlock(water,Blocks.WATER.defaultBlockState(),2);
        h.assertTrue(waterside(world,p),"shore radius");
        world.setBlock(water,Blocks.AIR.defaultBlockState(),2);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_FLORA_OK species={}",covered.size());
        h.succeed();
    }
}
