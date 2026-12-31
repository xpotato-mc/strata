package dev.xpotato.mc.strata;

import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;
import static dev.xpotato.mc.strata.OutletSurvey.*;

final class JoinAudit {
    interface Check { void run(FreeJoin f,FreeJoin.Link link) throws Exception; }
    static void audit(Path dir,long seed,Check check) throws Exception {
        var file=dir.resolve(seed+".grid");
        int sea=DrainageAtlas.read(file).sea();
        var choice=BasinChecks.replay(file);
        var observed=new HashMap<Pos,Sample>();
        for(var line:Files.readAllLines(dir.resolve(seed+".join9"))) {
            var a=line.split(" ");
            observed.put(new Pos(Integer.parseInt(a[0]),Integer.parseInt(a[1])),
                    new Sample(Integer.parseInt(a[2]),0,a[3].equals("1"),false));
        }
        var f=new FreeJoin(choice,sea,(x,z)->Objects.requireNonNull(observed.get(new Pos(x,z))));
        var coarse=ValleySearch.solve(choice,sea);
        var rows=Files.readAllLines(dir.toAbsolutePath().getParent().getParent().getParent().resolve("docs/hydrology-v8/sources.csv"));
        var grid=DrainageAtlas.read(file);
        var original=grid.mesh();
        var known=DrainageAtlas.detail(dir.resolve(seed+".detail"),grid);
        original.connect(known,true,true);
        var origins=FreeJoin.starts(integrated(original,sea),grid.width()*grid.width());
        var existing=new ArrayList<>(known);
        existing.addAll(choice.accepted());
        var all=new HashMap<Pos,JoinFaces.Column>();
        for(String row:rows) {
            var a=row.split(",");
            if(!a[0].equals(Long.toString(seed)) || !a[3].equals("false")) continue;
            int i=Integer.parseInt(a[1]);
            var link=f.find(i);
            System.out.printf("SEARCH,%d,%d,%s,%s%n",seed,i,coarse.containsKey(i),link!=null);
            if(link==null) continue;
            var mesh=new DrainageMesh(f.mesh,Map.of());
            var route=new Route(i,link.end(),false,link.line());
            mesh.connect(List.of(route),true,false);
            var plan=attach(f.mesh,sea,f.plan,Map.of(i,link.end()));
            var grades=ChannelProfile.solve(mesh,plan,sea);
            int lost=0,changed=0,gain=0;
            for(int j=0;j<mesh.size();j++) {
                var c=f.plan.cells().get(j);
                var b=plan.cells().get(j);
                boolean old=c.river()&&f.grade.get(j).allowed();
                boolean now=b.river()&&grades.get(j).allowed();
                if(old&&!now) lost++;
                if(old&&(c.next()!=b.next()||f.grade.get(j).y()!=grades.get(j).y())) changed++;
                if(!old&&now) gain++;
            }
            var c=plan.cells().get(i);
            System.out.printf("TEST,%d,%d,%d,%d,%s,%s,%d,%d,%d,%d,%s%n",seed,i,link.end(),link.line().size(),
                    c.river(),grades.get(i).allowed(),c.next(),lost,changed,gain,f.plan.cells().get(link.end()));
            if(check!=null) { check.run(f,link); continue; }
            var map=read(dir.resolve(seed+"_"+i+".faces9"));
            all.putAll(map);
            var faces=JoinFaces.inspect(sea,link.line(),map);
            int lakeChanges=0,oceanChanges=0,basinChanges=0;
            for(int j=0;j<mesh.size();j++) {
                var old=f.plan.cells().get(j);
                var now=plan.cells().get(j);
                if(old.ocean()!=now.ocean()) oceanChanges++;
                if(old.lake()>=0 && f.grade.get(j).allowed() && (old.lake()!=now.lake() ||
                        old.next()!=now.next() || !grades.get(j).equals(f.grade.get(j)))) lakeChanges++;
                if(old.river() && f.grade.get(j).allowed() && old.basin()!=now.basin()) basinChanges++;
            }
            DrainageChecks.verify(plan,129,sea,mesh);
            DrainageChecks.checkCurves(mesh,plan,new ChannelCurve(mesh,plan,seed,sea),sea);
            boolean marine=c.river() && grades.get(i).allowed() && c.next()==link.end() &&
                    grades.get(i).y()==sea && c.end()==End.SEA;
            int hops=0;
            for(int j=i;marine && !plan.cells().get(j).ocean();) {
                j=plan.cells().get(j).next();
                if(j<0 || ++hops>mesh.size() || !grades.get(j).allowed() || grades.get(j).y()!=sea)
                    marine=false;
            }
            boolean ok=marine && lost+changed+lakeChanges+oceanChanges+basinChanges==0 && faces.safe();
            System.out.printf("DECISION,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%s,%s%n",
                    seed,i,link.end(),link.line().size()-1,faces.area(),faces.cut(),faces.deepest(),faces.added(),
                    faces.exposed(),faces.unknown(),faces.blocked(),lost,changed,lakeChanges,basinChanges,marine,ok);
        }
        if(check!=null) return;
        // Repeat without supplying any source coordinates from the CSV.
        var replay=new FreeJoin(choice,sea,(x,z)->Objects.requireNonNull(observed.get(new Pos(x,z))));
        var u=replay.plan(origins,p->Objects.requireNonNull(all.get(p)),existing);
        var grades=ChannelProfile.solve(u.mesh(),u.plan(),sea);
        int old=0,now=0;
        for(int i=origins.nextSetBit(0);i>=0;i=origins.nextSetBit(i+1)) {
            var b=f.plan.cells().get(i);
            var a=u.plan().cells().get(i);
            boolean was=b.river() && b.end()==End.SEA && f.grade.get(i).allowed();
            boolean ok=a.river() && a.end()==End.SEA && grades.get(i).allowed();
            if(was&&!ok) throw new AssertionError("lost source");
            if(was) old++;
            if(ok) now++;
        }
        DrainageChecks.verify(u.plan(),grid.width(),sea,u.mesh());
        DrainageChecks.checkCurves(u.mesh(),u.plan(),new ChannelCurve(u.mesh(),u.plan(),seed,sea),sea);
        existing.addAll(u.routes());
        var saved=DrainageSnapshot.capture(seed,45,sea,u.mesh(),u.plan(),existing);
        var dest=dir.resolve(seed+".cache9");
        saved.save(dest);
        if(!saved.equals(DrainageSnapshot.load(dest,seed,45,sea).orElseThrow())) throw new AssertionError("cache");
        System.out.printf("RECHECK,%d,%d,%d,%d,%d%n",seed,origins.cardinality(),old,now,u.routes().size());
    }
    static Map<Pos,JoinFaces.Column> read(Path path) throws Exception {
        var map=new HashMap<Pos,JoinFaces.Column>();
        for(var line:Files.readAllLines(path)) {
            var a=line.split(" ");
            if(a.length!=4 || a[3].length()!=6) throw new IllegalArgumentException("column");
            map.put(new Pos(Integer.parseInt(a[0]),Integer.parseInt(a[1])),new JoinFaces.Column(Integer.parseInt(a[2]),a[3]));
        }
        return map;
    }
    static void run(Path dir,long seed,Terrain sampler) throws Exception {
        var file=dir.resolve(seed+".grid");
        var g=DrainageAtlas.read(file);
        var f=new FreeJoin(BasinChecks.replay(file),g.sea(),sampler);
        for(String row:Files.readAllLines(Path.of("../../docs/hydrology-v8/sources.csv"))) {
            var a=row.split(",");
            if(!a[0].equals(Long.toString(seed)) || !a[3].equals("false")) continue;
            int i=Integer.parseInt(a[1]);
            var link=f.find(i);
            System.out.println("JOIN9 "+seed+" "+i+" "+f.probes.size()+" "+(link==null?"-":link.end()+" "+link.line().size()));
        }
        try(var out=Files.newBufferedWriter(dir.resolve(seed+".join9"))) {
            for(var e:f.probes.entrySet()) {
                var p=e.getKey();var s=e.getValue();
                out.write(p.x()+" "+p.z()+" "+s.ground()+" "+(s.wet()?1:0)+"\n");
            }
        }
    }
    private static void fixtures() {
        var line=List.of(new Pos(-1,0),new Pos(0,0));
        var map=new HashMap<Pos,JoinFaces.Column>();
        for(int x=-3;x<=2;x++) for(int z=-2;z<=2;z++)
            map.put(new Pos(x,z),new JoinFaces.Column(63,"SSSSAA"));
        var ok=JoinFaces.inspect(62,line,map);
        if(!ok.safe() || ok.area()!=12 || ok.added()!=24 || ok.deepest()!=3)
            throw new AssertionError("cross-border channel");
        var p=new Pos(-1,0);
        map.put(p,new JoinFaces.Column(63,"ASSSAA"));
        if(JoinFaces.inspect(62,line,map).safe()) throw new AssertionError("bottom hole");
        map.put(p,new JoinFaces.Column(63,"SSSSAA"));
        for(String mask:List.of("SASSAA","S?SSAA")) {
            map.put(new Pos(-3,0),new JoinFaces.Column(63,mask));
            if(JoinFaces.inspect(62,line,map).safe()) throw new AssertionError("side opening");
        }
    }
    public static void main(String[] args) throws Exception {
        fixtures();
        for(String a:args) {
            var p=Path.of(a);
            audit(p.getParent(),Long.parseLong(p.getFileName().toString().replace(".join9","")),null);
        }
    }
}
