package dev.xpotato.mc.strata;

import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Climate;

/** Opt-in long river experiment. Immutable once published. Coordinates in blocks. */
final class Mainstem {
    static final int SIZE=4096;
    private static final Map<Climate.Sampler,Map<Long,Mainstem>> CACHE=new WeakHashMap<>();
    private static final Map<Climate.Sampler,Map<Long,Mainstem>> REACHES=new WeakHashMap<>();
    static Mainstem at(Climate.Sampler sampler,int x,int z) {
        return at(sampler,x,z,false);
    }
    private static final Map<Climate.Sampler,Map<Long,Mainstem>> NETWORK=new WeakHashMap<>();
    private static final Map<Climate.Sampler,Map<Long,Mainstem>> BASINS=new WeakHashMap<>();
    private static final Map<Climate.Sampler,Map<Long,Mainstem>> WILD=new WeakHashMap<>();
    final boolean wild;
    static final int HALO=1024;

    // One owner per mouth. Adjacent tiles query the same immutable plan within
    // its survey halo. No recursive lookups, neighbor chunks or generation order.
    static Mainstem basin(Climate.Sampler sampler,int x,int z) {
        return lookup(sampler,x,z,true,true,true);
    }
    record Window(List<Mainstem> rivers) {
        Cross cross(int x,int z) { return cross(x,z,false); }
        Cross cross(int x,int z,boolean natural) {
            if(rivers.isEmpty()) return null;
            Bend bend=natural?Bend.at(x,z):null;
            Cross best=null;
            for(var river:rivers) {
                Cross c=river.cross(x,z,bend);
                if(c!=null && (best==null || c.offset-c.radius<best.offset-best.radius)) best=c;
            }
            return best;
        }
    }
    static Window window(Climate.Sampler sampler,int x,int z,boolean extended) {
        return window(sampler,x,z,extended,0);
    }
    static Window window(Climate.Sampler sampler,int x,int z,boolean extended,int layout) {
        if(!extended) return new Window(List.of(network(sampler,x,z)));
        var local=new ArrayList<Mainstem>(4);
        x&=~15; z&=~15;
        for(int a=Math.floorDiv(x-HALO,SIZE);a<=Math.floorDiv(x+15+HALO,SIZE);a++)
            for(int b=Math.floorDiv(z-HALO,SIZE);b<=Math.floorDiv(z+15+HALO,SIZE);b++) {
                var r=lookup(sampler,a*SIZE,b*SIZE,true,true,true,layout>=44);
                if(r.indexed(x,z)) local.add(r);
            }
        return new Window(List.copyOf(local));
    }
    static Mainstem at(Climate.Sampler sampler,int x,int z,boolean graded) {
        return lookup(sampler,x,z,graded,false);
    }
    static Mainstem network(Climate.Sampler sampler,int x,int z) {
        return lookup(sampler,x,z,true,true);
    }
    private static Mainstem lookup(Climate.Sampler sampler,int x,int z,boolean graded,boolean network) {
        return lookup(sampler,x,z,graded,network,false);
    }
    private static Mainstem lookup(Climate.Sampler sampler,int x,int z,boolean graded,boolean network,boolean extended) {
        return lookup(sampler,x,z,graded,network,extended,false);
    }
    static Mainstem lookup(Climate.Sampler sampler,int x,int z,boolean graded,boolean network,boolean extended,boolean wild) {
        var cache=wild?WILD:extended?BASINS:network?NETWORK:graded?REACHES:CACHE;
        Map<Long,Mainstem> map;
        synchronized(cache) {
            map=cache.computeIfAbsent(sampler,k->new LinkedHashMap<>(16,.75f,true));
        }
        int a=Math.floorDiv(x,SIZE),b=Math.floorDiv(z,SIZE);
        synchronized(map) {
            var river=map.computeIfAbsent(ChunkPos.asLong(a,b),k->new Mainstem(sampler,a,b,graded,network,extended,wild));
            if(map.size()>32) map.remove(map.keySet().iterator().next());
            return river;
        }
    }

