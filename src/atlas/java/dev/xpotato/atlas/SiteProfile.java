package dev.xpotato.atlas;

import java.util.Optional;
import static dev.xpotato.atlas.Watershed.*;

/** Heights are metres above the same sea datum as Relief. No world reads. */
record SiteProfile(double maxGrade,Spring spring) {
    enum Spring { NONE, UNKNOWN, SUPPORTED, UNSUPPORTED }
    record Strata(double head,boolean permeable,boolean sealBelow) {
        Strata { if(!Double.isFinite(head)) throw new IllegalArgumentException("hydraulic head"); }
    }
    @FunctionalInterface interface Geology {
        Optional<Strata> at(int x,double elevation,int z);
        Geology UNKNOWN=(x,y,z)->Optional.empty();
    }
    static SiteProfile inspect(Relief terrain,Geology geology,int x,int z,int d,int flags) {
        double start=terrain.elevation(x,z),grade=0;
        if((flags&LocalFlow.FALL)!=0) {
            double length=Math.hypot(DX[d],DZ[d])*4,previous=start;
            for(int step=4;step<=64;step+=4) {
                double next=terrain.elevation(x+DX[d]*step,z+DZ[d]*step);
                grade=Math.max(grade,(previous-next)/length);
                previous=next;
            }
        }
        Spring status=Spring.NONE;
        if((flags&LocalFlow.SPRING)!=0)
            status=geology.at(x,start,z).map(g->g.permeable && g.sealBelow && g.head>=start
                    ? Spring.SUPPORTED : Spring.UNSUPPORTED).orElse(Spring.UNKNOWN);
        return new SiteProfile(grade,status);
    }
}
