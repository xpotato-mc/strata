package dev.xpotato.mc.strata;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

/** One-block flood fill to distinguish undersampling from genuine disconnected channels. */
final class ChannelReach {
    private static final int WIDTH=1024, CENTER=512*WIDTH+512;
    private static final int[] STEPS={-1,1,-WIDTH,WIDTH};
    static void check(GameTestHelper h,long seed,int x,int z) {
        var reg=h.getLevel().registryAccess();
        var sampler=RandomState.create(reg.asGetterLookup(),NoiseGeneratorSettings.LARGE_BIOMES,seed).sampler();
        short[] levels=new short[WIDTH*WIDTH];
        var grids=new Landform[64*64];
        int[] queue=new int[WIDTH*WIDTH];
        for(int limit:new int[]{Integer.MAX_VALUE,1}) {
            int head=0,tail=1,max=0;
            boolean clipped=false;
            var seen=new java.util.BitSet(levels.length);
            queue[0]=CENTER;
            seen.set(CENTER);
            var source=Landform.shape(Landform.single(sampler,x,z),75,62);
            h.assertTrue(source.channel(),"not a channel");
            levels[CENTER]=(short)source.water();
            while(head<tail) {
                int i=queue[head++],dx=i%WIDTH-512,dz=i/WIDTH-512;
                max=Math.max(max,dx*dx+dz*dz);
                for(int step:STEPS) {
                    int j=i+step;
                    if(j<0 || j>=levels.length || Math.abs(i%WIDTH-j%WIDTH)>1) {
                        clipped=true;
                        continue;
                    }
                    if(seen.get(j)) continue;
                    if(levels[j]==0) {
                        int a=j%WIDTH,b=j/WIDTH,k=(a>>4)+(b>>4)*64;
                        if(grids[k]==null) grids[k]=new Landform(sampler,x-512+(a&~15),z-512+(b&~15));
                        var shape=Landform.shape(grids[k].at(a&15,b&15),75,62);
                        levels[j]=(short)(shape.channel()?shape.water():-1);
                    }
                    if(levels[j]>0 && Math.abs(levels[j]-levels[i])<=limit) {
                        queue[tail++]=j;
                        seen.set(j);
                    }
                }
            }
            com.mojang.logging.LogUtils.getLogger().info("REACH seed={} limit={} cells={} radius={} clipped={}",
                    seed,limit,tail,Math.round(Math.sqrt(max)),clipped);
        }
    }
}
