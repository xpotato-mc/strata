package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap;
import static dev.xpotato.mc.strata.Landform.*;

final class CoveSurvey {
    static void check(GameTestHelper h,Continents g,Continents old) {
        var noises=h.getLevel().registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        for(long seed:new long[]{42,-731,20261227,20261229}) {
            var state=RandomState.create(g.generatorSettings().value(),noises,seed);
            var rng=new java.util.Random(7301);
            int sites=0,cuts=0,cliffs=0,seams=0,open=0;
            for(int n=0;n<10000 && sites<32;n++) {
                int a=rng.nextInt(-128,128)*256,b=rng.nextInt(-128,128)*256;
                var site=Cove.at(state.sampler(),a,b);
                if(site==null) continue;
                sites++;
                for(int k=0;k<20;k++) {
                    int x0=a+(k*7%16)*16,z0=b+(k*11%16)*16+(k/16)*16;
                    var grid=new Landform(state.sampler(),x0,z0,g.layout);
                    var prior=new Landform(state.sampler(),x0,z0,old.layout);
                    for(int i=0;i<256;i++) {
                        int x=i&15,z=i>>4,y=58+i%10;
                        var s=grid.column(x,z,y,62);
                        var prev=prior.column(x,z,y,62);
                        if(s.equals(prev)) continue;
                        h.assertTrue(prev.kind()==Kind.SHORE && prev.form()==Erosion.Form.BEACH
                            && !prev.wet() && s.floor()>=57 && s.water()>=62,"cove scope");
                        if(s.wet()) cuts++;
                        if(s.form()==Erosion.Form.CLIFF) cliffs++;
                        if(x==0||x==15||z==0||z==15) {
                            var p=network(single(state.sampler(),x0+x,z0+z));
                            h.assertTrue(s.equals(g.profile(state,x0+x,z0+z,y,p)),"cove seam");
                            seams++;
                        }
                    }
                }
                if(seed!=42) continue;
                int score=0,land=0,sea=0,spit=0;
                for(int v=-40;v<=40;v+=8) for(int u=-64;u<=48;u+=8) {
                    int x=site.worldX(u,v),z=site.worldZ(u,v);
                    int floor=old.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,h.getLevel(),state)-1;
                    int next=g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,h.getLevel(),state)-1;
                    if(floor>=62 && next<62) score++;
                    if(u==-64 && next<62) sea++;
                    if(u==48 && next>=62) land++;
                    if(u==8 && next>=62 && v<8) spit++;
                }
                if(sea>0 && land>0 && score>2) {
                    open++;
                    System.out.println("COVE_SITE "+site+" cut="+score+" sea="+sea+" land="+land+" spit="+spit);
                }
            }
            h.assertTrue(sites==32 && cuts>0 && cliffs>0 && seams>0,"cove coverage "+seed+" "+sites+" "+cuts+" "+cliffs);
            h.assertTrue(seed!=42 || open>0,"no coastal candidates");
            System.out.println("COVE_OK seed="+seed+" cuts="+cuts+" cliffs="+cliffs+" seams="+seams);
        }
    }
}
