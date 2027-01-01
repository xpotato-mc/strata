package dev.xpotato.mc.strata;

import java.util.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.RiverScale.*;

/** Counterfactual only. Does not mutate terrain or write chunks. */
public final class ShelfTrial {
    private static void run(Path grid) throws Exception {
        var w=BarView.load(grid,0,0,8192);
        var t=w.terrain();
        var arms=new HashSet<Pos>();
        for(var split:t.braid.splits)arms.addAll(split.branch());
        var delta=new HashMap<Pos,Integer>();
        long shelves=0,edges=0,before=0,after=0,one=0;
        for(var p:t.positions()) {
            var c=t.cell(p);
            if(c.form()!=Form.WIDE || c.kind()==Kind.STREAM || arms.contains(p))continue;
            int depth=c.y()-t.column(p.x(),p.z()).bed(),target=depth;
            boolean shore=false;
            for(int i=0;i<4;i++) {
                var q=AtlasTerrain.side(p,i);var b=t.cell(q);
                if(b==null || b.y()!=c.y() || b.kind()==Kind.STREAM) {shore=true;break;}
                if(b.form()!=Form.WIDE)target=Math.max(target,c.y()-t.column(q.x(),q.z()).bed()-2);
            }
            if(w.box().contains(p))shelves++;
            if(!shore && target>depth)delta.put(p,1);
        }
        for(var p:t.positions()) {
            if(!w.box().contains(p))continue;
            var c=t.cell(p);
            if(c.kind()==Kind.STREAM)continue;
            one+=delta.getOrDefault(p,0);
            for(int i=0;i<4;i++) {
                var q=AtlasTerrain.side(p,i);var b=t.cell(q);
                if(q.x()<p.x() || q.z()<p.z() || b==null || b.kind()==Kind.STREAM || b.y()!=c.y()
                        || c.form()!=Form.WIDE && b.form()!=Form.WIDE)continue;
                int diff=t.column(p.x(),p.z()).bed()-t.column(q.x(),q.z()).bed();
                edges++;
                if(Math.abs(diff)>=3)before++;
                if(Math.abs(diff-delta.getOrDefault(p,0)+delta.getOrDefault(q,0))>=3)after++;
            }
        }
        System.out.printf("%s,%d,%d,%d,%d,%d%n",grid.getFileName().toString().replace(".climate15",""),shelves,one,edges,before,after);
    }
    public static void main(String[] args)throws Exception {
        System.out.println("seed,shelves,deepened,edges,before,after");
        for(String path:args)run(Path.of(path));
    }
}
