package dev.xpotato.mc.strata;

import java.util.*;

/** Pure, bounded catchment solver. Row-major samples. No chunk loads or block writes.
 * A dry survey edge is unresolved, never an estuary. Heights are top block Y.
 */
final class DrainagePlan {
    enum End { SEA, CLOSED, UNKNOWN }
    enum Type { SOURCE, THROUGH, TERMINAL, ISOLATED }
    record Lake(int id,int stage,int sill,int outlet,List<Integer> cells,List<Integer> inlets,Type type) {}
    record Cell(int ground,int stage,int next,int basin,End end,int runoff,int lake,boolean river,boolean ocean) {}
    record Result(List<Cell> cells,List<Lake> lakes,boolean requireSeaPass) {
        Result(List<Cell> cells,List<Lake> lakes) { this(cells,lakes,false); }
    }
    record Sample(int ground,int runoff,boolean wet,boolean marine) {}
    private record Entry(int i,int level,int distance) {}
    private final int w,sea,n,minPool;
    private final DrainageMesh mesh;
    private final boolean continental;
    private final int[][] links;
    static Result solve(DrainageMesh mesh,int sea,int threshold,int loss,int minPool) {
        if(threshold<1 || loss<1 || minPool<2) throw new IllegalArgumentException("invalid budget");
        Sample[] samples=new Sample[mesh.size()];
        for(int i=0;i<samples.length;i++) samples[i]=mesh.at(i).sample();
        return new DrainagePlan(0,sea,samples,mesh,minPool,false).run(threshold,loss,false);
    }
    static Result continents(DrainageMesh mesh,int sea) {
        return continents(mesh,sea,true);
    }
    static Result continents(DrainageMesh mesh,int sea,boolean repair) {
        Sample[] samples=new Sample[mesh.size()];
        for(int i=0;i<samples.length;i++) samples[i]=mesh.at(i).sample();
        return new DrainagePlan(0,sea,samples,mesh,6,true).run(240,18,repair);
    }
    // Compare complete graphs. Splicing two plans at cell boundaries can
    // create new sinks, reversed tributaries or double-counted runoff.
    private record Quality(int accepted,int held,List<ChannelProfile.Surface> grades) {}
    private static Quality quality(DrainageMesh mesh,int sea,Result r) {
        var grades=ChannelProfile.solve(mesh,r,sea);
        int accepted=0,held=0;
        for(int i=0;i<mesh.size();i++) if(mesh.area(i)==1 && r.cells.get(i).river) {
            if(grades.get(i).allowed()) accepted++;
            else held++;
        }
        return new Quality(accepted,held,grades);
    }
    private boolean integrated;
    static Result integrated(DrainageMesh mesh,int sea) {
        return integrated(mesh,sea,false);
    }
    static Result integrated(DrainageMesh mesh,int sea,boolean redirect) {
        var initial=continents(mesh,sea);
        var base=new Result(initial.cells,initial.lakes,true);
        var before=quality(mesh,sea,base);
        if(before.held==0) return base;
        Sample[] samples=new Sample[mesh.size()];
        for(int i=0;i<samples.length;i++) samples[i]=mesh.at(i).sample();
        var plan=new DrainagePlan(0,sea,samples,mesh,6,true);
        plan.integrated=true;
        var candidate=plan.run(240,18,true);
        var after=quality(mesh,sea,candidate);
        boolean tidal=after.accepted>=before.accepted && after.held<before.held;
        var chosen=tidal?candidate:base;
        var score=tidal?after:before;
        if(score.held==0) return chosen;
        var blocked=new BitSet(mesh.size());
        var open=new BitSet(mesh.size());
        for(int i=0;i<mesh.size();i++) {
            var c=chosen.cells.get(i);
            if(mesh.area(i)!=1 || !c.river || c.end!=End.SEA) continue;
            if(score.grades.get(i).allowed()) open.set(c.basin);
            else if(!samples[i].wet && !samples[i].marine) blocked.set(c.basin);
        }
        if(!redirect && !blocked.intersects(open)) return chosen;
        var alt=new DrainagePlan(0,sea,samples,mesh,6,true);
        alt.integrated=tidal;
        alt.reference=chosen;
        alt.divert=redirect;
        alt.referenceGrades=score.grades;
        var alternative=alt.run(240,18,true);
        if(redirect) return alternative;
        if(alternative==chosen) return chosen;
        var revised=quality(mesh,sea,alternative);
        if(revised.accepted<=score.accepted || revised.held>=score.held) return chosen;
        var prior=score.grades;
        var proposed=revised.grades;
        for(int i=0;i<mesh.size();i++) {
            var a=chosen.cells.get(i);
            var b=alternative.cells.get(i);
            if(a.end!=b.end || a.basin!=b.basin) return chosen;
            if(a.river && prior.get(i).allowed() && (!b.river || !proposed.get(i).allowed())) return chosen;
        }
        return alternative;
    }
    private int bank(int i) {
        return continental && terrain[i].wet ? sea : terrain[i].ground;
    }
    private int area(int i) { return mesh==null?1:mesh.area(i); }
    private final Sample[] terrain;
    private final int[] next,level,root,flux,basin;
    private final boolean[] ocean;
    private final End[] end;
    private final Map<Integer,List<Integer>> pools=new LinkedHashMap<>();

