package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;

final class DrainageChecks {
    private static void check(boolean ok,String message) {
        if(!ok) throw new AssertionError(message);
    }

    static void verify(Result result,int width,int sea) {
        verify(result,width,sea,null);
    }

    static void verify(Result result,int width,int sea,DrainageMesh mesh) {
        var cells=result.cells();
        var stations=mesh==null?ReachProfile.measure(result,64):ReachProfile.measure(result,mesh::length);
        for(int i=0;i<cells.size();i++) if(cells.get(i).river()) {
            int j=cells.get(i).next();
            int length=mesh==null?64:mesh.length(i,j);
            check(stations.get(j).upstream()>=stations.get(i).upstream()+length,"lost upstream length");
            check(stations.get(i).remaining()==stations.get(j).remaining()+length,"downstream length");
        }
        var lakes=new HashSet<Integer>();
        for(var l:result.lakes()) {
            check(lakes.add(l.id()),"duplicate lake");
            check(l.stage()<=l.sill() && (l.outlet()<0)==(l.stage()<l.sill()),"spill height");
            for(int j:l.cells()) {
                Cell c=cells.get(j);
                check(c.lake()==l.id() && c.stage()==l.stage() && c.ground()<c.stage(),"lake surface");
            }
            for(int j:l.inlets()) check(cells.get(j).river() &&
                    cells.get(cells.get(j).next()).lake()==l.id(),"lake inlet");
            if(l.outlet()>=0) check(cells.get(l.outlet()).lake()!=l.id(),"lake outlet");
        }
        // Validate each edge once, including unresolved catchments.
        int[] status=new int[cells.size()];
        for(int i=0;i<cells.size();i++) {
            var c=cells.get(i);
            if(c.ocean()) check(c.stage()==sea && c.next()<0,"sea");
            if(c.end()!=End.UNKNOWN && c.lake()>=0) check(lakes.contains(c.lake()),"lake id");
            if(c.next()>=0) {
                var d=cells.get(c.next());
                check(d.stage()<=c.stage() && d.end()==c.end(),"uphill or inconsistent");
                if(!d.ocean()) check(c.basin()==d.basin(),"basin split");
                if(c.river()) check(d.river() || d.ocean() || d.lake()>=0,"broken stream");
                if(c.end()!=End.UNKNOWN && (c.lake()<0 || c.lake()==i)) check(mesh!=null?Arrays.stream(mesh.neighbours(i)).anyMatch(j->j==c.next()):Math.abs(i%width-c.next()%width)
                        +Math.abs(i/width-c.next()/width)==1,"nonlocal edge");
            } else check(c.end()==End.UNKNOWN || c.ocean() || c.end()==End.CLOSED && lakes.contains(i),"sink");
            int j=i;
            while(j>=0 && status[j]==0) { status[j]=1; j=cells.get(j).next(); }
            check(j<0 || status[j]==2,"cycle");
            for(j=i;j>=0 && status[j]==1;j=cells.get(j).next()) status[j]=2;
        }
    }

    static int checkCurves(DrainageMesh mesh,Result result,ChannelCurve curves,int sea) {
        var surface=ChannelProfile.solve(mesh,result,sea);
        int count=0;
        for(int i=0;i<mesh.size();i++) {
            var c=result.cells().get(i);
            if(c.lake()>=0 && mesh.at(i).sample().wet() && surface.get(i).allowed())
                check(surface.get(i).y()==sea,"raised existing lake");
            if(c.lake()>=0 && c.next()>=0 && surface.get(i).allowed())
                check(surface.get(c.next()).allowed(),"stranded through lake");
            if(c.river() && surface.get(i).allowed()) {
                var p=mesh.at(i).sample();
                int bank=p.wet()?sea:p.ground();
                int y=surface.get(i).y();
                check(!p.marine() && (!p.wet() || y==sea),"altered sea or existing water");
                var d=surface.get(c.next());
                check(y<=bank && y>=bank-4 && d.allowed() && y>=d.y(),"invalid surface");
            }
            var a=curves.arc(i);
            if(a==null) continue;
            count++;
            int j=result.cells().get(i).next();
            var b=curves.arc(j);
            if(b!=null) check(a.end().equals(b.start()) && a.lower()==b.upper(),"separated knots");
            var p=mesh.at(i);
            var q=mesh.at(j);
            double x=q.x()-p.x(),z=q.z()-p.z();
            double previous=Double.NEGATIVE_INFINITY;
            for(int m=0;m<=16;m++) {
                double t=m/16.;
                var point=a.at(t);
                double dx=point.x()-p.x(),dz=point.z()-p.z();
                double distance=x*dx+z*dz;
                check(distance>previous && a.stage(t)>=a.lower(),"backtracking curve");
                check(Math.abs(dx*z-dz*x)<.36*p.step()*p.step(),"outside channel corridor");
                previous=distance;
            }
        }
        return count;
    }

