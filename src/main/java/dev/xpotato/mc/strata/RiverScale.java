package dev.xpotato.mc.strata;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** A reach retains the strongest upstream navigation requirement. Discharge
 * is a relative catchment score, not cubic metres per second. */
final class RiverScale {
    enum Kind { STREAM, RIVER, GREAT }
    enum Form { CHANNEL, SPRING, NARROWS, RAPID, TORRENT, FALL, WIDE, ROCK_SPRING, INNER, OUTER }
    record Reach(Kind kind,int longest,int flow,int drop) {}
    record Cell(int y,Kind kind,Form form) {}
    record Shape(Map<Pos,Cell> water,Set<Pos> locked,Set<Pos> lips) {}
    private static final int[] D={1,0,-1,0,1};
    static Pos side(Pos p,int k) {return new Pos(p.x()+D[k],p.z()+D[k+1]);}
    static Map<Integer,Reach> classify(ValleyNetwork.Result plan) {
        var longest=new HashMap<Integer,Integer>();
        for(int source:plan.springs()) {
            int dist=plan.points().get(source).distance();
            for(int j=source;j>=0;j=plan.points().get(j).next()) longest.merge(j,dist,Math::max);
        }
        var result=new TreeMap<Integer,Reach>();
        for(var e:plan.points().entrySet()) {
            int j=e.getKey(),distance=longest.get(j);
            var a=e.getValue();
            if(a.next()<0) continue;
            Kind kind=distance>=2048 && a.flow()>=1000?Kind.GREAT:
                    distance>=1024 || a.flow()>=500?Kind.RIVER:Kind.STREAM;
            result.put(j,new Reach(kind,distance,a.flow(),a.stage()-plan.points().get(a.next()).stage()));
        }
        return result;
    }
    private final Map<Pos,Cell> water=new LinkedHashMap<>();
    private final Set<Pos> locked=new HashSet<>(),lips=new HashSet<>();
    private final ContinentalRelief surface;
    private int h(Pos p) {return surface.height(p.x(),p.z());}
    private static Pos at(ValleyNetwork.Point a,ValleyNetwork.Point b,int k,int off) {
        int dx=(b.x()-a.x())/64,dz=(b.z()-a.z())/64;
        return new Pos(a.x()+k*dx+off*dz,a.z()+k*dz-off*dx);
    }
    private boolean fits(Pos p,int y) {
        if(h(p)<y-3 || h(p)>y+3) return false;
        for(int k=0;k<4;k++) {
            var b=side(p,k);
            if(!water.containsKey(b) && h(b)<y-1) return false;
        }
        return true;
    }
    private void tag(Pos p,Kind kind) {
        var c=water.get(p);
        if(c!=null && c.kind.ordinal()<kind.ordinal()) water.put(p,new Cell(c.y,kind,c.form));
        if(c!=null && kind!=Kind.STREAM) locked.add(p);
    }
    private static boolean straight(ValleyNetwork.Point a,ValleyNetwork.Point b) {
        return a.x()==b.x() || a.z()==b.z();
    }
    private RiverScale(ContinentalRelief surface,Map<Pos,Integer> existing) {
        this.surface=surface;
        existing.forEach((p,y)->water.put(p,new Cell(y,Kind.STREAM,Form.CHANNEL)));
    }
    static Shape shape(ValleyNetwork.Result network,List<Integer> sources,Map<Integer,Reach> classes,
                       ContinentalRelief surface,Map<Pos,Integer> existing) {
        return shape(network,sources,classes,surface,existing,null);
    }
    static Shape shape(ValleyNetwork.Result network,List<Integer> sources,Map<Integer,Reach> classes,
                       ContinentalRelief surface,Map<Pos,Integer> existing,Highlands mountains) {
        return shape(network,sources,classes,surface,existing,mountains,null,false);
    }
    static Shape shape(ValleyNetwork.Result network,List<Integer> sources,Map<Integer,Reach> classes,
                       ContinentalRelief surface,Map<Pos,Integer> existing,Highlands mountains,ReachCurve curve,boolean varied) {
        return shape(network,sources,classes,surface,existing,mountains,curve,varied,false,0);
    }
    static Shape shape(ValleyNetwork.Result network,List<Integer> sources,Map<Integer,Reach> classes,
                       ContinentalRelief surface,Map<Pos,Integer> existing,Highlands mountains,ReachCurve curve,boolean varied,
                       boolean variableWidth,int sea) {
        var s=new RiverScale(surface,existing);
        var edges=new TreeSet<Integer>();
        for(int source:sources) {
            for(int j=source;network.points().get(j).next()>=0;j=network.points().get(j).next()) edges.add(j);
        }
        // A tributary earns its own width. The larger combined discharge applies
        // below a junction, never retroactively to both approaching arms.
        var incoming=new HashMap<Integer,Integer>();
        Map<Pos,Margin> margins=variableWidth?new HashMap<>():null;
        if(variableWidth) for(int j:edges) {
            var a=network.points().get(j);
            incoming.merge(a.next(),a.flow(),Math::max);
        }
        for(int j:edges) {
            var a=network.points().get(j);var b=network.points().get(a.next());
            int len=curve==null?64:curve.line(j).size();
            int before=incoming.getOrDefault(j,0);
            boolean waterfall=variableWidth && mountains!=null && a.spring() && mountains.at(a.x(),a.z())!=null;
            for(int k=0;k<=len;k++) {
                var p=curve==null?ValleyGrade.at(a,b,k):k<len?curve.line(j).get(k):new Pos(b.x(),b.z());
                var margin=variableWidth && !waterfall?margin(a,b,classes.get(j),before,k,len):null;
                for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {
                    var q=new Pos(p.x()+x,p.z()+z);
                    s.tag(q,classes.get(j).kind);
                    if(margin!=null && existing.containsKey(q))margins.putIfAbsent(q,margin);
                    if((k<12 || k>len-12) && s.water.containsKey(q)) s.locked.add(q);
                }
            }
        }
        for(int j:edges) {
            var a=network.points().get(j);var b=network.points().get(a.next());
            if(!straight(a,b) || b.next()<0) continue;
            var r=classes.get(j);
            if(mountains!=null && a.spring()) {
                var ridge=mountains.at(a.x(),a.z());
                if(ridge!=null && a.x()==ridge.x() && a.z()==ridge.z()) {
                    if(r.kind!=Kind.STREAM || b.x()-a.x()!=ridge.dx()*64 || b.z()-a.z()!=ridge.dz()*64)
                        throw new IllegalStateException("invalid waterfall edge");
                    s.bench(ridge,varied);
                    continue;
                }
            }
            if(!variableWidth && curve==null && r.kind==Kind.GREAT) s.widen(a,b);
            if(mountains==null && r.kind==Kind.STREAM && r.drop>=4) s.gorge(a,b,r);
        }
        for(int j:sources) {
            var a=network.points().get(j);
            var p=new Pos(a.x(),a.z());
            var c=s.water.get(p);
            Form form=Form.SPRING;
            // Only a stream may acquire a low rock roof. Keep the
            // facing towards the downstream reach and the outlet open.
            var b=network.points().get(a.next());
            if(c.kind==Kind.STREAM && straight(a,b)) {
                var wall=at(a,b,-2,0);
                if(!s.water.containsKey(wall) && surface.contains(wall.x(),wall.z()) && s.h(wall)>=c.y+1) {
                    var throat=at(a,b,-1,0);
                    var entrance=s.water.get(throat);
                    if(entrance!=null && entrance.y==c.y && entrance.kind==Kind.STREAM) {
                        form=Form.ROCK_SPRING;
                    }
                }
            }
            s.water.put(p,new Cell(c.y,c.kind,form));
        }
        if(curve!=null) {
            for(int edge:edges)s.bend(curve.line(edge));
        }
        if(curve!=null || variableWidth)s.shelves(margins,sea);
        return new Shape(Collections.unmodifiableMap(s.water),Set.copyOf(s.locked),Set.copyOf(s.lips));
    }
    // Use a supported shelf at the existing water level. Never raise the
    // centreline or the existing surface to obtain a wider section.
    private void bench(Highlands.Ridge ridge,boolean varied) {
        // The graph is solved in coordinates relative to the rock bench.
        // Only the spring edge has a discontinuous datum. Keep all three lanes.
        for(int u=-1;u<59;u++) for(int v=-1;v<=1;v++) {
            var p=ridge.at(u,v);
            var old=Objects.requireNonNull(water.get(p));
            int rise=ridge.raising(p.x(),p.z(),varied);
            if(rise!=(varied?ridge.datum(u):u<=ridge.lip()?ridge.lift():0)) throw new IllegalStateException("bench clearance");
            if(u==ridge.lip() || varied && u==ridge.footLip()) lips.add(p);
            water.put(p,new Cell(old.y+rise,Kind.STREAM,lips.contains(p)?Form.FALL:Form.CHANNEL));
        }
        if(varied) {
            if(ridge.lowerLift()>0) basin(ridge,ridge.lip(),ridge.footLip()-ridge.lip()-2,true);
            basin(ridge,ridge.footLip(),ridge.poolLength(),false);
            return;
        }
        // Widen only below the rock shoulders. Mirror each bank lane so the
        // extension inherits its exact longitudinal supply and drainage.
        for(int i=3;i<=12;i++) for(int sign:new int[]{-1,1}) {
            int u=ridge.lip()+i;
            int radius=2+Math.min(3,Math.min(i-3,12-i));
            if(sign<0 && radius>2) radius--;
            var lane=water.get(ridge.at(u,sign));
            for(int v=2;v<=radius;v++) {
                var p=ridge.at(u,sign*v);
                if(ridge.raising(p.x(),p.z())>0 || h(p)<lane.y-1 || h(p)>lane.y+2) break;
                water.put(p,lane);
            }
        }
    }
    // Grow contiguous shoulders from the solved three-lane channel. A dry
    // rock, another reach or an incompatible stage ends that cross-section.
    private void basin(Highlands.Ridge r,int lip,int length,boolean upper) {
        int extent=upper?length:Math.min(164,lip+104)-lip;
        for(int k=3;k<=extent;k++)for(int sign:new int[]{-1,1}) {
            int u=lip+k;
            var lane=water.get(r.at(u,sign));
            if(lane==null || lane.kind!=Kind.STREAM || lane.form==Form.FALL)continue;
            double drift=Math.sin(.105*k+r.phase())+.45*Math.cos(.22*k-r.phase());
            boolean pool=k<=length;
            double width=upper?2:switch(r.valley()){case SLOT -> 3;case SPUR -> 4;case TROUGH -> 6;};
            double taper=Math.min(1,(extent-k)/10.0);
            double reach=pool?width*Math.sin(Math.PI*(k-2)/(length-1)):
                    taper*(.5*width+sign*drift*2+.7*Math.sin(k*.27));
            int radius=1+Math.clamp((int)Math.round(reach+(pool?sign*drift*.7:0)),0,6);
            for(int v=2;v<=radius;v++) {
                var p=r.at(u,sign*v);
                if(water.containsKey(p) || !surface.contains(p.x()-1,p.z()-1)
                        || !surface.contains(p.x()+1,p.z()+1))break;
                int rock=r.raising(p.x(),p.z(),true);
                int grade=h(p)+rock-lane.y;
                if(grade< -1 || grade>2 || rock!=r.datum(u))break;
                boolean ok=true;
                for(int j=0;j<4;j++) {
                    var q=side(p,j);var c=water.get(q);
                    if(c==null ? h(q)+r.raising(q.x(),q.z(),true)<lane.y-1 : Math.abs(c.y-lane.y)>1)ok=false;
                }
                if(!ok)break;
                water.put(p,new Cell(lane.y,Kind.STREAM,pool?Form.WIDE:Form.RAPID));
            }
        }
    }
    // A longer baseline suppresses turns introduced by rounding the centreline.
    // Classify the existing lane first so its side can guide shelf growth.
    private void bend(List<Pos> line) {
        for(int i=9;i+9<line.size();i++) {
            var a=line.get(i-9);var p=line.get(i);var b=line.get(i+9);
            int dx=b.x()-a.x(),dz=b.z()-a.z();
            int turn=dx*(b.z()+a.z()-2*p.z())-dz*(b.x()+a.x()-2*p.x());
            if(Math.abs(turn)<27)continue;
            for(int k=0;k<4;k++) {
                var q=side(p,k);var c=water.get(q);
                if(c==null || c.kind==Kind.STREAM || c.form!=Form.CHANNEL)continue;
                int cross=dx*(q.z()-p.z())-dz*(q.x()-p.x());
                if(Math.abs(cross)>=11)water.put(q,new Cell(c.y,c.kind,cross*turn>0?Form.INNER:Form.OUTER));
            }
        }
    }
    private record Edge(Pos p,Form bank) {}
    private record Margin(ValleyNetwork.Point from,ValleyNetwork.Point to,double width) {
        boolean connected(Margin other) {
            return other!=null && (from==other.from || from==other.to || to==other.from);
        }
    }
    private static Margin margin(ValleyNetwork.Point a,ValleyNetwork.Point b,Reach r,int before,int k,int len) {
        double blend=Math.min(1.,k/28.);
        double discharge=before+(a.flow()-before)*blend;
        double distance=r.longest-a.distance()+64.*k/len;
        double gain=Math.min(1.,Math.max(0.,(distance-12)/100.));
        double width=.48+Math.sqrt(Math.min(3200.,discharge)/130.)+Math.min(1.,distance/1300.);
        return new Margin(a,b,gain*width);
    }
    private void shelves(Map<Pos,Margin> margins,int sea) {
        var frontier=new ArrayList<Edge>();
        for(var e:water.entrySet()) { var p=e.getKey();var c=e.getValue();
            if((margins==null?c.kind!=Kind.STREAM:margins.containsKey(p) && margins.get(p).width>0)
                    && c.form!=Form.SPRING && c.form!=Form.ROCK_SPRING)
                frontier.add(new Edge(p,c.form));
        }
        for(int pass=0;pass<(margins==null?3:7);pass++) {
            var next=new ArrayList<Edge>();
            for(var edge:frontier) {
                var p=edge.p;
                var c=water.get(p);
                var margin=margins==null?null:margins.get(p);
                for(int k=0;k<4;k++) {
                    var q=side(p,k);
                    if(water.containsKey(q) || !surface.contains(q.x()-1,q.z()-1)
                            || !surface.contains(q.x()+1,q.z()+1) || h(q)<c.y-(margin!=null && c.y>sea+1?1:0) || h(q)>c.y+(margin==null?2:4))continue;
                    // Broad, shallow point bars on the inside, steep outer banks.
                    // The finer field breaks long parallel shorelines.
                    double bar=edge.bank==Form.INNER?.95:edge.bank==Form.OUTER?-.62:0;
                    double budget;
                    if(margin==null) {
                        budget=(c.kind==Kind.GREAT?2.1:1.04)+bar
                                +1.25*RiverNoise.sample(q.x(),q.z(),21,913)
                                +.68*RiverNoise.sample(q.x(),q.z(),5,977);
                    } else {
                        double reach=RiverNoise.sample(q.x(),q.z(),54,1409);
                        double local=RiverNoise.sample(q.x(),q.z(),15,1523);
                        double grain=RiverNoise.sample(q.x(),q.z(),5,977);
                        budget=margin.width*(1+.66*reach)+bar+1.65*local+.45*grain;
                    }
                    if(budget<=pass+.35)continue;
                    boolean safe=true;
                    for(int d=0;d<4;d++) {
                        var n=side(q,d);var other=water.get(n);
                        if(other==null?h(n)<c.y-(margin!=null && c.y>sea+1?1:0):other.y!=c.y ||
                                (margin==null?other.kind==Kind.STREAM:!margin.connected(margins.get(n))))safe=false;
                    }
                    if(safe) {
                        water.put(q,new Cell(c.y,c.kind,Form.WIDE));
                        if(margin!=null)margins.put(q,margin);
                        next.add(new Edge(q,edge.bank));
                    }
                }
            }
            frontier=next;
        }
    }
    private void widen(ValleyNetwork.Point a,ValleyNetwork.Point b) {
        // Stagger the two shelves, so the channel does not expand in
        // lockstep every time it crosses a grid cell.
        for(int sign:new int[]{-1,1}) for(int k=9;k<=55;k++) {
            int mix=Objects.hash(a.x()/64,a.z()/64,sign*31,a.flow());
            if(k<9+Math.floorMod(mix,13) || k>55-Math.floorMod(mix/17,12)) continue;
            var p=at(a,b,k,sign*2);
            var old=water.get(at(a,b,k,sign));
            if(old==null || water.containsKey(p) || !surface.contains(p.x()-1,p.z()-1)
                    || !surface.contains(p.x()+1,p.z()+1) || !fits(p,old.y)) continue;
            boolean safe=true;
            for(int d=0;d<4;d++) {
                var q=side(p,d);var other=water.get(q);
                if(other!=null && other.y!=old.y) safe=false;
                var opposite=water.get(side(q,d));
                if(other!=null && opposite!=null && opposite.y>other.y && old.y>other.y) safe=false;
            }
            if(safe) water.put(p,new Cell(old.y,Kind.GREAT,Form.WIDE));
        }
    }
    // Preserve the endpoints and total relief. Concentrate two existing
    // steps only inside a supported, single-lane section.
    private void gorge(ValleyNetwork.Point a,ValleyNetwork.Point b,Reach reach) {
        int shift=Math.floorMod(Objects.hash(a.x()/64,a.z()/64,a.flow()),7)-3;
        int first=16+shift,last=48+shift;
        var removed=new HashMap<Pos,Cell>();
        for(int k=first+1;k<last;k++) for(int off:new int[]{-1,1}) {
            var p=at(a,b,k,off);
            if(locked.contains(p) || !water.containsKey(p)) return;
            removed.put(p,water.get(p));
        }
        var up=water.get(at(a,b,first,0));var down=water.get(at(a,b,last,0));
        if(up==null || down==null) return;
        for(int off:new int[]{-1,1}) {
            var l=water.get(at(a,b,first,off));var r=water.get(at(a,b,last,off));
            if(l==null || r==null || l.y!=up.y || r.y!=down.y ||
                    h(at(a,b,first+1,off))<up.y-1 || h(at(a,b,last-1,off))<down.y-1) return;
        }
        removed.keySet().forEach(water::remove);
        int start=up.y,end=down.y;
        if(start<end || start-end>8) {water.putAll(removed);return;}
        int[] levels=new int[33];
        for(int trial=0;trial<3;trial++) {
            int cliff=trial==0 && reach.drop>=8 && start-end>=3?2:0;
            int run=trial==1 && start-end>=2?Math.min(3,start-end):0;
            int normal=start-end-cliff-run;
            boolean ok=true;
            for(int t=0;t<=32;t++) {
                int y=start-(int)Math.round(t*normal/32.0)-(t>=16?cliff:0)-Math.clamp(t-14,0,run);
                levels[t]=y;
                if(t==0 || t==32) continue;
                var p=at(a,b,t+first,0);
                if(locked.contains(p) || !fits(p,y)) ok=false;
            }
            if(!ok) continue;
            // The shoulders of the receiving column must also support
            // falling water up to the upstream lip, not just the pool.
            for(int t=1;t<32;t++) if(levels[t-1]>levels[t]) {
                for(int off:new int[]{-1,1})
                    if(h(at(a,b,t+first,off))<levels[t-1]-1) ok=false;
            }
            if(!ok) continue;
            for(int t=1;t<32;t++) {
                var p=at(a,b,t+first,0);
                int change=levels[t]-levels[t+1];
                Form form=change>=2?Form.FALL:change==0?Form.NARROWS:
                        run>0 && t>=14 && t<14+run?Form.TORRENT:Form.RAPID;
                if(form==Form.FALL) lips.add(p);
                water.put(p,new Cell(levels[t],Kind.STREAM,form));
            }
            return;
        }
        water.putAll(removed);
    }

