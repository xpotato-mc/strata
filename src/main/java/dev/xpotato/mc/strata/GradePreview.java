package dev.xpotato.mc.strata;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Standalone reach profiles. Ports still need stitching and post-carver
 * verification before block placement. No implicit changes to the network. */
final class GradePreview {
    record Column(int floor,String blocks) {
        char at(int y) {
            int i=y-floor+7;
            return i<0?'?':i>=blocks.length()?'A':blocks.charAt(i);
        }
    }
    static List<Integer> eligible(DrainageSnapshot snapshot) {
        var out=new ArrayList<Integer>();
        var nodes=snapshot.nodes();
        for(int i=0;i<Math.min(nodes.size(),129*129);i++) {
            var a=nodes.get(i);
            if(a.next()<0 || (a.flags()&5)!=5 || a.floor()<a.y() || a.floor()>a.y()+2) continue;
            var b=nodes.get(a.next());
            if((b.flags()&5)!=5 || b.floor()!=b.y() || b.y()<=snapshot.sea() ||
                    a.y()<=b.y() || a.y()-b.y()>5) continue;
            int dx=b.x()-a.x(),dz=b.z()-a.z();
            if(Math.abs(dx)+Math.abs(dz)==64 && dx*dz==0) out.add(i);
        }
        return out;
    }
    static GradeReach channel(DrainageSnapshot plan,int i,Function<Pos,Column> probe) {
        return between(plan,i,plan.nodes().get(i).next(),probe);
    }
    static GradeReach between(DrainageSnapshot plan,int i,int j,Function<Pos,Column> probe) {
        var a=plan.nodes().get(i);
        var b=plan.nodes().get(j);
        var cache=new HashMap<Pos,Column>();
        return new GradeReach(new Pos(a.x(),a.z()),new Pos(b.x(),b.z()),a.y(),b.y(),new GradeReach.Terrain(){
            public int floor(Pos p){return cache.computeIfAbsent(p,probe).floor();}
            public char at(Pos p,int y){return cache.computeIfAbsent(p,probe).at(y);}
        });
    }
    static int write(Path file,DrainageSnapshot plan,Function<Pos,Column> probe) throws IOException {
        return write(file,plan,probe,2);
    }
    static int write(Path file,DrainageSnapshot plan,Function<Pos,Column> probe,int radius) throws IOException {
        var rows=new ArrayList<String>();
        rows.add("seed,sourceIndex,receiverIndex,station,x,z,left,right,stage");
        int count=0;
        for(int i:eligible(plan)) {
            var reach=channel(plan,i,probe);
            var solution=reach.solve(radius,4,4,false);
            if(solution.isEmpty()) continue;
            count++;
            var list=solution.get().sections();
            for(int k=0;k<list.size();k++) {
                var s=list.get(k);
                var p=reach.at(k,0);
                rows.add(plan.seed()+","+i+","+plan.nodes().get(i).next()+","+k+","+p.x()+","+p.z()+","+
                        s.left()+","+s.right()+","+s.stage());
            }
        }
        publish(file,rows);
        return count;
    }
    // One independent 128-block survey per straight, non-branching pair.
    // Both outer ports are pinned. The interior grid point is unconstrained.
    static int pairs(Path file,DrainageSnapshot plan,Function<Pos,Column> probe) throws IOException {
        var nodes=plan.nodes();
        var eligible=new LinkedHashSet<>(eligible(plan));
        int[] incoming=new int[nodes.size()];
        for(var n:nodes) if(n.next()>=0 && (n.flags()&1)!=0) incoming[n.next()]++;
        var rows=new ArrayList<String>();
        rows.add("seed,sourceIndex,viaIndex,receiverIndex,station,x,z,left,right,stage");
        int count=0;
        for(int i:eligible) {
            var a=nodes.get(i);
            if(!eligible.contains(a.next()) || incoming[a.next()]!=1) continue;
            var b=nodes.get(a.next());
            var c=nodes.get(b.next());
            if(a.x()+c.x()!=2*b.x() || a.z()+c.z()!=2*b.z()) continue;
            var reach=between(plan,i,b.next(),probe);
            var solution=reach.solve(11,4,4,false);
            if(solution.isEmpty()) continue;
            count++;
            var list=solution.get().sections();
            for(int k=0;k<list.size();k++) {
                var s=list.get(k);
                var p=reach.at(k,0);
                rows.add(plan.seed()+","+i+","+a.next()+","+b.next()+","+k+","+p.x()+","+p.z()+","+
                        s.left()+","+s.right()+","+s.stage());
            }
        }
        publish(file,rows);
        return count;
    }
    private static void publish(Path file,List<String> rows) throws IOException {
        var tmp=Files.createTempFile(file.getParent(),"grade-",".tmp");
        try {
            Files.write(tmp,rows);
            if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            try { Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE); }
            catch(AtomicMoveNotSupportedException e) { Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(tmp); }
    }
}
