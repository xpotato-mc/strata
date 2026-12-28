package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;

// Profile-only survey. Fixed ground excludes base noise, structures and scheduled water updates.
final class DrainageSurvey {
    private static void checkReturn(GameTestHelper h,Continents g,RandomState state,int x,int z,Channels.Route forward) {
        var grid=new Landform(state.sampler(),x&~15,z&~15,g.layout);
        var local=new Landform.Shape[256];
        int u=x&15,v=z&15;
        local[u+16*v]=grid.column(u,v,75,62);
        for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            int a=u+d.getStepX(),b=v+d.getStepZ();
            if(a>=0 && a<16 && b>=0 && b<16) local[a+16*b]=grid.column(a,b,75,62);
        }
        var back=Channels.route(grid,local,u,v,62);
        // At a waterfall the recorded direction may describe the incoming face, not a departure.
        h.assertTrue(back==null || back.flow()==4 || back.downstream()!=forward.downstream().getOpposite(),
                "reciprocal seam "+x+" "+z);
    }
    static void check(GameTestHelper h,Continents g) {
        var noises=h.getLevel().registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        for(long seed:new long[]{42,-731,20261227,20261229}) {
            var state=RandomState.create(g.generatorSettings().value(),noises,seed);
            var rng=new java.util.Random(49281);
            int gained=0,addedSeams=0;
            int fallback=0,blocked=0,coastal=0;
            int channels=0,still=0,lakes=0,pools=0,falls=0,borders=0,rapids=0;
            var columns=new Landform.Shape[256];
            for(int n=0;n<1024;n++) {
                int a=rng.nextInt(-4096,4096)*16,b=rng.nextInt(-4096,4096)*16;
                var grid=new Landform(state.sampler(),a,b,g.layout);
                var oldGrid=new Landform(state.sampler(),a,b,14);
                for(int i=0;i<256;i++) columns[i]=grid.column(i&15,i>>4,75,62);
                for(int i=0;i<256;i++) {
                    var here=columns[i];
                    if(!here.channel()) continue;
                    int x=i&15,z=i>>4;
                    var old=Channels.route(oldGrid,columns,x,z,62);
                    var route=Channels.route(grid,columns,x,z,62);
                    if(!java.util.Objects.equals(old,route)) {
                        h.assertTrue(old==null && here.water()>62 && here.kind()!=Landform.Kind.LAKE
                                && route.flow()<3 && Channels.direction(grid,x,z)==null,"protected flow "+seed);
                        int u=x+route.downstream().getStepX(),v=z+route.downstream().getStepZ();
                        if(u<0||v<0||u>=16||v>=16) addedSeams++;
                        var dest=u<0||v<0||u>=16||v>=16?grid.localNeighbour(u,v,62):columns[u+v*16];
                        h.assertTrue(dest.channel() && dest.kind()!=Landform.Kind.LAKE && dest.water()==here.water()
                                && dest.floor()<=here.floor() && grid.border(u,v).coast()<grid.at(x,z).coast(),"unsafe flow");
                        gained++;
                    }
                    if(here.kind()==Landform.Kind.LAKE) { lakes++; continue; }
                    channels++;
                    if(here.form()==Erosion.Form.POOL) pools++;
                    if(route==null) {
                        still++;
                        boolean candidate=false,levelBed=false;
                        if(here.water()==62) coastal++;
                        for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                            int nx=x+dir.getStepX(),nz=z+dir.getStepZ();
                            var next=nx<0||nx>=16||nz<0||nz>=16?grid.localNeighbour(nx,nz,62):columns[nx+nz*16];
                            if(next.channel() && next.water()==here.water() && grid.border(nx,nz).coast()<grid.at(x,z).coast()) {
                                candidate=true;
                                if(next.floor()<=here.floor()) levelBed=true;
                            }
                        }
                        if(levelBed) fallback++;
                        else if(candidate) blocked++;
                        continue;
                    }
                    if(route.flow()==4) { falls++; continue; }
                    if(route.flow()==3) rapids++;
                    int nx=x+route.downstream().getStepX(),nz=z+route.downstream().getStepZ();
                    if(nx>=0 && nx<16 && nz>=0 && nz<16) continue;
                    borders++;
                    int xx=a+nx,zz=b+nz;
                    checkReturn(h,g,state,xx,zz,route);
                    var pt=Landform.network(Landform.single(state.sampler(),xx,zz));
                    var next=g.profile(state,xx,zz,75,pt);
                    h.assertTrue(next.channel() && next.water()<=here.water()
                        && (next.water()<here.water() || pt.coast()<grid.at(x,z).coast()),"seam "+seed+" "+xx+" "+zz);
                }
            }
            h.assertTrue(channels>0 && borders>0 && gained>0,"no drainage samples");
            com.mojang.logging.LogUtils.getLogger().info(
                "STRATA_DRAINAGE seed={} river={} noRoute={} lake={} pool={} fall={} rapid={} seam={} fallback={} shallower={} seaLevel={} added={} addedSeams={}",
                seed,channels,still,lakes,pools,falls,rapids,borders,fallback,blocked,coastal,gained,addedSeams);
        }
    }
}
