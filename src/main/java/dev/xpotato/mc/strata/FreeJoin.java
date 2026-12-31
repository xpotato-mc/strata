package dev.xpotato.mc.strata;


import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;
import static dev.xpotato.mc.strata.OutletSurvey.*;

final class FreeJoin {
    record Visit(Pos p,int g,int h,Visit prev) {}
    record Link(int start,int end,List<Pos> line) {}
    final int sea;
    final DrainageMesh mesh;
    final Result plan;
    final List<ChannelProfile.Surface> grade;
    final Map<Pos,Integer> targets=new HashMap<>();
    final Set<Pos> protectedCells=new HashSet<>();
    final Map<Pos,Sample> probes=new LinkedHashMap<>();
    final Terrain terrain;
    int limit;
    Pos point(int i) { var v=mesh.at(i);return new Pos(v.x(),v.z()); }
    FreeJoin(OutletRepair.Choice choice,int sea,Terrain sampler) {
        this.sea=sea;mesh=choice.mesh();plan=choice.plan();terrain=sampler;
        grade=ChannelProfile.solve(mesh,plan,sea);
        for(int i=0;i<mesh.size();i++) {
            var c=plan.cells().get(i);
            if(!grade.get(i).allowed() || c.end()!=End.SEA) continue;
            if(grade.get(i).y()==sea && mesh.at(i).sample().wet()) targets.put(point(i),i);
            else protectedCells.add(point(i));
        }
    }
    Sample sample(Pos p) {
        if(probes.size()>=limit && !probes.containsKey(p)) return null;
        return probes.computeIfAbsent(p,k->terrain.sample(k.x(),k.z()));
    }
    int cut(Pos p,int radius) {
        int max=0;
        for(int x=-radius;x<=radius;x++) for(int z=-radius;z<=radius;z++) {
            var q=new Pos(p.x()+x,p.z()+z);
            if(protectedCells.contains(q)) return 99;
            var s=sample(q);
            if(s==null || (!s.wet() && s.ground()<sea)) return 99;
            max=Math.max(max,s.ground()-sea+2);
            if(max>4) return 99;
        }
        return max;
    }
    int distance(Pos p,List<Pos> ends) {
        int best=Integer.MAX_VALUE;
        for(var q:ends) best=Math.min(best,p.distance(q));
        return best;
    }
    Link search(int start,int step,Set<Pos> corridor,List<Pos> ends) {
        Pos origin=point(start);
        var queue=new PriorityQueue<>(Comparator.comparingInt((Visit v)->v.g+2*v.h)
                .thenComparingInt(Visit::h).thenComparingInt(v->v.p.x()).thenComparingInt(v->v.p.z()));
        var best=new HashMap<Pos,Integer>();
        queue.add(new Visit(origin,0,distance(origin,ends),null));
        best.put(origin,0);
        int[] d={step,0,-step,0,step};
        while(!queue.isEmpty()) {
            var v=queue.remove();
            if(v.g!=best.get(v.p)) continue;
            if(targets.containsKey(v.p)) {
                var path=new ArrayList<Pos>();
                for(var u=v;u!=null;u=u.prev) path.add(u.p);
                Collections.reverse(path);
                return new Link(start,targets.get(v.p),List.copyOf(path));
            }
            for(int k=0;k<4;k++) {
                var p=new Pos(v.p.x()+d[k],v.p.z()+d[k+1]);
                if(p.distance(origin)>1024 || corridor!=null && !corridor.contains(p)) continue;
                int old=best.getOrDefault(p,Integer.MAX_VALUE);
                if(v.g+step>=old) continue;
                int c=cut(p,step==1?1:0);
                if(c>4) continue;
                int cost=v.g+step*(1+c);
                if(cost>=old) continue;
                best.put(p,cost);
                queue.add(new Visit(p,cost,distance(p,ends),v));
            }
        }
        return null;
    }
    Link find(int start) {
        var origin=point(start);
        var ends=targets.keySet().stream().filter(q->q.distance(origin)<=1024).toList();
        int initial=probes.size();
        limit=initial+800;
        if(ends.isEmpty() || cut(origin,1)>4) return null;
        Set<Pos> corridor=null;
        for(int step:new int[]{8,2,1}) {
            limit=initial+(step==8?4500:step==2?9000:24000);
            var link=search(start,step,corridor,ends);
            if(link==null) return null;
            if(step==1) return link;
            corridor=new HashSet<>();
            for(var p:link.line) for(int x=-step*2;x<=step*2;x+=step==8?2:1)
                for(int z=-step*2;z<=step*2;z+=step==8?2:1)
                    corridor.add(new Pos(p.x()+x,p.z()+z));
        }
        throw new AssertionError();
    }
    interface Columns { JoinFaces.Column read(Pos pos); }
    record Update(DrainageMesh mesh,Result plan,List<Route> routes) {}

