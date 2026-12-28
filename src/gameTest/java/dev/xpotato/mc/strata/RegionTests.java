package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class RegionTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void regions(GameTestHelper h) {
        var w=h.getLevel();
        var p=new ChunkPos(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(w.getMaxBuildHeight()-75).west(4);
        var volume=BlockPos.betweenClosed(p.offset(-1,-1,-3),p.offset(10,5,3));
        for(var at:volume) h.assertTrue(w.isEmptyBlock(at),"empty space");
        try {
            for(var k:Wildlife.Species.values()) {
                var mob=k.type.get().create(w);
                h.assertTrue(mob!=null && mob.canBreatheUnderwater()==(k!=Wildlife.Species.RED_SQUIRREL),"air "+k);
                mob.discard();
            }
            for(var f:Fittings.values()) {
                var state=f.face(Direction.EAST);
                h.assertTrue(!state.hasBlockEntity() && !state.isRandomlyTicking() && !state.isSignalSource(),"passive "+f);
            }
            for(boolean mine:new boolean[]{true,false}) {
                for(var at:volume) w.setBlock(at,Blocks.STONE.defaultBlockState(),2);
                w.setBlock(p.west(),Blocks.AIR.defaultBlockState(),2);
                w.setBlock(p.west().above(),Blocks.AIR.defaultBlockState(),2);
                for(var obstacle:java.util.List.of(Blocks.WATER,Blocks.IRON_ORE,Blocks.SPRUCE_PLANKS)) {
                    w.setBlock(p.east(2),obstacle.defaultBlockState(),2);
                    h.assertTrue(!Underground.carve(w,p,Direction.EAST,mine) && w.getBlockState(p).is(Blocks.STONE),"protected "+obstacle);
                }
                w.setBlock(p.east(2),Blocks.STONE.defaultBlockState(),2);
                h.assertTrue(Underground.carve(w,p,Direction.EAST,mine),"excavate");
                h.assertTrue(mine?w.getBlockState(p.east(2)).is(Blocks.RAIL):w.getBlockState(p.below()).is(Blocks.CALCITE),"lining");
            }
            for(int i=0;i<=4;i++) w.setBlock(p.above(i),Blocks.WATER.defaultBlockState(),2);
            w.setBlock(p.below(),Blocks.GRAVEL.defaultBlockState(),2);
            h.assertTrue(Underground.chimney(w,p) && w.getBlockState(p.above(4)).is(Blocks.WATER),"vent");
            var s=new Landform.Shape(Landform.Kind.SEA,40,62);
            var ria=Region.inlet(new Landform.Point(-.32,0,0),s,62);
            var fjord=Region.inlet(new Landform.Point(-.32,-.8,0),s,62);
            h.assertTrue(fjord.floor()<ria.floor() && ria.floor()<40 && fjord.water()==62,"inlets");
            var hill=new Landform.Shape(Landform.Kind.BASE,76,76);
            var bay=Region.inlet(new Landform.Point(-.17,0,.49),hill,62);
            var valley=Region.inlet(new Landform.Point(-.17,-.6,.49),hill,62);
            h.assertTrue(bay.wet() && valley.floor()<bay.floor() && valley.water()==62,"flooded coastline");
            h.assertTrue(Region.inlet(new Landform.Point(-.17,-.6,.8),hill,62).equals(hill),"headland");
            h.assertTrue(Harbour.city((u,v)->v<0?2:-8) && !Harbour.city((u,v)->v<0?2:-3),"port basin");
        } finally {
            for(var at:volume) w.setBlock(at,Blocks.AIR.defaultBlockState(),2);
        }
        com.mojang.logging.LogUtils.getLogger().info("STRATA_REGIONS_OK");
        h.succeed();
    }
}
