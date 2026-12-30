package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;

final class CirqueSurvey {
    static void check(GameTestHelper h,Continents g,Continents old,Continents current) {
        var noises=h.getLevel().registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        for(long seed:new long[]{42,-731,20261227,20261229}) {
            var state=RandomState.create(g.generatorSettings().value(),noises,seed);
            var rng=new java.util.Random(37281);
            int sites=0,before=0,after=0,lake=0;
            var seen=new java.util.HashSet<HangingValley>();
            for(int i=0;i<600000 && sites<2;i++) {
                var valley=Fjord.valley(state.sampler(),rng.nextInt(-512,512)*1024,rng.nextInt(-512,512)*1024);
                if(valley==null || !seen.add(valley)) continue;
                sites++;
                for(int u=170;u<=416;u++) for(int v=-160;v<=160;v++) {
                    int x=valley.a(u,v),z=valley.b(u,v);
                    var p=network(single(state.sampler(),x,z));
                    var a=old.profile(state,x,z,75,p);
                    var b=g.profile(state,x,z,75,p);
                    var now=current.profile(state,x,z,75,p);
                    if(b.channel() || now.channel()) h.assertTrue(b.equals(now),"valley water changed");
                    if(!b.equals(now)) h.assertTrue(b.kind()==Kind.BANK && now.kind()==Kind.BANK,"off-bank change");
                    if(u==170 || u==416 || Math.abs(v)==160 || a.channel() || b.channel())
                        h.assertTrue(a.equals(b),"rim or channel changed");
                    if(a.kind()==Kind.LAKE) lake++;
                    if((x&15)==0 && (z&7)==0) {
                        var grid=new Landform(state.sampler(),x,z&~15,g.layout);
                        h.assertTrue(grid.column(0,z&15,75,62).equals(b),"cirque seam");
                    }
                    if(u>=290 && u<=325 && Math.abs(v)<=48) {
                        int high=valley.level(216,62)+20;
                        if(a.floor()>=high) before++;
                        if(b.floor()>=high) after++;
                    }
                }
            }
            h.assertTrue(sites==2 && after>before && lake>5000,"missing headwall "+seed+" "+before+" "+after);
            com.mojang.logging.LogUtils.getLogger().info("CIRQUE_OK seed={} sites={} before={} after={} lake={}",
                    seed,sites,before,after,lake);
        }
    }
}
