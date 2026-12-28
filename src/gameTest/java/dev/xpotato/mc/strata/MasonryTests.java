package dev.xpotato.mc.strata;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.*;

final class MasonryTests {
    static void check(GameTestHelper h) {
        var recipes=h.getLevel().getRecipeManager();
        h.assertTrue(Masonry.parts.size()==52,"stone catalogue");
        Masonry.parts.forEach((id,ref)->{
            var b=ref.get();
            var state=b.defaultBlockState();
            h.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE) && !state.is(BlockTags.STONE_ORE_REPLACEABLES)
                    && !state.is(BlockTags.BASE_STONE_OVERWORLD) && !Underground.host(state),"natural rock overlap "+id);
            if(b instanceof WallBlock) h.assertTrue(state.is(BlockTags.WALLS),id);
            if(b instanceof StairBlock) h.assertTrue(state.is(BlockTags.STAIRS),id);
            if(b instanceof SlabBlock) h.assertTrue(state.is(BlockTags.SLABS),id);
            for(var suffix:java.util.List.of("","_from_stonecutting")) {
                var r=recipes.byKey(ResourceLocation.parse("strata:"+id+suffix)).orElseThrow().value();
                var result=r.getResultItem(h.getLevel().registryAccess());
                h.assertTrue(r.getType()==(suffix.isEmpty()?RecipeType.CRAFTING:RecipeType.STONECUTTING)
                        && result.is(b.asItem()),"recipe "+id+suffix);
                if(!suffix.isEmpty()) h.assertTrue(result.getCount()==(b instanceof SlabBlock?2:1),"yield "+id);
            }
        });
        com.mojang.logging.LogUtils.getLogger().info("STRATA_MASONRY_OK blocks=52 recipes=104");
    }
}
