package dev.xpotato.mc.strata;

import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class TallReliefTests {
    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=200)
    public static void extendedRelief(GameTestHelper h) {
        var high=new Landform.Shape(Landform.Kind.BASE,103,103);
        var deep=new Landform.Shape(Landform.Kind.SEA,-31,62);
        var river=new Landform.Shape(Landform.Kind.RIVER,81,84);
        for(long seed:new long[]{1284863595303955787L,42L,-1L}) {
            // Exercise the relief envelope on fixed strata independent of coast placement.
            var relief=new TallRelief(seed,62);
            int max=0,min=0,ax=0,az=0,tx=0,tz=0;
            for(int z=-8192;z<=8192;z+=64)for(int x=-8192;x<=8192;x+=64) {
                var peak=relief.apply(x,z,high,1,103);
                var trough=relief.apply(x,z,deep,1,-31);
                if(peak.floor()>max){max=peak.floor();ax=x;az=z;}
                if(trough.floor()<min){min=trough.floor();tx=x;tz=z;}
                h.assertTrue(peak.floor()==peak.water()&&peak.floor()<=767,"dry crest");
                h.assertTrue(trough.water()==62&&trough.floor()>=-166,"sealed trough");
            }
            h.assertTrue(max>340&&min< -96,"extended relief envelope");
            h.assertTrue(TallRelief.cap(ax,max,az).is(Blocks.SNOW_BLOCK),"summit snow");
            h.assertTrue(relief.apply(ax,az,river,1,81)==river&&relief.apply(ax,az,high,0,103)==high,"drainage");
            h.assertTrue(relief.apply(tx,tz,deep,0,-31)==deep,"shore apron");
            for(int x=ax-512;x<ax+512;x++) {
                double step=relief.mountain(x+1,az)-relief.mountain(x,az);
                h.assertTrue(Math.abs(step)<12,"ridge discontinuity");
            }
            System.out.println("RELIEF27 synthetic seed="+seed+" peak="+max+" trench="+min);
        }
        h.succeed();
    }
}
