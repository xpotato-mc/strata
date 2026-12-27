package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class NavigationTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void navigation(GameTestHelper h) {
        var level=h.getLevel();
        var origin=h.absolutePos(new BlockPos(0,1,3));
        var bed=Strata.BED.get().defaultBlockState().setValue(Riverbed.DOWNSTREAM,Direction.EAST)
                .setValue(Riverbed.FLOW,1);
        var water=Blocks.WATER.defaultBlockState();
        for(int x=0;x<20;x++) for(int z=-2;z<=2;z++) {
            var p=origin.offset(x,0,z);
            level.setBlock(p,bed,2);
            level.setBlock(p.above(),water,2);
            var top=x<6?water:x<13?water.setValue(LiquidBlock.LEVEL,x-5):Blocks.AIR.defaultBlockState();
            level.setBlock(p.above(2),top,2);
            for(int y=3;y<=5;y++) level.setBlock(p.above(y),Blocks.AIR.defaultBlockState(),2);
        }
        for(Boat boat:new Boat[]{EntityType.BOAT.create(level),EntityType.CHEST_BOAT.create(level)}) {
            boat.setPos(origin.getX()+16.5,origin.getY()+1.5,origin.getZ()+.5);
            var floor=origin.east(16);
            for(int mode:new int[]{-1,0,1,2,3,4}) {
                level.setBlock(floor,mode<0?Blocks.GRAVEL.defaultBlockState():bed.setValue(Riverbed.FLOW,mode),2);
                boat.setDeltaMovement(-.2,0,0);
                RiverNavigation.apply(boat,true);
                double vx=boat.getDeltaMovement().x;
                h.assertTrue(mode>=1 && mode<=3?vx>-.2:vx==-.2,"current mode "+mode);
            }
            level.setBlock(floor,bed,2);
            boat.setDeltaMovement(-.2,0,0);
            // Drive the real server boat integrator with synthetic paddle thrust.
            for(int step=0;step<100 && boat.getX()>origin.getX()+4.5;step++) {
                boat.setDeltaMovement(boat.getDeltaMovement().add(-.04,0,0));
                RiverNavigation.apply(boat,true);
                boat.tick();
                h.assertTrue(boat.getY()>origin.getY()+1,"sank at "+boat.position());
            }
            h.assertTrue(boat.getX()<=origin.getX()+4.5 && boat.getY()>origin.getY()+2.25,
                    "upstream "+boat.position()+" origin "+origin);
            boat.discard();
        }
        com.mojang.logging.LogUtils.getLogger().info("STRATA_NAVIGATION_OK");
        h.succeed();
    }
}
