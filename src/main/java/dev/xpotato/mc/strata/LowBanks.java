package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.AtlasTerrain.side;

/** Grade the dry margin from the entire shoreline. Single perpendicular
 * rays leave thin untouched teeth wherever a diagonal changes direction. */
final class LowBanks {
    static void grade(AtlasTerrain t,Map<Pos,Integer> slopes,Map<Pos,Integer> notches) {
        var front=new HashMap<Pos,Integer>();
        int sea=t.plan.sea();
        for(var p:t.positions()) {
            var c=t.cell(p);
            if(c.y()>sea+14 || c.form()==RiverScale.Form.SPRING || c.form()==RiverScale.Form.ROCK_SPRING)continue;
            for(int k=0;k<4;k++) {
                var q=side(p,k);
                if(t.cell(q)==null)front.merge(q,c.y(),Math::max);
            }
        }
        var seen=new HashSet<Pos>();
        for(int d=1;d<=13 && !front.isEmpty();d++){
            var next=new HashMap<Pos,Integer>();
            for(var e:front.entrySet()){
                var p=e.getKey();
                int x=p.x(),z=p.z(),stage=e.getValue();
                if(!seen.add(p)||!t.plan.surface().contains(x,z)||t.protectedBed(p)
                        ||t.oases.banks.containsKey(p)||t.braid.bars.containsKey(p))continue;
                var land=t.column(x,z);
                if(land.river()||land.bed()!=land.top()||land.bed()<stage)continue;
                int h=land.bed();
                double inland=(stage-sea)/14.;
                double rough=RiverNoise.sample(x,z,15,2917);
                double rise=(d-1)*(.28+.32*inland+.10*rough);
                double u=Math.min(1,(d-1)/(12-4*inland+rough));
                double blend=u*u*(3-2*u);
                int cut=(int)Math.round((1-blend)*Math.min(10,h-stage-rise));
                if(cut>0){
                    slopes.put(p,h-cut);
                    notches.remove(p);
                }
                if(u>=1)continue;
                for(int k=0;k<4;k++){
                    var q=side(p,k);
                    if(!seen.contains(q)&&t.cell(q)==null)next.merge(q,stage,Math::max);
                }
            }
            front=next;
        }
    }
}
