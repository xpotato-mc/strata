package dev.xpotato.mc.strata;

import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.Sample;

public final class ValleyNetworkAudit {
    static void check(boolean valid) { if(!valid) throw new AssertionError("invalid valley network"); }
    static void test(Path file) throws Exception {
        var grid=DrainageAtlas.read(file);
        int w=grid.width(),sea=grid.sea();
        var land=new Sample[w*w];
        for(int i=0;i<land.length;i++) land[i]=grid.mesh().at(i).sample();
        for(int budget:new int[]{0,4}) {
            var plan=new ValleyNetwork(w,sea,land).solve(budget);
            check(plan.equals(new ValleyNetwork(w,sea,land).solve(budget)));
            var points=plan.points();
            var incoming=new HashMap<Integer,Integer>();
            var flow=new HashMap<Integer,Integer>();
            var seen=new HashSet<Integer>();
            int outlets=0,longest=0,joins=0,cut=0,changed=0;
            for(int i:plan.springs()) {
                longest=Math.max(longest,points.get(i).distance());
                check(points.get(i).distance()>=1024 && points.get(i).stage()>=sea+8);
                var path=new HashSet<Integer>();
                for(int j=i;j>=0;j=points.get(j).next()) {check(path.add(j));seen.add(j);}
            }
            check(seen.equals(points.keySet()));
            for(var entry:points.entrySet()) {
                int i=entry.getKey();var a=entry.getValue();
                if(a.next()<0) {
                    check(land[i].wet() && a.stage()==sea && a.distance()==0);
                    outlets++;continue;
                }
                int depth=a.raw()-a.floor();
                check(!land[i].wet() && depth>=0 && depth<=budget && a.floor()>=a.stage() && a.floor()<=a.stage()+2);
                cut+=depth;if(depth>0) changed++;
                var b=points.get(a.next());
                int dx=Math.abs(a.x()-b.x()),dz=Math.abs(a.z()-b.z());
                check(Math.max(dx,dz)==64 && a.distance()==b.distance()+(dx*dz==0?64:91));
                check(a.stage()>=b.stage() && a.width()<=b.width() && (b.next()>=0 || a.stage()==sea));
                incoming.merge(a.next(),1,Integer::sum);
                flow.merge(a.next(),a.flow(),Integer::sum);
            }
            for(int i:seen) {
                int k=incoming.getOrDefault(i,0);
                check((k==0)==points.get(i).spring() && points.get(i).flow()>=flow.getOrDefault(i,0));
                if(k>1) joins++;
            }
            String seed=file.getFileName().toString().replace(".grid","");
            var surface=new ContinentalRelief(w,land,plan);
            for(int i=0;i<land.length;i++) {
                var point=points.get(i);
                int h=surface.height((i%w-w/2)*64,(i/w-w/2)*64);
                check(h==(point==null?land[i].ground():point.floor()));
            }
            if(budget==4) ValleyTree.export(file.resolveSibling(seed+".water12.csv"),plan,surface,sea);
            if(budget==4) {
                trees(seed,plan,surface,sea,"TREE");
                var streams=new ValleyNetwork(w,sea,land).solve(4,512);
                check(streams.springs().containsAll(plan.springs()));
                int extra=streams.springs().size()-plan.springs().size();
                int max=streams.springs().stream().mapToInt(j->streams.points().get(j).distance()).max().orElse(0);
                System.out.printf("SHORT,%s,%d,%d,%d,%d%n",seed,plan.springs().size(),streams.springs().size(),extra,max);
                trees(seed,streams,new ContinentalRelief(w,land,streams),sea,"STREAM");
            }
            if(budget==4) AxisAudit.check(file,seed,plan,sea,surface);
            ValleyNetwork.write(file.resolveSibling(seed+"."+budget+".valley12.csv"),plan);
            System.out.printf("VALLEY,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",seed,budget,plan.marine(),plan.inland(),
                    plan.reachable(),plan.springs().size(),outlets,joins,points.size(),longest,changed,cut);
        }
    }
    static void flood(Map<OutletSurvey.Pos,Integer> water,List<OutletSurvey.Pos> roots,int sign) {
        var queue=new ArrayDeque<>(roots);
        var seen=new HashSet<>(roots);
        while(!queue.isEmpty()) {
            var p=queue.remove();
            for(int k=0;k<4;k++) {
                var b=SlopeAudit.side(p,k);
                if(water.containsKey(b) && sign*(water.get(b)-water.get(p))>=0 && seen.add(b)) queue.add(b);
            }
        }
        if(seen.size()!=water.size()) throw new AssertionError("flood "+sign+" missing "+(water.size()-seen.size()));
    }
    static void trees(String seed,ValleyNetwork.Result plan,ContinentalRelief surface,int sea,String kind) {
        var groups=new TreeMap<Integer,List<Integer>>();
        for(int id:plan.springs()) {
            int i=id;
            while(plan.points().get(plan.points().get(i).next()).next()>=0) i=plan.points().get(i).next();
            groups.computeIfAbsent(i,k->new ArrayList<>()).add(id);
        }
        var used=new HashSet<OutletSurvey.Pos>();
        for(var entry:groups.entrySet()) {
            var sources=entry.getValue();
            var tree=new ValleyTree(plan,sources,surface,sea);
            if(!tree.inside()) {
                System.out.printf((kind.equals("TREE")?"BOUNDARY":"SHORTEDGE")+",%s,%d,%d%n",seed,entry.getKey(),sources.size());
                continue;
            }
            int budget=0;
            while(budget<=6 && tree.solve(budget,budget).isEmpty()) budget++;
            if(budget>6) throw new AssertionError("unresolved tree");
            var result=tree.solve(budget,budget).orElseThrow();
            check(result.equals(new ValleyTree(plan,sources.reversed(),surface,sea).solve(budget,budget).orElseThrow()));
            var water=result.water();
            var roots=new ArrayList<OutletSurvey.Pos>();
            for(int source:sources) {
                var a=plan.points().get(source);
                roots.add(new OutletSurvey.Pos(a.x(),a.z()));
            }
            flood(water,roots,-1);
            var mouth=plan.points().get(plan.points().get(entry.getKey()).next());
            var exit=water.keySet().stream().min(Comparator.comparingInt(p->
                    Math.abs(p.x()-mouth.x())+Math.abs(p.z()-mouth.z()))).orElseThrow();
            check(water.get(exit)==sea);
            flood(water,List.of(exit),1);
            check(result.opposed()==0);
            int touch=0;
            for(var e:water.entrySet()) {
                if(used.contains(e.getKey())) touch++;
                for(int k=0;k<4;k++) {
                    var p=SlopeAudit.side(e.getKey(),k);
                    if(used.contains(p)) touch++;
                    var y=water.get(p);
                    if(y!=null) check(Math.abs(y-e.getValue())<=1);
                }
            }
            check(touch==0);
            used.addAll(water.keySet());
            System.out.printf(kind+",%s,%d,%d,%d,%d,%d,%d,%d,%d%n",seed,entry.getKey(),sources.size(),water.size(),
                    budget,result.raise(),result.lower(),result.opposed(),touch);
        }
    }
    public static void main(String[] args)throws Exception {
        for(String f:args) test(Path.of(f));
    }
}
