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
        for(var plan:Quay.Plan.values()) verify(h,new Quay(center,Direction.WEST,plan));
        h.succeed();
    }
    private static void verify(GameTestHelper h,Quay q) {
        var w=h.getLevel();
        boolean city=q.plan==Quay.Plan.CITY;
        boolean yard=q.plan==Quay.Plan.HIGHLAND || q.plan==Quay.Plan.FARM;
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
            h.assertTrue(w.getEntitiesOfClass(Villager.class,area).size()==(city?5:3),"residents");
            int beds=0,doors=0;
            for(var p:positions) {
                var state=w.getBlockState(p);
                if(state.is(Blocks.BLUE_BED)) beds++;
                if(state.is(Blocks.SPRUCE_DOOR)) doors++;
            }
            h.assertTrue(beds==(city?10:6) && doors==(city?16:8),"incomplete beds or doors "+beds+" "+doors);
            for(int v=-15;v<=(yard?12:14);v++) h.assertTrue(w.getBlockState(q.at(0,0,v)).blocksMotion()
                    && w.isEmptyBlock(q.at(0,1,v)) && w.isEmptyBlock(q.at(0,2,v)),"street "+v);
            if(q.plan==Quay.Plan.FARM) h.assertTrue(w.getBlockState(q.at(6,6,9)).is(Fittings.WIND_SAIL.block.get()),"wind sails");
            if(q.plan==Quay.Plan.HIGHLAND) h.assertTrue(w.getBlockState(q.at(6,1,7)).is(Fittings.MILL_WHEEL.block.get()),"wheel");
            if(city) h.assertTrue(w.getBlockState(q.at(-21,10,-1)).is(Blocks.LANTERN),"lighthouse");
            com.mojang.logging.LogUtils.getLogger().info("STRATA_QUAY_OK plan={} beds={}",q.plan,beds);
        } finally {
            for(var e:w.getEntitiesOfClass(Villager.class,area)) e.discard();
            for(var p:positions) if(!w.isEmptyBlock(p)) w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        }
    }
}
