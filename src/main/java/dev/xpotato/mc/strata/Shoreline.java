package dev.xpotato.mc.strata;

import java.util.concurrent.ConcurrentHashMap;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Deform the rasterised sea contour after routing. Each substep moves only
 * non-touching simple points. The dependency halo makes tiles independent. */
final class Shoreline {
    private static final int SIZE=32, ROUNDS=8, HALO=ROUNDS+4, W=SIZE+2*HALO;
    private static final int[] RING={1,1+W,W,W-1,-1,-W-1,-W,1-W};
    private static final byte[] EMPTY=new byte[0];
    private final ConcurrentHashMap<Pos,byte[]> tiles=new ConcurrentHashMap<>();
    private final AtlasTerrain t;
    Shoreline(AtlasTerrain terrain){t=terrain;}

    int adjust(int x,int z,int h) {
        int sea=t.plan.sea();
        if(h!=sea && h!=sea-1)return h;
        var tile=new Pos(x&-SIZE,z&-SIZE);
        var delta=tiles.computeIfAbsent(tile,this::build);
        return delta==EMPTY?h:h+delta[(z&(SIZE-1))*SIZE+(x&(SIZE-1))];
    }

    // A single run of each material around the ring and a cardinal neighbour
    // of both colours preserve four-connected paths through the centre.
    static boolean simple(int mask) {
        int sides=mask&85;
        if(sides==0 || sides==85)return false;
        return Integer.bitCount(mask^(((mask<<1)|(mask>>>7))&255))==2;
    }

    private byte[] build(Pos tile) {
        int x0=tile.x()-HALO,z0=tile.z()-HALO,sea=t.plan.sea();
        var surface=t.plan.surface();
        var wet=new boolean[W*W];
        var target=new byte[W*W];
        boolean land=false,water=false;
        for(int j=0;j<W;j++)for(int i=0;i<W;i++) {
            int x=x0+i,z=z0+j,k=j*W+i;
            if(!surface.contains(x,z))continue;
            var col=t.baseColumn(x,z);
            wet[k]=col.bed()<col.top();
            if(wet[k])water=true;else land=true;
            if(col.bed()==sea-1 && wet[k] || col.bed()==sea && !wet[k])target[k]=1;
        }
        if(!land || !water)return EMPTY;
        // Bound each displacement by distance to the original contour. A
        // constant offset must move an entire beach, not grow narrow fingers.
        var distance=new int[W*W];
        for(int k=0;k<distance.length;k++) {
            int d=5;
            if(k>=W)d=wet[k-W]!=wet[k]?1:Math.min(d,distance[k-W]+1);
            if(k%W>0)d=wet[k-1]!=wet[k]?1:Math.min(d,distance[k-1]+1);
            distance[k]=d;
        }
        for(int k=distance.length-1;k>=0;k--) {
            int d=distance[k];
            if(k+W<distance.length)d=wet[k+W]!=wet[k]?1:Math.min(d,distance[k+W]+1);
            if(k%W<W-1)d=wet[k+1]!=wet[k]?1:Math.min(d,distance[k+1]+1);
            distance[k]=d;
        }
        for(int j=4;j<W-4;j++)for(int i=4;i<W-4;i++) {
            int k=j*W+i,x=x0+i,z=z0+j;
            if(target[k]==0)continue;
            target[k]=0;
            if(distance[k]>4)continue;
            double n=RiverNoise.sample(x,z,17,617)+.32*RiverNoise.sample(x,z,7,618);
            if(distance[k]>.5+3.8*(wet[k]?n:-n))continue;
            int h=surface.height(x,z);
            if(h!=(wet[k]?sea-1:sea) || !t.shoreRoom(x,z))continue;
            target[k]=(byte)(wet[k]?1:-1);
        }
        byte[] delta=EMPTY;
        for(int step=0;step<ROUNDS;step++) {
            int margin=step+5;
            int parity=(step&3)^((step&3)>>>1);
            for(int j=margin+((margin^(parity>>1))&1);j<W-margin;j+=2)
                for(int i=margin+((margin^parity)&1);i<W-margin;i+=2) {
                    int k=j*W+i;
                    if(target[k]==0)continue;
                    int mask=0;
                    for(int r=0;r<8;r++)if(wet[k+RING[r]])mask|=1<<r;
                    if(!simple(mask))continue;
                    wet[k]=!wet[k];
                    if(i>=HALO && i<HALO+SIZE && j>=HALO && j<HALO+SIZE) {
                        if(delta==EMPTY)delta=new byte[SIZE*SIZE];
                        delta[(j-HALO)*SIZE+i-HALO]=target[k];
                    }
                    target[k]=0;
                }
        }
        return delta;
    }
}