    record Point(double x,double z) {
        Point mix(Point p,double t) { return new Point(x+t*(p.x-x),z+t*(p.z-z)); }
        double distance(Point p) { return Math.hypot(p.x-x,p.z-z); }
    }
    record Segment(Point a,Point b,double from,double length,double head,double tail) {}
    final List<Segment> line=new ArrayList<>();
    private final Map<Long,List<Segment>> index=new HashMap<>();
    final double length;

    final boolean graded;

    // Move survey knots once, before subdivision. The existing height lattice
    // supplies the cross-valley slope without any extra density evaluations.
    private static ArrayList<Point> fair(ArrayList<Point> path,Catchment c) {
        var result=new ArrayList<>(path);
        for(int i=1;i<path.size()-1;i++) {
            var a=path.get(i-1);
            var b=path.get(i);
            var e=path.get(i+1);
            double len=a.distance(e);
            if(len<1) continue;
            double nx=(a.z-e.z)/len,nz=(e.x-a.x)/len;
            int k=((int)b.x-c.x0)/64+((int)b.z-c.z0)/64*c.n;
            int side=(int)Math.round(nx)+c.n*(int)Math.round(nz);
            double slope=c.ground[k-side]-c.ground[k+side];
            double phase=Math.sin(b.x*.033+b.z*.017+c.ground[k]*.08)
                    +.6*Math.sin(b.z*.042-b.x*.021);
            double flat=1/(1+Math.abs(slope)*.05);
            double turn=a.mix(e,.5).distance(b);
            double delta=(Math.clamp(slope*.36,-6,6)+6*phase*flat)*Math.max(0,1-turn/30);
            // Preserve endpoints and stay well inside the surveyed tile.
            var p=b.mix(a.mix(e,.5),Math.min(.46,turn/100));
            result.set(i,new Point(p.x+nx*delta,p.z+nz*delta));
        }
        return result;
    }

