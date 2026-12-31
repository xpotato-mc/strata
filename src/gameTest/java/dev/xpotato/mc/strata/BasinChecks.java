package dev.xpotato.mc.strata;
import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;

public class BasinChecks {
    // Falsification only. A 16-block lattice can reject a leaky coarse
    // proposal, never certify a watertight shoreline at block resolution.
    static void shoreline(Path file,OutletSurvey.Terrain terrain) throws java.io.IOException {
        var grid=DrainageAtlas.read(file);
        var mesh=grid.mesh();
        int sea=grid.sea();
        mesh.connect(DrainageAtlas.detail(file.resolveSibling(file.getFileName().toString().replace(".grid",".detail")),grid),true,true);
        var r=integrated(mesh,sea);
        var trial=BasinPreparation.evaluate(mesh,sea,r,BasinPreparation.Mode.SPILL,4);
        var cache=new LinkedHashMap<OutletSurvey.Pos,Sample>();
        var output=new ArrayList<String>();
        for(var lake:r.lakes()) {
            if(lake.cells().stream().noneMatch(i->mesh.at(i).sample().wet() && !trial.terrain().at(i).sample().wet())) continue;
            var result=traceShore(mesh,lake,16,cache,terrain,12000);
            if(result.equals("BOUNDED")) {
                var fine=traceShore(mesh,lake,4,cache,terrain,12000);
                result="FINE_"+fine;
            }
            output.add(lake.id()+" "+result+" "+cache.size());
        }
        Files.write(file.resolveSibling(file.getFileName().toString().replace(".grid",".rim")),output);
        System.out.println("SHORE "+file+" lakes="+output.size()+" samples="+cache.size());
    }

    static String traceShore(DrainageMesh mesh,Lake lake,int step,Map<OutletSurvey.Pos,Sample> cache,
            OutletSurvey.Terrain terrain,int limit) {
        var footprint=new HashSet<OutletSurvey.Pos>();
        var queue=new ArrayDeque<OutletSurvey.Pos>();
        var seen=new HashSet<OutletSurvey.Pos>();
        for(int i:lake.cells()) {
            var v=mesh.at(i);
            var p=new OutletSurvey.Pos(v.x(),v.z());
            footprint.add(p);
            if(v.sample().wet()) queue.add(p);
        }
        int count=0;
        int[] d={step,0,-step,0,step};
        while(!queue.isEmpty()) {
            var p=queue.remove();
            if(!seen.add(p)) continue;
            if(!cache.containsKey(p) && cache.size()>=limit) return "BUDGET";
            var s=cache.computeIfAbsent(p,k->terrain.sample(k.x(),k.z()));
            if(s.ground()>=lake.stage()) continue;
            if(s.marine()) return "MARINE";
            int x=Math.floorDiv(p.x()+32,64)*64,z=Math.floorDiv(p.z()+32,64)*64;
            if(!footprint.contains(new OutletSurvey.Pos(x,z))) {
                // A block beyond the coarse shoreline can still be contained.
                // Fail on a different submerged 64-grid anchor, not on the
                // first disagreement with nearest-neighbour interpolation.
                if(x==p.x() && z==p.z()) return "OTHER";
                boolean close=false;
                for(int dx=-64;dx<=64;dx+=64) for(int dz=-64;dz<=64;dz+=64)
                    if(footprint.contains(new OutletSurvey.Pos(x+dx,z+dz))) close=true;
                if(!close) return "ESCAPE";
            }
            count++;
            for(int k=0;k<4;k++) queue.add(new OutletSurvey.Pos(p.x()+d[k],p.z()+d[k+1]));
        }
        for(var p:footprint) if(!seen.contains(p)) return "SPLIT";
        return count==0?"EMPTY":"BOUNDED";
    }

