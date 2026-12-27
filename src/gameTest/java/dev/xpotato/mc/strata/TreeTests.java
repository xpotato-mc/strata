package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class TreeTests {
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void oakFruit(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(0,1,0));
        var silk=new ItemStack(Items.DIAMOND_HOE);
        silk.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.SILK_TOUCH),1);
        for(var leaves:java.util.List.of(Blocks.OAK_LEAVES,Blocks.DARK_OAK_LEAVES,Strata.LEAVES.get())) {
            var state=leaves.defaultBlockState();
            for (var tool:java.util.List.of(silk,new ItemStack(Items.SHEARS))) {
                var intact=Block.getDrops(state,level,pos,null,null,tool);
                h.assertTrue(intact.size()==1 && intact.getFirst().is(leaves.asItem()),"intact "+leaves);
            }
            boolean acorn=false, sapling=false, stick=false;
            for(int i=0;i<8192 && !(acorn && sapling && (stick || leaves==Strata.LEAVES.get()));i++) {
                for (var drop:Block.getDrops(state,level,pos,null,null,ItemStack.EMPTY)) {
                    h.assertTrue(!drop.is(Items.APPLE),"unreplaced apple "+leaves);
                    acorn |= drop.is(Strata.ACORN.get());
                    sapling |= drop.is(ItemTags.SAPLINGS);
                    stick |= drop.is(Items.STICK);
                }
            }
            h.assertTrue(acorn && sapling && (stick || leaves==Strata.LEAVES.get()),"leaf drops "+leaves);
        }
        com.mojang.logging.LogUtils.getLogger().info("STRATA_DROPS_OK");
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void tree(GameTestHelper h) {
        var level=h.getLevel();
        var reg=level.registryAccess();
        var key=ResourceLocation.parse("strata:ubame_oak");
        var placed=reg.registryOrThrow(Registries.PLACED_FEATURE).get(key);
        h.assertTrue(reg.registryOrThrow(Registries.BIOME).get(Biomes.FOREST)
                .getGenerationSettings().hasFeature(placed),"forest registration");
        var p=h.absolutePos(new BlockPos(0,3,0));
        level.setBlockAndUpdate(p.below(),Blocks.DIRT.defaultBlockState());
        for(int i=0;i<10;i++) level.setBlockAndUpdate(p.above(i),Blocks.AIR.defaultBlockState());
        var tree=reg.registryOrThrow(Registries.CONFIGURED_FEATURE).get(key);
        h.assertTrue(tree.place(level,level.getChunkSource().getGenerator(),level.getRandom(),p)
                && level.getBlockState(p).is(Strata.LOG.get()),"ubame trunk");
        CrownSurvey.record(level,p,Strata.LOG.get(),Strata.LEAVES.get(),"ubame_oak");
        var stack=new ItemStack(Strata.LOG.get());
        h.assertTrue(stack.is(ItemTags.LOGS_THAT_BURN) && !stack.is(ItemTags.OAK_LOGS),"distinct wood");
        h.assertTrue(level.getRecipeManager().byKey(ResourceLocation.parse("strata:ubame_oak_planks"))
                .orElseThrow().value().getResultItem(reg).getCount()==4,"planks");
        h.assertTrue(!OakDrops.replace(OakDrops.Mode.AUTO,false) && OakDrops.replace(OakDrops.Mode.AUTO,true)
                && !OakDrops.replace(OakDrops.Mode.VANILLA,true) && OakDrops.replace(OakDrops.Mode.ACORNS,false),"apple policy");
        com.mojang.logging.LogUtils.getLogger().info("STRATA_TREE_OK");
        h.succeed();
    }
}
