package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;

final class ReliefSurvey {
    static void check(GameTestHelper h,Continents g) {
        var noises=h.getLevel().registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        int totalDeep=0,totalRapids=0;
        for(long seed:new long[]{42,-731,20261227,20261229}) {
            var state=RandomState.create(g.generatorSettings().value(),noises,seed);
            var rng=new java.util.Random(49281);
            int river=0,same=0,lakes=0,deep=0,maxDepth=0,pools=0,falls=0,rapid=0,seams=0;
            var cols=new Shape[256];
            var before=new Shape[256];
            for(int n=0;n<1024;n++) {
                int a=rng.nextInt(-4096,4096)*16,b=rng.nextInt(-4096,4096)*16;
                var grid=new Landform(state.sampler(),a,b,g.layout);
                var old=new Landform(state.sampler(),a,b,15);
                for(int i=0;i<256;i++) {
                    cols[i]=grid.column(i&15,i>>4,75,62);
                    before[i]=old.column(i&15,i>>4,75,62);
                }
                for(int i=0;i<256;i++) {
                    int x=i&15,z=i>>4;
                    var s=cols[i];
                    var prev=before[i];
                    if(grid.valley!=null) {
                        var prior=new Landform(state.sampler(),a,b,21).column(x,z,75,62);
                        if(g.layout>=29 && prior.kind()==Kind.BANK) prior=Alluvium.bank(grid.at(x,z),prior,62,a+x,b+z,single(state.sampler(),a+x,b+z));
                        if(g.layout>=26) prior=transition(grid.at(x,z),prior,75,62);
                        if(g.layout>=34) prior=grade(state.sampler(),grid.at(x,z),prior,75,62,a+x,b+z);
                        if(!prior.equals(s)) {
                            h.assertTrue(!prior.channel() && grid.valley.profile(a+x,b+z,prior,62,g.layout,state.sampler()).equals(s),"tributary footprint");
                            continue;
                        }
                    }
                    // Layout 34 can submerge a small offshore outcrop. It must
                    // never turn an inland channel into a land or ocean column.
                    if(g.layout>=34 && prev.kind()==Kind.BASE && grid.at(x,z).coast()<-.36
                            && (s.kind()==Kind.SEA || s.kind()==Kind.SHORE)) {
                        h.assertTrue(s.floor()<75 && s.water()>=62,"offshore grading");
                        continue;
                    }
                    if(prev.kind()!=s.kind()) {
                        var f=g.layout>=21?Fjord.at(state.sampler(),a+x,b+z):null;
                        var prior=new Landform(state.sampler(),a,b,20).column(x,z,75,62);
                        h.assertTrue(f!=null && !prev.channel() && !s.channel() && prior.kind()==prev.kind()
                                && f.apply(a+x,b+z,grid.at(x,z),prior,62).equals(s),"channel footprint");
                    }
                    if(!s.channel()) continue;
                    if(x==0||z==0||x==15||z==15) {
                        var pt=network(single(state.sampler(),a+x,b+z));
                        h.assertTrue(g.profile(state,a+x,b+z,75,pt).equals(s),"profile seam");
                        int dx=x==0?-1:x==15?1:0,dz=z==0?-1:z==15?1:0;
                        if(dx!=0) seam(h,g,state,grid,a,b,x+dx,z);
                        if(dz!=0) seam(h,g,state,grid,a,b,x,z+dz);
                        seams++;
                    }
                    if(s.kind()==Kind.LAKE) {
                        lakes++;
                        h.assertTrue(s.water()==prev.water() && s.floor()<=prev.floor()
                                && prev.floor()-s.floor()<=6,"lake level");
                        if(prev.water()-prev.floor()<=2) h.assertTrue(prev.equals(s),"littoral");
                        if(prev.floor()>s.floor()) deep++;
                        maxDepth=Math.max(maxDepth,s.water()-s.floor());
                        continue;
                    }
                    river++;
                    if(s.form()==Erosion.Form.POOL) pools++;
                    var route=Channels.route(grid,cols,x,z,62);
                    var prior=Channels.route(old,before,x,z,62);
                    if(java.util.Objects.equals(route,prior)) same++;
                    if(grid.at(x,z).coast()<=.04) h.assertTrue(prev.equals(s) && java.util.Objects.equals(route,prior),"coast");
                    if(route!=null && route.spill()) falls++;
                    if(route!=null && route.flow()==3) rapid++;
                }
            }
            totalDeep+=deep; totalRapids+=rapid;
            com.mojang.logging.LogUtils.getLogger().info("RELIEF_OK layout={} seed={} river={} same={} lake={} deep={} max={} pools={} lips={} rapid={} seams={}",
                    g.layout,seed,river,same,lakes,deep,maxDepth,pools,falls,rapid,seams);
        }
        h.assertTrue(totalDeep>0 && totalRapids>0,"missing deep lakes or rapids");
        for(double e:new double[]{-.12,-.26,-.35,-.48,-.65}) {
            int last=62;
            for(int i=0;i<=1000;i++) {
                var p=new Point(i/1000.0,e,0);
                int level=shape(p,75,62,true,true).water();
                h.assertTrue(level>=last && level-last<=5,"stacked step "+p);
                if(i>=375 && i<=385) h.assertTrue(level==shape(p,75,62,true).water(),"legacy sill");
                last=level;
            }
        }
    }
    private static void seam(GameTestHelper h,Continents g,RandomState state,Landform grid,int a,int b,int x,int z) {
        var actual=grid.localNeighbour(x,z,62);
        var expected=g.profile(state,a+x,b+z,75,network(single(state.sampler(),a+x,b+z)));
        h.assertTrue(actual.channel()==expected.channel() && (!actual.channel() || actual.equals(expected)),"outer seam");
    }
}
