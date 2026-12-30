package dev.xpotato.mc.strata;

import static dev.xpotato.mc.strata.Landform.*;
import static dev.xpotato.mc.strata.Erosion.Form;

/** Layout 29. Vary the banks around the routed channel, never its bed or current. */
final class Alluvium {
    static Shape bank(Point p,Shape s,int sea,int x,int z,Point raw) {
        double c=p.coast(),e=p.erosion();
        if(s.wet() || c<=-.20 || e>=.40) return s;
        double lake=ramp(.30,.61,e)*ramp(.05,.27,c);
        double gorge=ramp(.18,.56,-e)*ramp(.05,.30,c);
        double edge=Math.abs(p.valley())-(.023+.079*lake-.009*gorge);
        if(edge<0 || edge>=.079) return s;
        int stage=shape(new Point(c,e,0),sea,sea,true,true).water();
        if(s.floor()<stage) return s;
        // A coherent lateral bias alternates the exposed and sheltered shores.
        // Signed distance changes sides across both the trunk and its branches.
        double bend=.65*Math.sin(.039*x+.026*z+8*c)+.35*Math.sin(.017*x-.053*z+4*e);
        double outer=bend*Math.signum(p.valley());
        if(gorge>.25) {
            if(edge<.009 && outer<-.18) return dry(s.floor(),Form.GRAVEL_BAR);
            double cut=gorge*ramp(.25,.85,outer)*ramp(.004,.024,edge)*ramp(.065,.027,edge);
            int y=Math.max(stage+1,s.floor()-(int)Math.round(4*cut));
            return y<s.floor()?dry(y,Form.WALL):s;
        }

        double flat=ramp(-.27,.04,e)*ramp(.40,.29,e)*ramp(-.20,-.11,c)*ramp(.25,.05,gorge);
        if(flat<=0) return s;
        double delta=ramp(.04,-.09,c);
        // The saddle between two arms is close to both raw axes. Restrict
        // confluence deposits to the strip between them, away from other banks.
        double offset=.092*ramp(.04,-.12,c)+.135*ramp(.14,.36,c)*ramp(-.18,.15,e);
        double w=Math.abs(raw.valley());
        boolean between=(c<.04 || raw.valley()>0) && w<offset && w>.023 && offset-w>.016;
        double join=between?ramp(.135,.070,offset):0;
        double span=.037+.019*delta+.013*join-.014*outer;
        double strength=flat*ramp(.079,Math.min(.070,span),edge);
        if(strength<=0) return s;
        // On tidal reaches the side arm rejoins the main channel as the
        // crest of the bend passes. It is slack water, without a second push.
        if(stage==sea && flat>.4) {
            double loop=ramp(.10,.90,outer);
            double centre=(.032+.008*delta)*loop-.004;
            double width=(.009+.004*delta)*flat*ramp(.07,.015,c);
            if(Math.abs(edge-centre)<width)
                return new Shape(Kind.BANK,sea-(loop>.75?2:1),sea,Form.BRAID);
        }
        double bar=.008+.012*delta+.009*join+.008*Math.max(0,-outer);
        int target=stage+(edge<bar?0:1)+(int)Math.round(2*ramp(bar,.067,edge));
        int y=s.floor()-(int)Math.round(Math.max(0,s.floor()-target)*strength);
        if(edge<bar && strength>.55) {
            if(delta>.5 && between && edge>.008) return dry(y,Form.SILT);
            return dry(y,e<.02 && c>.08?Form.GRAVEL_BAR:Form.BAR);
        }
        return y<s.floor()?dry(y,Form.TERRACE):s;
    }
    private static Shape dry(int y,Form form) { return new Shape(Kind.BANK,y,y,form); }
}
