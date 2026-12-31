package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

final class ReefSurvey {
    static void check(GameTestHelper h) {
        var reg=h.getLevel().registryAccess();
        var g=(Continents)reg.registryOrThrow(Registries.WORLD_PRESET)
                .get(net.minecraft.resources.ResourceLocation.parse("strata:continents")).overworld().orElseThrow().generator();
        long seed=-3798231996145433414L;
        var state=RandomState.create(g.generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),seed);
        int n=128,x0=-5680,z0=-1456;
        int[] bed=new int[n*n];
        for(int j=0;j<n;j+=16) for(int i=0;i<n;i+=16) {
            int a=x0+i,b=z0+j;
            TerrainSurvey.inspect(h,g,state,a,b,seed,(chunk,done)->{
                if(!done) return;
                for(int z=b;z<b+16;z++) for(int x=a;x<a+16;x++)
                    bed[(z-z0)*n+x-x0]=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z);
            });
        }
        int walls=0,max=0,peaks=0;
        for(int i=n;i<n*n;i++) if(i%n>0) {
            if(bed[i]>=58) peaks++;
            for(int j:new int[]{i-1,i-n}) {
                int diff=Math.abs(bed[i]-bed[j]);
                if(diff>12) walls++;
                max=Math.max(max,diff);
            }
        }
        h.assertTrue(walls==0 && peaks>0,"vertical reef or lost crest "+walls+" "+peaks);
        System.out.println("REEF_RESULT max="+max+" walls="+walls+" peaks="+peaks);
    }
}
