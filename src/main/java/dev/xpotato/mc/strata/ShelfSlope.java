package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.RiverScale.*;

/** One pass over the original cross-section. Never read a partially lowered bed. */
final class ShelfSlope {
    static boolean eligible(Cell centre,Cell neighbour) {
        return centre.form()==Form.WIDE && centre.kind()!=Kind.STREAM &&
                neighbour!=null && neighbour.y()==centre.y() && neighbour.kind()!=Kind.STREAM &&
                (neighbour.form()==Form.WIDE || neighbour.form()==Form.CHANNEL || neighbour.form()==Form.INNER);
    }

    static Set<Pos> plan(AtlasTerrain t) {
        if(!t.curved())return Set.of();
        var arms=new HashSet<Pos>();
        for(var split:t.braid.splits)arms.addAll(split.branch());
        var lower=new HashSet<Pos>();
        sites: for(var p:t.positions()) {
            var c=t.cell(p);
            if(c.form()!=Form.WIDE || c.kind()==Kind.STREAM || arms.contains(p) || t.protectedBed(p))continue;
            int deepest=0;
            for(int i=0;i<4;i++) {
                var q=AtlasTerrain.side(p,i);var b=t.cell(q);
                if(!eligible(c,b) || t.protectedBed(q) || arms.contains(q))continue sites;
                if(b.form()!=Form.WIDE)deepest=Math.max(deepest,t.rawDepth(q,b));
            }
            if(deepest>=4 && deepest-t.rawDepth(p,c)>=3)lower.add(p);
        }
        return lower;
    }
}
