package dev.xpotato.mc.strata;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import net.minecraft.world.level.biome.Climate;
import static dev.xpotato.mc.strata.Landform.*;

/** Eight-block lattice in valley coordinates. No chunk access. One 1.4 KiB
 * distance field per active worker, held only for its most recent cirque. */
final class CirqueClearance {
    private static final int WIDTH=41,ROWS=33;
    private static final ThreadLocal<CirqueClearance> LOCAL=ThreadLocal.withInitial(CirqueClearance::new);
    private final byte[] distance=new byte[WIDTH*ROWS];
    private WeakReference<Climate.Sampler> owner=new WeakReference<>(null);
    private HangingValley site;

    static double factor(Climate.Sampler sampler,HangingValley h,int u,int v) {
        var c=LOCAL.get();
        if(c.site!=h || c.owner.get()!=sampler) c.prepare(sampler,h);
        int i=((u-160)>>3)*WIDTH+((v+160)>>3);
        double du=(u&7)*.125,dv=(v&7)*.125;
        byte[] d=c.distance;
        double lo=d[i]+dv*(d[i+1]-d[i]);
        double hi=d[i+WIDTH]+dv*(d[i+WIDTH+1]-d[i+WIDTH]);
        return ramp(12,76,lo+du*(hi-lo));
    }

    private void prepare(Climate.Sampler sampler,HangingValley h) {
        Arrays.fill(distance,(byte)80);
        for(int row=0;row<ROWS;row++) for(int col=0;col<WIDTH;col++) {
            int u=160+8*row,v=8*col-160;
            var p=network(Point.sample(sampler,(h.a(u,v)+2)&~3,(h.b(u,v)+2)&~3));
            if(p.coast()>-.23 && Math.abs(p.valley())<.20) {
                var s=shape(p,75,62,true,true);
                if(s.channel() || s.kind()==Kind.BANK) distance[row*WIDTH+col]=0;
            }
        }
        // Two chamfer sweeps, using integer approximations of 8 and sqrt(128).
        for(int step:new int[]{1,-1}) for(int k=0;k<distance.length;k++) {
            int i=step>0?k:distance.length-1-k;
            int col=i%WIDTH,prev=i-step*WIDTH;
            int d=distance[i];
            if(col-step>=0 && col-step<WIDTH) d=Math.min(d,distance[i-step]+8);
            if(prev>=0 && prev<distance.length) {
                d=Math.min(d,distance[prev]+8);
                if(col>0) d=Math.min(d,distance[prev-1]+11);
                if(col+1<WIDTH) d=Math.min(d,distance[prev+1]+11);
            }
            distance[i]=(byte)d;
        }
        owner=new WeakReference<>(sampler);
        site=h;
    }
}
