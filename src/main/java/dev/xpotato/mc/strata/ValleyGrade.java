package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.ValleyNetwork.Point;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Longitudinal prototype. A valley uses a shared low-frequency height
 * at each junction. Preserve bounded detail on top of the grade envelope.
 * No edits to loaded terrain. Mouth spans are recorded separately. */
final class ValleyGrade {
    record Station(Pos pos,int level,int base,int terrain,int original,int width,boolean tidal) {}
    record Edge(int from,int to,List<Station> line) {}
    static Pos at(Point a,Point b,int k) {
        return new Pos(a.x()+(b.x()-a.x())*k/64,a.z()+(b.z()-a.z())*k/64);
    }
    static List<Edge> solve(ValleyNetwork.Result plan,int sea,java.util.function.ToIntFunction<Pos> probe,int detail) {
        if(detail<0 || detail>100) throw new IllegalArgumentException();
        var edges=new ArrayList<Edge>();
        for(var entry:plan.points().entrySet()) {
            var a=entry.getValue();
            if(a.next()<0) continue;
            var b=plan.points().get(a.next());
            boolean tidal=b.next()<0;
            var line=new ArrayList<Station>();
            for(int k=0;k<=64;k+=4) {
                var p=at(a,b,k);
                int raw=probe.applyAsInt(p);
                // Interpolate water and bank reserve separately to avoid
                // rounding an interpolated bed below its surface.
                int y=mix(a.stage(),b.stage(),k);
                int spare=mix(a.floor()-a.stage(),tidal?0:b.floor()-b.stage(),k);
                int base=y+spare;
                int width=mix(a.width(),b.width(),k);
                int residual=raw-base;
                int relief=(int)Math.round(residual*detail/100.0);
                int terrain=tidal?raw:base+relief;
                line.add(new Station(p,y,base,terrain,raw,width,tidal));
            }
            edges.add(new Edge(entry.getKey(),a.next(),List.copyOf(line)));
        }
        return List.copyOf(edges);
    }
    private static int mix(int a,int b,int t) {return (a*(64-t)+b*t+32)/64;}
}
