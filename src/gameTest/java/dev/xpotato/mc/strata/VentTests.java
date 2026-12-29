package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class VentTests {
    @GameTest(templateNamespace="strata",template="vent")
    public static void contact(GameTestHelper h) {
        var w=h.getLevel();
        var p=h.absolutePos(new BlockPos(4,18,4));
        var states=BlockPos.betweenClosedStream(p.below(7),p.above(4)).map(w::getBlockState).toList();
        int core=0;
        h.assertTrue(p.getY()>=-47 && p.getY()<=23,"test bed height "+p);
        try {
            w.setBlock(p.below(),Blocks.STONE.defaultBlockState(),2);
            w.setBlock(p.below(3),Blocks.TUFF.defaultBlockState(),2);
            w.setBlock(p.below(4),Blocks.ANDESITE.defaultBlockState(),2);
            for(int i=0;i<5;i++) w.setBlock(p.above(i),Blocks.WATER.defaultBlockState(),2);
            var q=ForestFloor.sameChunk(p,p.east())?p.east():p.west();
            w.setBlock(q.below(),Blocks.STONE.defaultBlockState(),2);
            w.setBlock(q,Blocks.WATER.defaultBlockState(),2);
            h.assertTrue(!SmokerVent.colony(w,q),"shallow colony");
            w.setBlock(q.above(),Blocks.WATER.defaultBlockState(),2);
            SmokerVent.colonize(w,p);
            h.assertTrue(w.getBlockState(q).is(Blocks.WATER),"dormant cap");
            h.assertTrue(Underground.chimney(w,p) && w.getBlockState(p.above(3)).is(Strata.THERMAL.get()),"thermal cap");
            h.assertTrue(w.getBlockState(q).is(Strata.TUBEWORMS.get()) && w.getFluidState(q).isSource(),"vent colony "+w.getBlockState(q)+" active="+RiverNavigation.marineLife());
            for(int i=-1;i<=1;i++) w.setBlock(q.above(i),Blocks.AIR.defaultBlockState(),2);
            for(int i=0;i<4;i++) w.setBlock(p.above(i),Blocks.WATER.defaultBlockState(),2);
            w.setBlock(p.above(2),Blocks.CHEST.defaultBlockState(),2);
            h.assertTrue(!Underground.chimney(w,p) && w.getBlockState(p).is(Blocks.WATER),"blocked shaft");
            w.setBlock(p.above(2),Blocks.WATER.defaultBlockState(),2);
            for(int depth:new int[]{6,7}) {
                w.setBlock(p.below(depth),Blocks.GOLD_ORE.defaultBlockState(),2);
                h.assertTrue(SmokerVent.sample(w,p)==SmokerVent.Activity.THERMAL,"no vanilla false positive");
                h.assertTrue(Underground.chimney(w,p,BlockTags.GOLD_ORES)
                        && w.getBlockState(p.above(3)).is(Strata.SMOKER.get())
                        && w.getBlockState(p.above(4)).is(Blocks.WATER)
                        && w.getBlockState(p.below(depth)).is(Blocks.GOLD_ORE),"tagged sample "+depth);
                for(int i=0;i<4;i++) w.setBlock(p.above(i),Blocks.WATER.defaultBlockState(),2);
                w.setBlock(p.below(depth),Blocks.STONE.defaultBlockState(),2);
            }
            for(String id:new String[]{"pyrite","chalcopyrite","deepslate_pyrite","deepslate_chalcopyrite"}) {
                var key=ResourceLocation.parse("xpotato_core:"+id+"_ore");
                if(!BuiltInRegistries.BLOCK.containsKey(key)) continue;
                w.setBlock(p.below(6),BuiltInRegistries.BLOCK.get(key).defaultBlockState(),2);
                h.assertTrue(SmokerVent.sample(w,p)==SmokerVent.Activity.SULFIDE,"Core "+key);
                core++;
            }
            w.setBlock(p.below(4),Blocks.STONE.defaultBlockState(),2);
            h.assertTrue(SmokerVent.sample(w,p)==SmokerVent.Activity.DORMANT,"missing contact");
            h.assertTrue(Strata.SMOKER.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE)
                    && Strata.THERMAL.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE),"pickaxe");
        } finally {
            for(int i=0;i<states.size();i++) w.setBlock(p.above(i-7),states.get(i),2);
        }
        com.mojang.logging.LogUtils.getLogger().info("STRATA_VENTS_OK coreBlocks={}",core);
        h.succeed();
    }
}