    private static void rings() {
        var a=new Sample[81];
        Arrays.fill(a,new Sample(20,3,false,false));
        var mesh=new DrainageMesh(9,64,a);
        var outer=new Sample[81];
        Arrays.fill(outer,new Sample(16,3,false,false));
        outer[44]=new Sample(1,0,true,true);
        mesh.surround(9,128,outer);
        check(mesh.size()==137,"duplicated sample");
        for(int i=0;i<mesh.size();i++) for(int j:mesh.neighbours(i)) {
            int id=i;
            check(Arrays.stream(mesh.neighbours(j)).filter(k->k==id).count()==1,"one-way seam");
        }
        var r=solve(mesh,5,1,8,6);
        verify(r,9,5,mesh);
        check(r.equals(solve(mesh,5,1,8,6)),"mesh determinism");
        var inland=new Sample[81];
        Arrays.fill(inland,new Sample(25,1,false,false));
        for(int j:new int[]{40,39,41,31,49}) inland[j]=new Sample(1,1,true,true);
        var seaMesh=new DrainageMesh(9,64,inland);
        check(solve(seaMesh,20,1,8,6).cells().get(40).ocean(),"deep marine core");
        inland[39]=new Sample(25,1,false,false);
        check(!solve(new DrainageMesh(9,64,inland),20,1,8,6).cells().get(40).ocean(),"insufficient marine core");
    }

    private static void lakeDistricts() {
        int w=97,sea=63;
        int[] h=new int[w*w];
        Arrays.fill(h,sea+4);
        for(int z=0;z<w;z++)for(int x=0;x<=9;x++)h[z*w+x]=sea-20;
        for(int z=16;z<20;z++)for(int x=11;x<15;x++)h[z*w+x]=sea-18;
        for(int z=30;z<=34;z++)for(int x=32;x<=36;x++)h[z*w+x]=sea-20;
        h[16*w+10]=sea;
        h[30*w+31]=sea;
        h[95*w+70]=sea-2;
        var center=new OutletSurvey.Pos(48*64,48*64);
        var d=new LakeDistricts(center,w,sea,h);
        check(d.at(9*64,16*64).kind()==LakeDistricts.Kind.OCEAN,"broad sea");
        var lake=d.at(34*64,31*64);
        check(lake.kind()==LakeDistricts.Kind.CLOSED && lake.outlet()==null && lake.area()==25 &&
                lake.id().equals(new OutletSurvey.Pos(32*64,30*64)) && lake.stage()==sea &&
                lake.sill()==sea && d.at(36*64,34*64)==lake,"deep closed lake identity");
        var spill=d.at(14*64,19*64);
        check(spill.kind()==LakeDistricts.Kind.OVERFLOW && spill.outlet().equals(new OutletSurvey.Pos(10*64,16*64)) &&
                spill.sill()==spill.stage() && !spill.id().equals(lake.id()),"marine saddle");
        check(d.at(70*64,95*64).kind()==LakeDistricts.Kind.UNKNOWN && d.at(0,0).kind()==LakeDistricts.Kind.OCEAN &&
                d.at(70*64,94*64)==null,"unresolved edge and dry ground");
    }

