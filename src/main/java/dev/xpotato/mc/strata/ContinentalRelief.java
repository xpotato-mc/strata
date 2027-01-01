package dev.xpotato.mc.strata;

import static dev.xpotato.mc.strata.DrainagePlan.Sample;

/** A shared terrain mesh, upstream of block and fluid placement. Water
 * surfaces are never read here. Selected valley diagonals are mesh edges,
 * so opposing mountain vertices cannot create a saddle across them. */
final class ContinentalRelief {
    private final int w,originX,originZ;
    private final double[] h;
    private final boolean[] diagonal;
    ContinentalRelief(int w,Sample[] samples,ValleyNetwork.Result plan) {
        this(w,samples,plan,0,0);
    }
    ContinentalRelief(int w,Sample[] samples,ValleyNetwork.Result plan,int originX,int originZ) {
        this.originX=originX;this.originZ=originZ;
        this.w=w;
        if(samples.length!=w*w) throw new IllegalArgumentException();
        h=new double[samples.length];
        diagonal=new boolean[h.length];
        for(int i=0;i<h.length;i++) {
            var p=plan.points().get(i);
            h[i]=p==null?samples[i].ground():p.floor();
        }
        for(int z=0;z<w-1;z++) for(int x=0;x<w-1;x++) {
            int a=z*w+x,b=a+1,c=a+w,d=c+1;
            boolean ad=linked(plan,a,d),bc=linked(plan,b,c);
            if(ad && bc) throw new IllegalStateException("crossing valleys");
            diagonal[a]=ad || (!bc && Math.abs(h[a]-h[d])<Math.abs(h[b]-h[c]));
        }
    }
    private static boolean linked(ValleyNetwork.Result p,int i,int j) {
        var a=p.points().get(i);var b=p.points().get(j);
        return a!=null && b!=null && (a.next()==j || b.next()==i);
    }
    boolean contains(int x,int z) {x-=originX;z-=originZ;int r=w/2*64;return x>=-r && x<=r && z>=-r && z<=r;}
    int height(int x,int z) {
        x-=originX;z-=originZ;
        int r=w/2*64;
        if(x< -r || z< -r || x>r || z>r) throw new IllegalArgumentException("outside survey");
        int ix=Math.min((x+r)/64,w-2),iz=Math.min((z+r)/64,w-2);
        double u=(x+r-ix*64)/64.0,v=(z+r-iz*64)/64.0;
        int i=iz*w+ix;
        double a=h[i],b=h[i+1],c=h[i+w],d=h[i+w+1];
        double y;
        if(diagonal[i]) y=u>=v?(1-u)*a+(u-v)*b+v*d:(1-v)*a+(v-u)*c+u*d;
        else y=u+v<=1?(1-u-v)*a+u*b+v*c:(1-v)*b+(1-u)*c+(u+v-1)*d;
        return (int)Math.round(y);
    }
}
