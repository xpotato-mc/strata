package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;

/** Bounded terrain probes. Only paths checked at block spacing are returned. */
final class OutletSurvey {
    record Pos(int x,int z) {
        int distance(Pos b) { return Math.abs(x-b.x)+Math.abs(z-b.z); }
    }
    record Route(int from,int to,boolean ocean,List<Pos> path) {}
    record Pair(int from,int to,int distance) {}
    interface Terrain { Sample sample(int x,int z); }
    final Map<Pos,Sample> samples=new LinkedHashMap<>();
    private final DrainageMesh mesh;
    private final Terrain terrain;
    private final int sea;
    private final int limit;
    private final Set<Pos> reserved=new HashSet<>();
    private int stop;
    OutletSurvey(DrainageMesh mesh,int sea,Terrain terrain,int limit) {
        this.mesh=mesh; this.sea=sea; this.terrain=terrain; this.limit=limit;
    }
    private Pos pos(int i) { var p=mesh.at(i);return new Pos(p.x(),p.z()); }
    private record Visit(Pos pos,int cost,int score,int run,int total,Visit prev) {
        boolean dominates(Visit v) {
            return cost<=v.cost && run<=v.run && total<=v.total;
        }
    }
    private List<Pos> path(Pos a,Pos b,int spacing,boolean water,Set<Pos> corridor) {
        var queue=new PriorityQueue<>(Comparator.comparingInt(Visit::score)
                .thenComparingInt(v->v.pos.x).thenComparingInt(v->v.pos.z)
                .thenComparingInt(Visit::total).thenComparingInt(Visit::run));
        var best=new HashMap<Pos,List<Visit>>();
        var start=new Visit(a,0,a.distance(b),0,0,null);
        queue.add(start); best.put(a,new ArrayList<>(List.of(start)));
        int extra=spacing==16?96:spacing==4?64:40;
        int[] delta={0,spacing,0,-spacing,0};
        while(!queue.isEmpty()) {
            var v=queue.remove();
            Pos p=v.pos;
            if(best.get(p).stream().noneMatch(x->x==v)) continue;
            if(p.equals(b)) {
                var out=new ArrayList<Pos>();
                for(var x=v;x!=null;x=x.prev) out.add(x.pos);
                Collections.reverse(out);
                return List.copyOf(out);
            }
            for(int k=0;k<4;k++) {
                Pos q=new Pos(p.x+delta[k],p.z+delta[k+1]);
                if(q.distance(a)+q.distance(b)>a.distance(b)+extra || reserved.contains(q)
                        || corridor!=null && !corridor.contains(q)) continue;
                if(!q.equals(b) && q.x%64==0 && q.z%64==0) continue;
                if(!samples.containsKey(q) && samples.size()>=stop) continue;
                var s=samples.computeIfAbsent(q,key->terrain.sample(key.x,key.z));
                if(!s.wet() && (water || s.ground()<sea || s.ground()>sea+4)) continue;
                if(!water && s.marine() && !q.equals(b)) continue;
                // Coarse passes locate a corridor. Only unit samples measure cuts.
                int run=s.wet() || spacing>1?0:v.run+1;
                int total=v.total+(run>0?1:0);
                if(run>32 || total>48) continue;
                int cost=v.cost+spacing*(s.wet()?1:2+2*(s.ground()-sea));
                var candidate=new Visit(q,cost,cost+q.distance(b),run,total,v);
                var choices=best.computeIfAbsent(q,key->new ArrayList<>());
                if(choices.stream().anyMatch(x->x.dominates(candidate))) continue;
                choices.removeIf(candidate::dominates);
                choices.add(candidate); queue.add(candidate);
            }
        }
        return List.of();
    }
    List<Pos> checkPass(int from,int to) {
        stop=limit;
        return refine(new Pair(from,to,pos(from).distance(pos(to))),false);
    }
    private List<Pos> refine(Pair pair,boolean water) {
        Pos a=pos(pair.from),b=pos(pair.to);
        Set<Pos> corridor=null;
        List<Pos> line=List.of();
        for(int spacing:new int[]{16,4,1}) {
            line=path(a,b,spacing,water,corridor);
            if(line.isEmpty()) return List.of();
            if(spacing==1) break;
            corridor=new HashSet<>();
            for(var p:line) for(int x=-spacing;x<=spacing;x+=spacing/4)
                for(int z=-spacing;z<=spacing;z+=spacing/4) corridor.add(new Pos(p.x+x,p.z+z));
        }
        int dry=0,total=0;
        for(int j=1;j<line.size();j++) {
            var s=samples.get(line.get(j));
            if(s.wet()) dry=0;
            else if(++dry>32 || ++total>48) return List.of();
        }
        return line;
    }
    // Split the flood envelope at every dry saddle before searching outlets.
    // These are observed water groups, never inferred terminal lakes.
    static List<List<Integer>> components(DrainageMesh mesh,Lake lake) {
        var remaining=new TreeSet<Integer>();
        for(int i:lake.cells()) if(mesh.at(i).sample().wet()) remaining.add(i);
        var groups=new ArrayList<List<Integer>>();
        while(!remaining.isEmpty()) {
            var group=new ArrayList<Integer>();
            group.add(remaining.pollFirst());
            for(int h=0;h<group.size();h++) {
                int i=group.get(h);
                for(int j:mesh.neighbours(i)) if(mesh.route(i,j)==null && remaining.remove(j)) group.add(j);
            }
            groups.add(List.copyOf(group));
        }
        return List.copyOf(groups);
    }
    private static long bin(int x,int z) { return ((long)x<<32) | (z&0xffffffffL); }
    int groups,unreachable,attempted;
    // Recover small links hidden between the coarse grid lines. The receiving
    // side must already drain to the sea without a change to its water level.
    List<Route> gaps(Result plan,List<Route> known) {
        for(var r:known) reserved.addAll(r.path.subList(1,r.path.size()-1));
        var grades=ChannelProfile.solve(mesh,plan,sea);
        var cells=plan.cells();
        var receivers=new HashMap<Pos,Integer>();
        var impacts=new HashMap<Integer,Integer>();
        for(int i=0;i<mesh.size();i++) {
            var c=cells.get(i);
            if(mesh.area(i)!=1) continue;
            if(mesh.at(i).sample().wet() && grades.get(i).allowed() && grades.get(i).y()==sea && c.end()==End.SEA)
                receivers.put(pos(i),i);
            if(!c.river() || grades.get(i).allowed()) continue;
            for(int j=i;j>=0 && !grades.get(j).allowed();j=cells.get(j).next()) {
                int id=cells.get(j).lake();
                if(id>=0) {impacts.merge(id,1,Integer::sum);break;}
            }
        }
        var candidates=new ArrayList<Pair>();
        for(int i=0;i<mesh.size();i++) {
            var c=cells.get(i);
            var p=mesh.at(i);
            if(mesh.area(i)!=1 || !p.sample().wet() || p.sample().marine() || grades.get(i).allowed()
                    || !(c.river() || impacts.containsKey(c.lake()))) continue;
            for(int dx=-256;dx<=256;dx+=64) for(int dz=-256;dz<=256;dz+=64) {
                int dist=Math.abs(dx)+Math.abs(dz);
                if(dist<128 || dist>256) continue;
                var dest=receivers.get(new Pos(p.x()+dx,p.z()+dz));
                if(dest!=null && mesh.route(i,dest)==null) candidates.add(new Pair(i,dest,dist));
            }
        }
        candidates.sort(Comparator.comparingInt(Pair::distance)
                .thenComparingInt(p->-impacts.getOrDefault(cells.get(p.from).lake(),0))
                .thenComparingInt(Pair::from).thenComparingInt(Pair::to));
        var result=new ArrayList<Route>();
        var done=new HashSet<Integer>();
        for(var pair:candidates) {
            if(samples.size()>=limit) break;
            if(done.contains(pair.from)) continue;
            stop=Math.min(limit,samples.size()+1400);
            var path=refine(pair,false);
            if(path.isEmpty()) continue;
            reserved.addAll(path.subList(1,path.size()-1));
            result.add(new Route(pair.from,pair.to,false,path));
            done.add(pair.from);
        }
        return List.copyOf(result);
    }

