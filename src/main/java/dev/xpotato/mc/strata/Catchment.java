package dev.xpotato.mc.strata;

import java.util.*;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Static reconnaissance on an aligned lattice. No chunk reads or edits. */
final class Catchment {
    static final int STEP=64, CHANNEL=8;
    // Adjacent windows overlap. Interpolate their estimates rather than joining
    // two independent drainage maps along a straight line.
    private static final int SPAN=16*STEP;
    private static final Map<Climate.Sampler,Map<Long,float[]>> CACHE=new WeakHashMap<>();
    private static float[] window(Climate.Sampler climate,int a,int b) {
        Map<Long,float[]> tiles;
        synchronized(CACHE) {
            tiles=CACHE.computeIfAbsent(climate,k->new LinkedHashMap<>(32,.75f,true));
        }
        long key=net.minecraft.world.level.ChunkPos.asLong(a,b);
        synchronized(tiles) {
            var existing=tiles.get(key);
            if(existing!=null) return existing;
        }
        var basin=new Catchment(37,a*SPAN,b*SPAN);
        for(int i=0;i<basin.n;i++) basin.sample(climate,i);
        basin.solve();
        float[] flow=new float[37*37];
        for(int i=0;i<flow.length;i++)
            flow[i]=(float)Math.min(1,Math.log1p(basin.area[i])/5+.1*basin.order[i]);
        synchronized(tiles) {
            tiles.put(key,flow);
            if(tiles.size()>96) tiles.remove(tiles.keySet().iterator().next());
        }
        return flow;
    }
    static double flow(Climate.Sampler climate,int x,int z) {
        int a=Math.floorDiv(x,SPAN),b=Math.floorDiv(z,SPAN);
        double u=Math.floorMod(x,SPAN)/(double)SPAN,v=Math.floorMod(z,SPAN)/(double)SPAN;
        double fx=Math.floorMod(x,STEP)/(double)STEP,fz=Math.floorMod(z,STEP)/(double)STEP;
        double sum=0;
        for(int i=0;i<=1;i++) for(int j=0;j<=1;j++) {
            var t=window(climate,a+i,b+j);
            int k=18+Math.floorDiv(x,STEP)-(a+i)*16+37*(18+Math.floorDiv(z,STEP)-(b+j)*16);
            sum+=(i==0?1-u:u)*(j==0?1-v:v)*((1-fz)*((1-fx)*t[k]+fx*t[k+1])+fz*((1-fx)*t[k+37]+fx*t[k+38]));
        }
        return sum;
    }
    final int n,x0,z0;
    final int[] ground,spill,next,area,origin,order,arms;
    final boolean[] sea,edge;
    final double[] ridge;
    int mouth=-1;
    Catchment(int n,int x,int z) {
        this.n=n;
        x0=(Math.floorDiv(x,STEP)-n/2)*STEP;
        z0=(Math.floorDiv(z,STEP)-n/2)*STEP;
        int size=n*n;
        ground=new int[size]; spill=new int[size]; next=new int[size]; area=new int[size];
        origin=new int[size]; order=new int[size]; arms=new int[size];
        sea=new boolean[size]; edge=new boolean[size]; ridge=new double[size];
    }
    int x(int i) { return x0+(i%n)*STEP; }
    int z(int i) { return z0+(i/n)*STEP; }
    void sample(Climate.Sampler climate,int row) {
        for(int i=row*n;i<(row+1)*n;i++) {
            int x=x(i),z=z(i);
            var p=Landform.Point.sample(climate,x,z);
            var ctx=new DensityFunction.SinglePointContext(x,64,z);
            int base=Math.clamp(62+Math.round(climate.depth().compute(ctx)*110),-48,300);
            ground[i]=Watershed.relief(p,x,z,base,62,climate);
            ridge[i]=Watershed.country(p,x,z,climate.temperature().compute(ctx),climate.humidity().compute(ctx)).range();
            sea[i]=p.coast()<=-.22 && ground[i]<=62;
        }
    }
    double sourceScore(int i) { return ground[i]+32*ridge[i]; }
    void solve() {
        int[] visit=new int[n*n],ties=new int[n*n];
        int count=0;
        Arrays.fill(next,-2);
        int[] distance=new int[n*n];
        var queue=new PriorityQueue<Integer>(Comparator.<Integer>comparingInt(i->spill[i])
                .thenComparingInt(i->distance[i]).thenComparingInt(i->i));
        for(int i=0;i<n*n;i++) {
            origin[i]=i;
            area[i]=sea[i]?0:1;
            order[i]=arms[i]=0;
            edge[i]=i%n==0 || i%n==n-1 || i/n==0 || i/n==n-1;
            if(sea[i] || edge[i]) {
                next[i]=-1;
                spill[i]=sea[i]?62:Math.max(63,ground[i]);
                queue.add(i);
            }
        }
        // Priority flood: flats drain back to an earlier cell, including closed depressions.
        while(!queue.isEmpty()) {
            int i=queue.remove();
            visit[count++]=i;
            for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
                int j=i+dz*n+dx;
                if(i%n+dx<0 || i%n+dx>=n || j<0 || j>=n*n || next[j]!=-2) continue;
                next[j]=i;
                spill[j]=Math.max(63,Math.max(ground[j],spill[i]));
                distance[j]=spill[j]>spill[i]?0:distance[i]+1;
                queue.add(j);
            }
        }
        double best=-1;
        mouth=-1;
        for(int k=count-1;k>=0;k--) {
            int i=visit[k];
            if(sea[i]) continue;
            if(area[i]>=CHANNEL) order[i]=Math.max(1,order[i]+(ties[i]>=2?1:0));
            if(next[i]<0) continue;
            double slope=0;
            for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
                int j=i+n*dz+dx;
                double drop=(spill[i]-spill[j])/(dx*dz==0?1:Math.sqrt(2));
                if(drop>slope) { slope=drop; next[i]=j; }
            }
            int j=next[i];
            if(sea[j]) {
                int head=origin[i];
                double score=area[i]*Math.max(1,sourceScore(head)-62)*(edge[i]?.1:1);
                if(area[i]>=CHANNEL && score>best) { best=score; mouth=i; }
                continue;
            }
            area[j]+=area[i];
            // An adjacent outside cell could add upstream area.
            edge[j]|=edge[i] || i%n==1 || i%n==n-2 || i/n==1 || i/n==n-2;
            if(sourceScore(origin[i])>sourceScore(origin[j])) origin[j]=origin[i];
            if(order[i]>0) {
                arms[j]++;
                if(order[i]>order[j]) { order[j]=order[i]; ties[j]=1; }
                else if(order[i]==order[j]) ties[j]++;
            }
        }
    }
    String summary() {
        if(mouth<0) return "調査範囲内に海へ到達する十分な規模の流域がありません。";
        int head=origin[mouth],joins=0,filled=0;
        double length=0;
        for(int i=head;!sea[i];i=next[i]) {
            if(arms[i]>=2) joins++;
            if(spill[i]>ground[i]) filled++;
            length+=Math.hypot(x(next[i])-x(i),z(next[i])-z(i));
        }
        return String.format(Locale.ROOT,"推計 X/Z　%s (%d,%d) 標高%d → 河口 (%d,%d)　%.2f km・%.2f km²・%d次・経路上の合流%d・窪地補正%dセル%s",
                ridge[head]>.25?"山稜":"上流",x(head),z(head),ground[head],x(mouth),z(mouth),
                length/1000,area[mouth]*STEP*STEP/1e6,order[mouth],joins,filled,edge[mouth]?"（範囲外に続く可能性）":"");
    }
}
