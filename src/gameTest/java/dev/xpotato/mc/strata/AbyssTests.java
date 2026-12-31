package dev.xpotato.mc.strata;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;

final class AbyssTests {
    static void check(GameTestHelper h,Continents current,Continents old,RandomState state) {
        var base=new Shape(Kind.SEA,-15,62);
        var cone=new Point(-.8,-.3,.42);
        h.assertTrue(Abyss.shape(cone,base,62,96,96).floor()==9,"summit");
        h.assertTrue(Abyss.shape(new Point(-.65,-.25,.02),base,62,-1,0).floor()==-42,"incision");
        h.assertTrue(Abyss.shape(new Point(-.75,0,0),base,62,96,96).equals(base),"ridge");
        var rng=new java.util.Random(731);
        int cuts=0,lifts=0,protectedCols=0,maxCut=0,maxRise=0;
        for(int i=0;i<12000;i++) {
            int x=rng.nextInt(-262144,262144),z=rng.nextInt(-262144,262144);
            var p=network(single(state.sampler(),x,z));
            if(p.coast()>-.42) continue;
            var prev=old.profile(state,x,z,49,p);
            var now=current.profile(state,x,z,49,p);
            if(current.layout>=34 && p.coast()<-.76) {
                var plain=Abyss.shape(p,prev,62,x,z);
                h.assertTrue(now.floor()>=plain.floor() && now.floor()<=49 && now.water()==62
                        && now.equals(new Landform(state.sampler(),x&~15,z&~15,current.layout).column(x&15,z&15,49,62)),
                        "island shelf bounds "+now+" "+plain);
                continue;
            }
            if(Belts.kind(prev,p)==Belts.Kind.OCEAN) {
                h.assertTrue(prev.equals(now),"moved ore contact");
                protectedCols++;
            }
            if(prev.equals(now)) continue;
            var grid=new Landform(state.sampler(),x&~15,z&~15,current.layout);
            h.assertTrue(now.equals(grid.column(x&15,z&15,49,62)),"surface vs query");
            int delta=now.floor()-prev.floor();
            h.assertTrue(now.kind()==Kind.SEA && now.water()==prev.water() && now.floor()>=-48,"ocean limits");
            if(delta>0) {
                h.assertTrue(now.floor()<=32 && delta<=39 && now.form()==Erosion.Form.SEAMOUNT,"navigation");
                maxRise=Math.max(maxRise,delta);
                lifts++;
            } else {
                h.assertTrue(delta>=-27 && now.form()==Erosion.Form.SUBMARINE_CANYON,"canyon");
                maxCut=Math.max(maxCut,-delta);
                cuts++;
            }
        }
        h.assertTrue(cuts>0 && lifts>0 && protectedCols>0,"abyss coverage "+cuts+"/"+lifts+"/"+protectedCols);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_ABYSS_OK probes=12000 cuts={} lifts={} contacts={} maxCut={} maxRise={}",
                cuts,lifts,protectedCols,maxCut,maxRise);
    }
}
