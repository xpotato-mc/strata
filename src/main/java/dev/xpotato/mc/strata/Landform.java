package dev.xpotato.mc.strata;

import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;

/** A five-by-five lattice is shared by all 256 columns. Coordinates are world aligned. */
final class Landform {
    record Point(double coast,double erosion,double valley) {
        static Point sample(Climate.Sampler sampler,int x,int z) {
            var p=new DensityFunction.SinglePointContext(x,64,z);
            return new Point(sampler.continentalness().compute(p),sampler.erosion().compute(p),
                    sampler.weirdness().compute(p));
        }
        Point mix(Point b,double f) {
            if(f==0) return this;
            if(f==1) return b;
            return new Point(coast+(b.coast-coast)*f,erosion+(b.erosion-erosion)*f,
                    valley+(b.valley-valley)*f);
        }
    }
    enum Kind { BASE, SEA, RIDGE, BANK, RIVER, LAKE, GORGE }
    /** Absolute topmost solid and liquid block heights. A dry column has water==floor. */
    record Shape(Kind kind,int floor,int water) {
        boolean wet() { return water>floor; }
        boolean channel() { return kind==Kind.RIVER || kind==Kind.LAKE || kind==Kind.GORGE; }
    }

    private final Climate.Sampler climate;
    private final int originX,originZ;
    // Only the west and north edges need extra samples. Never request a neighbour chunk.
    private final Point[] fringe=new Point[10];
    private Point outside(boolean west,int i) {
        int index=west?i:5+i;
        if(fringe[index]==null)
            fringe[index]=Point.sample(climate,originX+(west?-4:i*4),originZ+(west?i*4:-4));
        return fringe[index];
    }
    Point border(int x,int z) {
        if(x>=0 && z>=0) return at(x,z);
        if(x<0) {
            int i=z/4;
            return outside(true,i).mix(nodes[i*5],.75)
                    .mix(outside(true,i+1).mix(nodes[(i+1)*5],.75),(z&3)*.25);
        }
        int i=x/4;
        double u=(x&3)*.25;
        return outside(false,i).mix(outside(false,i+1),u).mix(nodes[i].mix(nodes[i+1],u),.75);
    }
    Shape neighbour(int x,int z,int sea) {
        return shape(border(x-originX,z-originZ),sea,sea);
    }
    private final Point[] nodes=new Point[25];
    Landform(Climate.Sampler sampler,int x,int z) {
        climate=sampler;
        originX=x; originZ=z;
        for(int b=0;b<5;b++) for(int a=0;a<5;a++) nodes[a+5*b]=Point.sample(sampler,x+4*a,z+4*b);
    }
    Point at(int x,int z) {
        int a=Math.min(3,x/4),b=Math.min(3,z/4),i=a+5*b;
        double u=(x-4*a)*.25,v=(z-4*b)*.25;
        return nodes[i].mix(nodes[i+1],u).mix(nodes[i+5].mix(nodes[i+6],u),v);
    }
    static Point single(Climate.Sampler sampler,int x,int z) {
        int a=x & ~3,b=z & ~3;
        double u=(x-a)*.25,v=(z-b)*.25;
        Point top=Point.sample(sampler,a,b);
        if(u!=0) top=top.mix(Point.sample(sampler,a+4,b),u);
        if(v==0) return top;
        Point bottom=Point.sample(sampler,a,b+4);
        if(u!=0) bottom=bottom.mix(Point.sample(sampler,a+4,b+4),u);
        return top.mix(bottom,v);
    }
    static double ramp(double a,double b,double t) {
        double v=Math.clamp((t-a)/(b-a),0,1);
        return v*v*(3-2*v);
    }

    static Shape shape(Point p,int ground,int sea) {
        double c=p.coast,e=p.erosion,w=Math.abs(p.valley);
        if(c<-.22 && ground<sea) {
            double deep=ramp(.22,.76,-c);
            int floor=Math.min(ground,sea-4-(int)Math.round(deep*(72+26*ramp(-.55,.65,e))));
            return new Shape(Kind.SEA,Math.max(-48,floor),sea);
        }
        if(c>-.10 && w<.20) {
            Shape river=channel(c,e,w,ground,sea);
            if(river!=null) return river;
        }
        if(c>.02 && e<-.14 && w>.32 && ground>sea+4) {
            double crest=ramp(.02,.34,c)*ramp(.14,.68,-e)
                    *(1-ramp(.02,.34,Math.abs(w-.67)));
            int lift=(int)Math.round(crest*55);
            if(lift>0 && ground<296) {
                int top=Math.min(296,ground+lift);
                return new Shape(Kind.RIDGE,top,top);
            }
        }
        return new Shape(Kind.BASE,ground,ground);
    }
    private static Shape channel(double c,double e,double w,int ground,int sea) {
        double lake=ramp(.30,.61,e)*ramp(.05,.27,c);
        double gorge=ramp(.18,.56,-e)*ramp(.05,.30,c);
        double width=.023+.079*lake-.009*gorge;
        double edge=w-width;
        if(edge>.085) return null;
        // A connected lake core has a single stage. Blend the tributaries into it.
        double rise=34*ramp(.01,.82,c);
        int level=sea+(int)Math.round(rise+(12-rise)*ramp(.05,.55,lake));
        // A resistant sill creates a discrete change of stage in deeply incised valleys.
        if(c>=.38) level+=(int)Math.round(5*gorge);
        if(edge<0) {
            int depth=1+(int)Math.round((2+5*lake)*ramp(0,width*.70,-edge));
            Kind k=lake>.55?Kind.LAKE:gorge>.55?Kind.GORGE:Kind.RIVER;
            return new Shape(k,level-depth,level);
        }
        double bank=level+1+gorge*18*ramp(.003,.045,edge)+4*ramp(0,.06,edge);
        int y=(int)Math.round(bank+(ground-bank)*ramp(.018,.085,edge));
        return new Shape(Kind.BANK,y,Math.max(sea,y));
    }
}