    static void fixtures() {
        rings();
        var estuary=new Sample[81];
        Arrays.fill(estuary,new Sample(30,0,false,false));
        int mouth=44;
        estuary[mouth]=new Sample(1,0,true,true);
        for(int i=1;i<=4;i++) estuary[mouth-i]=new Sample(5,300,true,false);
        var inlet=new DrainageMesh(9,64,estuary);
        var delta=continents(inlet,10);
        verify(delta,9,10,inlet);
        check(delta.cells().get(mouth).ocean(),"marine outlet lost");
        for(int i=1;i<=4;i++) {
            var c=delta.cells().get(mouth-i);
            check(!c.ocean() && c.river() && c.stage()==10 && c.next()==mouth-i+1,"sea swallowed river");
        }
        // A short low divide can be incised without lifting the upstream water.
        estuary[mouth-1]=new Sample(13,0,false,false);
        inlet=new DrainageMesh(9,64,estuary);
        var pass=continents(inlet,10);
        verify(pass,9,10,inlet);
        check(pass.cells().get(mouth-1).stage()==10 && pass.cells().get(mouth-2).stage()==10,"low pass");
        estuary[mouth-1]=new Sample(18,0,false,false);
        inlet=new DrainageMesh(9,64,estuary);
        var dam=continents(inlet,10);
        check(!ChannelProfile.solve(inlet,dam,10).get(mouth-2).allowed(),"flooded closed lake");
        check(!ChannelProfile.solve(inlet,integrated(inlet,10),10).get(mouth-2).allowed(),"raised lake");
        for(int i=1;i<=3;i++) estuary[mouth-i]=new Sample(11,0,false,false);
        inlet=new DrainageMesh(9,64,estuary);
        check(!ChannelProfile.solve(inlet,integrated(inlet,10),10).get(mouth-4).allowed(),"long canal");
        var strait=new Sample[81];
        Arrays.fill(strait,new Sample(30,0,false,false));
        strait[44]=new Sample(1,0,true,true);
        strait[43]=new Sample(6,0,true,false);
        strait[42]=new Sample(1,300,true,true);
        strait[41]=new Sample(5,300,true,false);
        var coast=new DrainageMesh(9,64,strait);
        var linked=integrated(coast,10);
        verify(linked,9,10,coast);
        check(linked.cells().get(42).ocean() && !linked.cells().get(43).ocean(),"climate seam");
        check(ChannelProfile.solve(coast,linked,10).get(41).allowed(),"blocked estuary");
        strait[43]=new Sample(13,0,false,false);
        check(!integrated(new DrainageMesh(9,64,strait),10).cells().get(42).ocean(),"cut created sea");
        // A through lake cannot hide a downstream channel suspended over a pit.
        Sample[] valley=new Sample[9];
        Arrays.fill(valley,new Sample(15,1,false,false));
        valley[2]=new Sample(2,1,false,false);
        var mesh=new DrainageMesh(3,64,valley);
        var test=new ArrayList<Cell>();
        for(int i=0;i<9;i++) test.add(new Cell(15,15,-1,i,End.UNKNOWN,1,-1,false,false));
        test.set(0,new Cell(15,15,1,2,End.SEA,1,-1,true,false));
        test.set(1,new Cell(5,12,2,2,End.SEA,1,1,false,false));
        test.set(2,new Cell(2,10,5,2,End.SEA,1,-1,true,false));
        test.set(5,new Cell(3,8,-1,5,End.SEA,1,-1,false,true));
        var grades=ChannelProfile.solve(mesh,new Result(test,List.of()),8);
        for(int i=0;i<3;i++) check(!grades.get(i).allowed(),"perched path accepted");
        test.set(2,new Cell(9,10,5,2,End.SEA,1,-1,true,false));
        valley[2]=new Sample(9,1,false,false);
        grades=ChannelProfile.solve(new DrainageMesh(3,64,valley),new Result(test,List.of()),8);
        check(grades.get(0).allowed() && grades.get(2).y()==9,"repaired path");
        var low=new ReachProfile.Station(1200,600,true);
        var high=new ReachProfile.Station(800,2000,true);
        var bend=new ReachProfile.Bend(12,60,24,100,64,1,4,true,false);
        check(bend.canCut(List.of(low,low)),"valid cutoff");
        check(!bend.canCut(List.of(low,high,low)),"upstream cutoff");
        check(!bend.canCut(List.of(new ReachProfile.Station(200,50,true))),"headwater cutoff");
        check(!new ReachProfile.Bend(12,60,24,100,64,1,4,true,true).canCut(List.of(low)),"reserved reach");
        // Two contiguous holes and a single sill opening east into the sea.
        var samples=new Sample[63];
        Arrays.fill(samples,new Sample(30,0,false,false));
        int u=3*9+3;
        samples[u]=samples[u+1]=new Sample(2,1,false,false);
        samples[u+2]=new Sample(10,0,false,false);
        samples[u+3]=new Sample(9,0,false,false);
        samples[u+4]=new Sample(7,0,false,false);
        samples[u+5]=new Sample(4,0,true,true);
        for(Type type:Type.values()) {
            boolean inflow=type==Type.THROUGH || type==Type.TERMINAL;
            boolean closed=type==Type.TERMINAL || type==Type.ISOLATED;
            samples[u-1]=new Sample(12,inflow?8:0,false,false);
            samples[u-9]=new Sample(13,inflow?8:0,false,false);
            samples[u]=new Sample(2,closed?(inflow?1:12):30,false,false);
            var r=solve(9,7,5,samples,5,10);
            verify(r,9,5);
            check(r.equals(solve(9,7,5,samples,5,10)),"determinism");
            check(r.lakes().size()==1 && r.lakes().getFirst().type()==type,"lake "+type);
            check(r.lakes().getFirst().inlets().size()==(inflow?2:0),"tributary count");
            check(r.cells().get(u).end()==(closed?End.CLOSED:End.SEA),"outlet");
        }
        Arrays.fill(samples,new Sample(15,10,false,false));
        var flat=solve(9,7,5,samples,1,10);
        verify(flat,9,5);
        check(flat.cells().stream().allMatch(c->c.end()==End.UNKNOWN && !c.river()),"fake sea");
        samples[u]=new Sample(3,0,true,true);
        check(solve(9,7,5,samples,1,10).cells().stream().noneMatch(Cell::ocean),"inland marine sample");
    }