    static Result solve(int width,int height,int sea,Sample[] input,int threshold,int loss) {
        if(width<3 || height<3 || Math.multiplyExact(width,height)!=input.length || threshold<=0 || loss<=0)
            throw new IllegalArgumentException("grid or water budget");
        return new DrainagePlan(width,sea,input,null,2,false).run(threshold,loss,false);
    }
    private DrainagePlan(int w,int sea,Sample[] terrain,DrainageMesh mesh,int minPool,boolean continental) {
        this.continental=continental;
        this.w=w; this.mesh=mesh; this.minPool=minPool; this.sea=sea; this.terrain=terrain;
        n=terrain.length;
        links=new int[n][];
        if(mesh!=null) for(int i=0;i<n;i++) links[i]=mesh.neighbours(i);
        next=new int[n]; level=new int[n]; root=new int[n]; flux=new int[n];
        basin=new int[n]; end=new End[n]; ocean=new boolean[n];
        Arrays.fill(next,-1);
        for(int i=0;i<n;i++) {
            if(terrain[i].runoff<0) throw new IllegalArgumentException("negative runoff");
            root[i]=i;
        }
    }
    private boolean edge(int i) { return mesh!=null?mesh.edge(i):i<w || i>=n-w || i%w==0 || i%w==w-1; }
    private int[] neighbours(int i) {
        if(mesh!=null) return links[i];
        return new int[]{i%w==0?-1:i-1,i%w==w-1?-1:i+1,i<w?-1:i-w,i>=n-w?-1:i+w};
    }
    private void findSea() {
        // A coarse outer ring can miss a strait. Accept an interior sea only
        // with a deep, contiguous marine core in the fine samples.
        var seen=new boolean[n];
        for(int i=0;i<n;i++) if(terrain[i].wet && (!continental || terrain[i].marine) && !seen[i]) {
            var group=new ArrayList<Integer>();
            group.add(i); seen[i]=true;
            boolean marine=false,boundary=false,deep=false;
            for(int k=0;k<group.size();k++) {
                int u=group.get(k);
                marine|=terrain[u].marine;
                boundary|=edge(u) || continental && mesh.confirmed(u);
                if(mesh!=null && area(u)==1 && terrain[u].marine && terrain[u].ground<=sea-12) {
                    int count=0;
                    for(int v:links[u]) if(area(v)==1 && terrain[v].wet && terrain[v].marine
                            && terrain[v].ground<=sea-8) count++;
                    deep |= count==4;
                }
                for(int v:neighbours(u)) if(v>=0 && !seen[v] && terrain[v].wet && (!continental || terrain[v].marine)) {
                    group.add(v); seen[v]=true;
                }
            }
            if(marine && (boundary || deep)) for(int u:group) ocean[u]=true;
        }
    }
    // Follow sampled tidal connections across climate boundaries. Preserve
    // freshwater channels. A cut through a saddle never confirms an ocean.
    private void tidalConnections() {
        var q=new ArrayDeque<Integer>();
        var reached=ocean.clone();
        for(int i=0;i<n;i++) if(ocean[i]) q.add(i);
        while(!q.isEmpty()) {
            int u=q.remove();
            if(area(u)>16) continue; // Exclude the 1024-block ring.
            for(int v:links[u]) if(!reached[v] && terrain[v].wet && area(v)<=16 && mesh.route(u,v)==null) {
                reached[v]=true;
                ocean[v]=terrain[v].marine;
                q.add(v);
            }
        }
    }