    static BitSet starts(Result plan,int n) {
        var incoming=new BitSet();
        for(var c:plan.cells()) if((c.river() || c.lake()>=0) && c.next()>=0) incoming.set(c.next());
        var starts=new BitSet();
        for(int i=0;i<n;i++) if(plan.cells().get(i).river() && !incoming.get(i)) starts.set(i);
        return starts;
    }

    // Do not let a new lake, shifted confluence or changed estuary pay for
    // a new source. Only runoff may change on already certified reaches.
    boolean preserves(Result old,Result candidate,DrainageMesh extended,Map<Integer,Integer> joins) {
        var before=ChannelProfile.solve(extended,old,sea);
        var after=ChannelProfile.solve(extended,candidate,sea);
        for(int i=0;i<extended.size();i++) {
            var a=old.cells().get(i);
            var b=candidate.cells().get(i);
            if(a.ocean()!=b.ocean() || a.end()!=End.UNKNOWN && b.end()==End.UNKNOWN) return false;
            if(!before.get(i).allowed() || !(a.river() || a.lake()>=0)) continue;
            if(a.river()!=b.river() || a.lake()!=b.lake() || a.next()!=b.next() ||
                    a.end()!=b.end() || a.basin()!=b.basin() || !before.get(i).equals(after.get(i))) return false;
        }
        for(var e:joins.entrySet()) {
            int j=e.getKey();
            var c=candidate.cells().get(j);
            if(!c.river() || c.next()!=e.getValue() || c.end()!=End.SEA) return false;
            for(int count=0;!candidate.cells().get(j).ocean();count++) {
                if(count>=extended.size() || !after.get(j).allowed() || after.get(j).y()!=sea) return false;
                j=candidate.cells().get(j).next();
                if(j<0) return false;
            }
        }
        return true;
    }
    Update plan(BitSet sources,Columns columns,List<Route> existing) {
        var joins=new TreeMap<Integer,Integer>();
        var accepted=new ArrayList<Route>();
        var reserved=new HashSet<Pos>();
        for(var route:existing) reserved.addAll(route.path().subList(1,route.path().size()-1));
        var output=mesh;
        var current=plan;
        for(int i=sources.nextSetBit(0);i>=0;i=sources.nextSetBit(i+1)) {
            if(probes.size()>=60000 || Thread.currentThread().isInterrupted()) break;
            if(grade.get(i).allowed() || !mesh.at(i).sample().wet() || !plan.cells().get(i).river()) continue;
            var link=find(i);
            if(link==null || mesh.route(i,link.end)!=null) continue;
            var route=new Route(i,link.end,false,link.line);
            var area=new HashSet<Pos>();
            for(var p:link.line) for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++)
                area.add(new Pos(p.x()+x,p.z()+z));
            if(!Collections.disjoint(area,reserved)) continue;
            var changes=new TreeMap<>(joins);
            changes.put(i,link.end);
            var trial=attach(mesh,sea,plan,changes);
            var extended=new DrainageMesh(output,Map.of());
            extended.connect(List.of(route),true,false);
            if(!preserves(current,trial,extended,changes)) continue;
            var map=new HashMap<Pos,JoinFaces.Column>();
            for(var p:link.line) for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
                if(Math.abs(x)+Math.abs(z)>3) continue;
                map.computeIfAbsent(new Pos(p.x()+x,p.z()+z),columns::read);
            }
            if(!JoinFaces.inspect(sea,link.line,map).safe()) continue;
            output=extended;
            current=trial;
            joins=changes;
            accepted.add(route);
            reserved.addAll(area);
        }
        return new Update(output,current,List.copyOf(accepted));
    }
}
