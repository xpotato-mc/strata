package dev.xpotato.mc.strata;

import static dev.xpotato.mc.strata.Landform.*;
import static dev.xpotato.mc.strata.Erosion.Form;

/** Layout 5. All heights depend only on the existing lattice and original ground. */
final class Coasts {
    // Layout 6 adds low wind ridges on the dry part of sandy shores only.
    static Shape profile(Point p,Shape base,int sea,int x,int z,boolean dunes) {
        return profile(p,base,sea,x,z,dunes,false);
    }

    static Shape profile(Point p,Shape base,int sea,int x,int z,boolean dunes,boolean graded) {
        Shape s=apply(p,base,sea,graded);
        if(!dunes || s.form()!=Form.BEACH || s.floor()<=sea || p.erosion()>=.28) return s;
        double band=ramp(.11,.19,-p.coast())*ramp(.40,.30,-p.coast());
        double crest=.5+.5*Math.cos(.22*x+.081*z+2*Math.sin(.046*z)+p.valley()*9);
        double dry=ramp(0,2,s.floor()-sea)*ramp(.28,.08,p.erosion());
        // Fade dunes before the cliff boundary and the inland edge of the beach.
        if(graded) dry*=ramp(-.20,-.06,p.erosion())*ramp(7,4,base.floor()-sea);
        int lift=(int)Math.round(3*band*dry*crest*crest);
        return lift==0?s:shore(s.floor()+lift,Form.BEACH);
    }

    // Inlets and glacial cuts use the legacy beach as their starting height.
    // Only grade untouched dry shores, and never expose a new inlet to a cut.
    static Shape finish(Point p,Shape original,Shape beach,Shape result,int sea,int x,int z) {
        if(beach.kind()!=Kind.SHORE || !beach.equals(result) || original.kind()!=Kind.BASE
                || original.floor()>sea+6) return result;
        Shape next=profile(p,original,sea,x,z,true,true);
        return Region.inlet(p,next,sea).equals(next)?next:result;
    }

    static boolean inShoreBand(Point p) {
        return shoreWeight(-p.coast())>=.08;
    }
    private static double shoreWeight(double offshore) {
        return ramp(.11,.19,offshore)*ramp(.40,.29,offshore);
    }

    static Shape apply(Point p,Shape s,int sea) {
        return apply(p,s,sea,false);
    }

    private static Shape apply(Point p,Shape s,int sea,boolean graded) {
        double offshore=-p.coast();
        if(s.kind()==Kind.SEA) {
            // A gently deepening shelf merges into the deeper of the two profiles.
            // Never fill a shipping channel or truncate a submarine ridge.
            if(offshore<.48) {
                int shelf=sea-4-(int)Math.round(11*ramp(.22,.30,offshore)+7*ramp(.30,.45,offshore));
                if(shelf<s.floor()) return new Shape(Kind.SEA,shelf,sea,Form.SHELF);
            }
            if(offshore>.46 && p.erosion()>.14 && p.erosion()<.38) {
                double cut=ramp(.46,.64,offshore)*ramp(.12,.014,Math.abs(p.erosion()-.26));
                int bed=Math.max(-48,s.floor()-(int)Math.round(24*cut));
                if(bed<s.floor()) return new Shape(Kind.SEA,bed,sea,Form.TRENCH);
            }
            return s;
        }
        // Leave river mouths, lakes, relief belts and submerged vanilla columns alone.
        if(s.kind()!=Kind.BASE || offshore<.11 || offshore>.40) return s;
        int h=s.floor()-sea;
        if(h<0 || h>36) return s;
        double coast=shoreWeight(offshore);
        if(coast<.08) return s;
        if(p.erosion()<-.20 && h>=3) {
            double lift=coast*ramp(.20,.55,-p.erosion())*ramp(2,9,h)*ramp(36,22,h);
            int top=s.floor()+(int)Math.round(9*lift);
            return shore(top,Form.CLIFF);
        }
        if(h>6) return s;
        double flat=coast*ramp(7,3,h);
        if(graded) {
            // Blend the unrounded cuts. The old flat branch reset the cut to zero at .28.
            double beach=Math.max(0,h-1)*.62*ramp(-.20,-.06,p.erosion());
            double mud=ramp(.28,.52,p.erosion());
            int top=s.floor()-(int)Math.round(flat*(beach+(h-beach)*mud));
            return shore(top,mud>0 && top<=sea+1?Form.FLAT:Form.BEACH);
        }
        if(p.erosion()>.28) {
            int top=s.floor()-(int)Math.round(h*flat*ramp(.28,.52,p.erosion()));
            return shore(top,top<=sea+1?Form.FLAT:Form.BEACH);
        }
        return shore(s.floor()-(int)Math.round(Math.max(0,h-1)*flat*.62),Form.BEACH);
    }

    private static Shape shore(int y,Form form) {
        return new Shape(Kind.SHORE,y,y,form);
    }
}
