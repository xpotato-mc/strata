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
        drop(h,g,state,44687,-70340,2);
        drop(h,g,state,-2885,1516,4);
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
        h.assertTrue(top.channel() && top.kind()!=Kind.LAKE && base.channel() && top.water()-base.water()==step,"drop "+top+" to "+base);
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
