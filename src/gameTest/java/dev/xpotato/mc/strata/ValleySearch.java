package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;

/** Coarse candidates only. Stages, not just positions, distinguish search states. */
final class ValleySearch {
    record State(int i,int y) {}
    record Step(State key,int cost,Step next) {}
    static Map<Integer,Step> solve(OutletRepair.Choice choice,int sea) {
        var mesh=choice.mesh();
        var plan=choice.plan();
        var grades=ChannelProfile.solve(mesh,plan,sea);
        var q=new PriorityQueue<>(Comparator.comparingInt(Step::cost)
            .thenComparingInt(v->v.key.i).thenComparingInt(v->v.key.y));
        var best=new HashMap<State,Step>();
        var first=new TreeMap<Integer,Step>();
        for(int i=0;i<mesh.size();i++) {
            var c=plan.cells().get(i);
            var g=grades.get(i);
            if(!g.allowed() || c.end()!=End.SEA || mesh.area(i)!=1) continue;
            var anchor=new Step(new State(i,g.y()),0,null);
            q.add(anchor);
            best.put(anchor.key,anchor);
        }
        while(!q.isEmpty()) {
            var v=q.remove();
            if(best.get(v.key)!=v) continue;
            first.putIfAbsent(v.key.i,v);
            for(int i:mesh.neighbours(v.key.i)) {
                if(mesh.area(i)!=1 || grades.get(i).allowed() || mesh.route(i,v.key.i)!=null) continue;
                var s=mesh.at(i).sample();
                if(s.marine()) continue;
                int cap=s.wet()?sea:s.ground();
                int floor=Math.max(v.key.y,cap-2);
                int hi=Math.min(cap,v.key.y+mesh.length(i,v.key.i)/16);
                for(int y=floor;y<=hi;y++) {
                    var k=new State(i,y);
                    int cost=v.cost+64+12*Math.max(0,s.ground()+2-y)+3*(y-v.key.y);
                    if(best.containsKey(k) && best.get(k).cost<=cost) continue;
                    boolean loop=false;
                    for(Step t=v;t!=null;t=t.next) if(t.key.i==i) {loop=true;break;}
                    if(loop) continue;
                    var candidate=new Step(k,cost,v);
                    best.put(k,candidate);
                    q.add(candidate);
                }
            }
        }
        return first;
    }
}