    static Map<Integer,List<Integer>> groups(ValleyNetwork.Result network) {
        var groups=new TreeMap<Integer,List<Integer>>();
        for(int s:network.springs()) {
            int i=s;
            while(network.points().get(network.points().get(i).next()).next()>=0) i=network.points().get(i).next();
            groups.computeIfAbsent(i,k->new ArrayList<>()).add(s);
        }
        return groups;
    }
    static int write(Path file,ValleyNetwork.Result network,ContinentalRelief relief,int sea) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp=Files.createTempFile(file.getParent(),"streams-",".tmp");
        int count=0;
        var classes=classify(network);
        try {
            try(var out=Files.newBufferedWriter(tmp)) {
                out.write("lastLand,x,z,water,terrain,kind,form,downX,downZ,drop\n");
                for(var group:groups(network).entrySet()) {
                    if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
                    var tree=new ValleyTree(network,group.getValue(),relief,sea);
                    if(!tree.inside()) continue;
                    var base=tree.solve(0,0).or(()->tree.solve(1,1));
                    if(base.isEmpty()) continue;
                    var result=shape(network,group.getValue(),classes,relief,base.get().water());
                    var springs=new HashMap<Pos,Pos>();
                    for(int id:group.getValue()) {
                        var a=network.points().get(id);
                        springs.put(new Pos(a.x(),a.z()),ValleyGrade.at(a,network.points().get(a.next()),1));
                    }
                    for(var e:result.water.entrySet()) {
                        var p=e.getKey();var c=e.getValue();
                        int drop=0,dx=0,dz=0;
                        for(int k=0;k<4;k++) {
                            var neighbor=result.water.get(side(p,k));
                            if(neighbor!=null && c.y-neighbor.y>drop) {
                                drop=c.y-neighbor.y;dx=D[k];dz=D[k+1];
                            }
                        }
                        if(c.form==Form.ROCK_SPRING) {
                            var facing=springs.get(p);
                            dx=facing.x()-p.x();dz=facing.z()-p.z();
                            drop=c.y-result.water.get(facing).y;
                        }
                        out.write(group.getKey()+","+p.x()+","+p.z()+","+c.y+","+relief.height(p.x(),p.z())+
                                ","+c.kind+","+c.form+","+dx+","+dz+","+drop+"\n");
                    }
                    count++;
                }
            }
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {Files.deleteIfExists(tmp);}
        return count;
    }
}
