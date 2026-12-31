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
    @GameTest(templateNamespace="strata",template="boat_course",setupTicks=40)
    public static void course(GameTestHelper h) {
        var level=h.getLevel();
        var p=h.absolutePos(new BlockPos(12,1,4));
        var bed=level.getBlockState(p);
        h.assertTrue(bed.is(Strata.BED.get()) && bed.getValue(Riverbed.FLOW)==1
                && bed.getValue(Riverbed.DOWNSTREAM)==Direction.EAST,"course direction "+bed+" below="+level.getBlockState(p.below())+" above="+level.getBlockState(p.above()));
        h.assertTrue(level.getFluidState(p.west(4).above(2)).isSource(),"upper pool");
        h.assertTrue(level.getBlockState(p.above(2)).is(Blocks.WATER)
                && !level.getFluidState(p.above(2)).isSource(),"flowing step");
        h.assertTrue(level.getFluidState(p.east(11).above()).isSource()
                && level.getBlockState(p.east(11).above(2)).isAir(),"lower pool");
        h.succeed();
    }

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
            var slope=origin.east(11);
            boat.setPos(slope.getX()+.5,origin.getY()+1.8,slope.getZ()+.5);
            for(int mode=0;mode<=4;mode++) {
                level.setBlock(slope,bed.setValue(Riverbed.FLOW,mode),2);
                for(boolean paddle:new boolean[]{false,true}) {
                    boat.setDeltaMovement(-.2,0,0);
                    RiverNavigation.apply(boat,paddle);
                    h.assertTrue((boat.getDeltaMovement().y>0)==(paddle && (mode==1 || mode==2)),
                            "lift condition "+mode+" paddle "+paddle);
                }
            }
            level.setBlock(slope,bed,2);
            level.setBlock(slope.above(4),Blocks.STONE.defaultBlockState(),2);
            boat.setDeltaMovement(-.2,0,0);
            RiverNavigation.apply(boat,true);
            h.assertTrue(boat.getDeltaMovement().y==0,"clearance");
            level.setBlock(slope.above(4),Blocks.AIR.defaultBlockState(),2);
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
            boat.setDeltaMovement(.15,0,0);
            for(int step=0;step<100 && boat.getX()<origin.getX()+15;step++) {
                boat.setDeltaMovement(boat.getDeltaMovement().add(.04,0,0));
                RiverNavigation.apply(boat,true);
                boat.tick();
            }
            h.assertTrue(boat.getX()>=origin.getX()+15 && boat.getY()>origin.getY()+1,
                    "downstream "+boat.position());
            // Recover on the flat immediately above a lip. Deep water,
            // a change of heading, and submerged plants must not hide the bed.
            var deep=origin.east(3);
            boat.setPos(deep.getX()+.5,origin.getY()+1.95,deep.getZ()+.5);
            for(int i=0;i<5;i++) level.setBlock(deep.below(i),water,2);
            level.setBlock(deep.below(5),bed,2);
            level.setBlock(deep.below(4),Blocks.SEAGRASS.defaultBlockState(),2);
            boat.setDeltaMovement(-.03,-.12,.01);
            RiverNavigation.apply(boat,true);
            h.assertTrue(boat.getDeltaMovement().y>0,"lost buoyancy over deep vegetated bed");
            level.setBlock(deep.below(5),bed.setValue(Riverbed.FLOW,4),2);
            boat.setDeltaMovement(-.03,-.12,.01);
            RiverNavigation.apply(boat,true);
            h.assertTrue(boat.getDeltaMovement().y<0,"lifted a waterfall");
            // The stranded case has no player tick, no paddles and starts
            // well below the previous 1.45-block assistance cutoff.
            // A boat spans more than one block. The one-column depth probe
            // above is surrounded by solid test-platform blocks.
            for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
                var cell=deep.offset(dx,0,dz);
                level.setBlock(cell.below(5),bed.setValue(Riverbed.NATURAL,true),2);
                for(int i=0;i<5;i++) level.setBlock(cell.below(i),water,2);
                level.setBlock(cell.above(2),water.setValue(LiquidBlock.LEVEL,1),2);
            }
            level.setBlock(deep.below(4),Blocks.SEAGRASS.defaultBlockState(),2);
            level.setBlock(deep.above(3),Blocks.STONE.defaultBlockState(),2);
            boat.setPos(deep.getX()+.5,origin.getY()-2.7,deep.getZ()+.5);
            h.assertTrue(level.noCollision(boat,boat.getBoundingBox()),"obstructed test pool");
            boat.setDeltaMovement(0,-.1,0);
            boat.tick();
            h.assertTrue(boat.getDeltaMovement().y<=0,"lift under cover");
            level.setBlock(deep.above(3),Blocks.AIR.defaultBlockState(),2);
            boat.setPos(deep.getX()+.5,origin.getY()-2.7,deep.getZ()+.5);
            boat.setDeltaMovement(0,-.1,0);
            for(int i=0;i<55;i++) boat.tick();
            h.assertTrue(boat.getY()>origin.getY()+2.20 && !boat.isUnderWater(),"submerged hull "+boat.position());
            for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
                level.setBlock(deep.offset(dx,0,dz),bed,2);
                level.setBlock(deep.offset(dx,2,dz),water,2);
            }
            boat.discard();
        }
        com.mojang.logging.LogUtils.getLogger().info("STRATA_NAVIGATION_OK");
        h.succeed();
    }
}
