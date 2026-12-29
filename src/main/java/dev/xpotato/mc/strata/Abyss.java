package dev.xpotato.mc.strata;

import static dev.xpotato.mc.strata.Landform.*;

// Layout 23. Use the same interpolated climate samples in surface generation and height queries.
final class Abyss {
    static Shape shape(Point p,Shape base,int sea,int x,int z) {
        if(base.kind()!=Kind.SEA || p.coast()>=-.42 || base.form()==Erosion.Form.TRENCH) return base;
        double ridge=oceanRidge(p);
        if(ridge>=.38) return base;
        double weight=ramp(.42,.58,-p.coast())*ramp(.38,.10,ridge)
                *ramp(.12,.18,Math.abs(p.erosion()-.26));
        // Cross the continental slope along a valley, fading before the abyssal plain.
        double line=Math.abs(p.valley()+.08*p.erosion());
        double cut=ramp(.10,.012,line)*ramp(.86,.67,-p.coast());
        if(cut>0) {
            int bed=Math.max(-48,base.floor()-(int)Math.round(27*weight*cut));
            return bed<base.floor()?new Shape(Kind.SEA,bed,sea,Erosion.Form.SUBMARINE_CANYON):base;
        }
        if(p.coast()>-.55 || base.floor()>=sea-30) return base;
        // Each elliptical footprint ends well inside its cell, including at negative coordinates.
        int a=x>>8,b=z>>8;
        int bits=a*0x1f1f1f1f ^ b*0x6ac690c5;
        bits=(bits^(bits>>>16))*0x7feb352d;
        bits^=bits>>>15;
        double u=((x&255)-96-(bits&63))/(56.+((bits>>>12)&31));
        double v=((z&255)-96-((bits>>>6)&63))/(48.+((bits>>>17)&31));
        double r=u*u+v*v;
        if(r>=1) return base;
        double cone=ramp(1,.015,r)*ramp(.55,.74,-p.coast())*ramp(.10,.18,line);
        int rise=(int)Math.round((24+((bits>>>22)&15))*weight*cone);
        int top=Math.min(sea-30,base.floor()+rise);
        return top>base.floor()?new Shape(Kind.SEA,top,sea,Erosion.Form.SEAMOUNT):base;
    }
}
