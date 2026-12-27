package dev.xpotato.atlas;

import java.util.Arrays;
import static dev.xpotato.atlas.Watershed.*;

/** Finite dependency radius on a world-aligned 64 m grid. One workspace per worker. */
final class LocalFlow {
    static final int BASIN=48, FLAT=48, CAP=64;
    // Component proof + downhill neighbour + flat BFS + upstream chain + feature neighbours.
    static final int PAD=BASIN+1+FLAT+CAP+2;
    private final Watershed w;
    private final int n;
    private final int[] links, size, buckets=new int[TOP+1];

    LocalFlow(Watershed w) {
        this.w=w;
        n=w.side;
        links=w.order;
        size=new int[n*n];
    }

    // Only unresolved components need a label. Each contains fewer than BASIN cells.
    // A resolved neighbour alone certifies that the threshold has been reached.
    private void join(int a,int b,int level) {
        if(a==b || b==-2) return;
        if(a==-1 || (b>=0 && size[a]>size[b])) { int t=a; a=b; b=t; }
        int tail=a;
        for(int k=a;k>=0;k=links[k]) {
            w.area[k]=b;
            if(b<0) w.water[k]=(short)level;
            tail=k;
        }
        if(b<0) return;
        links[tail]=links[b];
        links[b]=a;
        size[b]+=size[a];
        if(size[b]>=BASIN) join(b,-1,level);
    }

    private void fill() {
        Arrays.fill(buckets,-1);
        Arrays.fill(w.area,-2);
        for(int i=0;i<n*n;i++) {
            int h=Math.max(0,w.ground[i]);
            links[i]=buckets[h]; buckets[h]=i;
        }
        for(int h=0;h<=TOP;h++) while(buckets[h]>=0) {
            int i=buckets[h],x=i%n,z=i/n;
            buckets[h]=links[i];
            links[i]=-1; w.area[i]=i; size[i]=1;
            for(int d=0;d<8;d++) {
                int a=x+DX[d],b=z+DZ[d];
                if(a>=0 && a<n && b>=0 && b<n) join(w.area[i],w.area[a+n*b],h);
            }
        }
    }

    void route() {
        if(n*n<BASIN) throw new IllegalArgumentException("grid too small");
        fill();
        int end=0;
        Arrays.fill(w.direction,(byte)-1);
        for(int i=0;i<n*n;i++) {
            if(w.sea(i)) continue;
            int x=i%n,z=i/n;
            double best=0;
            for(int d=0;d<8;d++) {
                int a=x+DX[d],b=z+DZ[d];
                if(a<0 || a>=n || b<0 || b>=n) continue;
                double slope=(w.water[i]-w.water[a+b*n])*((d&1)==0 ? 1 : .7071067811865476);
                if(slope>best) { best=slope; w.direction[i]=(byte)d; }
            }
            if(best>0) links[end++]=i;
        }
        // Equal-distance ties follow global (z,x) seed order, then fixed compass order.
        int start=0;
        for(int step=0;step<FLAT && start<end;step++) {
            int stop=end;
            while(start<stop) {
                int i=links[start++],x=i%n,z=i/n;
                for(int d=0;d<8;d++) {
                    int a=x+DX[d],b=z+DZ[d];
                    if(a<0 || a>=n || b<0 || b>=n) continue;
                    int j=a+b*n;
                    if(w.direction[j]<0 && w.water[j]==w.water[i]) {
                        w.direction[j]=(byte)(d^4);
                        links[end++]=j;
                    }
                }
            }
        }
        // Count in topological order. Saturation is monotone across tile boundaries.
        Arrays.fill(size,0);
        Arrays.fill(w.area,1);
        for(int i=0;i<n*n;i++) {
            int j=w.downstream(i);
            if(j>=0) size[j]++;
        }
        end=0;
        for(int i=0;i<n*n;i++) if(size[i]==0) links[end++]=i;
        for(int p=0;p<end;p++) {
            int i=links[p],j=w.downstream(i);
            if(j<0) continue;
            w.area[j]=Math.min(CAP,w.area[j]+w.area[i]);
            if(--size[j]==0) links[end++]=j;
        }
        if(end!=n*n) throw new AssertionError("cycle");
    }

    static final int FALL=1, SPRING=2;
    // Only evaluate in the interior. Flags are survey hints, not placed blocks.
    static int features(Watershed w,int i) {
        if(w.area[i]<CAP || w.water[i]!=w.ground[i] || w.sea(i)) return 0;
        int j=w.downstream(i);
        if(j<0) return 0;
        int flags=w.water[i]-w.water[j]>=60 ? FALL : 0;
        if(w.ground[i]<100) return flags;
        int rise=0;
        for(int d=0;d<8;d++) {
            int k=i+DX[d]+DZ[d]*w.side;
            if(w.downstream(k)==i && (w.area[k]>=CAP || w.water[k]>w.ground[k]+5)) return flags;
            rise=Math.max(rise,w.ground[k]-w.ground[i]);
        }
        return rise>=30 ? flags|SPRING : flags;
    }
}
