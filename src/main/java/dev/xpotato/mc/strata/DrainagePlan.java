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
    record Result(List<Cell> cells,List<Lake> lakes) {}
    record Sample(int ground,int runoff,boolean wet,boolean marine) {}
    private record Entry(int i,int level,int distance) {}
    private final int w,sea,n,minPool;
    private final DrainageMesh mesh;
    private final int[][] links;
    static Result solve(DrainageMesh mesh,int sea,int threshold,int loss,int minPool) {
        if(threshold<1 || loss<1 || minPool<2) throw new IllegalArgumentException("invalid budget");
        Sample[] samples=new Sample[mesh.size()];
        for(int i=0;i<samples.length;i++) samples[i]=mesh.at(i).sample();
        return new DrainagePlan(0,sea,samples,mesh,minPool).run(threshold,loss);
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
        return new DrainagePlan(width,sea,input,null,2).run(threshold,loss);
    }
    private DrainagePlan(int w,int sea,Sample[] terrain,DrainageMesh mesh,int minPool) {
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
        for(int i=0;i<n;i++) if(terrain[i].wet && !seen[i]) {
            var group=new ArrayList<Integer>();
            group.add(i); seen[i]=true;
            boolean marine=false,boundary=false,deep=false;
            for(int k=0;k<group.size();k++) {
                int u=group.get(k);
                marine|=terrain[u].marine;
                boundary|=edge(u);
                if(mesh!=null && area(u)==1 && terrain[u].marine && terrain[u].ground<=sea-12) {
                    int count=0;
                    for(int v:links[u]) if(area(v)==1 && terrain[v].wet && terrain[v].marine
                            && terrain[v].ground<=sea-8) count++;
                    deep |= count==4;
                }
                for(int v:neighbours(u)) if(v>=0 && !seen[v] && terrain[v].wet) {
                    group.add(v); seen[v]=true;
                }
            }
            if(marine && (boundary || deep)) for(int u:group) ocean[u]=true;
        }
    }
    private void flood() {
        var queue=new PriorityQueue<>(Comparator.comparingInt(Entry::level)
                .thenComparingInt(Entry::distance).thenComparingInt(Entry::i));
        var seen=new boolean[n];
        for(int i=0;i<n;i++) if(ocean[i] || edge(i)) {
            level[i]=ocean[i]?sea:terrain[i].ground;
            queue.add(new Entry(i,level[i],0)); seen[i]=true;
        }
        var order=new ArrayList<Integer>();
        while(!queue.isEmpty()) {
            var e=queue.remove();
            int u=e.i;
            if(!ocean[u] && terrain[u].ground<level[u]) order.add(u);
            for(int v:neighbours(u)) if(v>=0 && !seen[v]) {
                seen[v]=true;
                next[v]=u;
                level[v]=Math.max(level[u],terrain[v].ground);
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
                        && level[v]==level[u] && terrain[v].ground<level[u]) {
                    root[v]=u; cells.add(v); grouped[v]=true;
                }
            }
            // Single samples and one-block hollows carry routing information
            // only. Their unmodified elevations remain available for refinement.
            if(cells.size()<2 || cells.stream().noneMatch(j->terrain[j].ground<=level[u]-2)) {
                pools.remove(u);
                for(int j:cells) root[j]=j;
            }
        }
    }

    private Result run(int threshold,int loss) {
        findSea();
        flood();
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
                    for(int j:pool) holds &= terrain[j].ground<sill-1;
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
        return new Result(List.copyOf(cells),List.copyOf(lakes));
    }
}
