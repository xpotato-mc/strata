package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.*;

final class MushroomSurvey {
    static final int N=512;
    static void check(GameTestHelper h,Continents old,Continents current) {
        var reg=h.getLevel().registryAccess();
        var noises=reg.registryOrThrow(Registries.NOISE).asLookup();
        long seed=1331092576155797310L;
        var base=RandomState.create(reg.asGetterLookup(),NoiseGeneratorSettings.LARGE_BIOMES,seed);
        var before=RandomState.create(old.generatorSettings().value(),noises,seed);
        var after=RandomState.create(current.generatorSettings().value(),noises,seed);
        int[][] grids=new int[3][N*N];
        int i=0;
        for(var state:new RandomState[]{base,before,after}) {
            for(int z=0;z<N;z++) for(int x=0;x<N;x++) {
                var point=new DensityFunction.SinglePointContext((x-N/2)*64,64,(z-N/2)*64);
                if(state.sampler().continentalness().compute(point)<-1.05) grids[i][z*N+x]=1;
            }
            i++;
        }
        h.assertTrue(java.util.Arrays.equals(grids[0],grids[2]),"expanded mushroom range");
        for(int[] grid:grids) {
            int total=0,largest=0,groups=0,joined=0;
            var queue=new int[N*N];
            for(int j=0;j<grid.length;j++) if(grid[j]==1) {
                int size=1,first=0;
                groups++;
                queue[0]=j;
                grid[j]=-groups;
                boolean merge=false;
                for(int k=0;k<size;k++) {
                    int t=queue[k];
                    if(grids[0][t]<0) {
                        if(first!=0 && grids[0][t]!=first) merge=true;
                        first=grids[0][t];
                    }
                    for(int next:new int[]{t-1,t+1,t-N,t+N}) {
                        if(next<0 || next>=grid.length || grid[next]!=1 || Math.abs(t%N-next%N)>1) continue;
                        grid[next]=-groups;
                        queue[size++]=next;
                    }
                }
                if(merge) joined++;
                total+=size;
                largest=Math.max(largest,size);
            }
            System.out.println("MUSHROOM_MAP cells="+total+" largest="+largest+" groups="+groups+" merged="+joined);
        }
    }
}
