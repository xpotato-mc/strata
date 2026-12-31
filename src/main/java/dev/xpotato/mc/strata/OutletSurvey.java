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
    private record Visit(Pos pos,int cost,int score) {}
    private List<Pos> path(Pos a,Pos b,int spacing,boolean water,Set<Pos> corridor) {
        var queue=new PriorityQueue<>(Comparator.comparingInt(Visit::score)
                .thenComparingInt(v->v.pos.x).thenComparingInt(v->v.pos.z));
        var previous=new HashMap<Pos,Pos>();
        var best=new HashMap<Pos,Integer>();
        queue.add(new Visit(a,0,a.distance(b))); best.put(a,0);
        int extra=spacing==16?96:spacing==4?64:40;
        int[] delta={0,spacing,0,-spacing,0};
        while(!queue.isEmpty()) {
            var v=queue.remove();
            Pos p=v.pos;
            if(best.get(p)!=v.cost) continue;
            if(p.equals(b)) {
                var out=new ArrayList<Pos>();
                for(Pos x=b;x!=null;x=previous.get(x)) out.add(x);
                Collections.reverse(out);
                return List.copyOf(out);
            }
            for(int k=0;k<4;k++) {
                Pos q=new Pos(p.x+delta[k],p.z+delta[k+1]);
                if(q.distance(a)+q.distance(b)>a.distance(b)+extra || reserved.contains(q)
                        || corridor!=null && !corridor.contains(q)) continue;
                if(!q.equals(b) && q.x%64==0 && q.z%64==0) continue;
                if(best.getOrDefault(q,Integer.MAX_VALUE)<=v.cost+spacing) continue;
                if(!samples.containsKey(q) && samples.size()>=stop) return List.of();
                var s=samples.computeIfAbsent(q,key->terrain.sample(key.x,key.z));
                if(!s.wet() && (water || s.ground()<sea || s.ground()>sea+4)) continue;
                if(!water && s.marine() && !q.equals(b)) continue;
                int cost=v.cost+spacing*(s.wet()?1:2+2*(s.ground()-sea));
                if(cost>=best.getOrDefault(q,Integer.MAX_VALUE)) continue;
                previous.put(q,p);best.put(q,cost);
                queue.add(new Visit(q,cost,cost+q.distance(b)));
            }
        }
        return List.of();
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
        var targets=new ArrayList<Integer>();
        for(int i=0;i<mesh.size();i++) if(mesh.at(i).sample().wet() && surface.get(i).allowed()
                && cells.get(i).end()==End.SEA && surface.get(i).y()==sea && cells.get(i).lake()<0) targets.add(i);
        var result=new ArrayList<Route>();
        for(int id:ranked) {
            if(samples.size()>=limit) break;
            boolean water=!locked.containsKey(id);
            var starts=water?List.of(id):locked.get(id).cells();
            var pairs=new ArrayList<Pair>();
            for(int i:starts) if(mesh.at(i).sample().wet() && (water || !mesh.at(i).sample().marine())) {
                var a=pos(i);
                for(int j:targets) {
                    if(water && !cells.get(j).ocean()) continue;
                    int d=a.distance(pos(j));
                    if(d<=(water?768:512)) pairs.add(new Pair(i,j,d));
                }
            }
            if(pairs.isEmpty() && samples.size()+289<=limit) {
                // Inspect isolated spills too. Never invent an ocean connection
                // when no verified receiving water is in range.
                var centre=pos(id);
                for(int x=centre.x-128;x<=centre.x+128;x+=16)
                    for(int z=centre.z-128;z<=centre.z+128;z+=16)
                        samples.computeIfAbsent(new Pos(x,z),p->terrain.sample(p.x,p.z));
            }
            pairs.sort(Comparator.comparingInt(Pair::distance));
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
        return List.copyOf(result);
    }
}
