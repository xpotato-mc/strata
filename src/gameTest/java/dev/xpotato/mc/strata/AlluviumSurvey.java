package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;
import static dev.xpotato.mc.strata.Erosion.Form;

final class AlluviumSurvey {
    static void check(GameTestHelper h,Continents g,Continents old) {
        var noises=h.getLevel().registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        int gravel=0,silt=0;
        for(long seed:new long[]{42,-731,20261227,20261229}) {
            var state=RandomState.create(g.generatorSettings().value(),noises,seed);
            var rng=new java.util.Random(49281);
            int routes=0,side=0,bars=0,plain=0,seams=0,best=0,bx=0,bz=0;
            var before=new Shape[256];
            var after=new Shape[256];
            for(int n=0;n<1024;n++) {
                int a=rng.nextInt(-4096,4096)*16,b=rng.nextInt(-4096,4096)*16;
                var grid=new Landform(state.sampler(),a,b,g.layout);
                var prior=new Landform(state.sampler(),a,b,old.layout);
                int count=0,trunk=0;
                for(int i=0;i<256;i++) {
                    int x=i&15,z=i>>4;
                    var prev=before[i]=prior.column(x,z,75,62);
                    var s=after[i]=grid.column(x,z,75,62);
                    if(prev.channel() || s.channel()) {
                        h.assertTrue(s.equals(prev),"riverbed or stage");
                        trunk++;
                    }
                    if(s.equals(prev)) continue;
                    h.assertTrue(s.kind()==Kind.BANK && prev.kind()==Kind.BANK && !prev.wet(),"outside dry banks");
                    if(s.wet()) {
                        h.assertTrue(s.form()==Form.BRAID && s.water()==62 && s.floor()>=60,"slack water");
                        count++;
                    }
                    if(s.form()==Form.BAR) bars++;
                    if(s.form()==Form.SILT) silt++;
                    if(s.form()==Form.GRAVEL_BAR) gravel++;
                    if(s.form()==Form.TERRACE) plain++;
                    if(x==0||z==0||x==15||z==15) {
                        var p=network(single(state.sampler(),a+x,b+z));
                        h.assertTrue(s.equals(g.profile(state,a+x,b+z,75,p)),"alluvial seam");
                        seams++;
                    }
                }
                side+=count;
                if(count>best && trunk>25) { best=count; bx=a; bz=b; }
                for(int i=0;i<256;i++) if(before[i].channel()) {
                    h.assertTrue(java.util.Objects.equals(Channels.route(grid,after,i&15,i>>4,62),
                            Channels.route(prior,before,i&15,i>>4,62)),"changed boat route");
                    routes++;
                }
            }
            com.mojang.logging.LogUtils.getLogger().info("ALLUVIUM_OK seed={} routes={} side={} bars={} plain={} seams={} best={} x={} z={}",
                    seed,routes,side,bars,plain,seams,best,bx,bz);
            h.assertTrue(routes>0 && side>0 && bars>0 && plain>0 && seams>0,"alluvial coverage "+seed);
        }
        h.assertTrue(gravel>0 && silt>0,"missing gravel or mud");
    }
}
