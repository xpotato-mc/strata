package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

final class ProspectTests {
    static void check(GameTestHelper h,BlockPos p) {
        int hash=1;
        for(long seed:new long[]{0,42,-731,Long.MAX_VALUE})
            for(int x=-16;x<16;x++) for(int z=-16;z<16;z++)
                hash=31*hash+(OreBelt.rich(seed,x,z)?1:0);
        h.assertTrue(hash==260764929,"Core 0.1.12 rich belt");
        var farm=Quay.Plan.FARM;
        h.assertTrue(Hamlet.district(farm,70,Geology.CONTACT,true)==Quay.Plan.MINING
                && Hamlet.district(farm,70,null,true)==farm
                && Hamlet.district(farm,70,Geology.CONTACT,false)==farm,"mining hamlet");
        var w=h.getLevel();
        var stone=Blocks.STONE.defaultBlockState();
        var iron=Blocks.IRON_ORE.defaultBlockState();
        var rock=Geology.CONTACT.block.get().defaultBlockState();
        for(int step=1;step<=6;step++) for(int y=0;y<=1;y++)
            w.setBlock(p.east(step).above(y),step==6?iron:stone,2);
        w.setBlock(p.east(5),Blocks.OAK_PLANKS.defaultBlockState(),2);
        h.assertTrue(!MineTimbers.drift(w,p,Direction.EAST,6) && w.getBlockState(p.east()).is(Blocks.STONE),"no partial drift");
        w.setBlock(p.east(5),stone,2);
        h.assertTrue(!MineTimbers.drift(w,p,Direction.EAST)
                && MineTimbers.drift(w,p,Direction.EAST,6)
                && w.getBlockState(p.east(5)).isAir() && w.getBlockState(p.east(6)).is(Blocks.IRON_ORE),"extended drift");
        var top=p.above(5);
        for(var col:java.util.List.of(top,top.east())) {
            w.setBlock(col.above(),Blocks.AIR.defaultBlockState(),2);
            w.setBlock(col,Blocks.GRASS_BLOCK.defaultBlockState(),2);
            w.setBlock(col.below(5),rock,2);
        }
        w.setBlock(top.below(9),iron,2);
        h.assertTrue(!Prospect.patch(w,top),"single ore");
        w.setBlock(top.east().below(9),iron,2);
        w.setBlock(top.east().above(),Blocks.OAK_PLANKS.defaultBlockState(),2);
        h.assertTrue(!Prospect.patch(w,top) && w.getBlockState(top).is(Blocks.GRASS_BLOCK),"covered patch");
        w.setBlock(top.east().above(),Blocks.AIR.defaultBlockState(),2);
        h.assertTrue(Prospect.patch(w,top) && w.getBlockState(top).is(rock.getBlock())
                && w.getBlockState(top.east()).is(rock.getBlock())
                && w.getBlockState(top.below(9)).is(Blocks.IRON_ORE) && !Prospect.patch(w,top),"outcrop");
        w.setBlock(top,stone,2);
        w.setBlock(top.south().below(5),rock,2);
        w.setBlock(top.south().below(9),iron,2);
        w.setBlock(top.south().above(),Blocks.AIR.defaultBlockState(),2);
        h.assertTrue(Prospect.patch(w,top) && w.getBlockState(top.south()).is(rock.getBlock()),"south outcrop");
    }
}