    // A shallow saddle between existing sea-level waters may be cut, but
    // never raise the water behind it. Only retain paths serving real water.
    private boolean[] lowPasses() {
        var keep=new boolean[n];
        if(!continental) return keep;
        if(integrated) tidalConnections();
        var dryRun=new int[n];
        var cost=new int[n];
        Arrays.fill(cost,Integer.MAX_VALUE);
        var parent=new int[n];
        var q=new PriorityQueue<>(Comparator.comparingInt(Entry::distance).thenComparingInt(Entry::i));
        for(int i=0;i<n;i++) if(ocean[i]) {
            cost[i]=0;
            keep[i]=true;
            q.add(new Entry(i,sea,0));
        }
        while(!q.isEmpty()) {
            var e=q.remove();
            int i=e.i;
            if(cost[i]!=e.distance) continue;
            for(int v:links[i]) {
                if(edge(v) || bank(v)<sea || bank(v)>sea+4) continue;
                if(area(v)!=1 || area(i)!=1) continue;
                int run=terrain[v].wet?0:dryRun[i]+1;
                if(integrated && run>2) continue;
                var route=mesh.route(i,v);
                int c=cost[i]+(route==null?1:(route.path().size()+62)/64)+8*(bank(v)-sea);
                if(c>=cost[v]) continue;
                dryRun[v]=run;
                cost[v]=c; parent[v]=i;
                q.add(new Entry(v,sea,c));
            }
        }
        // Cut only short barriers. A high plateau must not become a canal.
        for(int i=0;i<n;i++) if(terrain[i].wet && cost[i]<Integer.MAX_VALUE) {
            int dry=0,j=i;
            while(!keep[j]) {
                dry=terrain[j].wet?0:dry+1;
                if(dry>2) break;
                j=parent[j];
            }
            if(!keep[j]) continue;
            for(j=i;!keep[j];j=parent[j]) {
                keep[j]=true;
                next[j]=parent[j];
            }
        }
        return keep;
    }

