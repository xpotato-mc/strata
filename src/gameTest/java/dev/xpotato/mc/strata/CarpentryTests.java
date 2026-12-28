package dev.xpotato.mc.strata;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;

final class CarpentryTests {
    static void check(GameTestHelper h,BlockPos p) {
        var world=h.getLevel();
        h.assertTrue(Carpentry.families.size()==14,"carpentry families");
        for(var entry:Carpentry.families.entrySet()) {
            var f=entry.getValue();
            for(var supplier:List.of(f.sign(),f.wall(),f.hanging(),f.wallHanging())) {
                var b=supplier.get();
                var state=b.defaultBlockState();
                boolean wall=supplier==f.wall() || supplier==f.wallHanging();
                var base=(supplier==f.wallHanging()||supplier==f.hanging()?f.hanging():f.sign()).get();
                h.assertTrue(base.asItem()==b.asItem() && base.getLootTable().equals(b.getLootTable()),"wall drop "+b);
                h.assertTrue(state.is(BlockTags.ALL_SIGNS) && state.is(BlockTags.MINEABLE_WITH_AXE),"sign tags "+b);
                world.setBlock(p,state,2);
                var entity=world.getBlockEntity(p);
                h.assertTrue(entity instanceof SignBlockEntity && entity.getType().isValid(state),"sign type "+b);
                var sign=(SignBlockEntity)entity;
                sign.setText(sign.getFrontText().setMessage(0,Component.literal(entry.getKey())),true);
                sign.setText(sign.getBackText().setMessage(2,Component.literal("鉱山")),false);
                sign.setWaxed(true);
                var tag=sign.saveWithFullMetadata(world.registryAccess());
                world.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                var read=BlockEntity.loadStatic(p,state,tag,world.registryAccess());
                h.assertTrue(read instanceof SignBlockEntity restored && restored.isWaxed()
                        && restored.getFrontText().getMessage(0,false).getString().equals(entry.getKey())
                        && restored.getBackText().getMessage(2,false).getString().equals("鉱山"),"sign persistence "+b);
                if(!wall) h.assertTrue(world.getRecipeManager().byKey(BuiltInRegistries.BLOCK.getKey(b)).isPresent(),"sign recipe "+b);
            }
            for(var part:f.solids()) {
                var b=part.get();
                var id=BuiltInRegistries.BLOCK.getKey(b);
                h.assertTrue(world.getRecipeManager().byKey(id).isPresent() && b.defaultBlockState().is(BlockTags.MINEABLE_WITH_AXE),"joinery "+id);
                if(id.getPath().endsWith("_bookshelf")) h.assertTrue(b.defaultBlockState().is(BlockTags.ENCHANTMENT_POWER_PROVIDER),"shelf");
            }
        }
        com.mojang.logging.LogUtils.getLogger().info("STRATA_CARPENTRY_OK families=14 signs=56");
    }
}
