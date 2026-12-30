package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;
import static dev.xpotato.mc.strata.Erosion.Form;

final class AlluviumSurvey {
    // Verify a dry, eight-connected component bounded by both the main channel
    // and slack water. A sand spit touching the window edge is not an island.
    private static void island(GameTestHelper h,RandomState state,int layout,int a,int b) {
        final int size=128;
        byte[] map=new byte[size*size];
        for(int i=0;i<size;i+=16) for(int k=0;k<size;k+=16) {
            var grid=new Landform(state.sampler(),a+i,b+k,layout);
            for(int f=0;f<256;f++) {
                var s=grid.column(f&15,f>>4,75,62);
                map[i+(f&15)+size*(k+(f>>4))]=(byte)(s.form()==Form.BRAID?2:s.channel()?1:s.wet()?3:0);
            }
        }
        int[] queue=new int[map.length];
        for(int i=0;i<map.length;i++) {
            if(map[i]!=0) continue;
            int q=1;
            queue[0]=i;
            map[i]=-1;
            boolean edge=false,river=false,arm=false;
            for(int v=0;v<q;v++) {
                int idx=queue[v],x=idx%size,z=idx/size;
                if(x==0||x==size-1||z==0||z==size-1) { edge=true; continue; }
                for(int m=-1;m<=1;m++) for(int j=-1;j<=1;j++) {
                    int r=idx+j+m*size;
                    if(map[r]==0) { queue[q++]=r;map[r]=-1; }
                    river|=map[r]==1;
                    arm|=map[r]==2;
                }
            }
            if(!edge && q>=64 && arm && river) return;
        }
        h.assertTrue(false,"missing mid-channel island "+a+" "+b);
    }
    static void check(GameTestHelper h,Continents g,Continents old) {
        var noises=h.getLevel().registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        int gravel=0,silt=0;
        for(long seed:new long[]{42,-731,20261227,20261229}) {
            var state=RandomState.create(g.generatorSettings().value(),noises,seed);
            if(seed==42) island(h,state,g.layout,-26400,-2912);
            if(seed==-731) island(h,state,g.layout,-14816,5328);
            if(seed==20261227) island(h,state,g.layout,-4784,21488);
            if(seed==20261229) island(h,state,g.layout,-17312,-31040);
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
