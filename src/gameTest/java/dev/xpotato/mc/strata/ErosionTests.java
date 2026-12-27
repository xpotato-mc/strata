package dev.xpotato.mc.strata;

import static dev.xpotato.mc.strata.Landform.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;

final class ErosionTests {
    static void check(GameTestHelper h,Continents gen,Continents previous,RandomState state) {
        var sampler=state.sampler();
        var oldState=RandomState.create(previous.generatorSettings().value(),
                h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.NOISE).asLookup(),42);
        h.assertTrue(Erosion.inside(.03,.029,.029,.018,.042),"inside bend");
        h.assertTrue(!Erosion.inside(.03,.031,.031,.018,.042),"outside bend");
        for(int depth=1;depth<=3;depth++) {
            var pool=Erosion.scour(new Shape(Kind.GORGE,80-depth,80));
            h.assertTrue(pool.water()==80 && pool.floor()==Math.max(76,78-depth),"bounded pool");
        }
        int[] counts=new int[Erosion.Form.values().length];
        int edges=0;
        var random=new java.util.Random(35137);
        for(int k=0;k<4096;k++) {
            int a=random.nextInt(-4096,4096)*16,b=random.nextInt(-4096,4096)*16;
            var p=Point.sample(sampler,a,b);
            h.assertTrue(p.equals(Point.sample(oldState.sampler(),a,b)),"basin compatibility");
            if(p.coast()<-.1 || Math.abs(p.valley())>.35) continue;
            var grid=new Landform(sampler,a,b,4);
            var old=new Landform(sampler,a,b,3);
            for(int j=0;j<256;j++) {
                int x=j&15,z=j>>4;
                var before=old.column(x,z,93,62);
                var after=grid.column(x,z,93,62);
                h.assertTrue(before.kind()==after.kind() && before.wet()==after.wet(),"channel footprint");
                if(before.wet()) h.assertTrue(before.water()==after.water(),"stage changed");
                if(after.form()==Erosion.Form.NONE) continue;
                h.assertTrue(before.form()==Erosion.Form.NONE,"legacy erosion");
                counts[after.form().ordinal()]++;
                if(x==0 || z==0 || x==15 || z==15 || (j&15)==7) {
                    var pt=network(single(sampler,a+x,b+z));
                    h.assertTrue(gen.profile(state,a+x,b+z,93,pt).equals(after),"profile seam");
                    edges++;
                }
            }
        }
        h.assertTrue(counts[2]>0 && counts[3]>0 && counts[4]>0 && edges>0,"erosion coverage "+java.util.Arrays.toString(counts));
        com.mojang.logging.LogUtils.getLogger().info("STRATA_EROSION_OK pool={} bar={} terrace={} wall={} comparisons={}",
                counts[1],counts[2],counts[3],counts[4],edges);
    }
}
