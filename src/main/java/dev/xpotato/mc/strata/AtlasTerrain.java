package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Bounded development generator. Compile complete drainage trees before
 * querying a column. No access to old blocks, terrain profiles or seed caches. */
final class AtlasTerrain {
    record Column(int bed,int top,boolean river) {}
    record Stats(int chosen,int admitted,int boundary,int rejected,int trees,int wet,int failures) {}
    record Mesh(int sea,ValleyNetwork.Result network,ContinentalRelief surface) {}
    private final Mesh plan;
    private final Map<Pos,RiverScale.Cell> water=new HashMap<>();
    private static final int[] D={1,0,-1,0,1};
    final Stats stats;
    private final Highlands mountains;
    private final Map<Pos,Integer> falling=new HashMap<>(),pools=new HashMap<>();
    int fallingTop(int x,int z) {return falling.getOrDefault(new Pos(x,z),Integer.MIN_VALUE);}
    Set<Pos> drops() {return Collections.unmodifiableSet(falling.keySet());}
    private void waterfall(Highlands.Ridge r) {
        for(int v=-1;v<=1;v++) {
            var lip=r.at(r.lip(),v);
            var foot=r.at(r.lip()+1,v);
            int top=water.get(lip).y();
            if(top-water.get(foot).y()<r.lift()) throw new IllegalStateException("lost drop");
            falling.put(foot,top);
            if(v!=0) for(int k=3;k<=12;k++) for(int j=2;j<=5;j++) {
                var q=r.at(r.lip()+k,j*v);
                if(water.containsKey(q)) pools.put(q,Math.max(2,6-j-Math.abs(k-7)/2));
            }
            for(int k=1;k<=9;k++) pools.put(r.at(r.lip()+k,v),2+Math.min(4,Math.min(k,10-k))-(v==0?0:1));
        }
    }
    static Pos side(Pos p,int k) {return new Pos(p.x()+D[k],p.z()+D[k+1]);}
    private boolean flows(Map<Pos,RiverScale.Cell> cells,List<Pos> starts,int sign) {
        var seen=new HashSet<>(starts);
        var q=new ArrayDeque<>(starts);
        while(!q.isEmpty()) {
            var p=q.remove();
            int y=cells.get(p).y();
            for(int k=0;k<4;k++) {
                var b=side(p,k);
                var v=cells.get(b);
                if(v!=null && sign*(v.y()-y)>=0 && seen.add(b)) q.add(b);
            }
        }
        return seen.size()==cells.size();
    }
    private boolean valid(RiverScale.Shape shape,List<Integer> sources,int last) {
        var cells=shape.water();
        var starts=new ArrayList<Pos>();
        for(int i:sources) {
            var s=plan.network().points().get(i);
            starts.add(new Pos(s.x(),s.z()));
        }
        var mouth=plan.network().points().get(plan.network().points().get(last).next());
        Pos end=null;int best=Integer.MAX_VALUE;
        for(var e:cells.entrySet()) {
            var p=e.getKey();int y=e.getValue().y();
            if(water.containsKey(p) || y<plan.sea()) return false;
            for(int k=0;k<4;k++) {
                var q=side(p,k);
                if(water.containsKey(q)) return false;
                var b=cells.get(q);
                if(b==null) {
                    if(!plan.surface().contains(q.x(),q.z())) return false;
                    int h=plan.surface().height(q.x(),q.z());
                    if(h<plan.sea() && y==plan.sea()) {
                        int d=Math.abs(mouth.x()-p.x())+Math.abs(mouth.z()-p.z());
                        if(d<best) {best=d;end=p;}
                    }
                    if(h<plan.sea() && y>plan.sea()) return false;
                } else {
                    if(y-b.y()>1 && !shape.lips().contains(p)) return false;
                    var opposite=cells.get(side(p,(k+2)%4));
                    if(opposite!=null && b.y()>y && opposite.y()>y) return false;
                }
            }
        }
        return end!=null && best<=128 && flows(cells,starts,-1) && flows(cells,List.of(end),1);
    }
    AtlasTerrain(WaterAtlas.Plan p) {
        this(new Mesh(p.sea(),p.network(),p.surface()),(x,z)->Math.max(Math.abs(x),Math.abs(z))<=4224);
    }
    AtlasTerrain(Mesh p,java.util.function.BiPredicate<Integer,Integer> include) {
        this(p,include,null);
    }
    AtlasTerrain(Mesh p,java.util.function.BiPredicate<Integer,Integer> include,Highlands mountains) {
        this.mountains=mountains;
        plan=p;
        var graph=p.network();
        var classes=RiverScale.classify(graph);
        int chosen=0,admitted=0,boundary=0,rejected=0,trees=0,failures=0;
        for(var e:RiverScale.groups(graph).entrySet()) {
            if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            var group=e.getValue();
            boolean in=false;
            for(int s:group) {
                for(int j=s;j>=0;j=graph.points().get(j).next()) {
                    var v=graph.points().get(j);
                    if(include.test(v.x(),v.z())) {in=true;break;}
                }
                if(in) break;
            }
            if(!in) continue;
            chosen+=group.size();
            var tree=new ValleyTree(graph,group,p.surface(),p.sea());
            if(!tree.inside()) {boundary+=group.size();continue;}
            var base=tree.solve(0,0).or(()->tree.solve(1,1));
            if(base.isEmpty()) {rejected+=group.size();continue;}
            var shape=RiverScale.shape(graph,group,classes,p.surface(),base.get().water(),mountains);
            if(!valid(shape,group,e.getKey())) {failures+=group.size();continue;}
            water.putAll(shape.water());admitted+=group.size();trees++;
            if(mountains!=null) for(int source:group) {
                var a=graph.points().get(source);
                var r=mountains.at(a.x(),a.z());
                if(r!=null && r.x()==a.x() && r.z()==a.z()) waterfall(r);
            }
        }
        stats=new Stats(chosen,admitted,boundary,rejected,trees,water.size(),failures);
    }
    void write(java.nio.file.Path file) throws java.io.IOException {
        var dir=file.toAbsolutePath().getParent();
        java.nio.file.Files.createDirectories(dir);
        var tmp=java.nio.file.Files.createTempFile(dir,"atlas-", ".tmp");
        try {
            try(var out=java.nio.file.Files.newBufferedWriter(tmp)) {
                out.write("x,z,water_y,kind,form\n");
                for(var p:water.keySet().stream().sorted(Comparator.comparingInt(Pos::z).thenComparingInt(Pos::x)).toList()) {
                    if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
                    var v=water.get(p);
                    out.write(p.x()+","+p.z()+","+v.y()+","+v.kind()+","+v.form()+"\n");
                }
            }
            java.nio.file.Files.move(tmp,file,java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {java.nio.file.Files.deleteIfExists(tmp);}
    }
    RiverScale.Cell cell(Pos p) {return water.get(p);}
    Set<Pos> positions() {return Collections.unmodifiableSet(water.keySet());}
    Column column(int x,int z) {
        var pos=new Pos(x,z);
        var cell=water.get(pos);
        if(cell!=null) return new Column(cell.y()-pools.getOrDefault(pos,2),cell.y(),true);
        int h=plan.surface().height(x,z);
        if(h<plan.sea()) return new Column(h,plan.sea(),false);
        if(mountains!=null) {
            var r=mountains.at(x,z);
            if(r!=null) h+=Math.min(r.raising(x,z),Math.max(0,(h-plan.sea())*12));
        }
        for(int k=0;k<4;k++) {
            var neighbor=side(pos,k);
            var b=water.get(neighbor);
            if(b!=null && !falling.isEmpty()) h=Math.max(h,falling.getOrDefault(neighbor,Integer.MIN_VALUE));
            if(b!=null) h=Math.max(h,b.y());
        }
        return new Column(h,h,false);
    }
}
