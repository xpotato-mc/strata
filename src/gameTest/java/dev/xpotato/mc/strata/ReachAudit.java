package dev.xpotato.mc.strata;

import java.util.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

public final class ReachAudit {
    private static void require(boolean pass) { if(!pass) throw new AssertionError("invalid profile"); }
    // Recreate the whole water mask and check all external faces except the
    // two explicit ports. Do not reuse the solver's volume or fits predicates.
    static void verify(GradeReach channel,GradeReach.Plan plan,Map<Pos,GradePreview.Column> terrain,int start,int end) {
        verify(channel,plan,terrain,start,end,2,4,4,false,plan.sections().size()-1);
    }
    static void verify(GradeReach channel,GradeReach.Plan plan,Map<Pos,GradePreview.Column> terrain,
                       int start,int end,int radius,int gap,int limit,boolean floating) {
        verify(channel,plan,terrain,start,end,radius,gap,limit,floating,64);
    }
    static void verify(GradeReach channel,GradeReach.Plan plan,Map<Pos,GradePreview.Column> terrain,
                       int start,int end,int radius,int gap,int limit,boolean floating,int length) {
        verify(channel,plan,terrain,start,end,radius,gap,limit,floating,length,3);
    }
    static void verify(GradeReach channel,GradeReach.Plan plan,Map<Pos,GradePreview.Column> terrain,
                       int start,int end,int radius,int gap,int limit,boolean floating,int length,int lanes) {
        require(length==64 || length==128);
        var wet=new HashMap<Pos,Integer>();
        var ports=new HashSet<Pos>();
        int y=start,previous=0,actual=0;
        require(plan.sections().size()==length+1);
        for(int i=0;i<=length;i++) {
            var s=plan.sections().get(i);
            require(s.right()-s.left()>=lanes-1 && s.right()-s.left()<=4 && s.left()>=-radius && s.right()<=radius);
            if(i==0 || i==length) require(floating?s.right()-s.left()==2:s.left()==-1 && s.right()==1);
            if(i>0) {
                var a=plan.sections().get(i-1);
                require(Math.min(a.right(),s.right())-Math.max(a.left(),s.left())>=lanes-1);
            }
            if(s.stage()!=y) {
                require(i-previous>=gap && length+1-i>=gap && s.stage()==y-1);
                previous=i;
            }
            if(i==0) require(s.stage()==start);
            y=s.stage();
            for(int k=s.left();k<=s.right();k++) {
                Pos p=channel.at(i,k);
                require(wet.put(p,y)==null);
                if(i==0 || i==length) ports.add(channel.at(i==0?-1:length+1,k));
                var m=terrain.get(p);
                require(m.at(y-2)=='S' && m.floor()<=y+limit-2 && m.floor()>=y-2);
                for(int h=y-1;h<=Math.max(y+3,m.floor());h++) {
                    require(m.at(h)=='S' || m.at(h)=='A');
                    if(m.at(h)=='S') actual++;
                }
            }
        }
        require(y==end && actual==plan.volume());
        for(var e:wet.entrySet()) for(int k=0;k<4;k++) {
            var p=SlopeAudit.side(e.getKey(),k);
            int h=e.getValue();
            if(wet.containsKey(p)) require(Math.abs(wet.get(p)-h)<=1);
            else if(!ports.contains(p)) require(terrain.get(p).at(h)=='S' && terrain.get(p).at(h-1)=='S');
        }
    }
    static void check(Path file) throws Exception {
        long seed=Long.parseLong(file.getFileName().toString().replace(".cache9",""));
        var snapshot=DrainageSnapshot.load(file,seed,45,62).orElseThrow();
        var all=new HashMap<Pos,GradePreview.Column>();
        int count=0;
        var passed=new TreeMap<Integer,GradeReach.Plan>();
        for(int i:GradePreview.eligible(snapshot)) {
            var a=snapshot.nodes().get(i);var b=snapshot.nodes().get(a.next());
            var area=SlopeAudit.read(file.resolveSibling(seed+"_"+i+".reach10"));
            require(area.size()==483);
            for(var e:area.entrySet()) {
                var old=all.put(e.getKey(),e.getValue());
                require(old==null || old.equals(e.getValue()));
            }
            var channel=GradePreview.channel(snapshot,i,area::get);
            var baseline=channel.solve(false,4,4);
            var trial=channel.solve(true,4,4);
            require(baseline.isEmpty() || trial.isPresent());
            var plan=trial.orElse(null);
            if(plan!=null) {
                count++;
                passed.put(i,plan);
                verify(channel,plan,area,a.y(),b.y());
                require(trial.equals(channel.solve(true,4,4)));
            }
            System.out.printf("REACH,%d,%d,%d,%d,%d,%b,%b,%d,%d%n",seed,i,a.next(),a.y(),b.y(),
                    baseline.isPresent(),trial.isPresent(),plan==null?0:plan.volume(),plan==null?0:plan.maxCut());
        }
        for(var e:passed.entrySet()) {
            int id=e.getKey();
            var a=snapshot.nodes().get(id);
            if(!passed.containsKey(a.next())) continue;
            var b=snapshot.nodes().get(a.next());
            var c=snapshot.nodes().get(b.next());
            if(b.x()-a.x()!=c.x()-b.x() || b.z()-a.z()!=c.z()-b.z()) continue;
            var pair=new GradeReach(new Pos(a.x(),a.z()),new Pos(c.x(),c.z()),a.y(),c.y(),new GradeReach.Terrain() {
                public int floor(Pos p){ return all.get(p).floor(); }
                public char at(Pos p,int y){ return all.get(p).at(y); }
            });
            var line=new ArrayList<>(e.getValue().sections());
            var tail=passed.get(a.next());
            require(line.getLast().equals(tail.sections().getFirst()));
            line.addAll(tail.sections().subList(1,65));
            int overlap=0;
            for(int offset=-1;offset<=1;offset++) for(int h=b.y()-1;h<=b.y()+3;h++)
                if(all.get(pair.at(64,offset)).at(h)=='S') overlap++;
            var merged=new GradeReach.Plan(line,e.getValue().volume()+tail.volume()-overlap,
                    Math.max(e.getValue().maxCut(),tail.maxCut()));
            verify(pair,merged,all,a.y(),c.y());
            System.out.printf("PAIR,%d,%d,%d,%d,%d,%d,%d,%d%n",seed,id,a.next(),b.next(),a.y(),b.y(),c.y(),merged.maxCut());
        }
        var dest=file.resolveSibling(seed+".grade10.csv");
        require(GradePreview.write(dest,snapshot,all::get)==count);
        require(Files.readAllLines(dest).size()==1+65*count);
    }
    public static void main(String[] args)throws Exception {
        for(String f:args) check(Path.of(f));
    }
}