    List<Route> collect(Result plan,int fineCount) {
        var surface=ChannelProfile.solve(mesh,plan,sea);
        var cells=plan.cells();
        var locked=new HashMap<Integer,Lake>();
        for(var lake:plan.lakes()) if(lake.stage()>sea && lake.outlet()>=0 &&
                lake.cells().stream().anyMatch(i->mesh.at(i).sample().wet())) locked.put(lake.id(),lake);
        var impacts=new TreeMap<Integer,Integer>();
        for(int i=0;i<fineCount;i++) if(cells.get(i).river() && !surface.get(i).allowed()) {
            for(int j=i;j>=0 && !surface.get(j).allowed();j=cells.get(j).next()) {
                var c=cells.get(j);
                if(locked.containsKey(c.lake())) {impacts.merge(c.lake(),1,Integer::sum);break;}
                if(c.river() && mesh.at(j).sample().marine()) {impacts.merge(j,1,Integer::sum);break;}
            }
        }
        var ranked=new ArrayList<>(impacts.keySet());
        ranked.sort(Comparator.comparingInt((Integer i)->impacts.get(i)).reversed());
        var targets=new HashMap<Long,List<Integer>>();
        for(int i=0;i<mesh.size();i++) if(mesh.at(i).sample().wet() && surface.get(i).allowed()
                && cells.get(i).end()==End.SEA && surface.get(i).y()==sea && cells.get(i).lake()<0) {
            var p=pos(i);
            targets.computeIfAbsent(bin(p.x>>9,p.z>>9),k->new ArrayList<>()).add(i);
        }
        var result=new ArrayList<Route>();
        for(int id:ranked) {
            boolean water=!locked.containsKey(id);
            var parts=water?List.of(List.of(id)):components(mesh,locked.get(id));
            if(!water) groups+=parts.size();
            var options=new ArrayList<List<Pair>>();
            for(var part:parts) {
                var pairs=new ArrayList<Pair>();
                for(int i:part) if(water || !mesh.at(i).sample().marine()) {
                    var a=pos(i);
                    int range=water?768:512;
                    for(int x=(a.x-range)>>9;x<=((a.x+range)>>9);x++)
                        for(int z=(a.z-range)>>9;z<=((a.z+range)>>9);z++)
                            for(int j:targets.getOrDefault(bin(x,z),List.of())) {
                                if(water && !cells.get(j).ocean()) continue;
                                int d=a.distance(pos(j));
                                if(d<=range) pairs.add(new Pair(i,j,d));
                            }
                }
                if(pairs.isEmpty()) { unreachable++; continue; }
                pairs.sort(Comparator.comparingInt(Pair::distance).thenComparingInt(Pair::from).thenComparingInt(Pair::to));
                options.add(pairs);
            }
            options.sort(Comparator.comparingInt(v->v.getFirst().distance));
            for(var pairs:options) {
                if(samples.size()>=limit) break;
                attempted++;
                stop=Math.min(limit,samples.size()+(water?4000:1800));
                for(var pair:pairs.subList(0,Math.min(12,pairs.size()))) {
                    if(samples.size()>=stop) break;
                    var route=refine(pair,water);
                    if(route.isEmpty()) continue;
                    result.add(new Route(pair.from,pair.to,water,route));
                    reserved.addAll(route.subList(1,route.size()-1));
                    break;
                }
            }
        }
        return List.copyOf(result);
    }
}
