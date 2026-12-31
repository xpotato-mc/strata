package dev.xpotato.mc.strata;

import java.util.ArrayDeque;
import java.util.List;

/** Longitudinal stationing on the contracted network. Lake crossings have
 * zero length until detailed shore and inlet positions are available. */
final class ReachProfile {
    record Station(long upstream,long remaining,boolean river) {
        boolean lateReach() {
            return river && upstream>=512 && upstream>=remaining;
        }
    }

    static List<Station> measure(DrainagePlan.Result plan,int step) {
        if(step<=0) throw new IllegalArgumentException("grid spacing");
        return measure(plan,(i,j)->step);
    }
    static List<Station> measure(DrainagePlan.Result plan,java.util.function.IntBinaryOperator distance) {
        var cells=plan.cells();
        int n=cells.size();
        var count=new int[n];
        var up=new long[n];
        var down=new long[n];
        var order=new int[n];
        var queue=new ArrayDeque<Integer>();
        for(var c:cells) if(c.next()>=0) count[c.next()]++;
        for(int i=0;i<n;i++) if(count[i]==0) queue.add(i);
        int size=0;
        while(!queue.isEmpty()) {
            int i=queue.remove();
            order[size++]=i;
            var c=cells.get(i);
            int j=c.next();
            if(j<0) continue;
            if(c.river() || c.lake()>=0) up[j]=Math.max(up[j],up[i]+(c.river()?distance.applyAsInt(i,c.next()):0));
            if(--count[j]==0) queue.add(j);
        }
        if(size!=n) throw new IllegalStateException("cycle");
        var stations=new Station[n];
        for(int k=n-1;k>=0;k--) {
            int i=order[k];
            var c=cells.get(i);
            if(c.next()>=0) down[i]=down[c.next()]+(c.river()?distance.applyAsInt(i,c.next()):0);
            stations[i]=new Station(up[i],down[i],c.river());
        }
        return List.of(stations);
    }

    /** All stations along the old loop must pass, not just the shortcut ends.
     * Distances and relief are measured on unmodified terrain in blocks. */
    record Bend(double width,double floodplain,double neck,double arc,double nearestJunction,
                int drop128,int dryGap,boolean levelEnds,boolean protectedReach) {
        boolean canCut(List<Station> loop) {
            return !loop.isEmpty() && loop.stream().allMatch(Station::lateReach)
                    && !protectedReach && levelEnds && width>0 && floodplain>=4*width
                    && neck>0 && neck<=2.5*width && arc>=3*neck
                    && nearestJunction>=3*width && drop128>=0 && drop128<=1 && dryGap>=3;
        }
    }
}
