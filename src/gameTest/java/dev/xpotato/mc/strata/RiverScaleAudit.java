package dev.xpotato.mc.strata;

import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.RiverScale.*;

public final class RiverScaleAudit {
    static void check(boolean ok) {if(!ok) throw new AssertionError("scale");}
    static void test(Path path)throws Exception {
        var grid=DrainageAtlas.read(path);
        int w=grid.width(),sea=grid.sea();
        var data=new DrainagePlan.Sample[w*w];
        for(int i=0;i<data.length;i++) data[i]=grid.mesh().at(i).sample();
        var plan=new ValleyNetwork(w,sea,data).solve(4,512);
        var land=new ContinentalRelief(w,data,plan);
        var kinds=classify(plan);
        int[] counts=new int[3],forms=new int[Form.values().length];
        int passed=0,held=0,trees=0,total=0,falls2=0,falls3=0,torrents=0;
        String seed=path.getFileName().toString().replace(".grid","");
        var groups=new TreeMap<Integer,List<Integer>>();
        for(int s:plan.springs()) {
            int i=s;
            while(plan.points().get(plan.points().get(i).next()).next()>=0) i=plan.points().get(i).next();
            groups.computeIfAbsent(i,k->new ArrayList<>()).add(s);
        }
        for(var e:kinds.entrySet()) {
            var b=kinds.get(plan.points().get(e.getKey()).next());
            counts[e.getValue().kind().ordinal()]++;
            if(b!=null) check(e.getValue().kind().ordinal()<=b.kind().ordinal());
        }
        var used=new HashSet<Pos>();
        for(var entry:groups.entrySet()) {
            var sources=entry.getValue();
            var tree=new ValleyTree(plan,sources,land,sea);
            if(!tree.inside()) {held+=sources.size();continue;}
            var base=tree.solve(0,0).or(()->tree.solve(1,1)).orElseThrow().water();
            var shape=shape(plan,sources,kinds,land,base);
            check(shape.equals(shape(plan,sources.reversed(),kinds,land,base)));
            var stages=new HashMap<Pos,Integer>();
            for(var e:shape.water().entrySet()) {
                var p=e.getKey();var c=e.getValue();
                forms[c.form().ordinal()]++;
                if(c.form()==Form.FALL || c.form()==Form.TORRENT) {
                    check(c.kind()==Kind.STREAM && !shape.locked().contains(p));
                    int direction=-1;
                    for(int k=0;k<4;k++) {
                        var b=shape.water().get(side(p,k));
                        if(b!=null && b.y()<c.y()) {check(direction<0);direction=k;}
                    }
                    check(direction>=0);
                    int dx=side(p,direction).x()-p.x(),dz=side(p,direction).z()-p.z();
                    var prev=shape.water().get(new Pos(p.x()-dx,p.z()-dz));
                    if(c.form()==Form.FALL || prev.form()!=Form.TORRENT) {
                        int drop=c.y()-shape.water().get(side(p,direction)).y();
                        boolean rapid=c.form()==Form.TORRENT;
                        if(rapid) {check(drop==1);torrents++;}
                        else if(drop==2) falls2++;
                        else {check(drop==3);falls3++;}
                        for(int t=-3;t<=4;t++) {
                            var v=new Pos(p.x()+dx*t,p.z()+dz*t);
                            int expected=c.y()-(rapid?Math.clamp(t,0,3):t>0?drop:0);
                            check(shape.water().get(v).y()==expected);
                            check(!shape.water().containsKey(new Pos(v.x()+dz,v.z()-dx)));
                            check(!shape.water().containsKey(new Pos(v.x()-dz,v.z()+dx)));
                        }
                    }
                }
                stages.put(p,c.y());
                check(!used.contains(p));
                for(int k=0;k<4;k++) {
                    var q=side(p,k);var b=shape.water().get(q);
                    check(!used.contains(q));
                    if(b==null) continue;
                    if(c.y()>b.y()+1) check(shape.lips().contains(p) && c.kind()==Kind.STREAM && b.kind()==Kind.STREAM);
                    var other=shape.water().get(side(p,(k+2)%4));
                    check(other==null || b.y()<=c.y() || other.y()<=c.y());
                }
            }
            for(int id:sources) {
                for(int j=id;plan.points().get(j).next()>=0;j=plan.points().get(j).next()) {
                    var a=plan.points().get(j);var b=plan.points().get(a.next());
                    if(kinds.get(j).kind()==Kind.STREAM) continue;
                    for(int k=0;k<=64;k++) {
                        var p=ValleyGrade.at(a,b,k);
                        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {
                            var v=new Pos(p.x()+x,p.z()+z);
                            if(base.containsKey(v)) check(base.get(v).equals(stages.get(v)));
                        }
                    }
                }
            }
            for(var p:shape.locked()) check(base.get(p).equals(stages.get(p)));
            used.addAll(stages.keySet());
            var roots=new ArrayList<Pos>();
            for(int s:sources) {
                var a=plan.points().get(s);
                roots.add(new Pos(a.x(),a.z()));
            }
            ValleyNetworkAudit.flood(stages,roots,-1);
            var m=plan.points().get(plan.points().get(entry.getKey()).next());
            var end=stages.keySet().stream().min(Comparator.comparingInt(p->Math.abs(p.x()-m.x())+Math.abs(p.z()-m.z()))).orElseThrow();
            check(stages.get(end)==sea);
            ValleyNetworkAudit.flood(stages,List.of(end),1);
            passed+=sources.size();trees++;total+=stages.size();
        }
        var csv=path.resolveSibling(seed+".streams13.csv");
        check(write(csv,plan,land,sea)==trees);
        try(var lines=Files.lines(csv)) {check(lines.count()==1+total);}
        System.out.printf("SCALE,%s,%d,%d,%d,%d,%d,%d,%d",seed,trees,passed,held,total,counts[0],counts[1],counts[2]);
        for(int value:forms) System.out.print(","+value);
        System.out.printf(",%d,%d,%d%n",falls2,falls3,torrents);
    }
    public static void main(String[] args)throws Exception {for(String f:args) test(Path.of(f));}
}
