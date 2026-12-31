package dev.xpotato.mc.strata;

/** Candidate for new continents only. Never writes water or chooses a channel.
 * A low valley is estimated from pre-uplift height and the climate valley axis.
 * Deep water, coastal transitions, and high ridges remain untouched. */
final class ValleyRelief {
    private ValleyRelief() {}

    static int adjust(int raw,int ground,int sea,double continentalness,double valley) {
        if(raw<=sea+1 || raw>=sea+24 || ground<=raw || continentalness<=-.10) return ground;
        double inland=smooth((continentalness+.10)/.14);
        double low=1-smooth((raw-sea-3)/21.);
        double trough=1-smooth((Math.abs(valley)-.04)/.36);
        return ground-(int)Math.round((ground-raw)*inland*low*trough);
    }

    private static double smooth(double t) {
        t=Math.max(0,Math.min(1,t));
        return t*t*(3-2*t);
    }
    // Look for low pre-existing saddles whose added relief alone pushes them
    // above the cut limit. A connected receiver must already exist. Work on
    // observed water groups and reserve at most two dry samples per crossing.
    record Adjustment(int[] heights,java.util.List<Pass> passes) {}
    static Adjustment saddles(DrainageMesh mesh,DrainagePlan.Result plan,int sea,int[] raw,boolean[] modifiable) {
        var passes=new java.util.ArrayList<Pass>();
        var grades=ChannelProfile.solve(mesh,plan,sea);
        int[] y=new int[mesh.size()];
        var source=new boolean[y.length];
        var target=new boolean[y.length];
        for(int i=0;i<y.length;i++) {
            var s=mesh.at(i).sample();
            y[i]=s.ground();
            if(!s.wet() || mesh.area(i)!=1) continue;
            var c=plan.cells().get(i);
            target[i]=grades.get(i).allowed() && grades.get(i).y()==sea && c.end()==DrainagePlan.End.SEA;
            source[i]=!s.marine() && !grades.get(i).allowed() && (c.lake()>=0 || c.river());
        }
        var seen=new boolean[y.length];
        for(int i=0;i<y.length;i++) if(source[i] && !seen[i]) {
            var group=new java.util.ArrayList<Integer>();
            group.add(i);seen[i]=true;
            Pass best=null;
            for(int k=0;k<group.size();k++) {
                int u=group.get(k);
                for(int v:mesh.neighbours(u)) {
                    if(mesh.route(u,v)!=null) continue;
                    if(source[v] && !seen[v]) {group.add(v);seen[v]=true;}
                    if(!dry(mesh,v,raw,modifiable,sea)) continue;
                    for(int j:mesh.neighbours(v)) {
                        if(target[j]) best=choose(best,u,v,-1,j,y,sea);
                        else if(dry(mesh,j,raw,modifiable,sea))
                            for(int dest:mesh.neighbours(j)) if(target[dest]) best=choose(best,u,v,j,dest,y,sea);
                    }
                }
            }
            if(best!=null && best.cost>0) {
                passes.add(best);
                y[best.a]=Math.min(y[best.a],sea+4);
                if(best.b>=0) y[best.b]=Math.min(y[best.b],sea+4);
            }
        }
        return new Adjustment(y,java.util.List.copyOf(passes));
    }
    record Pass(int from,int a,int b,int to,int cost) {}
    private static Pass choose(Pass best,int from,int a,int b,int to,int[] y,int sea) {
        int cost=Math.max(0,y[a]-sea-4)+(b<0?0:Math.max(0,y[b]-sea-4));
        return best==null || cost<best.cost ? new Pass(from,a,b,to,cost) : best;
    }
    private static boolean dry(DrainageMesh mesh,int i,int[] raw,boolean[] modifiable,int sea) {
        var s=mesh.at(i).sample();
        return mesh.area(i)==1 && !s.wet() && !s.marine() && s.ground()>=sea
                && (s.ground()<=sea+4 || modifiable[i] && raw[i]>sea+1 && raw[i]<=sea+4);
    }
}
