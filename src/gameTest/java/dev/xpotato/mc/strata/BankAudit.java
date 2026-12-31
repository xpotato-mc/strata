package dev.xpotato.mc.strata;

import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.DryBasin.*;

public final class BankAudit {
    private static void require(boolean condition) {
        if(!condition) throw new AssertionError("bank fixture");
    }
    private static void fixtures() {
        var sea=new StageTree.Node(-1,0,Map.of(62,0L));
        var join=new StageTree.Node(0,1,Map.of(62,0L,63,5L));
        var side=new StageTree.Node(1,1,Map.of(64,2L,66,0L));
        var main=new StageTree.Node(1,1,Map.of(62,1L,63,8L));
        var sol=StageTree.solve(List.of(sea,join,side,main)).orElseThrow();
        require(sol.cost()==15 && sol.stages().get(1)==63 && sol.stages().get(2)==64);
        require(StageTree.solve(List.of(sea,join,side,new StageTree.Node(1,1,Map.of(62,1L)))).isEmpty());
        try {
            StageTree.solve(List.of(new StageTree.Node(0,0,Map.of(62,0L))));
            throw new AssertionError("cycle accepted");
        } catch(IllegalArgumentException expected) { require("cycle".equals(expected.getMessage())); }
        int r=6,w=13,n=w*w,center=n/2;
        int[] floor=new int[n];
        long[] rock=new long[n];
        Arrays.fill(floor,63);
        Arrays.fill(rock,(1L<<14)-1);
        var p=new Patch(0,0,62,r,50,floor,rock);
        for(int[] dir:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
            var path=route(p,62,dir[0],dir[1]);
            var ok=inspect(p,62,path);
            require(ok.status()==Status.LOCAL && ok.bank()==63 && ok.maxCut()==3 && ok.area()==24);
            require(ok.equals(inspect(p,62,route(p,62,dir[0],dir[1]))));
        }
        var east=route(p,62,1,0);
        rock[center-2]&=~(1L<<11);
        require(inspect(p,62,east).status()==Status.CAVITY);
        for(int j=2;j<=r;j++) rock[center-j]&=~(1L<<11);
        require(inspect(p,62,east).status()==Status.EDGE);
        rock[center]=0;
        require(inspect(p,62,east).status()==Status.DEEP);
        Arrays.fill(rock,(1L<<14)-1);
        floor[center-2]=62;
        rock[center-2]=(1L<<13)-1;
        require(inspect(p,62,east).status()==Status.LOW_BANK);
        floor[center]=65;
        require(route(p,62,1,0)==null);
    }
    // Relaxation, never certification. Share downstream nodes across ALL old
    // sources. A lake's outlet represents its whole pool. Bank and footprint
    // constraints remain unknown outside measured patches. Minimize summed
    // standing depth proxy via squared excess depth plus excavation.
    static void profile(DrainageMesh mesh,DrainagePlan.Result plan,int sea,
                        List<Integer> starts,String seed,Map<Integer,Map<Integer,Long>> measured,Map<Integer,Map<Integer,Long>> local) {
        var index=new TreeMap<Integer,Integer>();
        for(int source:starts) {
            int i=source;
            while(i>=0) {
                var c=plan.cells().get(i);
                if(c.lake()>=0) i=c.lake();
                if(index.putIfAbsent(i,index.size())!=null) break;
                c=plan.cells().get(i);
                if(c.ocean()) break;
                i=c.next();
            }
        }
        var nodes=new ArrayList<StageTree.Node>(Collections.nCopies(index.size(),null));
        for(var entry:index.entrySet()) {
            int i=entry.getKey();
            var c=plan.cells().get(i);
            if(c.ocean()) {
                nodes.set(entry.getValue(),new StageTree.Node(-1,0,Map.of(sea,0L)));
                continue;
            }
            int j=c.next();
            if(j<0) throw new AssertionError("no ocean");
            int length=mesh.length(i,j);
            if(plan.cells().get(j).lake()>=0) j=plan.cells().get(j).lake();
            var costs=new TreeMap<Integer,Long>();
            for(int y=sea;y<=c.stage();y++) {
                int cut=Math.max(0,c.ground()-y+2);
                int excess=Math.max(0,y-c.ground()-3);
                if(measured.containsKey(i) && !measured.get(i).containsKey(y)) continue;
                long work=measured.containsKey(i)?measured.get(i).get(y):cut*cut;
                costs.put(y,work+(long)excess*excess);
            }
            // At most one single-block drop per 16 horizontal blocks.
            nodes.set(entry.getValue(),new StageTree.Node(index.get(j),length/16,costs));
        }
        // Force one local candidate at a time and reoptimize its entire
        // receiver tree. The other windows remain optimistic in this test.
        for(var site:local.entrySet()) {
            int i=site.getKey();
            if(!index.containsKey(i)) continue;
            for(int y:site.getValue().keySet()) {
                var trial=new ArrayList<>(nodes);
                int id=index.get(i);
                var before=nodes.get(id);
                trial.set(id,new StageTree.Node(before.receiver(),before.maxDrop(),
                        Map.of(y,site.getValue().get(y))));
                boolean possible=StageTree.solve(trial).isPresent();
                var original=new ArrayList<>(trial);
                for(int cap=4;cap<=384 && possible;cap++) {
                final int limit=cap;
                    for(var e:index.entrySet()) {
                        if(measured.containsKey(e.getKey())) continue;
                        int k=e.getValue();
                        var node=original.get(k);
                        var c=plan.cells().get(e.getKey());
                        if(c.ocean()) continue;
                        var limited=new TreeMap<>(node.cost());
                        limited.keySet().removeIf(h->c.ground()-h+2>limit);
                        trial.set(k,new StageTree.Node(node.receiver(),node.maxDrop(),limited));
                    }
                    var fit=StageTree.solve(trial);
                    if(fit.isEmpty()) continue;
                    var v=mesh.at(i);
                    int worst=-1,depth=-1;
                    for(var e:index.entrySet()) {
                        int k=e.getKey();
                        if(measured.containsKey(k) || plan.cells().get(k).ocean()) continue;
                        int cut=plan.cells().get(k).ground()-fit.get().stages().get(e.getValue())+2;
                        if(cut>depth) { depth=cut; worst=k; }
                    }
                    System.out.printf("FORCE,%s,%d,%d,%d,%d,%s,%s%n",seed,v.x(),v.z(),y,cap,
                            worst<0?"":mesh.at(worst).x(),worst<0?"":mesh.at(worst).z());
                    break;
                }
            }
        }
        var sol=StageTree.solve(nodes);
        if(sol.isEmpty()) {
            System.out.println("TREE,"+seed+","+starts.size()+","+index.size()+",NA,NA");
            return;
        }
        var stages=sol.get().stages();
        int maxCut=0,over=0;
        for(var e:index.entrySet()) {
            var c=plan.cells().get(e.getKey());
            int y=stages.get(e.getValue());
            if(c.ocean()) { require(y==sea); continue; }
            int cut=Math.max(0,c.ground()-y+2);
            if(cut>4) over++;
            maxCut=Math.max(maxCut,cut);
            var node=nodes.get(e.getValue());
            int drop=y-stages.get(node.receiver());
            require(drop>=0 && drop<=node.maxDrop());
        }
        System.out.printf("TREE,%s,%d,%d,%d,%d%n",seed,starts.size(),index.size(),over,maxCut);
        for(int i:measured.keySet()) {
            if(!index.containsKey(i)) continue;
            var v=mesh.at(i);
            System.out.printf("CHOICE,%s,%d,%d,%d,%d%n",seed,v.x(),v.z(),plan.cells().get(i).stage(),
                    stages.get(index.get(i)));
        }
    }
    static void audit(Path file,Path dir) throws Exception {
        var stem=file.getFileName().toString().replace(".grid","");
        var grid=DrainageAtlas.read(file);
        var choice=BasinChecks.replay(file);
        var mesh=choice.mesh();
        var plan=choice.plan();
        var grades=ChannelProfile.solve(mesh,plan,grid.sea());
        var target=new TreeMap<Integer,Integer>();
        var starts=new ArrayList<Integer>();
        var measured=new TreeMap<Integer,Map<Integer,Long>>();
        var local=new TreeMap<Integer,Map<Integer,Long>>();
        int count=0;
        for(String line:Files.readAllLines(Path.of("docs/hydrology-v8/sources.csv"))) {
            var a=line.split(",");
            if(!stem.equals(a[0])) continue;
            count++;
            int i=Integer.parseInt(a[1]);
            starts.add(i);
            var c=plan.cells().get(i);
            boolean pass=c.river() && c.end()==DrainagePlan.End.SEA && grades.get(i).allowed();
            if(pass!=Boolean.parseBoolean(a[3])) throw new AssertionError("baseline drift");
            if(pass) continue;
            while(plan.cells().get(i).next()>=0 && !grades.get(plan.cells().get(i).next()).allowed())
                i=plan.cells().get(i).next();
            var v=mesh.at(i);
            if(v.x()!=Integer.parseInt(a[5]) || v.z()!=Integer.parseInt(a[6])) throw new AssertionError("site drift");
            target.merge(i,1,Integer::sum);
        }
        System.out.println("CONTROL,"+stem+","+count+","+target.size());
        for(var e:target.entrySet()) {
            int i=e.getKey();
            var v=mesh.at(i);
            var c=plan.cells().get(i);
            int j=c.next();
            if(j<0 || !grades.get(j).allowed()) throw new AssertionError("receiver");
            var b=mesh.at(j);
            int dx=b.x()-v.x(),dz=b.z()-v.z();
            if(Math.abs(dx)>=Math.abs(dz)) { dx=Integer.signum(dx); dz=0; }
            else { dz=Integer.signum(dz); dx=0; }
            Path path=dir.resolve(stem+"_"+v.x()+"_"+v.z()+".bank8");
            var p=Patch.read(path);
            if(p.x()!=v.x() || p.z()!=v.z() || p.stage()!=c.stage()
                    || p.floor()[p.floor().length/2]!=v.sample().ground())
                throw new AssertionError("geometry mismatch "+path);
            int lo=Math.max(grid.sea(),grades.get(j).y());
            var costs=new TreeMap<Integer,Long>();
            var reachable=new TreeMap<Integer,Long>();
            measured.put(i,reachable);
            local.put(i,costs);
            for(int s=c.stage();s>=grid.sea();s--) {
                var pathToReceiver=route(p,s,dx,dz);
                var check=inspect(p,s,pathToReceiver);
                if(pathToReceiver!=null) reachable.put(s,(long)check.volume());
                int col=check.column();
                var result=check.status().name();
                if(check.status()==Status.LOCAL) costs.put(s,(long)check.volume());
                System.out.printf("BANK,%s,%d,%d,%d,%s,%d,%d,%d,%d,%d,%d,%s,%s,%s,%d,%d,%d,%d,%d%n",
                    stem,p.x(),p.z(),e.getValue(),c.lake()>=0?"LAKE":"CHANNEL",
                    dx,dz,v.sample().ground(),p.stage(),lo,s,result,
                    col<0?"":p.xAt(col),col<0?"":p.zAt(col),check.y(),check.area(),check.bank(),check.volume(),check.maxCut());
            }
            // Test just the local outlet interface. Never infer the rest of
            // a lake or the complete spring path from this pair of sections.
            var answer=StageTree.solve(List.of(new StageTree.Node(-1,0,Map.of(lo,0L)),
                    new StageTree.Node(0,1,costs)));
            System.out.printf("FIT,%s,%d,%d,%s%n",stem,p.x(),p.z(),
                    answer.map(sol->sol.stages().get(1).toString()).orElse("NONE"));
        }
        var groups=new TreeMap<Integer,List<Integer>>();
        for(int source:starts) {
            int j=source;
            while(j>=0 && !plan.cells().get(j).ocean()) j=plan.cells().get(j).next();
            if(j<0) throw new AssertionError("source is disconnected");
            groups.computeIfAbsent(j,k->new ArrayList<>()).add(source);
        }
        for(var group:groups.entrySet())
            profile(mesh,plan,grid.sea(),group.getValue(),stem+","+group.getKey(),measured,local);
    }
    public static void main(String[] args) throws Exception {
        fixtures();
        System.out.println("BANK,seed,x,z,sources,type,dx,dz,ground,proposed,downstream,trial,result,witnessX,witnessZ,witnessY,area,minBank,cutVolume,maxCut");
        for(String f:args) audit(Path.of(f),Path.of(f).getParent());
    }
}
