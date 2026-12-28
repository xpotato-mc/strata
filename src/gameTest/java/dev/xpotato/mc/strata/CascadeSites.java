package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;

// Fixed sites from a separate exploratory search, excluded from prevalence counts.
final class CascadeSites {
    private static final long SEED=42L;
    static void check(GameTestHelper h,Continents g) {
        var noises=h.getLevel().registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        var state=RandomState.create(g.generatorSettings().value(),noises,SEED);
        int x=-47332,z=-69732;
        var lake=g.profile(state,x,z,75,network(single(state.sampler(),x,z)));
        h.assertTrue(lake.kind()==Kind.LAKE && lake.water()==74 && lake.floor()==60,"deep lake");
        TerrainProbe.run(h,g,state,x,z,Kind.LAKE);
        log("lake",x,z,lake.water(),lake.floor());
        find(h,g,state);
    }
    private static void find(GameTestHelper h,Continents g,RandomState state) {
        boolean rapid=false,fall=false;
        var rng=new java.util.Random(16023);
        for(int n=0;n<600000 && !(rapid && fall);n++) {
            int x=4*rng.nextInt(-32768,32768),z=4*rng.nextInt(-32768,32768);
            var pt=network(Point.sample(state.sampler(),x,z));
            if(pt.coast()<.08 || Math.abs(pt.valley())>.11) continue;
            var start=shape(pt,75,62,true,true);
            if(!start.channel()) continue;
            if(start.kind()==Kind.LAKE || pt.erosion()>-.16 || (pt.coast()>.34 && pt.coast()<.41)) continue;
            for(int axis=0;axis<2;axis++) {
                int dx=axis==0?1:0,dz=1-dx;
                var prev=start;
                for(int i=1;i<=4;i++) {
                    int a=x+i*dx,b=z+i*dz;
                    var point=network(single(state.sampler(),a,b));
                    var next=shape(point,75,62,true,true);
                    if(!next.channel()) break;
                    int delta=prev.water()-next.water();
                    int step=Math.abs(delta);
                    prev=next;
                    if(step<2 || (step==2?rapid:fall)) continue;
                    int u=delta>0?a-dx:a,v=delta>0?b-dz:b;
                    int r=delta>0?a:a-dx,t=delta>0?b:b-dz;
                    var top=g.profile(state,u,v,75,network(single(state.sampler(),u,v)));
                    var base=g.profile(state,r,t,75,network(single(state.sampler(),r,t)));
                    if(step>=3 && base.form()!=Erosion.Form.POOL) continue;
                    if(top.kind()==Kind.LAKE || step>4) continue;
                    var grid=new Landform(state.sampler(),u&~15,v&~15,g.layout);
                    var cols=new Shape[256];
                    for(int j=0;j<256;j++) cols[j]=grid.column(j&15,j>>4,75,62);
                    var route=Channels.route(grid,cols,u&15,v&15,62);
                    if(route==null || route.flow()!=(step>=3?4:3)
                            || u+route.downstream().getStepX()!=r || v+route.downstream().getStepZ()!=t) continue;
                    drop(h,g,state,u,v,step);
                    if(step>=3) fall=true;
                    else rapid=true;
                }
            }
        }
        h.assertTrue(rapid && fall,"missing mountain sites");
    }
    private static void drop(GameTestHelper h,Continents g,RandomState state,int x,int z,int step) {
        var grid=new Landform(state.sampler(),x&~15,z&~15,g.layout);
        var cols=new Shape[256];
        for(int i=0;i<256;i++) cols[i]=grid.column(i&15,i>>4,75,62);
        var top=cols[(x&15)+16*(z&15)];
        var route=Channels.route(grid,cols,x&15,z&15,62);
        int flow=step>=3?4:3;
        h.assertTrue(route!=null && route.flow()==flow && route.spill()==(step>=3),"route "+route);
        int r=x+route.downstream().getStepX(),t=z+route.downstream().getStepZ();
        var base=g.profile(state,r,t,75,network(single(state.sampler(),r,t)));
        h.assertTrue(base.channel() && top.water()-base.water()==step,"drop "+top+" to "+base);
        var chunk=TerrainProbe.run(h,g,state,x,z,top.kind());
        var lower=TerrainProbe.run(h,g,state,r,t,base.kind());
        var bed=chunk.getBlockState(new BlockPos(x,top.floor(),z));
        h.assertTrue(bed.is(Strata.BED.get()) && bed.getValue(Riverbed.FLOW)==flow
                && bed.getValue(Riverbed.DOWNSTREAM)==route.downstream(),"cascade bed "+bed);
        if(step>=3) {
            var bottom=lower.getBlockState(new BlockPos(r,base.floor(),t));
            h.assertTrue(base.form()==Erosion.Form.POOL && bottom.is(Strata.BED.get())
                    && bottom.getValue(Riverbed.FLOW)==4,"lower bed "+base);
        }
        log(step>=3?"fall":"rapid",x,z,top.water(),base.water());
    }
    private static void log(String type,int x,int z,int surface,int lower) {
        com.mojang.logging.LogUtils.getLogger().info("CASCADE_SITE seed={} {} x={} z={} surface={} lower={}",SEED,type,x,z,surface,lower);
    }
}
