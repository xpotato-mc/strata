package dev.xpotato.mc.strata;

import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

public final class BankLiftAudit {
    static String verify(WideAudit.Trial t,GradeReach.Plan plan,int lift,int cut) {
        var terrain=new HashMap<>(t.terrain());
        var wet=new HashSet<Pos>();
        var banks=new HashMap<Pos,Integer>();
        for(int i=0;i<=64;i++) {
            var s=plan.sections().get(i);
            for(int k=s.left();k<=s.right();k++) {
                var p=t.reach().at(i,k);
                wet.add(p);
                for(int d=0;d<4;d++) {
                    var q=SlopeAudit.side(p,d);
                    if(i==0 && q.equals(t.reach().at(-1,k)) || i==64 && q.equals(t.reach().at(65,k))) continue;
                    banks.merge(q,s.stage(),Math::max);
                }
            }
        }
        int blocks=0;
        for(var e:banks.entrySet()) {
            if(wet.contains(e.getKey())) continue;
            var c=terrain.get(e.getKey());
            int delta=e.getValue()-c.floor();
            if(delta<=0) continue;
            if(delta>lift || c.at(c.floor())!='S') throw new AssertionError("unsupported bank");
            for(int j=1;j<=delta;j++) if(c.at(c.floor()+j)!='A') throw new AssertionError("occupied bank");
            blocks+=delta;
            terrain.put(e.getKey(),new GradePreview.Column(e.getValue(),
                    c.blocks().substring(delta,8)+"S".repeat(delta)+c.blocks().substring(8+delta)));
        }
        ReachAudit.verify(t.reach(),plan,terrain,t.start(),t.end(),11,4,cut,false);
        int lateral=0,run=0;
        for(int side:new int[]{-1,1}) {
            int streak=0;
            for(int i=0;i<=64;i++) {
                var s=plan.sections().get(i);
                var p=t.reach().at(i,side<0?s.left()-1:s.right()+1);
                int added=Math.max(0,s.stage()-t.terrain().get(p).floor());
                lateral+=added;
                streak=added==0?0:streak+1;
                run=Math.max(run,streak);
            }
        }
        if(lateral>blocks) throw new AssertionError("bank accounting");
        return blocks+","+lateral+","+run;
    }
    public static void main(String[] args)throws Exception {
        for(String f:args) {
            var file=Path.of(f);
            long seed=Long.parseLong(file.getFileName().toString().replace(".cache9",""));
            var plan=DrainageSnapshot.load(file,seed,45,62).orElseThrow();
            for(int i:GradePreview.eligible(plan)) {
                var a=plan.nodes().get(i);
                var b=plan.nodes().get(a.next());
                var area=SlopeAudit.read(file.resolveSibling(seed+"_"+i+".reach11"));
                var reach=GradePreview.channel(plan,i,area::get);
                var trial=new WideAudit.Trial(reach,area,a.y(),b.y());
                var line=new StringBuilder("LIFT,"+seed+","+i);
                for(int cut=4;cut<=5;cut++) {
                    String metric=null;
                    for(int lift=0;lift<=2;lift++) {
                        if(metric==null) {
                            var solution=(lift==0?reach:reach.trialBanks(lift)).solve(11,4,cut,false);
                            if(solution.isPresent()) metric=verify(trial,solution.get(),lift,cut);
                        }
                        line.append(",").append(metric==null?"-1,-1,-1":metric);
                    }
                }
                System.out.println(line);
            }
        }
    }
}
