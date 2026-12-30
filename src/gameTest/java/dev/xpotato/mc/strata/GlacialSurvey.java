package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;

/** Paired profiles on the same reference elevation. Actual water blocks are
 * checked separately by ValleyTests in the decorated test dimension. */
final class GlacialSurvey {
    static void check(GameTestHelper h,Continents g,Continents old) {
        var noises=h.getLevel().registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        for(long seed:new long[]{42,-731,20261227,20261229}) {
            var state=RandomState.create(g.generatorSettings().value(),noises,seed);
            var rng=new java.util.Random(37281);
            int sites=0,steep=0,prior=0,banks=0,changed=0;
            var seen=new java.util.HashSet<HangingValley>();
            for(int i=0;i<600000 && sites<2;i++) {
                var valley=Fjord.valley(state.sampler(),rng.nextInt(-512,512)*1024,rng.nextInt(-512,512)*1024);
                if(valley==null || !seen.add(valley)) continue;
                sites++;
                int min=100,max=0;
                for(int u=155;u<=308;u++) {
                    Shape last=null,former=null;
                    int width=0;
                    for(int v=-76;v<=76;v++) {
                        int x=valley.a(u,v),z=valley.b(u,v);
                        var p=network(single(state.sampler(),x,z));
                        var a=old.profile(state,x,z,75,p);
                        var b=g.profile(state,x,z,75,p);
                        if(u<=170 || u==308 || Math.abs(v)==76) h.assertTrue(a.equals(b),"outer limit");
                        if((x&15)==0 && (z&3)==0) {
                            var grid=new Landform(state.sampler(),x,z&~15,g.layout);
                            h.assertTrue(grid.column(0,z&15,75,62).equals(b),"shore seam");
                        }
                        if(u>=170 && u<=279 && v==Math.round(valley.centre(u)))
                            h.assertTrue(b.kind()==Kind.LAKE && b.water()==valley.level(u,62),"lake axis");
                        if(a.kind()==Kind.LAKE && b.kind()!=Kind.LAKE) changed++;
                        if(b.kind()==Kind.LAKE && Math.abs(v)<=40 && u>=170 && u<=279) {
                            width++;
                            h.assertTrue(a.kind()==Kind.LAKE && a.water()==b.water(),"lake expansion");
                            for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                                int xx=x+dir.getStepX(),zz=z+dir.getStepZ();
                                var n=g.profile(state,xx,zz,75,network(single(state.sampler(),xx,zz)));
                                h.assertTrue(n.water()>=b.water(),"uncontained lake "+x+" "+z);
                                if(!n.wet()) banks++;
                            }
                        }
                        if(u>=194 && u<=260 && last!=null) {
                            if(Math.abs(last.floor()-b.floor())>=5) steep++;
                            if(Math.abs(former.floor()-a.floor())>=5) prior++;
                        }
                        last=b;
                        former=a;
                    }
                    if(u>=204 && u<=238) { min=Math.min(min,width); max=Math.max(max,width); }
                }
                h.assertTrue(max-min>=3,"uniform shoreline");
            }
            com.mojang.logging.LogUtils.getLogger().info("GLACIAL_OK seed={} sites={} steepBefore={} steepAfter={} banks={} changed={}",
                    seed,sites,prior,steep,banks,changed);
            h.assertTrue(sites==2 && changed>0 && banks>400 && steep<prior,"glacial coverage "+seed);
        }
    }
}
