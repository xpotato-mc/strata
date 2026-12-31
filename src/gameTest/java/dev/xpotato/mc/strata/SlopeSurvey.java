package dev.xpotato.mc.strata;

import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.*;

/** Stage-aware search on dry terrain. Coarse steps propose, never certify. */
final class SlopeSurvey {
    record Node(Pos p,int stage) {}
    record Visit(Node node,int cost,int score,Visit prev) {}
    record Candidate(int start,int end,List<Node> line) {}
    final DrainageSnapshot plan;
    final Map<Pos,Integer> targets=new HashMap<>();
    final Set<Pos> reserved=new HashSet<>();
    final Map<Pos,Integer> heights=new LinkedHashMap<>();
    final Terrain terrain;
    int stop;
    SlopeSurvey(DrainageSnapshot plan,Terrain terrain) {
        this.plan=plan;
        this.terrain=terrain;
        for(int i=0;i<plan.nodes().size();i++) {
            var v=plan.nodes().get(i);
            if((v.flags()&4)==0) continue;
            var p=new Pos(v.x(),v.z());
            reserved.add(p);
            if((v.flags()&1)!=0 && v.y()>=plan.sea() && v.floor()>=v.y() && v.floor()<=v.y()+2)
                targets.put(p,i);
        }
    }
    int height(Pos p) {
        if(heights.size()>=stop && !heights.containsKey(p)) return Integer.MIN_VALUE;
        return heights.computeIfAbsent(p,q->terrain.sample(q.x(),q.z()).ground());
    }
    int estimate(Pos p,int stage,List<Pos> ends) {
        int min=100000;
        for(var e:ends) {
            int level=plan.nodes().get(targets.get(e)).y();
            if(level<=stage) min=Math.min(min,p.distance(e));
        }
        return min;
    }
    Candidate search(int i,int step,List<Pos> ends,Set<Pos> corridor) {
        var start=plan.nodes().get(i);
        var a=new Pos(start.x(),start.z());
        var queue=new PriorityQueue<>(Comparator.comparingInt(Visit::score)
                .thenComparingInt(Visit::cost).thenComparingInt(v->v.node.p.x())
                .thenComparingInt(v->v.node.p.z()).thenComparingInt(v->v.node.stage));
        var best=new HashMap<Node,Integer>();
        for(int y=start.floor();y>=start.floor()-2;y--) {
            var key=new Node(a,y);
            queue.add(new Visit(key,0,2*estimate(a,y,ends),null));
            best.put(key,0);
        }
        int[] d={step,0,-step,0,step};
        while(!queue.isEmpty()) {
            var v=queue.remove();
            if(best.get(v.node)!=v.cost) continue;
            var p=v.node.p;
            var dest=targets.get(p);
            if(dest!=null && ends.contains(p) && plan.nodes().get(dest).y()==v.node.stage) {
                var path=new ArrayList<Node>();
                for(var u=v;u!=null;u=u.prev) path.add(u.node);
                Collections.reverse(path);
                return new Candidate(i,dest,List.copyOf(path));
            }
            for(int k=0;k<4;k++) {
                var q=new Pos(p.x()+d[k],p.z()+d[k+1]);
                if(a.distance(q)>1024 || corridor!=null && !corridor.contains(q) ||
                        reserved.contains(q) && !ends.contains(q)) continue;
                int h=height(q);
                if(h<plan.sea()) continue;
                int lo=Math.max(Math.max(plan.sea(),h-2),v.node.stage-step);
                int hi=Math.min(h,v.node.stage);
                for(int y=hi;y>=lo;y--) {
                    var key=new Node(q,y);
                    int cost=v.cost+step*(1+h-y);
                    if(cost>=best.getOrDefault(key,Integer.MAX_VALUE)) continue;
                    int heuristic=estimate(q,y,ends);
                    if(heuristic>=100000) continue;
                    best.put(key,cost);
                    queue.add(new Visit(key,cost,cost+2*heuristic,v));
                }
            }
        }
        return null;
    }
    Candidate find(int i) {
        var v=plan.nodes().get(i);
        var a=new Pos(v.x(),v.z());
        var ends=targets.keySet().stream().filter(p->p.distance(a)<=1024 &&
                plan.nodes().get(targets.get(p)).y()<v.floor()).toList();
        if(ends.isEmpty() || v.floor()<=plan.sea()) return null;
        stop=heights.size()+3000;
        var path=search(i,4,ends,null);
        if(path==null) return null;
        var corridor=new HashSet<Pos>();
        for(var n:path.line) for(int dx=-8;dx<=8;dx++) for(int dz=-8;dz<=8;dz++)
            corridor.add(new Pos(n.p.x()+dx,n.p.z()+dz));
        stop+=7000;
        return search(i,1,ends,corridor);
    }
    interface Sink { void accept(Candidate path,Map<Pos,Integer> heights) throws Exception; }
    static void replay(Path dir,long seed,int sea,Sink sink) throws Exception {
        var data=new HashMap<Pos,Integer>();
        for(String line:Files.readAllLines(dir.resolve(seed+".slope10"))) {
            var a=line.split(" ");
            data.put(new Pos(Integer.parseInt(a[0]),Integer.parseInt(a[1])),Integer.parseInt(a[2]));
        }
        run(dir,seed,sea,(x,z)->new DrainagePlan.Sample(Objects.requireNonNull(data.get(new Pos(x,z))),0,false,false),sink);
    }
    static void run(Path dir,long seed,int sea,Terrain terrain,Sink sink) throws Exception {
        var snapshot=DrainageSnapshot.load(dir.resolve(seed+".cache9"),seed,45,sea).orElseThrow();
        var solver=new SlopeSurvey(snapshot,terrain);
        var grid=DrainageAtlas.read(dir.resolve(seed+".grid"));
        var mesh=grid.mesh();
        mesh.connect(DrainageAtlas.detail(dir.resolve(seed+".detail"),grid),true,true);
        var starts=FreeJoin.starts(DrainagePlan.integrated(mesh,sea),grid.width()*grid.width());
        {
            for(int i=starts.nextSetBit(0);i>=0;i=starts.nextSetBit(i+1)) {
                if((snapshot.nodes().get(i).flags()&4)!=0) continue;
                int old=solver.heights.size();
                var path=solver.find(i);
                System.out.println("SLOPE "+seed+" "+i+" "+(solver.heights.size()-old)+" "+(path==null?"-":path.end+" "+path.line.size()));
                if(path!=null && sink!=null) sink.accept(path,solver.heights);
                if(path!=null) for(var n:path.line) for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++) {
                    solver.stop=Integer.MAX_VALUE;
                    solver.height(new Pos(n.p.x()+x,n.p.z()+z));
                }
            }
            if(sink==null) try(var out=Files.newBufferedWriter(dir.resolve(seed+".slope10"))) {
            for(var e:solver.heights.entrySet()) out.write(e.getKey().x()+" "+e.getKey().z()+" "+e.getValue()+"\n");
            }
        }
    }
}
