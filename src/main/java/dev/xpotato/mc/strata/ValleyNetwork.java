package dev.xpotato.mc.strata;

import java.util.*;
import java.nio.file.*;
import java.io.IOException;
import static dev.xpotato.mc.strata.DrainagePlan.Sample;

/** Ocean-rooted design for a bounded continental survey. A sample at the
 * survey boundary alone never constitutes evidence of a sea. */
final class ValleyNetwork {
    record Front(int i,int cost) {}
    record Point(int x,int z,int stage,int floor,int raw,int flow,int width,int next,int distance,boolean spring) {}
    record Result(Map<Integer,Point> points,List<Integer> springs,int marine,int inland,int reachable) {}
    private static final int[] DX={1,0,-1,0,1,-1,-1,1},DZ={0,1,0,-1,1,1,-1,-1};
    private final int w,sea,n;
    private final Sample[] land;
    private final int[] next,stage,cost,dist,flow;
    private final BitSet ocean=new BitSet(),active=new BitSet(),heads=new BitSet();
    private int adjacent(int i,int k) {
        int x=i%w+DX[k],z=i/w+DZ[k];
        return x<0 || x>=w || z<0 || z>=w?-1:z*w+x;
    }
    private final boolean alpine;
    ValleyNetwork(int width,int sea,Sample[] data) {this(width,sea,data,false);}
    ValleyNetwork(int width,int sea,Sample[] data,boolean alpine) {
        this.alpine=alpine;
        if(width<3 || width%2==0 || Math.multiplyExact(width,width)!=data.length) throw new IllegalArgumentException();
        w=width;this.sea=sea;land=data.clone();n=data.length;
        next=new int[n];stage=new int[n];cost=new int[n];dist=new int[n];flow=new int[n];
        Arrays.fill(next,-1);Arrays.fill(cost,Integer.MAX_VALUE);
    }
    private boolean marine(int i) {return i>=0 && land[i].wet() && land[i].marine();}
    private void oceans() {
        var q=new ArrayDeque<Integer>();
        for(int i=0;i<n;i++) if(marine(i) && land[i].ground()<=sea-12) {
            int deep=0;
            for(int k=0;k<4;k++) {
                int j=adjacent(i,k);
                if(marine(j) && land[j].ground()<=sea-8) deep++;
            }
            if(deep>=2) {ocean.set(i);q.add(i);}
        }
        while(!q.isEmpty()) {
            int i=q.remove();
            for(int k=0;k<4;k++) {
                int j=adjacent(i,k);
                if(j>=0 && land[j].wet() && !ocean.get(j)) {ocean.set(j);q.add(j);}
            }
        }
    }
    private boolean dry(int i) {return i>=0 && !land[i].wet() && land[i].ground()>=sea;}
    // Steep drops belong in the headwaters, never at the sea outlet.
    private int maxRise(int i,boolean diagonal) {
        int extra=alpine?Math.clamp((land[i].ground()-sea-28)/4,0,28):0;
        return diagonal?12+extra*7/5:9+extra;
    }
    private List<Integer> grow(int relief,Highlands.Gates gates) {
        var q=new PriorityQueue<>(Comparator.comparingInt(Front::cost).thenComparingInt(Front::i));
        var order=new ArrayList<Integer>();
        for(int i=ocean.nextSetBit(0);i>=0;i=ocean.nextSetBit(i+1)) {
            cost[i]=0;stage[i]=sea;q.add(new Front(i,0));
        }
        while(!q.isEmpty()) {
            var f=q.remove();
            int i=f.i();
            if(f.cost()!=cost[i]) continue;
            order.add(i);
            for(int k=0;k<8;k++) {
                int j=adjacent(i,k);
                if(!dry(j) || (gates!=null && !gates.allows(j,i))) continue;
                if(k>=4 && (ocean.get(i) || !dry(i+DX[k]) || !dry(i+DZ[k]*w))) continue;
                if(k>=4 && (next[i+DX[k]]==i+DZ[k]*w || next[i+DZ[k]*w]==i+DX[k])) continue;
                int h=land[j].ground();
                // Each step may absorb a limited amount of uplift into a
                // broad valley. The final bed needs at most two more cuts
                // above water. The last land node meets the ocean at sea Y.
                int ceiling=ocean.get(i)?sea:stage[i]+maxRise(j,k>=4);
                if(h<stage[i]) continue;
                int y=Math.max(stage[i],h-2-relief);
                if(y>ceiling) continue;
                int rise=y-stage[i];
                int c=cost[i]+(k<4?64:91)+rise*rise+2*(h-y)*(h-y);
                if(c>=cost[j]) continue;
                stage[j]=y;next[j]=i;dist[j]=dist[i]+(k<4?64:91);cost[j]=c;
                q.add(new Front(j,c));
            }
        }
        for(int i:order.reversed()) if(!ocean.get(i)) {
            flow[i]+=land[i].runoff();
            flow[next[i]]+=flow[i];
        }
        // Rebound to the highest feasible terrain after the receivers
        // have been fixed. Every child caps the same parent, even at joins.
        int[] cap=new int[n];
        for(int i:order.reversed()) {
            int h=land[i].ground();
            if(ocean.get(i)) continue;
            cap[i]=cap[i]==0?h:Math.min(h,cap[i]);
            int j=next[i];
            cap[j]=cap[j]==0?cap[i]:Math.min(cap[j],cap[i]);
        }
        for(int i:order) if(!ocean.get(i)) {
            int j=next[i];
            stage[i]=Math.min(cap[i],stage[j]+(ocean.get(j)?0:maxRise(i,dist[i]-dist[j]!=64)));
        }
        return order;
    }
    private boolean accept(int source,int minimum,int branch) {
        int i=source;
        while(!ocean.get(i) && !active.get(i)) i=next[i];
        if(heads.get(i) || dist[source]-dist[i]<(ocean.get(i)?minimum:branch)) return false;
        // Forbid a second river touching a selected reach except within
        // one grid cell of the declared confluence. This also rejects X crossings.
        for(int j=source;j!=i;j=next[j]) {
            for(int k=0;k<8;k++) {
                int p=adjacent(j,k);
                if(p>=0 && active.get(p) && p!=i && !((next[j]==i || next[next[j]]==i) && (next[i]==p || next[p]==i))) return false;
            }
        }
        for(int j=source;j!=i;j=next[j]) active.set(j);
        active.set(i);heads.set(source);
        return true;
    }
    Result solve(int relief) {return solve(relief,1024);}
    Result solve(int relief,int minimum) {return solve(relief,minimum,null);}
    Result solve(int relief,int minimum,Highlands.Gates gates) {
        return solve(relief,minimum,gates,false);
    }
    Result solve(int relief,int minimum,Highlands.Gates gates,boolean feeders) {
        return solve(relief,minimum,gates,feeders,false);
    }
    Result solve(int relief,int minimum,Highlands.Gates gates,boolean feeders,boolean nativeTerrain) {
        if(minimum<512) throw new IllegalArgumentException("short river");
        if(relief<0 || relief>8 || !ocean.isEmpty()) throw new IllegalArgumentException();
        oceans();
        var order=grow(relief,gates);
        var candidates=new ArrayList<Integer>();
        var secondary=new ArrayList<Integer>();
        int wet=0;
        for(int i=0;i<n;i++) {
            if(land[i].wet()) wet++;
            boolean spring=gates!=null && gates.head()[i];
            if(spring && (dist[i]>=1024 || flow[i]>=500)) continue;
            if(stage[i]<sea+8 || i%w==0 || i%w==w-1 || i/w==0 || i/w==w-1)continue;
            if(dist[i]>=minimum && (flow[i]>=36 || spring))candidates.add(i);
            else if(nativeTerrain && feeders && !spring && dist[i]>=384 && flow[i]>=24)secondary.add(i);
        }
        var priority=Comparator.<Integer>comparingInt(i->dist[i]+4*(stage[i]-sea)).reversed().thenComparingInt(i->i);
        candidates.sort(priority);
        var sources=new ArrayList<Integer>();
        for(int i:candidates) if(accept(i,minimum,512)) sources.add(i);
        if(feeders) {
            // Short tributaries need an independent source, a land junction
            // on the original network and the same crossing checks.
            var primary=(BitSet)active.clone();
            var occupied=new BitSet();
            if(nativeTerrain) {
                // Independent tributaries need 192 blocks to the junction and
                // 192 more to the sea. Keep the mainstem threshold for new
                // outlets, but allow smaller catchments on established trunks.
                var incoming=new BitSet();
                for(int i=primary.nextSetBit(0);i>=0;i=primary.nextSetBit(i+1)) {
                    int j=next[i];
                    if(j<0)continue;
                    if(incoming.get(j))occupied.set(j);
                    incoming.set(j);
                }
                secondary.sort(priority);
                candidates.addAll(secondary);
            }
            for(int i:candidates) {
                if(active.get(i) || gates!=null && gates.head()[i])continue;
                int j=i;
                while(!active.get(j) && !ocean.get(j))j=next[j];
                if(!primary.get(j) || ocean.get(j) || occupied.get(j) || dist[j]<192)continue;
                if(accept(i,minimum,192)) {
                    sources.add(i);
                    occupied.set(j);
                    for(int k=0;k<8;k++) {
                        int p=adjacent(j,k);
                        if(p>=0)occupied.set(p);
                    }
                }
            }
        }
        var points=new TreeMap<Integer,Point>();
        for(int i=active.nextSetBit(0);i>=0;i=active.nextSetBit(i+1)) {
            int h=land[i].ground();
            points.put(i,new Point((i%w-w/2)*64,(i/w-w/2)*64,stage[i],Math.min(h,stage[i]+2),
                    h,flow[i],3+2*Math.min(4,flow[i]/500),next[i],dist[i],sources.contains(i)));
        }
        return new Result(Collections.unmodifiableMap(points),List.copyOf(sources),ocean.cardinality(),
                wet-ocean.cardinality(),order.size()-ocean.cardinality());
    }
    static void write(Path file,Result result) throws IOException {
        var rows=new ArrayList<String>();
        rows.add("id,x,z,stage,valley,raw,flow,width,next,distance,spring");
        result.points.forEach((i,p)->rows.add(i+","+p.x+","+p.z+","+p.stage+","+p.floor+","+p.raw+","+
                p.flow+","+p.width+","+p.next+","+p.distance+","+p.spring));
        Files.createDirectories(file.getParent());
        Path tmp=Files.createTempFile(file.getParent(),"valley-", ".tmp");
        try {
            Files.write(tmp,rows);
            if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