    // Route only to a patch of deep sea, never to a survey edge or isolated coast cell.
    Mainstem(Climate.Sampler sampler,int tx,int tz,boolean graded) {
        this(sampler,tx,tz,graded,false,false,false);
    }
    private Mainstem(Climate.Sampler sampler,int tx,int tz,boolean graded,boolean network,boolean extended,boolean wild) {
        this.wild=wild;
        this.graded=graded;
        var c=new Catchment(extended?65+2*HALO/64:65,tx*SIZE+SIZE/2,tz*SIZE+SIZE/2);
        int n=c.n;
        for(int r=0;r<n;r++) c.sample(sampler,r);
        c.solve();
        int[] end=new int[n*n];
        Arrays.fill(end,-2);
        var q=new ArrayDeque<Integer>();
        for(int i=0;i<n*n;i++) {
            if(c.edge[i] || !c.sea[i]) continue;
            boolean deep=true;
            for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++)
                deep&=c.sea[i+dz*n+dx];
            if(deep && Landform.Point.sample(sampler,c.x(i),c.z(i)).coast()<-.42) {
                end[i]=-1;
                q.add(i);
            }
        }
        while(!q.isEmpty()) {
            int i=q.remove();
            for(int j:new int[]{i-1,i+1,i-n,i+n}) if(c.sea[j] && !c.edge[j] && end[j]==-2) {
                end[j]=i;
                q.add(j);
            }
        }
        int start=-1;
        double best=0;
        for(int i=0;i<n*n;i++) {
            if(c.edge[i] || c.ground[i]<81 || c.sea[i]) continue;
            int j=i,count=0;
            double cost=0;
            while(c.next[j]>=0) {
                cost+=Math.max(0,c.spill[j]-c.ground[j]);
                j=c.next[j];
                count++;
            }
            if(extended && (Math.floorDiv(c.x(j),SIZE)!=tx || Math.floorDiv(c.z(j),SIZE)!=tz)) continue;
            double score=4*count+Math.min(130,c.sourceScore(i))-cost*2;
            if(count>=9 && end[j]!=-2 && score>best) { best=score; start=i; }
        }
        if(start<0) { length=0; return; }
        var path=new ArrayList<Point>();
        for(int i=start;i>=0;i=c.sea[i]?end[i]:c.next[i]) path.add(new Point(c.x(i),c.z(i)));
        var knots=new ArrayList<>(path);
        if(graded) path=fair(path,c);
        for(int pass=0;pass<3;pass++) {
            var smooth=new ArrayList<Point>();
            smooth.add(path.getFirst());
            for(int i=1;i<path.size();i++) {
                var a=path.get(i-1);
                var b=path.get(i);
                smooth.add(a.mix(b,.25));
                smooth.add(a.mix(b,.75));
            }
            smooth.add(path.getLast());
            path=smooth;
        }
        if(wild) {
            // Low-frequency meanders, faded at both endpoints. Project all
            // junctions back onto this line before fitting the side streams.
            double run=0;
            var curved=new ArrayList<Point>();
            for(int i=0;i<path.size();i++) {
                Point p=path.get(i),a=path.get(Math.max(0,i-3)),b=path.get(Math.min(path.size()-1,i+3));
                if(i>0) run+=p.distance(path.get(i-1));
                double phase=start*.71;
                double wave=10*Math.sin(run*.036+phase)+4*Math.sin(run*.063-phase);
                double weight=Math.min(1,Math.min(i,path.size()-1-i)/6.)/Math.max(1,a.distance(b));
                curved.add(new Point(p.x+(b.z-a.z)*wave*weight,p.z-(b.x-a.x)*wave*weight));
            }
            path=curved;
        }
        // Limit incision through ridges and cap stage by the lowest preceding valley.
        double[] d=new double[path.size()],h=new double[path.size()];
        for(int i=0;i<path.size();i++) {
            var p=path.get(i);
            if(i>0) d[i]=d[i-1]+p.distance(path.get(i-1));
            int x=(int)Math.round(p.x),z=(int)Math.round(p.z);
            var raw=Landform.Point.sample(sampler,x,z);
            int base=Math.clamp(62+Math.round(110*sampler.depth().compute(
                    new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(x,64,z))),-48,300);
            int y=Watershed.relief(raw,x,z,base,62,sampler);
            h[i]=Math.min(i==0?112:h[i-1],raw.coast()<-.18?62:Math.max(62,y-3));
        }
        length=d[d.length-1];
        h[h.length-1]=62;
        for(int i=h.length-2;i>=0;i--) h[i]=Math.min(h[i],h[i+1]+(d[i+1]-d[i])/16);
        for(int i=1;i<path.size();i++) {
            var a=path.get(i-1);
            var b=path.get(i);
            var seg=new Segment(a,b,d[i-1],d[i]-d[i-1],h[i-1],h[i]);
            line.add(seg);
            index(seg,index);
        }
        if(network) tributaries(c,start,knots);
        if(wild) floodplain(sampler);
    }

    private static void index(Segment seg,Map<Long,List<Segment>> index) {
            Point a=seg.a,b=seg.b;
            for(int x=(int)Math.floor(Math.min(a.x,b.x)-48)>>4;x<=((int)Math.ceil(Math.max(a.x,b.x)+48)>>4);x++)
                for(int z=(int)Math.floor(Math.min(a.z,b.z)-48)>>4;z<=((int)Math.ceil(Math.max(a.z,b.z)+48)>>4);z++)
                    index.computeIfAbsent(ChunkPos.asLong(x,z),k->new ArrayList<>()).add(seg);
    }

    final List<Segment> arms=new ArrayList<>();
    private final Map<Long,List<Segment>> branches=new HashMap<>();
    private record Node(Point point,double stage) {}

    // Expand upstream only from nodes with a proven path to the offshore outlet.
    // Pin lattice junctions to the smoothed trunk, not the original survey knot.
    private void tributaries(Catchment c,int start,List<Point> knots) {
        var nodes=new HashMap<Integer,Node>();
        var queue=new ArrayDeque<Integer>();
        int k=0;
        for(int i=start;!c.sea[i];i=c.next[i]) {
            Point knot=knots.get(k++);
            Segment nearest=Collections.min(line,Comparator.comparingDouble(s->s.a.distance(knot)));
            nodes.put(i,new Node(nearest.a,nearest.head));
            if(k>1) queue.add(i);
        }
        var edges=new LinkedHashMap<Integer,Integer>();
        var upstream=new HashMap<Integer,Integer>();
        while(!queue.isEmpty()) {
            int parent=queue.remove();
            Node outlet=nodes.get(parent);
            for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
                int i=parent+dz*c.n+dx;
                if(c.next[i]!=parent || nodes.containsKey(i) || c.area[i]<3) continue;
                Point a=new Point(c.x(i),c.z(i)),b=outlet.point;
                double len=a.distance(b);
                double head=Math.clamp(c.ground[i]-3,outlet.stage,outlet.stage+len/20);
                nodes.put(i,new Node(a,head));
                queue.add(i);
                if(wild) {
                    edges.put(i,parent);
                    upstream.merge(parent,i,(u,v)->c.area[u]>=c.area[v]?u:v);
                    continue;
                }
                // A short level reach prevents a lip where the side channel meets the trunk.
                Point bend=a.mix(b,.5);
                double wave=.055*Math.sin(a.x*.021+a.z*.04);
                bend=new Point(bend.x+(b.z-a.z)*wave,bend.z-(b.x-a.x)*wave);
                double mid=outlet.stage+.4*(head-outlet.stage);
                arm(a,bend,head,mid);
                arm(bend,b,mid,outlet.stage);
            }
        }
        if(!wild) return;
        // Follow the strongest residual feeder above each former area cutoff.
        for(int leaf:List.copyOf(edges.keySet())) {
            if(upstream.containsKey(leaf)) continue;
            int j=leaf;
            for(int sub=0;sub<2;sub++) {
                int best=-1;
                for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
                    int i=j+dz*c.n+dx;
                    if(i<0 || i>=c.next.length || c.edge[i] || c.sea[i] || c.next[i]!=j || nodes.containsKey(i)
                            || c.ground[i]<nodes.get(j).stage+2) continue;
                    if(best<0 || c.ground[i]+12*c.area[i]>c.ground[best]+12*c.area[best]) best=i;
                }
                if(best<0) break;
                Point p=new Point(c.x(best),c.z(best));
                var low=nodes.get(j);
                nodes.put(best,new Node(p,Math.min(c.ground[best]-2,low.stage+p.distance(low.point)/24)));
                edges.put(best,j);
                upstream.put(j,best);
                j=best;
            }
        }
        for(var e:edges.entrySet()) {
            int i=e.getKey(),j=e.getValue();
            Node high=nodes.get(i),low=nodes.get(j);
            Point a=high.point,b=low.point;
            Point before=nodes.get(upstream.getOrDefault(i,i)).point;
            Point after=nodes.get(edges.getOrDefault(j,j)).point;
            if(!edges.containsKey(j)) {
                for(var s:line) if(s.a.equals(b)) {
                    after=b.mix(s.b,40/Math.max(1,s.length)); break;
                }
            }
            double len=a.distance(b);
            Point u=handle(a,b,before,len),v=handle(b,a,after,len);
            double wave=(i%2==0?1:-1)*(.105+.045*Math.sin(i*1.7));
            Point last=a;
            double stage=high.stage;
            for(int sub=1;sub<=16;sub++) {
                double t=sub/16.,r=1-t;
                var p=a.mix(u,t).mix(u.mix(v,t),t).mix(u.mix(v,t).mix(v.mix(b,t),t),t);
                double f=wave*16*t*t*r*r;
                var next=new Point(p.x+(b.z-a.z)*f,p.z-(b.x-a.x)*f);
                double y=high.stage+(low.stage-high.stage)*t;
                arm(last,next,stage,y);
                last=next; stage=y;
            }
            if(!upstream.containsKey(i)) spring(a,u,high.stage);
        }
        spring(line.getFirst().a,line.getFirst().b,line.getFirst().head);
    }
    private static Point handle(Point a,Point b,Point prior,double len) {
        double f=.36*len/Math.max(1,b.distance(prior));
        return new Point(a.x+(b.x-prior.x)*f,a.z+(b.z-prior.z)*f);
    }
    private void arm(Point a,Point b,double head,double tail) {
        Segment s=new Segment(a,b,0,a.distance(b),head,tail);
        arms.add(s);
        index(s,branches);
    }

    record Cross(double offset,double radius,int stage,int depth,Direction heading,double shelf) {
        Cross(double offset,double radius,int stage,int depth,Direction heading) {
            this(offset,radius,stage,depth,heading,1);
        }
        Landform.Shape cut(Landform.Shape s) {
            double bank=offset-radius;
            if(bank>=32) return s;
            if(stage==62 && s.wet() && s.water()==62 && s.floor()<=stage-depth) return s;
            if(bank<0) {
                int bed=stage-Math.min(depth,1+(int)(-bank/shelf));
                if(s.wet() && s.water()==stage) bed=Math.min(bed,s.floor());
                return new Landform.Shape(Landform.Kind.RIVER,bed,stage);
            }
            if(s.wet() && s.water()==stage) return s;
            // Low banks open out downstream. Preserve the full transition extent.
            double t=bank/32;
            t-=Math.max(0,shelf-1)*.38*t*(1-t);
            int y=(int)Math.round(stage+(s.floor()-stage)*t*t*(3-2*t));
            // Keep a dry divide against higher lakes. Two adjacent sources can
            // otherwise regenerate a sheet of water above the sailing surface.
            if(s.wet() && s.water()>stage) {
                if(bank>=16) return s;
                double u=Math.min(1,bank/10);
                y=stage+1+(int)Math.round((s.water()-stage)*u*u*(3-2*u));
            } else if(s.wet() && s.water()>y && bank>2) {
                return new Landform.Shape(s.kind(),y,s.water(),s.form());
            }
            return new Landform.Shape(Landform.Kind.BANK,y,y);
        }
    }
    boolean indexed(int x,int z) {
        long key=ChunkPos.asLong(x>>4,z>>4);
        return index.containsKey(key) || branches.containsKey(key);
    }
    // A shared, continuous displacement keeps the arms attached. Separate
    // short waves change the two banks independently. Leave stage and
    // discharge on the original longitudinal profile.
    final List<Spring> springs=new ArrayList<>();
    record Spring(int x,int z,int dx,int dz,int y,int drop) {
        int along(int a,int b) { return (a-x)*dx+(b-z)*dz; }
        int across(int a,int b) { return (a-x)*dz-(b-z)*dx; }
    }
    private void spring(Point a,Point next,double head) {
        if(head<64) return;
        double dx=next.x-a.x,dz=next.z-a.z;
        int u=Math.abs(dx)>=Math.abs(dz)?(int)Math.signum(dx):0;
        int v=u==0?(int)Math.signum(dz):0;
        int x=(int)Math.round(a.x),z=(int)Math.round(a.z);
        springs.add(new Spring(x,z,u,v,(int)Math.round(head),3+Math.floorMod(x/64+3*z/64,5)));
    }
    record Scar(double x,double z,double dx,double dz,double radius) {}
    final List<Scar> scars=new ArrayList<>();
    private void floodplain(Climate.Sampler sampler) {
        double last=-200;
        for(var s:line) {
            if(s.from-last<270 || s.from<160 || s.head>62.1 || s.length<2) continue;
            for(int side:new int[]{1,-1}) {
                double dx=side*(s.b.x-s.a.x)/s.length,dz=side*(s.b.z-s.a.z)/s.length;
                double x=s.a.x-dz*15,z=s.a.z+dx*15;
                double radius=12+2*Math.sin(s.from*.04);
                boolean ok=true;
                for(int k=-6;k<=6;k++) {
                    double t=k*.29,u=radius*Math.sin(t),v=radius*Math.cos(t);
                    int a=(int)Math.round(x+u*dx-v*dz),b=(int)Math.round(z+u*dz+v*dx);
                    var c=cross(a,b);
                    if(c==null || c.offset-c.radius<8 || c.offset-c.radius>25 || c.stage!=62
                            || Landform.Point.sample(sampler,a,b).coast()<-.08) { ok=false; break; }
                }
                if(ok) { scars.add(new Scar(x,z,dx,dz,radius)); last=s.from; break; }
            }
        }
    }
    Landform.Shape detail(int x,int z,Cross c,Landform.Shape shape) {
        for(var s:springs) {
            if(Math.abs(x-s.x)>15 || Math.abs(z-s.z)>15) continue;
            int u=s.along(x,z),v=s.across(x,z);
            double r=Math.hypot(u+6,v);
            if(r>=9 || u>=0 || Math.abs(c.stage-s.y)>1) continue;
            double noise=Bend.noise(x,z,3,41);
            int lip=s.y+s.drop;
            if(v==0 && u>=-6 && u<=-4)
                return new Landform.Shape(Landform.Kind.RIVER,lip-1,lip);
            if(v==0 && u>=-3) return new Landform.Shape(Landform.Kind.RIVER,s.y-3,s.y);
            double w=Math.clamp((9-r+noise)/5,0,1)*Math.clamp((-u-1)/3.,0,1);
            if(w<=0) continue;
            int h=(int)Math.round(shape.floor()+(lip+1+2*noise-shape.floor())*w);
            if(u>=-7 && u<=-4 && Math.abs(v)<=1) h=Math.max(h,lip+1);
            if(h<=s.y && shape.wet()) continue;
            return new Landform.Shape(Landform.Kind.BANK,Math.max(s.y,h),Math.max(s.y,h),Erosion.Form.WALL);
        }
        double margin=c.offset-c.radius;
        if(c.stage==62 && margin>4 && margin<30 && !shape.wet()) for(var l:scars) {
            double a=x-l.x,b=z-l.z;
            if(Math.abs(a)>19 || Math.abs(b)>19) continue;
            double v=b*l.dx-a*l.dz;
            double q=Math.abs(Math.hypot(a,b)-l.radius+.65*Bend.noise(x,z,6,57));
            double width=1.35+1.8*v/l.radius;
            if(v>=-2 && q<width && shape.floor()<=68)
                return new Landform.Shape(Landform.Kind.LAKE,q<width*.52?60:61,62,Erosion.Form.SILT);
        }
        if(margin>=0 && margin<12 && shape.kind()==Landform.Kind.BANK && !shape.wet()) {
            double bar=Bend.noise(x,z,13,67)+.35*Bend.noise(x,z,5,69);
            int y=shape.floor();
            if(bar>.18 && y<=c.stage+4) {
                y=Math.max(c.stage,y-(int)Math.round(2*bar*(1-margin/12)));
                return new Landform.Shape(Landform.Kind.BANK,y,y,Erosion.Form.GRAVEL_BAR);
            }
        }
        return shape;
    }
    void finishSpring(net.minecraft.world.level.chunk.ChunkAccess chunk,int x,int z,Landform.Shape shape) {
        for(var s:springs) {
            int u=s.along(x,z);
            if(u< -6 || u> -3 || s.across(x,z)!=0 || shape.kind()!=Landform.Kind.RIVER) continue;
            int lip=s.y+s.drop;
            var p=new net.minecraft.core.BlockPos(x,lip,z);
            var water=net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
            if(u==-3 && shape.water()==s.y) {
                for(int i=0;i<s.drop;i++) if(!chunk.getBlockState(p.below(i)).isAir()) return;
                for(int i=0;i<s.drop;i++) chunk.setBlockState(p.below(i),water.setValue(
                        net.minecraft.world.level.block.LiquidBlock.LEVEL,i==0?3:8),false);
            } else if(shape.water()==lip && chunk.getBlockState(p).is(net.minecraft.world.level.block.Blocks.WATER)) {
                chunk.setBlockState(p,water.setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,6+u),false);
            } else continue;
            chunk.markPosForPostprocessing(p);
        }
    }
    private record Bend(double dx,double dz,double spread) {
        static Bend at(int x,int z) {
            double dx=3.5*noise(x,z,32,11)+.95*noise(x,z,12,13);
            double dz=3.5*noise(x,z,32,17)+.95*noise(x,z,12,19);
            double scale=2.85/Math.sqrt(6.25+dx*dx+dz*dz);
            double spread=.85+1.08*noise(x,z,14,23)+.65*noise(x,z,6,29);
            return new Bend(dx*scale,dz*scale,spread);
        }
        static double noise(int x,int z,int size,int salt) {
            int a=Math.floorDiv(x,size),b=Math.floorDiv(z,size);
            double u=(x-a*size)/(double)size,v=(z-b*size)/(double)size;
            return net.minecraft.util.Mth.lerp2(u*u*(3-2*u),v*v*(3-2*v),
                    value(a,b,salt),value(a+1,b,salt),value(a,b+1,salt),value(a+1,b+1,salt));
        }
        static double value(int x,int z,int salt) {
            long n=x*0x9e3779b97f4a7c15L+z*0xc2b2ae3d27d4eb4fL+salt;
            n=(n^(n>>>30))*0xbf58476d1ce4e5b9L;
            n=(n^(n>>>27))*0x94d049bb133111ebL;
            return ((n^(n>>>31))>>>11)*0x1.0p-52-1;
        }
    }
    Cross cross(int x,int z) { return cross(x,z,null); }
    private Cross cross(int x,int z,Bend bend) {
        long key=ChunkPos.asLong(x>>4,z>>4);
        Cross main=nearest(index.get(key),x,z,false,bend);
        if(branches.isEmpty()) return main;
        Cross side=nearest(branches.get(key),x,z,true,bend);
        if(side==null) return main;
        if(main==null) return side;
        double bank=main.offset-main.radius;
        if(bank<=-1 || bank<=side.offset-side.radius) return main;
        if(bank<12) {
            double t=Math.clamp(bank/12,0,1);
            return new Cross(side.offset,side.radius,(int)Math.round(main.stage+t*(side.stage-main.stage)),
                    side.depth,side.heading);
        }
        return side;
    }
    private Cross nearest(List<Segment> near,int x,int z,boolean side,Bend bend) {
        if(near==null) return null;
        double best=48*48,along=0,height=0,warped=48*48;
        Direction dir=null;
        for(var s:near) {
            double dx=s.b.x-s.a.x,dz=s.b.z-s.a.z,u=x-s.a.x,v=z-s.a.z;
            double t=Math.clamp((u*dx+v*dz)/(s.length*s.length),0,1);
            if(bend!=null) {
                double p=u+bend.dx,q=v+bend.dz;
                double w=Math.clamp((p*dx+q*dz)/(s.length*s.length),0,1);
                p-=dx*w; q-=dz*w;
                warped=Math.min(warped,p*p+q*q);
            }
            u-=dx*t; v-=dz*t;
            double dist=u*u+v*v;
            if(dist>=best) continue;
            best=dist;
            along=s.from+s.length*t;
            height=s.head+t*(s.tail-s.head);
            dir=Math.abs(dx)>Math.abs(dz)?(dx>0?Direction.EAST:Direction.WEST):(dz>0?Direction.SOUTH:Direction.NORTH);
        }
        if(dir==null) return null;
        double offset=Math.sqrt(best),spread=0;
        if(bend!=null) {
            // Fade before the 48-block spatial index ends, even at a mouth.
            double weight=Math.clamp((47-offset)/9,0,1);
            offset+=weight*(Math.sqrt(warped)-offset);
            spread=weight*bend.spread;
        }
        if(side) return new Cross(offset,3.25+Math.max(0,spread),(int)Math.round(height),2,dir);
        double f=along/length;
        if(graded) {
            // A quiet spring pool, a narrow exit, then a broadening lowland
            // section. Shoals grow towards the margins, never across the lane.
            double radius=4.3+6.6*f+.48*Math.sin(along/85)*Math.sin(along/171)+(wild?1:5)*Math.exp(-along*along/150);
            return new Cross(offset,radius+spread,(int)Math.round(height),
                    f<.29?2:f<.65?3:4,dir,1+1.25*f);
        }
        double width=4+6*f+1.4*Math.sin(along/37)*Math.sin(along/83)+(wild?1:5)*Math.exp(-along*along/150);
        return new Cross(Math.sqrt(best),width,(int)Math.round(height),2+(int)(2.5*f),dir);
    }
}