    private static void outlets() {
        var samples=new Sample[81];
        Arrays.fill(samples,new Sample(20,0,false,false));
        for(int i:new int[]{39,40,42,44}) samples[i]=new Sample(6,0,true,i==44);
        var mesh=new DrainageMesh(9,64,samples);
        var lake=new Lake(40,15,15,44,List.of(42,40,39,41),List.of(31),Type.THROUGH);
        check(OutletSurvey.components(mesh,lake).equals(List.of(List.of(39,40),List.of(42))),
                "dry saddle joined water groups");
        var cells=new ArrayList<Cell>();
        for(int i=0;i<81;i++) {
            boolean inside=lake.cells().contains(i);
            int target=inside?44:i==31?40:-1;
            cells.add(new Cell(samples[i].ground(),inside?15:i==44?10:20,target,44,
                    End.SEA,300,inside?40:-1,i==31,i==44));
        }
        var plan=new Result(cells,List.of(lake));
        for(int length:new int[]{32,33}) {
            var survey=new OutletSurvey(mesh,10,(x,z)->(z<0 || z>16)?new Sample(20,0,false,false):
                    new Sample(x>128 && x<=128+length?12:6,0,x<=128 || x>128+length,x==256),12000);
            var routes=survey.collect(plan,81);
            check(survey.groups==2 && survey.samples.size()<=12000,"component budget");
            check(routes.size()==(length==32?1:0),"continuous excavation limit "+length+" "+routes.size());
            if(!routes.isEmpty()) {
                var line=routes.getFirst();
                check(line.from()==42 && line.to()==44 && line.path().size()>=129,"wrong inlet");
            }
        }
        var none=new OutletSurvey(mesh,10,(x,z)->{throw new AssertionError("unneeded probe");},0);
        check(none.collect(plan,81).isEmpty(),"zero survey budget");
    }

