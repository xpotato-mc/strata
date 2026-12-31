package dev.xpotato.mc.strata;

import java.util.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

public final class WideAudit {
    record Trial(GradeReach reach,Map<Pos,GradePreview.Column> terrain,int start,int end) {
        boolean test(int radius,int gap,int cut,boolean free) {
            var plan=reach.solve(radius,gap,cut,free);
            plan.ifPresent(p->ReachAudit.verify(reach,p,terrain,start,end,radius,gap,cut,free));
            return plan.isPresent();
        }
        boolean shift(boolean free,int sea) {
            for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) {
                int a=start+i,b=end+j;
                if(a<b || b<=sea || i==0 && j==0) continue;
                if(new Trial(reach.levels(a,b),terrain,a,b).test(11,4,4,free)) return true;
            }
            return false;
        }
    }
    static void check(Path file) throws Exception {
        long seed=Long.parseLong(file.getFileName().toString().replace(".cache9",""));
        var snapshot=DrainageSnapshot.load(file,seed,45,62).orElseThrow();
        int accepted=0;
        var all=new HashMap<Pos,GradePreview.Column>();
        for(int i:GradePreview.eligible(snapshot)) {
            var a=snapshot.nodes().get(i);var b=snapshot.nodes().get(a.next());
            var area=SlopeAudit.read(file.resolveSibling(seed+"_"+i+".reach11"));
            area.forEach((pos,col)->{
                var prev=all.put(pos,col);
                if(prev!=null && !prev.equals(col)) throw new AssertionError("inconsistent overlap");
            });
            var old=SlopeAudit.read(file.resolveSibling(seed+"_"+i+".reach10"));
            if(area.size()!=1725 || old.size()!=483 || !area.entrySet().containsAll(old.entrySet()))
                throw new AssertionError("survey mismatch");
            var reach=GradePreview.channel(snapshot,i,area::get);
            var t=new Trial(reach,area,a.y(),b.y());
            int min=0;
            for(int r:new int[]{1,2,4,7,11}) {
                if(t.test(r,4,4,false)) { if(min==0) min=r; }
                else if(min!=0) throw new AssertionError("lost narrower path");
            }
            boolean ok=min!=0;
            if(ok) accepted++;
            boolean free=t.test(11,4,4,true);
            if(ok && (!free || !reach.solve(11,4,4,false).equals(reach.solve(11,4,4,false))))
                throw new AssertionError("unstable");
            boolean shift=ok || t.shift(false,snapshot.sea());
            boolean both=free || shift || t.shift(true,snapshot.sea());
            int cut=ok?4:0;
            for(int c=5;cut==0 && c<=7;c++) if(t.test(11,4,c,false)) cut=c;
            boolean dense=ok || t.test(11,1,4,false);
            int lanes=3;
            if(!ok) {
                for(lanes=2;lanes>0;lanes--) {
                    var stream=reach.solve(11,4,4,false,lanes);
                    if(stream.isEmpty()) continue;
                    ReachAudit.verify(reach,stream.get(),area,a.y(),b.y(),11,4,4,false,64,lanes);
                    break;
                }
            }
            System.out.printf("LANES,%d,%d,%d%n",seed,i,lanes);
            System.out.printf("WIDE,%d,%d,%d,%d,%d,%d,%b,%b,%b,%d,%b%n",seed,i,a.next(),
                a.y(),b.y(),min,free,shift,both,cut,dense);
        }
        int paired=pairs(snapshot,all);
        var joined=file.resolveSibling(seed+".pairs11.csv");
        if(GradePreview.pairs(joined,snapshot,all::get)!=paired ||
                Files.readAllLines(joined).size()!=1+129*paired) throw new AssertionError("pairs");
        var dest=file.resolveSibling(seed+".grade11.csv");
        if(GradePreview.write(dest,snapshot,all::get,11)!=accepted ||
                Files.readAllLines(dest).size()!=1+65*accepted) throw new AssertionError("preview");
    }
    // Overlapping pairs are independent experiments, never applied together.
    static int pairs(DrainageSnapshot plan,Map<Pos,GradePreview.Column> map) {
        int passed=0;
        var nodes=plan.nodes();
        var eligible=new LinkedHashSet<>(GradePreview.eligible(plan));
        int[] incoming=new int[nodes.size()];
        for(var n:nodes) if(n.next()>=0 && (n.flags()&1)!=0) incoming[n.next()]++;
        for(int i:eligible) {
            var a=nodes.get(i);
            if(!eligible.contains(a.next()) || incoming[a.next()]!=1) continue;
            var b=nodes.get(a.next());
            var c=nodes.get(b.next());
            if(a.x()+c.x()!=2*b.x() || a.z()+c.z()!=2*b.z()) continue;
            var joint=new GradeReach(new Pos(a.x(),a.z()),new Pos(c.x(),c.z()),a.y(),c.y(),
                    new GradeReach.Terrain(){
                public int floor(Pos p){return map.get(p).floor();}
                public char at(Pos p,int y){return map.get(p).at(y);}
            });
            boolean first=GradePreview.channel(plan,i,map::get).solve(11,4,4,false).isPresent();
            boolean second=GradePreview.channel(plan,a.next(),map::get).solve(11,4,4,false).isPresent();
            var result=joint.solve(11,4,4,false);
            if(first && second && result.isEmpty()) throw new AssertionError("broken seam");
            if(result.isPresent()) passed++;
            result.ifPresent(p->ReachAudit.verify(joint,p,map,a.y(),c.y(),11,4,4,false,128));
            System.out.printf("PAIR,%d,%d,%d,%d,%b,%b,%b,%d,%d%n",plan.seed(),i,a.next(),b.next(),
                first,second,result.isPresent(),b.y(),result.map(p->p.sections().get(64).stage()).orElse(-1));
        }
        return passed;
    }
    static void synthetic() {
        for(int sign:new int[]{-1,1}) {
            var map=new HashMap<Pos,GradePreview.Column>();
            var c=new GradeReach(new Pos(0,0),new Pos(64,0),80,80,new GradeReach.Terrain(){
                public int floor(Pos p){return map.get(p).floor();}
                public char at(Pos p,int y){return map.get(p).at(y);}
            });
            var ground=new GradePreview.Column(80,"SSSSSSSSAAAA");
            var hill=new GradePreview.Column(83,"SSSSSSSSAAAA");
            for(int i=0;i<=64;i++) for(int j=-12;j<=12;j++)
                map.put(c.at(i,j),Math.abs(j-sign*Math.min(i,64-i)/4)<=2?ground:hill);
            var t=new Trial(c,map,80,80);
            if(t.test(2,4,4,false) || !t.test(11,4,4,false)) throw new AssertionError("bend");
            map.put(c.at(0,0),hill);
            if(t.test(11,4,4,false) || !t.test(11,4,5,false)) throw new AssertionError("deep port");
            map.put(c.at(0,0),ground);
            map.put(c.at(0,2),new GradePreview.Column(80,"SSSSSSASAAAA"));
            if(t.test(11,4,4,false)) throw new AssertionError("open bank");
        }
    }
    public static void main(String[] args)throws Exception {
        synthetic();
        for(String f:args) check(Path.of(f));
    }
}
