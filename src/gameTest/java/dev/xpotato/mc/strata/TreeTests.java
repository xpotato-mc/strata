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
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class TreeTests {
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
