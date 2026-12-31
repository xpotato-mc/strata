package dev.xpotato.mc.strata;

import java.util.function.IntBinaryOperator;
import static dev.xpotato.mc.strata.Landform.*;

// Opening on a graph of river samples. A narrow *high* strip cannot support
// itself, whereas a genuine step has a full upstream reach at its own level.
// No propagation through a dry cell or across an unmapped lake or gorge.
final class RiverStage {
    private static final int R=4, HALO=2*R+1, N=5+2*HALO;
    // Adjacent chunks share most of the halo. Cache only immutable samples,
    // keyed by sampler identity and exact coordinates, never a chunk or grid.
    private static final ThreadLocal<Samples> LAST=ThreadLocal.withInitial(Samples::new);
    private static final class Samples {
        java.lang.ref.WeakReference<net.minecraft.world.level.biome.Climate.Sampler> owner=new java.lang.ref.WeakReference<>(null);
        final long[] keys=new long[4096];
        final int[] heights=new int[4096];
        int sea;
    }
    static RiverStage at(net.minecraft.world.level.biome.Climate.Sampler sampler,int x,int z,int sea,
                         IntBinaryOperator sample) {
        var cache=LAST.get();
        if(cache.owner.get()!=sampler || cache.sea!=sea) {
            cache.owner=new java.lang.ref.WeakReference<>(sampler);
            cache.sea=sea;
            java.util.Arrays.fill(cache.heights,-1);
        }
        return new RiverStage((dx,dz)->{
            int a=x+dx,b=z+dz;
            int i=((a>>2)&63)+64*((b>>2)&63);
            long key=net.minecraft.world.level.ChunkPos.asLong(a,b);
            if(cache.heights[i]<0 || cache.keys[i]!=key) {
                cache.heights[i]=sample.applyAsInt(dx,dz);
                cache.keys[i]=key;
            }
            return cache.heights[i];
        });
    }
    private final int[] levels=new int[N*N];

    RiverStage(IntBinaryOperator sample) {
        for(int z=0;z<N;z++) for(int x=0;x<N;x++)
            levels[x+z*N]=sample.applyAsInt((x-HALO)*4,(z-HALO)*4);
        int[] scratch=new int[levels.length];
        for(int i=0;i<2*R;i++) {
            int[] from=i%2==0?levels:scratch,to=i%2==0?scratch:levels;
            // Shrink the valid region by one node each pass. The one-node
            // remainder also covers currents queried just over a chunk edge.
            for(int z=i+1;z<N-i-1;z++) for(int x=i+1;x<N-i-1;x++) {
                int k=x+N*z,v=from[k];
                if(v!=0) {
                    v=combine(v,from[k-1],i<R);
                    v=combine(v,from[k+1],i<R);
                    v=combine(v,from[k-N],i<R);
                    v=combine(v,from[k+N],i<R);
                }
                to[k]=v;
            }
        }
    }
    private static int combine(int a,int b,boolean lower) {
        return b==0?a:lower?Math.min(a,b):Math.max(a,b);
    }
    Shape limit(Shape s,int x,int z,int sea) {
        int k=(x>>2)+HALO+N*((z>>2)+HALO);
        int cap=0;
        // Keep the higher supported terrace at a transition. Only lower
        // existing water; never flood an adjacent bank or fill a dry cell.
        for(int i=0;i<=((x&3)==0?0:1);i++)
            for(int j=0;j<=((z&3)==0?0:1);j++) cap=Math.max(cap,levels[k+i+N*j]);
        if(cap<sea || cap>=s.water()) return s;
        int drop=1;
        return new Shape(s.kind(),s.floor()-drop,s.water()-drop,s.form());
    }
}