    private void flood() {
        var queue=new PriorityQueue<>(Comparator.comparingInt(Entry::level)
                .thenComparingInt(Entry::distance).thenComparingInt(Entry::i));
        var seen=new boolean[n];
        var passes=lowPasses();
        for(int i=0;i<n;i++) if(ocean[i] || edge(i) || passes[i]) {
            level[i]=ocean[i] || passes[i]?sea:bank(i);
            queue.add(new Entry(i,level[i],0)); seen[i]=true;
        }
        var order=new ArrayList<Integer>();
        while(!queue.isEmpty()) {
            var e=queue.remove();
            int u=e.i;
            if(!ocean[u] && bank(u)<level[u]) order.add(u);
            for(int v:neighbours(u)) if(v>=0 && !seen[v]) {
                seen[v]=true;
                next[v]=u;
                level[v]=Math.max(level[u],bank(v));
                queue.add(new Entry(v,level[v],level[v]==level[u]?e.distance+(mesh==null?1:mesh.length(u,v)):0));
            }
        }
        // Contract only connected inundated cells at the same spill elevation.
        // The earliest popped member drains to an earlier node outside the pool.
        boolean[] grouped=new boolean[n];
        for(int u:order) if(!grouped[u]) {
            var cells=new ArrayList<Integer>();
            cells.add(u); pools.put(u,cells); grouped[u]=true;
            for(int k=0;k<cells.size();k++) {
                for(int v:neighbours(cells.get(k))) if(v>=0 && !ocean[v] && !grouped[v]
                        && level[v]==level[u] && bank(v)<level[u]) {
                    root[v]=u; cells.add(v); grouped[v]=true;
                }
            }
            // Single samples and one-block hollows carry routing information
            // only. Their unmodified elevations remain available for refinement.
            if(cells.size()<2 || cells.stream().noneMatch(j->bank(j)<=level[u]-2)) {
                pools.remove(u);
                for(int j:cells) root[j]=j;
            }
        }
    }

    // The flood uses spill heights, which can bridge a dry depression. Repair
    // only infeasible paths, before runoff is counted. A receiver is fixed
    // before accepting any upstream link, and every lake retains its outlet.
    private void bypass() {
        int[] outlet=new int[n],low=new int[n];
        Arrays.fill(outlet,-1);
        Arrays.fill(low,Integer.MAX_VALUE);
        var stack=new ArrayDeque<Integer>();
        var queue=new PriorityQueue<>(Comparator.comparingInt(Entry::level)
                .thenComparingInt(Entry::distance).thenComparingInt(Entry::i));
        for(int i=0;i<n;i++) if(next[i]<0 || pools.containsKey(root[i])) {
            outlet[i]=root[i];
            if(ocean[i] || pools.containsKey(root[i])) low[i]=level[i];
        }
        for(int i=0;i<n;i++) {
            int j=i;
            while(outlet[j]<0) {
                stack.push(j);
                j=next[j];
            }
            while(!stack.isEmpty()) {
                int k=stack.pop();
                outlet[k]=outlet[j];
                if(low[j]<=bank(k)) low[k]=Math.max(low[j],bank(k)-4);
                j=k;
            }
        }
        for(int i=0;i<n;i++) if(low[i]!=Integer.MAX_VALUE) {
            for(int v:links[i]) if(low[v]==Integer.MAX_VALUE && outlet[v]==outlet[i]) {
                queue.add(new Entry(i,low[i],0));
                break;
            }
        }
        while(!queue.isEmpty()) {
            var e=queue.remove();
            int u=e.i;
            for(int v:links[u]) {
                if(low[v]!=Integer.MAX_VALUE || outlet[v]!=outlet[u] || level[v]<level[u]
                        || bank(v)<low[u]) continue;
                next[v]=u;
                low[v]=Math.max(low[u],bank(v)-4);
                queue.add(new Entry(v,low[v],e.distance+mesh.length(u,v)));
            }
        }
    }

    // Only permit a dry tributary to rejoin a verified reach draining to
    // its own mouth. Never move lake outlets or cross divides to fix a count.
    private Result reference;
    private List<ChannelProfile.Surface> referenceGrades;
    private boolean rejoin() {
        var cells=reference.cells();
        var grades=referenceGrades;
        boolean changed=false;
        var ready=new PriorityQueue<>(Comparator.comparingInt(Entry::distance)
                .thenComparingInt(Entry::level).thenComparingInt(Entry::i));
        var parent=new int[n];
        Arrays.fill(parent,-1);
        var connected=new boolean[n];
        for(int i=0;i<n;i++) {
            var c=cells.get(i);
            if(area(i)==1 && (c.river || divert && c.ocean) && c.end==End.SEA && grades.get(i).allowed()) {
                connected[i]=true;
                ready.add(new Entry(i,grades.get(i).y(),0));
            }
        }
        while(!ready.isEmpty()) {
            var reach=ready.remove();
            int u=reach.i;
            for(int v:links[u]) {
                var c=cells.get(v);
                if(connected[v] || area(v)!=1 || c.end!=End.SEA || terrain[v].wet || terrain[v].marine
                        || (!divert && c.basin!=cells.get(u).basin) || level[v]<level[u] || bank(v)<reach.level
                        || pools.containsKey(root[v]) || bank(v)<level[v]) continue;
                connected[v]=true;
                parent[v]=u;
                if(c.river) {
                    for(int j=v;parent[j]>=0;j=parent[j]) {
                        changed|=next[j]!=parent[j];
                        next[j]=parent[j];
                    }
                }
                ready.add(new Entry(v,bank(v),reach.distance+mesh.length(u,v)));
            }
        }
        return changed;
    }

