package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Bounded development generator. Compile complete drainage trees before
 * querying a column. No access to old blocks, terrain profiles or seed caches. */
final class AtlasTerrain {
    record Column(int bed,int top,boolean river) {}
    record Stats(int chosen,int admitted,int boundary,int rejected,int trees,int wet,int failures) {}
    record Mesh(int sea,ValleyNetwork.Result network,ContinentalRelief surface) {}
    final Map<Integer,List<Pos>> axis=new TreeMap<>();
    int full,half,fallback;
    final Mesh plan;
    private final boolean curves;
    boolean curved(){return curves;}
    private final Map<Pos,RiverScale.Cell> water=new HashMap<>();
    private static final int[] D={1,0,-1,0,1};
    final Stats stats;
    private final Highlands mountains;
    final SpringBowls oases=new SpringBowls();
    int estuaryColumns;
    void estuaries() {
        int before=water.size();
        Estuary.carve(this,water,pools);
        estuaryColumns=water.size()-before;
    }
    int supportedBanks(){return shoulders.size();}
    void headwaters(SpringBowls.Site site) {
        oases.carve(this,water,pools,site);
    }
    private final Map<Pos,Integer> falling=new HashMap<>(),pools=new HashMap<>();
    final FanPlan fans=new FanPlan();
    final Floodplain floodplain;
    final Braid braid;
    final BankRelief bankRelief;
    final GravelFlat gravelFlat;
    private final Shoreline shore;
    private Set<Pos> lowered=Set.of();
    boolean lowered(Pos p){return lowered.contains(p);}
    boolean protectedBed(Pos p) {
        return pools.containsKey(p) || falling.containsKey(p) || sideFalls.containsKey(p) ||
                rocks.containsKey(p) || fans.material(p)!=null || fans.level(p)!=null;
    }
    final List<Highlands.Ridge> gorges=new ArrayList<>();
    final List<SideSpring> springs=new ArrayList<>();
    private final Map<Pos,Integer> sideFalls=new HashMap<>();
    int fallingTop(int x,int z) {
        var p=new Pos(x,z);
        return falling.getOrDefault(p,sideFalls.getOrDefault(p,Integer.MIN_VALUE));
    }
    private void addSpring(Highlands.Ridge r,boolean high) {
        var s=SideSpring.find(this,r,high);
        if(s==null)return;
        springs.add(s);
        for(var q:s.path()) {
            boolean head=q.equals(s.source());
            water.put(q,new RiverScale.Cell(s.stage()+(head?s.drop():0),RiverScale.Kind.STREAM,
                    head?RiverScale.Form.ROCK_SPRING:RiverScale.Form.CHANNEL));
            pools.put(q,q.equals(s.foot()) && high?3:1);
        }
        if(high)sideFalls.put(s.foot(),s.stage()+s.drop());
    }
    Set<Pos> drops() {return Collections.unmodifiableSet(falling.keySet());}
    final Map<Pos,Integer> rocks=new HashMap<>();
    final List<Torrent.Split> splits=new ArrayList<>();
    private RiverScale.Shape divert(RiverScale.Shape shape,List<Integer> group,int last) {
        for(int source:group) {
            var a=plan.network().points().get(source);
            var r=mountains.at(a.x(),a.z());
            if(r==null || r.x()!=a.x() || r.z()!=a.z())continue;
            var wet=new LinkedHashMap<>(shape.water());
            var t=new Torrent(r,plan.surface(),wet);
            if(!t.carve())continue;
            var edited=new RiverScale.Shape(wet,shape.locked(),shape.lips());
            if(!valid(edited,group,last))continue;
            shape=edited;rocks.putAll(t.rock);splits.addAll(t.splits);
        }
        return shape;
    }
    private void waterfall(Highlands.Ridge r,boolean varied) {
        if(varied) {
            gorges.add(r);
            if(r.lowerLift()>0) plunge(r,r.lip(),r.footLip()-r.lip()-2,true);
            plunge(r,r.footLip(),r.poolLength(),false);
            return;
        }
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
    private void plunge(Highlands.Ridge r,int lip,int length,boolean upper) {
        for(int v=-1;v<=1;v++) {
            var foot=r.at(lip+1,v);
            int top=water.get(r.at(lip,v)).y();
            if(top-water.get(foot).y()<16)throw new IllegalStateException("short fall");
            falling.put(foot,top);
        }
        for(int k=1;k<=(upper?length:104);k++)for(int v=-7;v<=7;v++) {
            var p=r.at(lip+k,v);var c=water.get(p);
            if(c==null || c.kind()!=RiverScale.Kind.STREAM)continue;
            double depth;
            if(k<=length) {
                double radius=Math.hypot((k-length*.4)/(length*.6),v/(upper?3.0:5.5));
                depth=2+Math.min(6,r.lift()/6.0)*Math.max(0,1-radius);
            } else {
                double bend=Math.sin(.105*k+r.phase());
                depth=2.3+1.2*Math.cos(k*.24+r.phase())-.52*Math.abs(v-bend*2);
            }
            pools.put(p,Math.clamp((int)Math.round(depth),1,8));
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
        this(p,include,mountains,false);
    }
    AtlasTerrain(Mesh p,java.util.function.BiPredicate<Integer,Integer> include,Highlands mountains,boolean curves) {
        this(p,include,mountains,curves,false);
    }
    AtlasTerrain(Mesh p,java.util.function.BiPredicate<Integer,Integer> include,Highlands mountains,boolean curves,boolean varied) {
        this(p,include,mountains,curves,varied,false);
    }
    final boolean lowland;
    AtlasTerrain(Mesh p,java.util.function.BiPredicate<Integer,Integer> include,Highlands mountains,boolean curves,boolean varied,boolean lowland) {
        this(p,include,mountains,curves,varied,lowland,false);
    }
    AtlasTerrain(Mesh p,java.util.function.BiPredicate<Integer,Integer> include,Highlands mountains,boolean curves,boolean varied,boolean lowland,boolean tall) {
        this.lowland=lowland;
        this.curves=curves;this.mountains=mountains;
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
            RiverScale.Shape shape=null;
            for(double strength:lowland?new double[]{1,.70,.42,.22,-1,0}:curves?new double[]{1,.70,.42,.22,0}:new double[]{0}) {
                var curve=strength==0?null:new ReachCurve(graph,group,p.surface(),mountains,strength,tall?p.sea():Integer.MIN_VALUE);
                if(curve!=null && !curve.simple())continue;
                var tree=new ValleyTree(graph,group,p.surface(),p.sea(),curve);
                if(!tree.inside()) {if(curve==null)boundary+=group.size();continue;}
                var base=curve==null || strength<0?tree.solve(0,0).or(()->tree.solve(1,1)):tree.solve(1,1);
                if(base.isEmpty()) {if(curve==null)rejected+=group.size();continue;}
                var candidate=RiverScale.shape(graph,group,classes,p.surface(),base.get().water(),mountains,curve,curves,varied,p.sea());
                if(!valid(candidate,group,e.getKey())) {if(curve==null)failures+=group.size();continue;}
                shape=candidate;
                if(curves) {
                    if(curve!=null) {
                        curve.record(axis);
                        if(strength==1)full++;else half++;
                    } else {
                        fallback++;
                        for(int source:group)for(int j=source;graph.points().get(j).next()>=0;j=graph.points().get(j).next()){
                            var a=graph.points().get(j);var b=graph.points().get(a.next());
                            var line=new ArrayList<Pos>();
                            for(int k=0;k<64;k++)line.add(ValleyGrade.at(a,b,k));
                            axis.put(j,line);
                        }
                    }
                }
                break;
            }
            if(shape==null)continue;
            if(curves && mountains!=null)shape=divert(shape,group,e.getKey());
            water.putAll(shape.water());admitted+=group.size();trees++;
            if(mountains!=null) for(int source:group) {
                var a=graph.points().get(source);
                var r=mountains.at(a.x(),a.z());
                if(r!=null && r.x()==a.x() && r.z()==a.z()) waterfall(r,curves);
            }
        }
        for(var r:gorges) {
            addSpring(r,true);
            addSpring(r,false);
        }
        for(var r:gorges)fans.build(this,r,water);
        braid=new Braid(this,water);
        floodplain=new Floodplain(this);
        bankRelief=new BankRelief(this);
        gravelFlat=new GravelFlat(this);
        lowered=ShelfSlope.plan(this);
        shore=curves?new Shoreline(this):null;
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
    int rawDepth(Pos pos,RiverScale.Cell cell) {
        int x=pos.x(),z=pos.z();
        int depth=2;
        if(curves && cell.kind()!=RiverScale.Kind.STREAM) {
            // Riffle/pool sequences vary independently of the small bed relief.
            // Only the added shallows may drop below two blocks of water.
            double pool=RiverNoise.sample(x,z,29,1151);
            double bed=RiverNoise.sample(x,z,7,1237);
            if(cell.form()==RiverScale.Form.WIDE) {
                depth=pool+.8*bed>0?2:1;
            } else {
                int scour=cell.form()==RiverScale.Form.OUTER?1:
                        cell.form()==RiverScale.Form.INNER?-1:0;
                int base=cell.kind()==RiverScale.Kind.GREAT?5:3;
                depth=Math.max(2,base+scour+(int)Math.round(1.45*pool+.76*bed));
            }
        }
        return depth;
    }
    // Opt in after drainage and banks are finalized. Rasterize the union of
    // protected footprints just once. Grid corners within 8 m stay at zero,
    // then four more 8 m steps blend into the surrounding hills.
    boolean rollingLand;
    private volatile Map<Pos,Integer> clearance;
    private synchronized Map<Pos,Integer> makeClearance() {
        if(clearance!=null)return clearance;
        var occupied=new HashSet<Pos>();
        for(var cells:List.of(water.keySet(),falling.keySet(),sideFalls.keySet(),rocks.keySet(),
                floodplain.columns.keySet(),gravelFlat.columns.keySet(),bankRelief.columns.keySet(),
                braid.bars.keySet()))
            for(var p:cells)occupied.add(new Pos(p.x()>>3,p.z()>>3));
        var grid=new HashMap<Pos,Integer>();
        for(var p:occupied)for(int i=-4;i<=5;i++)for(int j=-4;j<=5;j++) {
            int d=Math.max(Math.max(-i,i-1),Math.max(-j,j-1));
            grid.merge(new Pos(p.x()+i,p.z()+j),Math.max(0,d-1),Math::min);
        }
        return clearance=grid;
    }
    private double hillRoom(int x,int z) {
        var g=clearance;
        if(g==null)g=makeClearance();
        int i=x>>3,j=z>>3;
        double u=(x&7)/8.,v=(z&7)/8.;
        double a=(1-u)*g.getOrDefault(new Pos(i,j),4)+u*g.getOrDefault(new Pos(i+1,j),4);
        double b=(1-u)*g.getOrDefault(new Pos(i,j+1),4)+u*g.getOrDefault(new Pos(i+1,j+1),4);
        double room=((1-v)*a+v*b)*.25;
        // The ridge also owns the alluvial fan for 64 m beyond its toe.
        var ridge=mountains==null?null:mountains.at(x,z);
        if(ridge!=null) {
            int along=ridge.u(x,z),across=Math.abs(ridge.v(x,z));
            int outside=Math.max(Math.max(-240-along,along-384),across-256);
            room=Math.min(room,Math.clamp(outside/32.,0,1));
        }
        return room;
    }
    boolean shoreRoom(int x,int z) {
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
            var p=new Pos(x+dx,z+dz);
            if(!plan.surface().contains(p.x(),p.z()) || water.containsKey(p) || protectedBed(p) ||
                    floodplain.columns.containsKey(p) || gravelFlat.columns.containsKey(p) ||
                    bankRelief.columns.containsKey(p) || braid.bars.containsKey(p))return false;
        }
        return true;
    }
    // The edge seal in baseColumn can force a lone row up to water level.
    // Keep the seal, then support it with a dry shoulder. Compile once after
    // springs and outlets, before publication. No writes to the river graph.
    private Map<Pos,Integer> shoulders=Map.of();
    void taperBanks(Set<Pos> reservedBanks) {
        var edge=new HashMap<Pos,Integer>();
        for(var p:water.keySet()) {
            int stage=water.get(p).y();
            if(stage<=plan.sea() || protectedBed(p))continue;
            for(int k=0;k<4;k++) {
                var q=side(p,k);
                if(!plainBank(q,reservedBanks))continue;
                int raw=plan.surface().height(q.x(),q.z());
                if(raw<plan.sea() || raw>stage)continue;
                var b=baseColumn(q.x(),q.z());
                if(b.bed()!=stage || b.top()!=stage)continue;
                edge.merge(q,stage,Math::max);
            }
        }
        var adjusted=new HashMap<Pos,Integer>();
        // Simultaneous fronts take the highest compatible support. No cell
        // propagates across standing water, special deposits or a higher ridge.
        for(int distance=1;distance<=8 && !edge.isEmpty();distance++) {
            var next=new HashMap<Pos,Integer>();
            for(var e:edge.entrySet()) {
                var p=e.getKey();
                boolean wide=distance==2 && RiverNoise.sample(p.x(),p.z(),11,1529)>.1;
                int y=e.getValue()-(distance==1 || wide?0:1);
                if(y<=plan.sea())continue;
                for(int k=0;k<4;k++) {
                    var q=side(p,k);
                    if(adjusted.getOrDefault(q,Integer.MIN_VALUE)>=y ||
                            next.getOrDefault(q,Integer.MIN_VALUE)>=y || !plainBank(q,reservedBanks))continue;
                    var c=baseColumn(q.x(),q.z());
                    if(c.bed()<plan.sea() || c.bed()!=c.top() || c.bed()>=y)continue;
                    next.put(q,y);
                }
            }
            adjusted.putAll(next);
            edge=next;
        }
        shoulders=adjusted;
    }
    boolean plainBank(Pos p,Set<Pos> reserved) {
        return !water.containsKey(p) && plan.surface().contains(p.x(),p.z()) &&
                !reserved.contains(p) && !protectedBed(p) && !gravelFlat.columns.containsKey(p) &&
                !bankRelief.columns.containsKey(p) && !braid.bars.containsKey(p) && !floodplain.columns.containsKey(p);
    }
    private boolean coast;
    private Map<Pos,Integer> slopes=Map.of(),notches=Map.of();
    void addShelves(Map<Pos,RiverScale.Cell> fill) {water.putAll(fill);}
    void finishSection(Map<Pos,Integer> depths,Map<Pos,Integer> cuts,Map<Pos,Integer> overhangs) {
        pools.putAll(depths);
        coast=true;
        slopes=cuts;
        notches=overhangs;
    }
    int notch(Pos p){return notches.getOrDefault(p,Integer.MIN_VALUE);}
    Column column(int x,int z) {
        if(!slopes.isEmpty()) {
            var cut=slopes.get(new Pos(x,z));
            if(cut!=null)return new Column(cut,cut,false);
        }
        if(!oases.banks.isEmpty()) {
            var y=oases.banks.get(new Pos(x,z));
            if(y!=null)return new Column(y,y,false);
        }
        if(!shoulders.isEmpty()) {
            var y=shoulders.get(new Pos(x,z));
            if(y!=null)return new Column(y,y,false);
        }
        var c=baseColumn(x,z);
        if(shore==null || c.river())return c;
        if(c.bed()>plan.sea()) {
            if(c.top()!=c.bed())return c;
            int h=plan.surface().landHeight(x,z,plan.sea(),rollingLand?hillRoom(x,z):0);
            if(coast && c.bed()<=plan.sea()+7)h=plan.surface().coastalHeight(x,z,plan.sea(),h);
            if(h==c.bed() || plan.surface().height(x,z)!=c.bed() || !shoreRoom(x,z))return c;
            return new Column(h,h,false);
        }
        int h=shore.adjust(x,z,c.bed());
        if(coast && h==plan.sea() && h==c.bed() && c.top()==h && shoreRoom(x,z)) {
            int dry=plan.surface().coastalHeight(x,z,h,h);
            return new Column(dry,dry,false);
        }
        return h==c.bed()?c:new Column(h,plan.sea(),false);
    }
    Column baseColumn(int x,int z) {
        var pos=new Pos(x,z);
        if(gravelFlat!=null) {
            var flat=gravelFlat.columns.get(pos);
            if(flat!=null)return flat;
        }
        if(bankRelief!=null) {
            var bank=bankRelief.columns.get(pos);
            if(bank!=null)return bank;
        }
        if(braid!=null) {
            var bar=braid.bars.get(pos);
            if(bar!=null)return bar;
        }
        if(floodplain!=null) {
            var terrace=floodplain.columns.get(pos);
            if(terrace!=null)return terrace;
        }
        var cell=water.get(pos);
        if(cell!=null) {
            int depth=rawDepth(pos,cell)+(lowered(pos)?1:0);
            return new Column(cell.y()-pools.getOrDefault(pos,depth),cell.y(),true);
        }
        var terrace=fans.level(pos);
        if(terrace!=null)return new Column(terrace,terrace,false);
        int h=plan.surface().height(x,z);
        if(h<plan.sea()) return new Column(h,plan.sea(),false);
        if(mountains!=null) {
            var r=mountains.at(x,z);
            if(r!=null) h+=Math.min(r.raising(x,z,curves),Math.max(0,(h-plan.sea())*12));
        }
        for(int k=0;k<4;k++) {
            var neighbor=side(pos,k);
            var b=water.get(neighbor);
            if(b!=null && !falling.isEmpty()) h=Math.max(h,falling.getOrDefault(neighbor,Integer.MIN_VALUE));
            if(b!=null) h=Math.max(h,b.y());
        }
        if(!rocks.isEmpty())h=Math.max(h,rocks.getOrDefault(pos,h));
        return new Column(h,h,false);
    }
}
