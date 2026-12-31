package dev.xpotato.mc.strata;

import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;

public final class EvolutionAudit {
    record Score(BitSet good,BitSet sources,int held,int unknown) {}
    static Score score(DrainageMesh mesh,Result plan,int sea,BitSet starts,int fine) {
        var grades=ChannelProfile.solve(mesh,plan,sea);
        BitSet good=new BitSet(),sources=new BitSet();
        int held=0,unknown=0;
        for(int i=0;i<fine;i++) {
            var c=plan.cells().get(i);
            if(c.end()==End.UNKNOWN) unknown++;
            if(!c.river()) continue;
            if(!grades.get(i).allowed()) held++;
            else {
                good.set(i);
                if(starts.get(i) && c.end()==End.SEA) sources.set(i);
            }
        }
        return new Score(good,sources,held,unknown);
    }
    static int missing(BitSet a,BitSet b) {
        var diff=(BitSet)a.clone();
        diff.andNot(b);
        return diff.cardinality();
    }
    static void report(String seed,String mode,Score base,Score s, int total,int edits,LandscapeEvolution.Budget b) {
        System.out.printf("EV,%s,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",
                seed,mode,total,s.sources.cardinality(),missing(base.sources,s.sources),missing(s.sources,base.sources),
                s.good.cardinality(),s.held,missing(base.good,s.good),s.unknown,edits,b.rain(),b.cut(),
                b.deposited(),b.trapped(),b.marine(),b.unresolved());
    }
    // Batches only propose edits. Every decision recomputes the entire connected
    // mesh, including previously accepted edits. Never splice drainage graphs.
    static void selective(String seed,DrainageMesh mesh,int sea,int width,BitSet starts,Score base,
                          LandscapeEvolution.Trial trial) {
        var groups=new TreeMap<Integer,Map<Integer,Sample>>();
        trial.edits().forEach((i,s)->groups.computeIfAbsent((i/width/16)*width+i%width/16,
                k->new TreeMap<>()).put(i,s));
        var accepted=new TreeMap<Integer,Sample>();
        Score current=base;
        for(var batch:groups.values()) {
            var union=new TreeMap<>(accepted);
            union.putAll(batch);
            var candidate=mesh.withSamples(union);
            var plan=integrated(candidate,sea);
            var score=score(candidate,plan,sea,starts,width*width);
            if(missing(current.sources,score.sources)>0 || missing(current.good,score.good)>0
                    || score.held>current.held || score.unknown>current.unknown) continue;
            if(score.sources.equals(current.sources) && score.good.equals(current.good)
                    && score.held==current.held) continue;
            DrainageChecks.verify(plan,width,sea,candidate);
            DrainageChecks.checkCurves(candidate,plan,new ChannelCurve(candidate,plan,Long.parseLong(seed),sea),sea);
            current=score;
            accepted=union;
        }
        report(seed,"SELECT",base,current,starts.cardinality(),accepted.size(),
                new LandscapeEvolution.Budget(0,0,0,0,0,0,0));
    }
    static void replay(Path path) throws Exception {
        var seed=path.getFileName().toString().replace(".grid","");
        var g=DrainageAtlas.read(path);
        var m=g.mesh();
        int sea=g.sea(),fine=g.width()*g.width();
        m.connect(DrainageAtlas.detail(path.resolveSibling(seed+".detail"),g),true,true);
        var old=integrated(m,sea);
        BitSet starts=new BitSet(),incoming=new BitSet(),ocean=new BitSet();
        for(var c:old.cells()) if((c.river() || c.lake()>=0) && c.next()>=0) incoming.set(c.next());
        for(int i=0;i<fine;i++) if(old.cells().get(i).river() && !incoming.get(i)) starts.set(i);
        var choice=BasinChecks.replay(path);
        var mesh=choice.mesh();
        var base=score(mesh,choice.plan(),sea,starts,fine);
        report(seed,"V6C",base,base,starts.cardinality(),0,new LandscapeEvolution.Budget(0,0,0,0,0,0,0));
        var lines=Files.readAllLines(path.resolveSibling(seed+".relief"));
        int[] uplift=new int[mesh.size()];
        for(int i=0;i<mesh.size();i++) {
            if(choice.plan().cells().get(i).ocean()) ocean.set(i);
            var a=lines.get(i).split(" ");
            var v=mesh.at(i);
            if(v.x()!=Integer.parseInt(a[0]) || v.z()!=Integer.parseInt(a[1]) ||
                    v.sample().ground()!=Integer.parseInt(a[6])) throw new AssertionError("trace mismatch");
            uplift[i]=v.sample().ground()-Integer.parseInt(a[2]);
        }
        for(var mode:LandscapeEvolution.Mode.values()) {
            var trial=LandscapeEvolution.simulate(mesh,sea,ocean,uplift,mode);
            var candidate=mesh.withSamples(trial.edits());
            var plan=integrated(candidate,sea);
            DrainageChecks.verify(plan,g.width(),sea,candidate);
            DrainageChecks.checkCurves(candidate,plan,new ChannelCurve(candidate,plan,Long.parseLong(seed),sea),sea);
            report(seed,mode.name(),base,score(candidate,plan,sea,starts,fine),starts.cardinality(),
                    trial.edits().size(),trial.budget());
            if(mode==LandscapeEvolution.Mode.SILL)
                selective(seed,mesh,sea,g.width(),starts,base,trial);
        }
    }
    static void fixtures() {
        int width=13;
        var samples=new Sample[width*width];
        var uplift=new int[samples.length];
        var ocean=new BitSet();
        for(int i=0;i<samples.length;i++) {
            int x=i%width,z=i/width;
            int h=x==12?58:65+(11-x)*3+Math.abs(z-6)*6;
            if(x==12) ocean.set(i);
            if(x==5 && z==6) h=59;
            samples[i]=new Sample(h,18,h<62,x==12);
            uplift[i]=6;
        }
        var mesh=new DrainageMesh(width,64,samples);
        for(var mode:LandscapeEvolution.Mode.values()) {
            var a=LandscapeEvolution.simulate(mesh,62,ocean,uplift,mode);
            if(!a.equals(LandscapeEvolution.simulate(mesh,62,ocean,uplift,mode))
                    || a.edits().containsKey(6*width+5) || a.budget().cut()==0
                    || a.budget().rain()!=6L*18*samples.length) throw new AssertionError(mode);
            for(int i:a.edits().keySet()) if(mesh.edge(i) || ocean.get(i))
                throw new AssertionError("protected");
        }
    }
    public static void main(String[] args) throws Exception {
        fixtures();
        if(args.length==0) throw new IllegalArgumentException("missing grid");
        for(String f:args) replay(Path.of(f));
    }
}
