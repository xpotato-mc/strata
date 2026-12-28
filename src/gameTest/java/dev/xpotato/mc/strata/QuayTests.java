package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class QuayTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void houses(GameTestHelper h) {
        var w=h.getLevel();
        var center=new ChunkPos(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(w.getMaxBuildHeight()-30);
        var q=new Quay(center,Direction.WEST);
        var box=q.getBoundingBox();
        var area=AABB.of(box);
        var positions=BlockPos.betweenClosed(box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ());
        for(var p:positions) h.assertTrue(w.isEmptyBlock(p),"quay fixture occupied");
        h.assertTrue(w.getEntitiesOfClass(Villager.class,area).isEmpty(),"occupied");
        try {
            for(int x=box.minX()>>4;x<=box.maxX()>>4;x++) for(int z=box.minZ()>>4;z<=box.maxZ()>>4;z++) {
                var clip=new BoundingBox(x*16,box.minY(),z*16,x*16+15,box.maxY(),z*16+15);
                q.new Site(w,clip).build();
            }
            h.assertTrue(w.getEntitiesOfClass(Villager.class,area).size()==3,"residents");
            int beds=0,doors=0;
            for(var p:positions) {
                var state=w.getBlockState(p);
                if(state.is(Blocks.BLUE_BED)) beds++;
                if(state.is(Blocks.SPRUCE_DOOR)) doors++;
            }
            h.assertTrue(beds==6 && doors==8,"incomplete beds or doors "+beds+" "+doors);
            for(int v=-15;v<=14;v++) h.assertTrue(w.getBlockState(q.at(0,0,v)).blocksMotion()
                    && w.isEmptyBlock(q.at(0,1,v)) && w.isEmptyBlock(q.at(0,2,v)),"street "+v);
            com.mojang.logging.LogUtils.getLogger().info("STRATA_QUAY_OK houses=3 store=1 villagers=3");
        } finally {
            for(var e:w.getEntitiesOfClass(Villager.class,area)) e.discard();
            for(var p:positions) if(!w.isEmptyBlock(p)) w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        }
        h.succeed();
    }
}
