package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Dry gravel apron adjoining the bypass channels. Spread only across low,
 * connected ground. Water and existing bank features stop the flood deposit. */
final class GravelFlat {
    final Map<Pos,AtlasTerrain.Column> columns=new HashMap<>();

    GravelFlat(AtlasTerrain t) {
        for(var split:t.braid.splits)spread(t,split);
    }

    private void spread(AtlasTerrain t,Braid.Split split) {
        int stage=split.stage();
        double width=Math.clamp(split.branch().size()/14.0,4.0,9.0);
        var seen=new HashSet<>(split.branch());
        var queue=new ArrayDeque<>(split.branch());
        // Each layer has a fixed distance from the nearest arm cell, independent
        // of hash iteration. Longer and wider channels leave broader deposits.
        for(int d=1;d<=14 && !queue.isEmpty();d++) {
            for(int left=queue.size();left>0;left--) {
                var p=queue.remove();
                for(int k=0;k<4;k++) {
                    var q=AtlasTerrain.side(p,k);
                    if(!seen.add(q) || t.cell(q)!=null || t.braid.bars.containsKey(q)
                            || t.bankRelief.columns.containsKey(q) || t.floodplain.columns.containsKey(q)
                            || t.fans.level(q)!=null || t.fans.material(q)!=null || t.rocks.containsKey(q))continue;
                    int x=q.x(),z=q.z();
                    if(!t.plan.surface().contains(x,z))continue;
                    double edge=width+3.8*RiverNoise.sample(x,z,15,636)+1.6*RiverNoise.sample(x,z,4,637);
                    if(d>Math.max(1,edge))continue;
                    var c=t.column(x,z);
                    int h=c.bed();
                    if(c.river() || h!=c.top() || h<stage || h>stage+3)continue;
                    boolean protectedBank=false;
                    for(int j=0;j<4;j++) {
                        var near=AtlasTerrain.side(q,j);
                        var water=t.cell(near);
                        if(t.floodplain.columns.containsKey(near) ||
                                water!=null && (water.y()!=stage || water.kind()==RiverScale.Kind.STREAM)) {
                            protectedBank=true;break;
                        }
                    }
                    if(protectedBank)continue;
                    // Preserve the outer terrace. The active margin may lose
                    // one layer but never falls below its channel's waterline.
                    int bed=h>stage && d<edge*.76 && (h>=stage+2 || RiverNoise.sample(x,z,7,638)>.2)?h-1:h;
                    var col=new AtlasTerrain.Column(bed,bed,false);
                    columns.merge(q,col,(a,b)->a.bed()>=b.bed()?a:b);
                    queue.add(q);
                }
            }
        }
    }
}
