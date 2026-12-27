package dev.xpotato.mc.strata;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class RegionalTreeTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void regionalTrees(GameTestHelper h) {
        var world=h.getLevel();
        var reg=world.registryAccess();
        var biomes=reg.registryOrThrow(Registries.BIOME);
        var placed=reg.registryOrThrow(Registries.PLACED_FEATURE).get(ResourceLocation.parse("strata:regional_trees"));
        var seen=EnumSet.noneOf(RegionalTrees.Tree.class);
        h.assertTrue(placed!=null && RiverNavigation.regionalTrees(),"tree config");
        for(var key:java.util.List.of(Biomes.FOREST,Biomes.TAIGA,Biomes.SAVANNA,Biomes.JUNGLE)) {
            var biome=biomes.getHolderOrThrow(key);
            h.assertTrue(biome.value().getGenerationSettings().hasFeature(placed),"forest feature "+key);
            h.assertTrue(RegionalTrees.choose(biome,88,false,0)==null,"treeline");
            for(int n=0;n<8;n++) {
                seen.add(RegionalTrees.choose(biome,15,false,n));
                seen.add(RegionalTrees.choose(biome,15,true,n));
            }
        }
        h.assertTrue(seen.size()==RegionalTrees.Tree.values().length,"unreachable tree");
        h.assertTrue(RegionalTrees.choose(biomes.getHolderOrThrow(Biomes.DESERT),10,false,0)==null,"desert");
        var p=h.absolutePos(new BlockPos(10,24,3));
        world.setBlock(p.below(),Blocks.DIRT.defaultBlockState(),2);
        for(var t:seen) {
            var wood=RegionalTrees.WOODS.get(t);
            var feature=reg.registryOrThrow(Registries.CONFIGURED_FEATURE).get(t.key);
            var log=wood.log().get();
            var leaf=wood.leaves().get();
            h.assertTrue(new ItemStack(log).is(ItemTags.LOGS_THAT_BURN) &&
                    new ItemStack(wood.sapling().get()).is(ItemTags.SAPLINGS),"tags "+t);
            var result=world.getRecipeManager().byKey(ResourceLocation.parse("strata:"+t.id+"_planks"))
                    .orElseThrow().value().getResultItem(reg);
            h.assertTrue(result.getCount()==4 && result.is(wood.planks().get().asItem()),"boards "+t);
            h.assertTrue(feature!=null && feature.place(world,world.getChunkSource().getGenerator(),
                    RandomSource.create(555),p),"placement "+t);
            h.assertTrue(world.getBlockState(p).is(log),"trunk "+t+" "+world.getBlockState(p));
            CrownSurvey.record(world,p,log,leaf,t.id);
            int leaves=0;
            for(var q:BlockPos.betweenClosed(p.offset(-8,0,-8),p.offset(8,16,8))) {
                var state=world.getBlockState(q);
                if(state.is(leaf)) {
                    h.assertTrue(state.getValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE)<=6,"decay "+t+" "+q.subtract(p));
                    if(leaves++==0) h.assertTrue(Block.getDrops(state,world,q,null,null,new ItemStack(Items.SHEARS))
                            .getFirst().is(leaf.asItem()),"shears "+t);
                } else if(!state.is(log)) continue;
                world.setBlock(q,Blocks.AIR.defaultBlockState(),2);
            }
            h.assertTrue(leaves>0,"crown "+t);
        }
        world.setBlock(p.below(),Blocks.AIR.defaultBlockState(),2);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_WOODS_OK trees={}",seen.size());
        h.succeed();
    }
}
