package dev.xpotato.mc.strata;

import static dev.xpotato.mc.strata.Landform.*;
import static dev.xpotato.mc.strata.Erosion.Form;

/** Layout 5. All heights depend only on the existing lattice and original ground. */
final class Coasts {
    static Shape apply(Point p,Shape s,int sea) {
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
        double coast=ramp(.11,.19,offshore)*ramp(.40,.29,offshore);
        if(coast<.08) return s;
        if(p.erosion()<-.20 && h>=3) {
            double lift=coast*ramp(.20,.55,-p.erosion())*ramp(2,9,h)*ramp(36,22,h);
            int top=s.floor()+(int)Math.round(9*lift);
            return shore(top,Form.CLIFF);
        }
        if(h>6) return s;
        double flat=coast*ramp(7,3,h);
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
