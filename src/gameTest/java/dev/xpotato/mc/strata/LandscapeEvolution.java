package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;

/** Survey-only. Integer sediment volumes in fine-cell layers. Flood levels route
 * runoff across depressions but are never used as new block or lake heights. */
final class LandscapeEvolution {
    enum Mode { BASIN, SILL }
    record Budget(long rain,long discharge,long cut,long deposited,long trapped,long marine,long unresolved) {}
    record Trial(Map<Integer,Sample> edits,Budget budget) {}
    private record Front(int id,int level,int length) {}
    private static final int STEPS=6;
    static Trial simulate(DrainageMesh mesh,int sea,BitSet ocean,int[] uplift,Mode mode) {
        int n=mesh.size();
        int[] y=new int[n],rise=new int[n],raw=new int[n];
        int[][] links=new int[n][];
        boolean[] movable=new boolean[n];
        for(int i=0;i<n;i++) {
            var s=mesh.at(i).sample();
            links[i]=mesh.neighbours(i);
            raw[i]=y[i]=s.ground();
            boolean free=mesh.area(i)==1 && !mesh.edge(i) && !ocean.get(i)
                    && !s.wet() && !s.marine() && !mesh.confirmed(i) && raw[i]>sea+1;
            for(int j:links[i]) if(mesh.area(j)!=1 || ocean.get(j) || mesh.route(i,j)!=null) free=false;
            if(free) {
                rise[i]=Math.clamp(uplift[i],0,raw[i]-sea-1);
                y[i]-=rise[i];
                movable[i]=raw[i]<sea+55;
            }
        }
        long rain=0,out=0,cut=0,deposit=0,trapped=0,export=0,unknown=0;
        for(int tick=1;tick<=STEPS;tick++) {
            var queue=new PriorityQueue<>(Comparator.comparingInt(Front::level)
                    .thenComparingInt(Front::length).thenComparingInt(Front::id));
            int[] level=new int[n],dist=new int[n],next=new int[n],order=new int[n];
            long[] flux=new long[n],load=new long[n];
            boolean[] rim=new boolean[n];
            Arrays.fill(level,Integer.MAX_VALUE);
            Arrays.fill(next,-1);
            for(int i=0;i<n;i++) {
                y[i]+=rise[i]*tick/STEPS-rise[i]*(tick-1)/STEPS;
                flux[i]=(long)mesh.at(i).sample().runoff()*mesh.area(i);
                rain+=flux[i];
                if(ocean.get(i)||mesh.edge(i)) {
                    level[i]=Math.max(sea,y[i]);
                    queue.add(new Front(i,level[i],0));
                }
            }
            int count=0;
            while(!queue.isEmpty()) {
                var f=queue.remove();
                int i=f.id();
                if(f.level()!=level[i] || f.length()!=dist[i]) continue;
                order[count++]=i;
                for(int j:links[i]) {
                    int h=Math.max(level[i],y[j]),d=dist[i]+mesh.length(i,j);
                    if(h<level[j] || (h==level[j] && d<dist[j])) {
                        level[j]=h;
                        dist[j]=d;
                        next[j]=i;
                        queue.add(new Front(j,h,d));
                    }
                }
            }
            if(count!=n) throw new AssertionError("incomplete flood");
            for(int k=n-1;k>=0;k--) {
                int i=order[k],j=next[i];
                if(j<0) {
                    out+=flux[i];
                    if(ocean.get(i)) export+=load[i]; else unknown+=load[i];
                    continue;
                }
                flux[j]+=flux[i];
                if(level[i]>Math.max(sea,y[i]) || mesh.at(i).sample().wet()) {
                    rim[j]=true;
                    trapped+=load[i];
                    continue;
                }
                int drop=level[i]-level[j];
                double power=Math.sqrt(flux[i]/80.0)*drop*64/mesh.length(i,j);
                int capacity=(int)Math.min(24,power);
                if(movable[i] && flux[i]>=40 && (mode==Mode.BASIN || rim[i])) {
                    int amount=(int)Math.min(2,capacity-load[i]);
                    amount=Math.min(amount,Math.min(drop,y[i]-Math.max(sea+1,raw[i]-8)));
                    if(amount>0) {
                        y[i]-=amount;
                        load[i]+=amount;
                        cut+=amount;
                    }
                }
                if(movable[i] && !rim[i] && load[i]>capacity && y[i]+rise[i]-rise[i]*tick/STEPS<raw[i]+2) {
                    y[i]++;
                    load[i]--;
                    deposit++;
                }
                load[j]+=load[i];
            }
        }
        var edits=new TreeMap<Integer,Sample>();
        long delta=0;
        for(int i=0;i<n;i++) if(y[i]!=raw[i]) {
            if(!movable[i] || y[i]<=sea || y[i]<raw[i]-8 || y[i]>raw[i]+2)
                throw new AssertionError("terrain constraint");
            delta+=y[i]-raw[i];
            edits.put(i,new Sample(y[i],mesh.at(i).sample().runoff(),false,false));
        }
        if(rain!=out || cut!=deposit+trapped+export+unknown || delta!=deposit-cut)
            throw new AssertionError("budget");
        return new Trial(Collections.unmodifiableMap(edits),new Budget(rain,out,cut,deposit,trapped,export,unknown));
    }
}
