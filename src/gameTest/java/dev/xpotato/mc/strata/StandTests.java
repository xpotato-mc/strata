package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class StandTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void stands(GameTestHelper h) {
        var w=h.getLevel();
        var p=h.absolutePos(new BlockPos(10,28,3));
        int matched=0;
        var random=RandomSource.create(31);
        for(int i=0;i<8192;i++) {
            int x=random.nextInt(8192)-4096,z=random.nextInt(8192)-4096;
            int a=ForestFloor.standRoll(42,x,z,random.nextInt(32));
            int b=ForestFloor.standRoll(42,x+16,z,random.nextInt(32));
            h.assertTrue(a>=0 && a<8,"stand index");
            if(a==b) matched++;
        }
        h.assertTrue(matched>3500 && matched<6000,"mixed stands "+matched);
        w.setBlock(p.below(),Blocks.DIRT.defaultBlockState(),2);
        for(var block:java.util.List.of(Strata.LITTER.get(),Strata.MAPLE.get(),Strata.GINKGO.get())) {
            h.assertTrue(ForestFloor.cover(w,p,block),"litter placement");
            h.assertTrue(Block.getDrops(w.getBlockState(p),w,p,null).getFirst().is(block.asItem()),"litter loot");
            w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        }
        w.setBlock(p,Strata.LOG.get().defaultBlockState(),2);
        h.assertTrue(ForestFloor.moss(w,p) && !ForestFloor.moss(w,p),"moss overwrite");
        w.setBlock(p.above(),Blocks.AIR.defaultBlockState(),2);
        w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        for(var t:RegionalTrees.Tree.values()) {
            var wood=RegionalTrees.WOODS.get(t);
            check(h,p,t.id,wood.log().get(),wood.leaves().get());
        }
        check(h,p,"ubame_oak",Strata.LOG.get(),Strata.LEAVES.get());
        w.setBlock(p.below(),Blocks.AIR.defaultBlockState(),2);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_STANDS_OK adjacent={}/8192",matched);
        h.succeed();
    }
    private static void check(GameTestHelper h,BlockPos p,String id,Block log,Block leaf) {
        var w=h.getLevel();
        var reg=w.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        int last=0;
        for(String prefix:java.util.List.of("young_","","old_","wild_")) {
            var name=prefix+id;
            var feature=reg.get(ResourceLocation.parse("strata:"+name));
            h.assertTrue(feature!=null && feature.place(w,w.getChunkSource().getGenerator(),RandomSource.create(555),p),name);
            if(prefix.equals("young_")) {
                int top=0;
                while(top<16 && w.getBlockState(p.above(top)).is(log)) top++;
                h.assertTrue(top>0 && w.getBlockState(p.above(top)).is(leaf),"bare tip "+name);
            }
            if(!prefix.equals("wild_")) CrownSurvey.record(w,p,log,leaf,"age_"+name);
            int height=0,count=0;
            for(var q:BlockPos.betweenClosed(p.offset(-9,0,-9),p.offset(9,19,9))) {
                var state=w.getBlockState(q);
                if(state.is(leaf)) {
                    count++;
                    h.assertTrue(state.getValue(LeavesBlock.DISTANCE)<7,"decay "+name+" "+q.subtract(p));
                } else if(!state.is(log)) continue;
                height=Math.max(height,q.getY()-p.getY()+1);
                w.setBlock(q,Blocks.AIR.defaultBlockState(),2);
            }
            h.assertTrue(count>0 && (prefix.equals("wild_") || height>last),"height "+name+" "+height+"/"+last);
            last=height;
        }
    }
}
