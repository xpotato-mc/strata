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
    int height(int x,int z) {return (int)Math.round(plane(x,z));}
    // Warp the continuous survey before rounding. At the beach a single
    // rounded step can otherwise trace an entire 64-block triangle edge.
    int coastalHeight(int x,int z,int sea,int base) {
        if(base<sea || base>sea+7 || !contains(x-12,z-12) || !contains(x+12,z+12))return base;
        double u=.8*x+.6*z,v=.8*z-.6*x;
        double dx=9*RiverNoise.sample(u,v,21,8519)+2*RiverNoise.sample(x,z,6,8521);
        double dz=9*RiverNoise.sample(u,v,23,8527)+2*RiverNoise.sample(x,z,7,8529);
        double y=plane(x,z),shifted=plane(x+(int)Math.round(dx),z+(int)Math.round(dz));
        double coast=.68*RiverNoise.sample(u,v,17,8531)+.24*RiverNoise.sample(x,z,6,8533);
        double weight=Math.clamp((sea+7.5-y)/4,0,1);
        double delta=weight*(Math.clamp(shifted-y,-.65,.65)+coast);
        return Math.max(sea,base+Math.clamp((int)Math.round(y+delta)-(int)Math.round(y),-1,1));
    }
    private double plane(int x,int z) {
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
        return y;
    }

    // A separate rendering of the same drainage mesh. Preserve vertices and
    // the sea contour, and do not feed the rounded result back into routing.
    int landHeight(int x,int z,int sea) {return landHeight(x,z,sea,0);}
    int landHeight(int x,int z,int sea,double room) {
        double y=plane(x,z);
        int base=(int)Math.round(y);
        if(base<=sea || !contains(x-16,z-16) || !contains(x+16,z+16))return base;
        int dx=Math.floorMod(x-originX,64),dz=Math.floorMod(z-originZ,64);
        double weight=Math.min(1,Math.hypot(Math.min(dx,64-dx),Math.min(dz,64-dz))/18.);
        if(weight==0)return base;
        // Smooth triangle junctions with an axial stencil. The local gradient
        // turns continuous horizontal displacement into an elevation change.
        double west=plane(x-16,z),east=plane(x+16,z);
        double north=plane(x,z-16),south=plane(x,z+16);
        double mean=(west+east+north+south)*.25;
        double wx=6*RiverNoise.sample(x,z,37,929)+1.9*RiverNoise.sample(x,z,13,930);
        double wz=6*RiverNoise.sample(x,z,37,931)+1.9*RiverNoise.sample(x,z,13,932);
        double change=.72*(mean-y)+(wx*(east-west)+wz*(south-north))/32;
        double limit=1.45*weight*Math.clamp((y-sea-.5)/3,0,1);
        double offset=limit*change/(1.45+Math.abs(change));
        if(room>0) {
            // Horizontal warping alone has no effect on a flat mesh. Distort
            // the broad hills with oblique swales, then soften the foothills.
            double a=.8*x+.6*z,b=.8*z-.6*x;
            double tilt=RiverNoise.sample(a,b,67,1607);
            double hills=6.5*RiverNoise.sample(x+13*tilt,z-9*tilt,91,1609)
                    +3.6*RiverNoise.sample(a,b,36,1613)+1.7*RiverNoise.sample(x,z,16,1619);
            double grade=Math.max(Math.abs(east-west),Math.abs(south-north))/32;
            double inland=Math.clamp((y-sea-.5)/16,0,1);
            offset+=room*weight*inland*Math.clamp(1.3-3*grade,0,1)*hills;
        }
        return Math.max(sea+1,(int)Math.round(y+Math.clamp(offset,-8,8)));
    }
}
