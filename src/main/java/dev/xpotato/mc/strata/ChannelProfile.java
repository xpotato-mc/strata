package dev.xpotato.mc.strata;

import java.util.*;

/** Separate routing elevations from admissible water surfaces. Each path
 * ends at a fixed lake or sea level. Reject infeasible sections upstream
 * rather than placing water above dry terrain or lifting the downstream bed. */
final class ChannelProfile {
    record Surface(int y,boolean allowed) {}
    static List<Surface> solve(DrainageMesh mesh,DrainagePlan.Result plan,int sea) {
        var cells=plan.cells();
        var result=new Surface[cells.size()];
        // An observed surface is not an empty basin. Reject the whole
        // candidate, including its tributaries, if its sill would raise it.
        for(var lake:plan.lakes()) if(lake.stage()!=sea &&
                lake.cells().stream().anyMatch(i->mesh.at(i).sample().wet()))
            for(int i:lake.cells()) result[i]=new Surface(lake.stage(),false);
        var stack=new ArrayDeque<Integer>();
        for(int i=0;i<cells.size();i++) {
            int j=i;
            while(result[j]==null && (cells.get(j).river() ||
                    cells.get(j).lake()>=0 && cells.get(j).next()>=0)) {
                stack.push(j);
                j=cells.get(j).next();
            }
            var c=cells.get(j);
            if(result[j]==null) result[j]=new Surface(c.stage(),c.ocean() || c.lake()>=0);
            while(!stack.isEmpty()) {
                int k=stack.pop();
                var downstream=result[cells.get(k).next()];
                if(cells.get(k).lake()>=0) {
                    int stage=cells.get(k).stage();
                    result[k]=new Surface(stage,downstream.allowed && stage>=downstream.y);
                    continue;
                }
                var sample=mesh.at(k).sample();
                int bank=sample.wet()?sea:sample.ground();
                // Reserve a maximum of four blocks of cutting. No artificial fill.
                int y=Math.max(sample.wet()?sea:bank-4,downstream.y);
                boolean ok=!sample.marine() && downstream.allowed && y<=bank && y<=cells.get(k).stage();
                // A spill elevation alone does not imply excavation. Count
                // only consecutive raised dry samples below a wet outlet.
                if(ok && plan.requireSeaPass() && sample.wet()) {
                    int target=cells.get(k).next();
                    for(int cut=0;cut<3 && target>=0 && cells.get(target).river();cut++) {
                        var p=mesh.at(target).sample();
                        if(p.wet() || p.ground()<=sea) break;
                        if(cut==2) ok=false;
                        target=cells.get(target).next();
                    }
                }
                result[k]=new Surface(y,ok);
            }
        }
        // Raise the lower bounds only as far as all tributaries permit.
        int[] cap=new int[cells.size()],pending=new int[cells.size()];
        var ready=new ArrayDeque<Integer>();
        for(int i=0;i<cells.size();i++) {
            var c=cells.get(i);
            var sample=mesh.at(i).sample();
            cap[i]=Math.min(c.stage(),sample.wet()?sea:sample.ground());
            if(c.river() && result[i].allowed) pending[c.next()]++;
        }
        for(int i=0;i<cells.size();i++) if(pending[i]==0 && cells.get(i).river() && result[i].allowed)
            ready.add(i);
        while(!ready.isEmpty()) {
            int i=ready.remove(),j=cells.get(i).next();
            if(cap[i]<result[i].y) throw new IllegalStateException("infeasible grade");
            result[i]=new Surface(cap[i],true);
            cap[j]=Math.min(cap[j],cap[i]);
            if(--pending[j]==0 && cells.get(j).river()) ready.add(j);
        }
        return List.of(result);
    }
}
