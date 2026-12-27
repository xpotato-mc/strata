package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class ForestFloorTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void forestFloor(GameTestHelper h) {
        var w=h.getLevel();
        var p=h.absolutePos(new BlockPos(9,25,3));
        var d=(p.getX()&15)<8?Direction.EAST:Direction.WEST;
        var log=RegionalTrees.WOODS.get(RegionalTrees.Tree.JAPANESE_MAPLE).log().get();
        for(int i=0;i<3;i++) w.setBlock(p.relative(d,i).below(),Blocks.DIRT.defaultBlockState(),2);
        var end=p.relative(d,3);
        h.assertTrue(!ForestFloor.fall(w,p,log,d,4) && w.isEmptyBlock(p),"suspended log");
        w.setBlock(end.below(),Blocks.DIRT.defaultBlockState(),2);
        h.assertTrue(ForestFloor.cover(w,end,Blocks.FERN),"fern");
        h.assertTrue(!ForestFloor.fall(w,p,log,d,4) && w.isEmptyBlock(p),"overwrite");
        w.setBlock(end,Blocks.AIR.defaultBlockState(),2);
        h.assertTrue(ForestFloor.fall(w,p,log,d,4),"fallen tree");
        for(int i=0;i<4;i++) {
            var q=p.relative(d,i);
            var s=w.getBlockState(q);
            h.assertTrue(s.is(log) && s.getValue(RotatedPillarBlock.AXIS)==Direction.Axis.X,"axis");
            h.assertTrue(!ForestFloor.cover(w,q,Blocks.MOSS_CARPET),"covered log");
            w.setBlock(q,Blocks.AIR.defaultBlockState(),2);
            w.setBlock(q.below(),Blocks.AIR.defaultBlockState(),2);
        }
        h.assertTrue(!ForestFloor.sameChunk(BlockPos.ZERO,BlockPos.ZERO.west()),"negative boundary");
        double total=0,min=1,max=0;
        for(int x=-128;x<128;x++) for(int z=-128;z<128;z++) {
            double t=ForestFloor.density(42,x*16,z*16);
            h.assertTrue(t>=.06 && t<=.96 && t==ForestFloor.density(42,x*16,z*16),"density");
            h.assertTrue(Math.abs(t-ForestFloor.density(42,x*16-1,z*16))<.022,"seam");
            total+=t;
            min=Math.min(min,t);
            max=Math.max(max,t);
        }
        double mean=total/65536;
        h.assertTrue(min<.1 && max>.8 && mean>.28 && mean<.38,"distribution");
        com.mojang.logging.LogUtils.getLogger().info("STRATA_FLOOR_OK min={} mean={} max={}",min,mean,max);
        h.succeed();
    }
}