    // Experimental comparison only. The default keeps the same outlet.
    private boolean divert;

    // Directed tributaries are not bidirectional flood adjacencies. Repeat the
    // exact original routing pass and redirect only before the runoff reduction.
    // Caller validates the measured geometry and checks for downstream changes.
    static Result attach(DrainageMesh mesh,int sea,Result original,Map<Integer,Integer> joins) {
        var terrain=new Sample[mesh.size()];
        for(int i=0;i<mesh.size();i++) terrain[i]=mesh.at(i).sample();
        var grades=ChannelProfile.solve(mesh,original,sea);
        for(var pair:joins.entrySet()) {
            int i=pair.getKey(),j=pair.getValue();
            if(!original.cells.get(i).river || grades.get(i).allowed() || !terrain[i].wet ||
                    !grades.get(j).allowed() || grades.get(j).y()!=sea ||
                    original.cells.get(j).end!=End.SEA || !original.cells.get(j).river ||
                    original.cells.get(i).stage<original.cells.get(j).stage) return original;
        }
        for(boolean tidal:new boolean[]{false,true}) {
            Result prior=null;
            for(int mode=0;mode<2;mode++) {
                var pass=new DrainagePlan(0,sea,terrain,mesh,6,true);
                pass.integrated=tidal;
                pass.reference=prior;
                if(prior!=null) pass.referenceGrades=ChannelProfile.solve(mesh,prior,sea);
                var probe=pass.run(240,18,true);
                if(probe.cells.equals(original.cells) && probe.lakes.equals(original.lakes)) {
                    var replay=new DrainagePlan(0,sea,terrain,mesh,6,true);
                    replay.integrated=tidal;
                    replay.reference=prior;
                    replay.referenceGrades=pass.referenceGrades;
                    replay.joins=Map.copyOf(joins);
                    var revised=replay.run(240,18,true);
                    return new Result(revised.cells,revised.lakes,true);
                }
                prior=probe;
            }
        }
        return original;
    }
    private Map<Integer,Integer> joins=Map.of();

