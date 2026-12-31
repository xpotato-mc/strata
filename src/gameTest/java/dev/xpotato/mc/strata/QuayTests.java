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
    private static final net.minecraft.server.level.TicketType<ChunkPos> YARD=
            net.minecraft.server.level.TicketType.create("strata_test_yard",java.util.Comparator.<ChunkPos>comparingLong(p->p.toLong()),360);
    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=400)
    public static void houses(GameTestHelper h) {
        var w=h.getLevel();
        var center=new ChunkPos(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(w.getMaxBuildHeight()-30);
        var pos=new ChunkPos(center);
        w.getChunkSource().addRegionTicket(YARD,pos,4,pos);
        whenReady(h,center,pos,0);
    }
    private static void whenReady(GameTestHelper h,BlockPos center,ChunkPos pos,int ticks) {
        var w=h.getLevel();
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
            if(!w.isPositionEntityTicking(center.offset(x*16,0,z*16))) {
                if(ticks>=300) {
                    w.getChunkSource().removeRegionTicket(YARD,pos,4,pos);
                    h.fail("residential chunks unavailable");
                    return;
                }
                h.runAfterDelay(2,()->whenReady(h,center,pos,ticks+2));
                return;
            }
        }
        try {
            for(var dir:Direction.Plane.HORIZONTAL) verify(h,new Quay(center,dir,Quay.Plan.FARM,true,true));
            for(var dir:Direction.Plane.HORIZONTAL) verify(h,new Quay(center,dir,Quay.Plan.FARM,true,true,true));
            for(var plan:java.util.List.of(Quay.Plan.FARM,Quay.Plan.HIGHLAND,Quay.Plan.MINING))
                verify(h,new Quay(center,Direction.WEST,plan,false));
            for(var plan:Quay.Plan.values()) verify(h,new Quay(plan==Quay.Plan.CAPITAL?center.west(20):center,Direction.WEST,plan,true));
        } finally {
            w.getChunkSource().removeRegionTicket(YARD,pos,4,pos);
        }
        h.succeed();
    }
    private static void verify(GameTestHelper h,Quay q) {
        var w=h.getLevel();
        boolean large=q.plan==Quay.Plan.CAPITAL;
        boolean miningCity=q.plan==Quay.Plan.MINING_CITY;
        boolean city=large || q.plan==Quay.Plan.CITY || miningCity;
        int residents=large?21:city?5:3;
        boolean yard=miningCity || q.plan==Quay.Plan.MINING || q.plan==Quay.Plan.HIGHLAND || q.plan==Quay.Plan.FARM;
        var box=q.getBoundingBox();
        if(miningCity) for(var dir:Direction.Plane.HORIZONTAL) {
            var cityPiece=new Quay(q.origin,dir,q.plan,true);
            for(int u:new int[]{-22,22}) for(int v:new int[]{-20,12}) for(int y:new int[]{-18,8})
                h.assertTrue(cityPiece.getBoundingBox().isInside(cityPiece.at(u,y,v)),"mine wings in bounds");
        }
        var area=AABB.of(box);
        var positions=BlockPos.betweenClosed(box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ());
        for(var p:positions) h.assertTrue(w.isEmptyBlock(p),"quay fixture occupied");
        h.assertTrue(w.getEntitiesOfClass(Villager.class,area).isEmpty(),"occupied");
        try {
            for(int x=box.minX()>>4;x<=box.maxX()>>4;x++) for(int z=box.minZ()>>4;z<=box.maxZ()>>4;z++) {
                var clip=new BoundingBox(x*16,box.minY(),z*16,x*16+15,box.maxY(),z*16+15);
                q.new Site(w,clip).build();
            }
            int count=w.getEntitiesOfClass(Villager.class,area).size();
            h.assertTrue(count==residents,q.plan+" residents "+count+" expected "+residents);
            int beds=0,doors=0;
            for(var p:positions) {
                var state=w.getBlockState(p);
                if(state.is(Blocks.BLUE_BED)) beds++;
                if(state.is(Blocks.SPRUCE_DOOR)) {
                    doors++;
                    var face=state.getValue(net.minecraft.world.level.block.DoorBlock.FACING);
                    for(int step:new int[]{-1,1,2}) h.assertTrue(w.isEmptyBlock(p.relative(face,step)),"door access "+p+" "+step);
                }
            }
            h.assertTrue(beds==2*residents && doors==(large?52:city?16:8),"incomplete beds or doors "+beds+" "+doors);
            for(int v=large?-51:-18;v<=(yard?12:14);v++) h.assertTrue(w.getBlockState(q.at(0,0,v)).blocksMotion()
                    && w.isEmptyBlock(q.at(0,1,v)) && w.isEmptyBlock(q.at(0,2,v)),"street "+v);
            if(q.plan==Quay.Plan.FARM || q.plan==Quay.Plan.HIGHLAND) {
                for(int v:new int[]{-14,-11}) h.assertTrue(!w.isEmptyBlock(q.at(6,8,v)),"missing eave");
                for(int v=-21;v<=-3;v++) h.assertTrue(w.getBlockState(q.at(2,0,v)).is(Blocks.STONE_BRICKS),"door paving "+v);
                for(int v=-13;v<=-12;v++) for(int y=4;y<=8;y++)
                    h.assertTrue(w.isEmptyBlock(q.at(6,y,v)),"connected roofs");
                h.assertTrue(w.getBlockState(q.at(8,3,-3)).is(Fittings.WOODEN_GEAR.block.get()),"wall gear");
            }
            if(q.plan==Quay.Plan.FARM) {
                if(q.dividedFields) {
                    for(int u=-9;u<=-2;u++) h.assertTrue(w.isEmptyBlock(q.at(u,1,6))
                            && w.getBlockState(q.at(u,0,6)).is(u==-6?Blocks.OAK_SLAB:Blocks.DIRT_PATH),"field access");
                    for(int v=2;v<=11;v++) {
                        h.assertTrue(!w.getFluidState(q.at(-6,0,v)).isEmpty(),"irrigation");
                        if(v!=6) for(int u=-9;u<=-3;u++) if(u!=-6)
                            h.assertTrue(w.getBlockState(q.at(u,1,v)).is(v>6?Blocks.WHEAT:
                                    u<-6?Blocks.CARROTS:Blocks.POTATOES),"field crop "+q.out+" "+u+" "+v+" "+w.getBlockState(q.at(u,1,v))+" light="+w.getRawBrightness(q.at(u,1,v),0));
                    }
                    System.out.println("FIELD_ACCESS_OK "+q.out);
                } else h.assertTrue(w.getBlockState(q.at(-9,1,6)).is(Blocks.WHEAT),"legacy farm");
                if(q.watermill) {
                    var hub=(MillHub)w.getBlockEntity(q.at(9,2,7));
                    h.assertTrue(hub!=null && hub.connected(),"water drive");
                    h.assertTrue(w.isEmptyBlock(q.at(6,1,5)) && w.isEmptyBlock(q.at(6,2,5)),"mill door");
                    w.setBlock(q.at(10,0,7),Blocks.AIR.defaultBlockState(),2);
                    h.assertTrue(!hub.connected(),"dry race");
                    System.out.println("WATERMILL_OK "+q.out);
                } else {
                    h.assertTrue(w.getBlockEntity(q.at(7,8,9)) instanceof MillHub,"mill axle");
                    for(int u=2;u<=12;u++) for(int y=3;y<=13;y++)
                        if((u-7)*(u-7)+(y-8)*(y-8)<=30) h.assertTrue(w.isEmptyBlock(q.at(u,y,10)),"sail sweep");
                    h.assertTrue(MillHub.degrees(60,0)==90 && MillHub.degrees(240,0)==0,"rotation");
                    var hub=(MillHub)w.getBlockEntity(q.at(7,8,9));
                    h.assertTrue(hub.connected(),"broken drive");
                    for(int v=4;v<=6;v++) for(int y=1;y<=2;y++) h.assertTrue(w.isEmptyBlock(q.at(7,y,v)),"mill entrance");
                    w.removeBlock(q.at(7,3,7),false);
                    h.assertTrue(!hub.connected(),"drive should stop");
                    System.out.println("MILL_OK "+q.out);
                }
            }
            if(q.plan==Quay.Plan.HIGHLAND) h.assertTrue(w.getBlockState(q.at(6,1,7)).is(Fittings.MILL_WHEEL.block.get()),"wheel");
            if(q.plan==Quay.Plan.FARM) h.assertTrue(w.getBlockState(q.at(3,1,4)).is(Blocks.WATER)==q.improved,"well");
            if(q.plan==Quay.Plan.HIGHLAND) h.assertTrue(w.getBlockState(q.at(6,1,5)).is(Blocks.SPRUCE_SLAB)==q.improved
                    && w.getBlockState(q.at(6,0,5)).is(Blocks.WATER),"mill bridge");
            if(miningCity || q.plan==Quay.Plan.MINING) {
                h.assertTrue(w.getBlockState(q.at(6,7,7)).is(Blocks.SPRUCE_PLANKS),"headframe roof");
                h.assertTrue(w.getBlockState(q.at(-6,1,6)).is(Blocks.RAIL),"mine tram");
                h.assertTrue(w.getBlockState(q.at(6,1,7)).is(Blocks.IRON_TRAPDOOR),"shaft cap");
            }
            if(large) {
                h.assertTrue(w.getBlockState(q.at(31,2,24)).is(Blocks.LANTERN),"outer light");
                h.assertTrue(w.getBlockState(q.at(27,1,-9)).is(Blocks.DARK_OAK_PLANKS),"keel");
                for(int u:new int[]{-10,10}) for(int v=1;v<=24;v++)
                    h.assertTrue(w.isEmptyBlock(q.at(u,0,v)),"navigation lane");
            }
            if(miningCity) h.assertTrue(w.getBlockState(q.at(16,1,5)).is(Blocks.SMITHING_TABLE)
                    && w.getBlockState(q.at(-16,1,5)).is(Blocks.CRAFTING_TABLE),"workshop pair");
            if(city && !miningCity) h.assertTrue(w.getBlockState(q.at(-21,10,-1)).is(Blocks.LANTERN),"lighthouse");
            com.mojang.logging.LogUtils.getLogger().info("STRATA_QUAY_OK plan={} beds={}",q.plan,beds);
        } finally {
            for(var e:w.getEntitiesOfClass(Villager.class,area)) e.discard();
            for(var p:positions) if(!w.isEmptyBlock(p)) w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        }
    }
}
