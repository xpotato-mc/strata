package dev.xpotato.atlas;

import java.util.Arrays;

/** Bounded priority flood, then reverse accumulation. Height units are decimetres. */
public final class Watershed {
    static final int MAX=1024+2*LocalFlow.PAD, TOP=2460;
    static final int[] DX={1,1,0,-1,-1,-1,0,1}, DZ={0,1,1,1,0,-1,-1,-1};
    final int side;
    final short[] ground,water;
    final byte[] direction;
    // before accumulation this array is an intrusive FIFO link, then a count of contributing cells
    final int[] area;
    final int[] order;
    private final int[] first=new int[TOP+1],last=new int[TOP+1];

    Watershed(int n) {
        if(n<3 || n>MAX) throw new IllegalArgumentException("grid size");
        side=n;
        ground=new short[n*n]; water=new short[n*n]; direction=new byte[n*n];
        area=new int[n*n]; order=new int[n*n];
    }
    long arrayBytes() { return 13L*ground.length+8L*first.length; }

    void sample(long seed,int x0,int z0,int step) {
        var terrain=new Relief(seed);
        for(int z=0,i=0;z<side;z++) {
            if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            for(int x=0;x<side;x++,i++)
                ground[i]=(short)Math.round(terrain.elevation(x0+x*step,z0+z*step)*10);
        }
    }
    private void offer(int i,int level,int dir) {
        direction[i]=(byte)dir;
        water[i]=(short)level;
        area[i]=-1;
        if(first[level]==-1) first[level]=i;
        else area[last[level]]=i;
        last[level]=i;
    }
    int downstream(int i) {
        int d=direction[i];
        return d<0 ? -1 : i+DX[d]+side*DZ[d];
    }
    boolean sea(int i) { return ground[i]<=0 && water[i]==0; }

    void route() {
        Arrays.fill(first,-1);
        Arrays.fill(direction,(byte)-2);
        int n=side,count=0;
        // Open survey edges. A below-sea-level depression behind a sill is an inland lake.
        for(int i=0;i<n;i++) {
            int j=i+n*(n-1);
            offer(i,Math.max(0,ground[i]),-1);
            offer(j,Math.max(0,ground[j]),-1);
            if(i==0 || i==n-1) continue;
            offer(i*n,Math.max(0,ground[i*n]),-1);
            offer(i*n+n-1,Math.max(0,ground[i*n+n-1]),-1);
        }
        for(int h=0;h<=TOP;h++) while(first[h]>=0) {
            int i=first[h],x=i%n,z=i/n;
            first[h]=area[i];
            order[count++]=i;
            double best=0;
            for(int d=0;d<8;d++) {
                int a=x+DX[d],b=z+DZ[d];
                if(a<0 || a>=n || b<0 || b>=n) continue;
                int j=a+b*n;
                if(direction[j]==-2) offer(j,Math.max(h,ground[j]),d^4);
                // On flats retain the earlier flood parent. A lower level always drains first.
                double slope=(h-water[j])*((d&1)==0 ? 1 : .7071067811865476);
                if(direction[i]>=0 && slope>best) { best=slope; direction[i]=(byte)d; }
            }
            if(sea(i)) direction[i]=-1;
        }
        if(count!=order.length) throw new AssertionError("incomplete flood");
        Arrays.fill(area,1);
        for(int k=count-1;k>=0;k--) {
            int i=order[k],j=downstream(i);
            if(j>=0) area[j]+=area[i];
        }
    }
}
