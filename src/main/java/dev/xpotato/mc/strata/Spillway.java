package dev.xpotato.mc.strata;

import java.util.*;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.ChunkPos;
import static dev.xpotato.mc.strata.Landform.*;

/** Flood from exits along the actual valley band. Tiles overlap, with zero
 * correction at open edges. No adjacent chunks or mutable block reads. */
final class Spillway {
    private static final int N=33, HALF=N/2, STEP=16, SPAN=STEP*HALF;
    private static final Map<Climate.Sampler,Map<Long,byte[]>> CACHE=new WeakHashMap<>();
    private static byte[] tile(Climate.Sampler climate,int a,int b) {
        Map<Long,byte[]> cache;
        synchronized(CACHE) {
            cache=CACHE.computeIfAbsent(climate,k->new LinkedHashMap<>(64,.75f,true));
        }
        long key=ChunkPos.asLong(a,b);
        synchronized(cache) {
            var prior=cache.get(key);
            if(prior!=null) return prior;
        }
        int[] level=new int[N*N];
        boolean[] active=new boolean[N*N];
        for(int i=0;i<level.length;i++) {
            int x=a*SPAN+(i%N-HALF)*STEP,z=b*SPAN+(i/N-HALF)*STEP;
            var p=Watershed.route(Point.sample(climate,x,z),x,z);
            if(Math.abs(p.valley())>.072) continue;
            active[i]=true;
            if(p.coast()<=.04) { level[i]=62; continue; }
            var axis=shape(new Point(p.coast(),p.erosion(),0),62,62,true,true);
            level[i]=grade(climate,p,axis,62,62,x,z).water();
        }
        var result=fill(level,active,N);
        synchronized(cache) {
            cache.put(key,result);
            if(cache.size()>128) cache.remove(cache.keySet().iterator().next());
        }
        return result;
    }

    // Use the lowest escape saddle, not a mean of opposing gradients.
    // Preserve closed lakes and leave isolated graphs with no known outlet alone.
    static byte[] fill(int[] level,boolean[] active,int n) {
        var queue=new PriorityQueue<Integer>();
        int size=level.length;
        boolean[] seen=new boolean[size];
        byte[] raise=new byte[size];
        for(int i=0;i<size;i++) if(active[i] &&
                (level[i]<=62 || i%n==0 || i%n==n-1 || i/n==0 || i/n==n-1)) {
            queue.add(level[i]*size+i);
            seen[i]=true;
        }
        while(!queue.isEmpty()) {
            int top=queue.remove(),i=top%size,h=top/size;
            for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
                int j=i+dx+dz*n;
                if(i%n+dx<0 || i%n+dx>=n || j<0 || j>=size || seen[j] || !active[j]) continue;
                seen[j]=true;
                int edge=Math.min(Math.min(j%n,n-1-j%n),Math.min(j/n,n-1-j/n));
                raise[j]=(byte)Math.clamp(h-level[j],0,Math.min(3,edge));
                queue.add(Math.max(h,level[j])*size+j);
            }
        }
        return raise;
    }
    static int node(Climate.Sampler climate,int x,int z) {
        int a=Math.floorDiv(x,SPAN),b=Math.floorDiv(z,SPAN);
        int u=Math.floorMod(x,SPAN)/STEP,v=Math.floorMod(z,SPAN)/STEP;
        int best=0;
        for(int i=0;i<=1;i++) for(int j=0;j<=1;j++)
            best=Math.max(best,tile(climate,a+i,b+j)[u+(1-i)*HALF+N*(v+(1-j)*HALF)]);
        return best;
    }
}