    private Result run(int threshold,int loss,boolean repair) {
        findSea();
        flood();
        if(repair) bypass();
        if(reference!=null && !rejoin()) return reference;
        for(var pair:joins.entrySet()) next[pair.getKey()]=pair.getValue();
        var pending=new int[n];
        var ready=new ArrayDeque<Integer>();
        int nodes=0;
        for(int i=0;i<n;i++) {
            flux[root[i]]=Math.addExact(flux[root[i]],Math.multiplyExact(terrain[i].runoff,area(i)));
            if(root[i]!=i) continue;
            nodes++;
            if(next[i]>=0) pending[root[next[i]]]++;
        }
        for(int i=0;i<n;i++) if(root[i]==i && pending[i]==0) ready.add(i);
        var order=new ArrayList<Integer>();
        var incoming=new HashMap<Integer,List<Integer>>();
        var lakes=new ArrayList<Lake>();
        var stream=new boolean[n];
        var minor=new boolean[n];
        while(!ready.isEmpty()) {
            int u=ready.remove();
            order.add(u);
            int v=next[u]<0?-1:root[next[u]];
            var pool=pools.get(u);
            if(pool!=null) {
                int sill=level[u];
                var in=List.copyOf(incoming.getOrDefault(u,List.of()));
                int demand=Math.multiplyExact(loss,pool.stream().mapToInt(this::area).sum());
                // Keep even a small terminal/through lake if it receives a river.
                // Minor hollows cannot start their own river, but their excess
                // runoff still contributes to the downstream catchment.
                minor[u]=pool.size()<minPool && in.isEmpty() && flux[u]<threshold;
                if(minor[u]) {
                    flux[u]=Math.max(0,flux[u]-demand);
                    if(flux[u]==0) {
                        next[u]=-1;
                        end[u]=End.UNKNOWN;
                    }
                } else if(flux[u]<=demand) {
                    // Conservative first pass: no new shoreline can be inferred
                    // if lowering the lake would split it or expose its rim cells.
                    boolean holds=flux[u]>0 && flux[u]*2L>=demand;
                    for(int j:pool) holds &= bank(j)<sill-1;
                    if(holds) {
                        level[u]--;
                        end[u]=End.CLOSED;
                    } else end[u]=End.UNKNOWN;
                    next[u]=-1;
                    flux[u]=0;
                } else flux[u]-=demand;
                var type=next[u]<0?(in.isEmpty()?Type.ISOLATED:Type.TERMINAL)
                        :(in.isEmpty()?Type.SOURCE:Type.THROUGH);
                if(!minor[u]) lakes.add(new Lake(u,level[u],sill,next[u],List.copyOf(pool),in,type));
            } else if(v<0) end[u]=ocean[u]?End.SEA:End.UNKNOWN;
            // A discharging lake and all downstream cells keep a continuous channel.
            stream[u]=v>=0 && next[u]>=0 && !minor[u] && (pool!=null || stream[u] || flux[u]>=threshold);
            if(v>=0) {
                flux[v]=Math.addExact(flux[v],flux[u]);
                if(stream[u]) {
                    stream[v]=true;
                    if(pools.containsKey(v)) incoming.computeIfAbsent(v,k->new ArrayList<>()).add(u);
                }
                if(--pending[v]==0) ready.add(v);
            }
        }
        if(order.size()!=nodes) throw new IllegalStateException("drainage cycle");
        for(int u:order.reversed()) {
            if(next[u]<0) basin[u]=u;
            else {
                int v=root[next[u]];
                end[u]=end[v];
                basin[u]=ocean[v]?u:basin[v];
                if(level[u]<level[v]) throw new IllegalStateException("uphill reach");
            }
        }
        // Reconnect omitted micro-pools to their common spill via adjacent cells.
        for(var e:pools.entrySet()) if(minor[e.getKey()]) {
            int u=e.getKey();
            var queue=new ArrayDeque<Integer>();
            queue.add(u);
            for(int j:e.getValue()) if(j!=u) next[j]=-2;
            while(!queue.isEmpty()) {
                int i=queue.remove();
                for(int j:neighbours(i)) if(j>=0 && root[j]==u && next[j]==-2) {
                    next[j]=i;
                    queue.add(j);
                }
            }
        }
        var cells=new ArrayList<Cell>(n);
        for(int i=0;i<n;i++) {
            int u=root[i];
            boolean lake=pools.containsKey(u);
            cells.add(new Cell(terrain[i].ground,level[u],i==u || minor[u]?next[i]:u,basin[u],end[u],flux[u],
                    lake && !minor[u] && end[u]!=End.UNKNOWN?u:-1,!lake && stream[u] && end[u]!=End.UNKNOWN,ocean[i]));
        }
        lakes.removeIf(l->end[l.id]==End.UNKNOWN);
        return new Result(List.copyOf(cells),List.copyOf(lakes),integrated || reference!=null);
    }
}