    private static void cacheCheck() throws java.io.IOException {
        var dir=java.nio.file.Files.createTempDirectory("drainage-test");
        var path=dir.resolve("plan.bin");
        try {
            var cache=new DrainageSnapshot(7,45,62,List.of(
                new DrainageSnapshot.Node(0,0,55,62,-1,0,-1,1,6)),List.of());
            var first=DrainageSnapshot.open(path,7,45,62,()->cache);
            check(first.equals(cache),"cache miss");
            check(DrainageSnapshot.load(path,7,44,62).isEmpty(),"layout mismatch");
            check(DrainageSnapshot.load(path,8,45,62).isEmpty(),"seed mismatch");
            check(DrainageSnapshot.load(path,7,45,63).isEmpty(),"sea mismatch");
            var bytes=java.nio.file.Files.readAllBytes(path);
            bytes[30]^=1;
            java.nio.file.Files.write(path,bytes);
            check(DrainageSnapshot.load(path,7,45,62).isEmpty(),"bad checksum");
            DrainageSnapshot.open(path,7,45,62,()->cache);
            check(DrainageSnapshot.load(path,7,45,62).orElseThrow().equals(cache),"cache regeneration");
            java.nio.file.Files.write(path,new byte[9]);
            check(DrainageSnapshot.load(path,7,45,62).isEmpty(),"short file");
        } finally {
            java.nio.file.Files.deleteIfExists(path);
            java.nio.file.Files.deleteIfExists(dir);
        }
    }
    public static void main(String[] args) throws java.io.IOException {
        for(int raw=30;raw<=130;raw++) for(int added=-5;added<=50;added++) {
            int ground=raw+added;
            int y=ValleyRelief.adjust(raw,ground,62,.3,0);
            if(raw<=63 || raw>=86 || added<=0) check(y==ground,"protected relief");
            else check(y>=raw && y<=ground,"excessive relief removal");
            check(ValleyRelief.adjust(raw,ground,62,-.2,0)==ground,"coastal edit");
            check(ValleyRelief.adjust(raw,ground,62,.3,.6)==ground,"ridge edit");
        }
        var shelf=new RiverScale.Cell(62,RiverScale.Kind.GREAT,RiverScale.Form.WIDE);
        check(!ShelfSlope.eligible(shelf,null),"shore must stay shallow");
        for(var form:RiverScale.Form.values()) {
            var adjacent=new RiverScale.Cell(62,RiverScale.Kind.GREAT,form);
            boolean ok=switch(form){case INNER,CHANNEL,WIDE -> true;default -> false;};
            check(ShelfSlope.eligible(shelf,adjacent)==ok,"shelf protection "+form);
            check(!ShelfSlope.eligible(shelf,new RiverScale.Cell(63,RiverScale.Kind.GREAT,form)),"stage change");
            check(!ShelfSlope.eligible(shelf,new RiverScale.Cell(62,RiverScale.Kind.STREAM,form)),"stream");
        }
        BasinChecks.fixtures();
        lakeDistricts();
        // A flip must keep both the wet and dry cardinal neighbours connected
        // using only edge-sharing cells of their own colour around the centre.
        for(int mask=0;mask<256;mask++)if(Shoreline.simple(mask)) {
            for(int bits:new int[]{mask,mask^255}) {
                int edge=bits&85;
                check(edge!=0,"shore isolated point");
                int seen=Integer.lowestOneBit(edge);
                for(int j=0;j<8;j++)seen=bits&(seen|seen<<1|seen>>>1|seen<<7|seen>>>7);
                check((seen&edge)==edge,"shore channel or isthmus severed");
            }
        }
        check(Shoreline.simple(7) && !Shoreline.simple(17),"shore mask");
        outlets();
        cacheCheck();
        fixtures();
        var rng=new Random(20270101);
        for(int trial=0;trial<500;trial++) {
            var a=new Sample[17*19];
            for(int i=0;i<a.length;i++) {
                int y=rng.nextInt(2,18);
                a[i]=new Sample(y,rng.nextInt(0,20),y<5,y<4);
            }
            verify(solve(17,19,5,a,10,17),17,5);
            var mesh=new DrainageMesh(17,64,Arrays.copyOf(a,289));
            var result=solve(mesh,5,10,17,6);
            verify(result,17,5,mesh);
            checkCurves(mesh,result,new ChannelCurve(mesh,result,trial,5),5);
            var reference=continents(mesh,5);
            verify(reference,17,5,mesh);
            checkCurves(mesh,reference,new ChannelCurve(mesh,reference,trial,5),5);
            var dedicated=integrated(mesh,5);
            check(dedicated.equals(integrated(mesh,5)),"unstable selection");
            verify(dedicated,17,5,mesh);
            checkCurves(mesh,dedicated,new ChannelCurve(mesh,dedicated,trial,5),5);
        }
        System.out.println("Drainage fixtures and 500 randomized grids passed");
    }
}
