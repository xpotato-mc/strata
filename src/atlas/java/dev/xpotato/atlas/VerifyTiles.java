package dev.xpotato.atlas;

import java.util.Arrays;
import java.util.Locale;
import static dev.xpotato.atlas.FlowTile.*;

public final class VerifyTiles {
    private static void check(boolean ok) { if(!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        var bowl=new Watershed(21);
        Arrays.fill(bowl.ground,(short)120);
        for(int z=8;z<=12;z++) for(int x=8;x<=12;x++) bowl.ground[z*21+x]=10;
        for(int z=0;z<21;z++) for(int x=0;x<3;x++) bowl.ground[z*21+x]=0;
        for(int x=0;x<8;x++) bowl.ground[10*21+x]=(short)(x*10);
        var local=new LocalFlow(bowl);
        local.route();
        check(bowl.water[220]==70 && bowl.downstream(220)>=0);
        Arrays.fill(bowl.ground,(short)100); local.route();
        for(int i=0;i<441;i++) check(bowl.downstream(i)<0 && bowl.area[i]==1);
        int falls=0,springs=0;
        for(long seed:new long[]{0,42,-731,20261227}) {
            int p=LocalFlow.PAD;
            var ref=new Watershed(2*WIDTH+1+2*p);
            ref.sample(seed,-BLOCKS-p*STEP,-BLOCKS-p*STEP,STEP);
            new LocalFlow(ref).route();
            FlowTile[] tiles=new FlowTile[4];
            for(int t:new int[]{3,0,2,1,1,2,0,3}) {
                int tx=t%2-1,tz=t/2-1;
                var tile=new FlowTile(seed,tx,tz);
                for(int z=0;z<=WIDTH;z++) for(int x=0;x<=WIDTH;x++) {
                    int a=tx*WIDTH+x,b=tz*WIDTH+z;
                    int i=a+WIDTH+p+(b+WIDTH+p)*ref.side;
                    long actual=tile.node(a*STEP,b*STEP);
                    check(actual==pack(ref,i));
                    if(tiles[t]!=null) check(actual==tiles[t].node(a*STEP,b*STEP));
                    else if(x<WIDTH && z<WIDTH) {
                        if((actual>>43&1)!=0) falls++;
                        if((actual>>44&1)!=0) springs++;
                    }
                }
                tiles[t]=tile;
            }
            for(int j=0;j<=BLOCKS;j++) for(int i=0;i<2;i++) {
                int q=j+(i-1)*BLOCKS;
                check(tiles[2*i].surface(0,q)==tiles[2*i+1].surface(0,q));
                check(tiles[i].surface(q,0)==tiles[i+2].surface(q,0));
            }
        }
        check(falls>0 && springs>0);
        System.out.println("PASS tiles, candidates: falls="+falls+" springs="+springs);
        long[] times=new long[24];
        long sum=0;
        for(int i=-6;i<times.length;i++) {
            long t=System.nanoTime();
            var tile=new FlowTile(i,-1,0);
            if(i>=0) times[i]=System.nanoTime()-t;
            sum^=tile.node(0,0);
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT,"tile p50 %.2f ms p95 %.2f ms checksum %x%n",
                (times[11]+times[12])/2e6,times[22]/1e6,sum);
    }
}