    static void gaps(Path file,OutletSurvey.Terrain terrain) throws java.io.IOException {
        var grid=DrainageAtlas.read(file);
        var mesh=grid.mesh();
        int sea=grid.sea();
        var known=DrainageAtlas.detail(file.resolveSibling(file.getFileName().toString().replace(".grid",".detail")),grid);
        mesh.connect(known,true,true);
        var r=integrated(mesh,sea);
        var survey=new OutletSurvey(mesh,sea,terrain,OutletRepair.LIMIT);
        var links=survey.gaps(r,known);
        var output=new ArrayList<String>();
        survey.samples.forEach((p,s)->output.add(p.x()+" "+p.z()+" "+s.ground()+" "+(s.wet()?(s.marine()?2:1):0)));
        Files.write(file.resolveSibling(file.getFileName().toString().replace(".grid",".gaps")),output);
        System.out.println("GAPS "+file+" samples="+output.size()+" links="+links.size());
    }
    static OutletRepair.Choice replay(Path file) throws java.io.IOException {
        var g=DrainageAtlas.read(file);
        var m=g.mesh();
        int sea=g.sea();
        String seed=file.getFileName().toString().replace(".grid","");
        var known=DrainageAtlas.detail(file.resolveSibling(seed+".detail"),g);
        m.connect(known,true,true);
        var base=integrated(m,sea);
        var data=new HashMap<OutletSurvey.Pos,Sample>();
        for(var line:Files.readAllLines(file.resolveSibling(seed+".gaps"))) {
            var s=line.split(" ");
            data.put(new OutletSurvey.Pos(Integer.parseInt(s[0]),Integer.parseInt(s[1])),
                    new Sample(Integer.parseInt(s[2]),0,!s[3].equals("0"),s[3].equals("2")));
        }
        var survey=new OutletSurvey(m,sea,(x,z)->Objects.requireNonNull(data.get(new OutletSurvey.Pos(x,z))),OutletRepair.LIMIT);
        var proposals=survey.gaps(base,known);
        var chosen=OutletRepair.select(m,sea,base,proposals);
        var plan=chosen.plan();
        var grades=ChannelProfile.solve(chosen.mesh(),plan,sea);
        DrainageChecks.verify(plan,g.width(),sea,chosen.mesh());
        DrainageChecks.checkCurves(chosen.mesh(),plan,new ChannelCurve(chosen.mesh(),plan,Long.parseLong(seed),sea),sea);
        var original=ChannelProfile.solve(m,base,sea);
        var incoming=new BitSet(m.size());
        for(var c:base.cells()) if((c.river() || c.lake()>=0) && c.next()>=0) incoming.set(c.next());
        int starts=0,prior=0,current=0;
        for(int i=0;i<g.width()*g.width();i++) if(base.cells().get(i).river() && !incoming.get(i)) {
            starts++;
            boolean was=base.cells().get(i).end()==End.SEA && original.get(i).allowed();
            boolean now=plan.cells().get(i).river() && plan.cells().get(i).end()==End.SEA && grades.get(i).allowed();
            if(was && !now) throw new AssertionError("lost source "+seed+" "+i);
            if(was) prior++;
            if(now) current++;
        }
        System.out.println("SOURCES,"+seed+","+starts+","+prior+","+current);
        int ok=0,held=0;
        for(int i=0;i<g.width()*g.width();i++) if(plan.cells().get(i).river()) {
            if(grades.get(i).allowed()) ok++;
            else held++;
        }
        System.out.println("REPLAY,"+seed+","+survey.samples.size()+","+proposals.size()+","+chosen.accepted().size()+","+ok+","+held);
        return chosen;
    }
    static void fixtures() {
        var samples=new Sample[81];
        Arrays.fill(samples,new Sample(20,0,false,false));
        samples[40]=new Sample(6,300,true,false);
        var mesh=new DrainageMesh(9,64,samples);
        var lake=new Lake(40,12,12,41,List.of(40),List.of(),Type.SOURCE);
        OutletSurvey.Terrain closed=(x,z)->Math.max(Math.abs(x),Math.abs(z))<24 ?
                new Sample(7,0,true,false):new Sample(16,0,false,false);
        OutletSurvey.Terrain channel=(x,z)->z==0 && x>=0 ? new Sample(8,0,true,false):closed.sample(x,z);
        for(int step:new int[]{4,16}) {
            if(!traceShore(mesh,lake,step,new HashMap<>(),closed,2000).equals("BOUNDED"))
                throw new AssertionError("closed basin");
            if(!traceShore(mesh,lake,step,new HashMap<>(),channel,2000).equals("OTHER"))
                throw new AssertionError("missed escape");
            if(!traceShore(mesh,lake,step,new HashMap<>(),closed,1).equals("BUDGET"))
                throw new AssertionError("budget");
        }
        var modified=mesh.withSamples(Map.of(40,new Sample(12,0,false,false)));
        if(!mesh.at(40).sample().wet() || modified.at(40).sample().wet()) throw new AssertionError("shared terrain");
    }
    public static void main(String[] args)throws Exception {
        for(String f:args) {
            if(f.endsWith(".gaps")) { replay(Path.of(f.replace(".gaps",".grid")));continue; }
            var grid=DrainageAtlas.read(Path.of(f));var mesh=grid.mesh();int sea=grid.sea();
            mesh.connect(DrainageAtlas.detail(Path.of(f.replace(".grid",".detail")),grid),true,true);
            var base=integrated(mesh,sea);
            var a=ChannelProfile.solve(mesh,base,sea);
            var incoming=new boolean[mesh.size()];
            for(var c:base.cells()) if((c.river() || c.lake()>=0) && c.next()>=0) incoming[c.next()]=true;
            for(var mode:BasinPreparation.Mode.values()) for(int rise:new int[]{2,4,8,16}) {
                if(mode!=BasinPreparation.Mode.SPILL && rise!=4) continue;
                var trial=BasinPreparation.evaluate(mesh,sea,base,mode,rise);
                var m=trial.terrain();var r=trial.plan();
                var grades=ChannelProfile.solve(m,r,sea);
                DrainageChecks.verify(r,grid.width(),sea,m);
                DrainageChecks.checkCurves(m,r,new ChannelCurve(m,r,1,sea),sea);
                int ok=0,held=0,recovered=0,lost=0,unknown=0,starts=0,ends=0;
                for(int i=0;i<grid.width()*grid.width();i++) {
                    var o=base.cells().get(i);var c=r.cells().get(i);
                    boolean pass=c.river()&&grades.get(i).allowed();
                    if(pass)ok++;else if(c.river())held++;
                    if(c.end()==End.UNKNOWN)unknown++;
                    if(!o.river()) continue;
                    if(!incoming[i]) {starts++;if(pass&&c.end()==End.SEA)ends++;}
                    if(a.get(i).allowed()&&!pass)lost++;
                    if(!a.get(i).allowed()&&pass)recovered++;
                }
                System.out.printf("%s,%s%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",f,mode,rise,ok,held,recovered,lost,unknown,starts,ends,trial.cuts(),trial.fills(),trial.basins(),trial.wet(),trial.dry());
            }
        }
    }
}
