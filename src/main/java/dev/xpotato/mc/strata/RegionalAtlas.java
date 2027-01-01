package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.ValleyNetwork.Point;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Per-world survey. Absolute outlet ownership is independent of the request.
 * An owner may route across its borders. Never clip a tributary to a window. */
final class RegionalAtlas {
    interface ClimateSource { WaterAtlas.Climate[] sample(int x,int z,int width); default boolean tall(){return false;} }
    static final int TILE=8192, STEP=64, WIDTH=257, LIMIT=TILE-3*STEP;
    record Box(int x,int z,int radius) {
        Box {
            if(radius<0 || radius>TILE || x%STEP!=0 || z%STEP!=0 ||
                    Math.abs((long)x)>30000000 || Math.abs((long)z)>30000000)
                throw new IllegalArgumentException("survey bounds");
        }
        int distance(int a,int b) {return Math.max(Math.abs(x-a),Math.abs(z-b));}
        boolean near(int a,int b) {return distance(a,b)<=radius+2*STEP;}
        boolean contains(Pos p) {return distance(p.x(),p.z())<=radius;}
    }
    record Window(Box box,AtlasTerrain terrain,Map<Pos,Link> links,int candidates,int blocked,int clipped,
                  Map<Pos,LakeDistricts> districts) {
        LakeDistricts.Body body(int x,int z) {
            var c=column(x,z);
            if(districts.isEmpty() || c.river() || c.bed()>=c.top() ||
                    terrain.floodplain.columns.containsKey(new Pos(x,z)))return null;
            return LakeDistricts.lookup(districts,x,z);
        }
        AtlasTerrain.Column column(int x,int z) {
            if(box.distance(x,z)>box.radius) throw new IllegalArgumentException("outside local window");
            return terrain.column(x,z);
        }
    }
    record Link(Pos next,int stage,int flow,int floor,boolean spring) {}
    private record Tree(Pos mouth,int longest,List<Point> nodes) {
        boolean beats(Tree other) {
            if(longest!=other.longest) return longest>other.longest;
            if(mouth.x()!=other.mouth.x()) return mouth.x()<other.mouth.x();
            return mouth.z()<other.mouth.z();
        }
    }
    private record Region(List<Tree> trees,Map<Pos,Tree> index,int clipped,LakeDistricts district) {}
    private final ClimateSource climate;
    private final int sea;
    private final Highlands mountains;
    private final boolean curves,lakeRouting,lowland;
    private final Map<Pos,Region> cache=new LinkedHashMap<>(64,.75f,true) {
        protected boolean removeEldestEntry(Map.Entry<Pos,Region> e) {return size()>49;}
    };
    RegionalAtlas(ClimateSource climate,int sea) {this(climate,sea,false);}
    RegionalAtlas(ClimateSource climate,int sea,boolean highlands) {
        this(climate,sea,highlands,false);
    }
    RegionalAtlas(ClimateSource climate,int sea,boolean highlands,boolean curves) {
        this(climate,sea,highlands,curves,false);
    }
    RegionalAtlas(ClimateSource climate,int sea,boolean highlands,boolean curves,boolean lakeRouting) {
        this(climate,sea,highlands,curves,lakeRouting,false);
    }
    RegionalAtlas(ClimateSource climate,int sea,boolean highlands,boolean curves,boolean lakeRouting,boolean lowland) {
        this.lowland=lowland;
        this.lakeRouting=lakeRouting;
        this.curves=curves;
        this.climate=climate;this.sea=sea;mountains=highlands?new Highlands(climate,sea):null;
    }
    private Region region(int x,int z) {
        return cache.computeIfAbsent(new Pos(x,z),this::plan);
    }
    private Region plan(Pos center) {
        if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
        var climateData=climate.sample(center.x(),center.z(),WIDTH);
        var gates=mountains==null?null:mountains.gates(center.x(),center.z(),WIDTH);
        var survey=lakeRouting?LakeDistricts.survey(center,sea,climateData,gates):null;
        var g=lakeRouting?survey.graph():WaterAtlas.create(WIDTH,sea,climateData,gates).network();
        var trees=new ArrayList<Tree>();
        var index=new HashMap<Pos,Tree>();
        int clipped=0;
        for(var e:RiverScale.groups(g).entrySet()) {
            var last=g.points().get(e.getKey());
            if(last.x()< -TILE/2 || last.x()>=TILE/2 || last.z()< -TILE/2 || last.z()>=TILE/2) continue;
            var ids=new TreeSet<Integer>();
            int longest=0;
            for(int s:e.getValue()) {
                longest=Math.max(longest,g.points().get(s).distance());
                for(int j=s;j>=0 && ids.add(j);j=g.points().get(j).next()) {}
            }
            var nodes=ids.stream().map(g.points()::get).toList();
            // Leave two grid cells for arbitration and one for climate smoothing.
            if(nodes.stream().anyMatch(p->Math.max(Math.abs(p.x()),Math.abs(p.z()))>LIMIT)) {clipped++;continue;}
            var tree=new Tree(new Pos(center.x()+last.x(),center.z()+last.z()),longest,nodes);
            trees.add(tree);
            for(var p:nodes) {
                var key=new Pos(center.x()+p.x(),center.z()+p.z());
                index.merge(key,tree,(a,b)->a.beats(b)?a:b);
            }
        }
        return new Region(trees,index,clipped,lakeRouting?survey.district():null);
    }
    // Compare against raw proposals, even if another proposal blocks them.
    // Recursive arbitration would make the dependency radius unbounded.
    private boolean blocked(Tree tree,int x,int z) {
        for(var p:tree.nodes) {
            int a=x+p.x(),b=z+p.z();
            for(int dx=-TILE;dx<=TILE;dx+=TILE) for(int dz=-TILE;dz<=TILE;dz+=TILE) {
                if(dx==0 && dz==0) continue;
                int u=x+dx,v=z+dz;
                if(Math.max(Math.abs(a-u),Math.abs(b-v))>LIMIT+2*STEP) continue;
                var index=region(u,v).index;
                for(int i=-2;i<=2;i++) for(int j=-2;j<=2;j++) {
                    var other=index.get(new Pos(a+i*STEP,b+j*STEP));
                    if(other!=null && other.beats(tree)) return true;
                }
            }
        }
        return false;
    }
    // A local surface only needs reached trees and their immediate mesh
    // neighbours. Adjacent owners are already separated by the conflict test.
    private static Set<Tree> relevant(Region region,Box box,int x,int z) {
        Set<Tree> result=Collections.newSetFromMap(new IdentityHashMap<>());
        for(var tree:region.trees) {
            if(tree.nodes.stream().noneMatch(p->box.near(x+p.x(),z+p.z()))) continue;
            result.add(tree);
            for(var p:tree.nodes) for(int i=-2;i<=2;i++) for(int j=-2;j<=2;j++) {
                var other=region.index.get(new Pos(x+p.x()+i*STEP,z+p.z()+j*STEP));
                if(other!=null) result.add(other);
            }
        }
        return result;
    }
    private static int first(int x) {return -Math.floorDiv(-x,TILE)*TILE;}
    synchronized Window window(Box box) {
        int reach=box.radius+LIMIT+2*STEP;
        var districts=new HashMap<Pos,LakeDistricts>();
        var links=new HashMap<Pos,Link>();
        int radius=box.radius+STEP*3,blocked=0,candidates=0,clipped=0;
        for(int x=first(box.x-reach);x<=box.x+reach;x+=TILE)
            for(int z=first(box.z-reach);z<=box.z+reach;z+=TILE) {
                var r=region(x,z);
                if(lakeRouting)districts.put(new Pos(x,z),r.district);
                clipped+=r.clipped;
                var needed=relevant(r,box,x,z);
                for(var tree:r.trees) {
                    if(!needed.contains(tree)) continue;
                    candidates++;
                    if(blocked(tree,x,z)) {blocked++;continue;}
                    for(var p:tree.nodes) {
                        int j=p.next();
                        var pos=new Pos(x+p.x(),z+p.z());
                        var dest=j<0?null:new Pos(x+(j%WIDTH-WIDTH/2)*STEP,z+(j/WIDTH-WIDTH/2)*STEP);
                        var link=new Link(dest,p.stage(),p.flow(),p.floor(),p.spring());
                        var previous=links.putIfAbsent(pos,link);
                        if(previous!=null && !previous.equals(link)) throw new IllegalStateException("duplicate owner");
                        radius=Math.max(radius,box.distance(pos.x(),pos.z())+STEP*2);
                    }
                }
            }
        int w=2*((radius+STEP-1)/STEP)+1;
        var raw=WaterAtlas.heights(w,sea,climate.sample(box.x,box.z,w));
        var grid=new DrainagePlan.Sample[raw.length];
        for(int i=0;i<raw.length;i++) grid[i]=new DrainagePlan.Sample(raw[i],0,raw[i]<sea,false);
        var pts=new TreeMap<Integer,Point>();
        var springs=new ArrayList<Integer>();
        for(var e:links.entrySet()) {
            var p=e.getKey();var l=e.getValue();
            int id=id(p,box,w),distance=0;
            for(var q=p;links.get(q).next!=null;) {
                var b=links.get(q).next;
                distance+=q.x()==b.x() || q.z()==b.z()?64:91;
                q=b;
            }
            pts.put(id,new Point(p.x(),p.z(),l.stage,l.floor,raw[id],l.flow,3+2*Math.min(4,l.flow/500),
                    l.next==null?-1:id(l.next,box,w),distance,l.spring));
            if(l.spring) springs.add(id);
        }
        Collections.sort(springs);
        var graph=new ValleyNetwork.Result(pts,springs,0,0,0);
        var mesh=new ContinentalRelief(w,grid,graph,box.x,box.z);
        var terrain=new AtlasTerrain(new AtlasTerrain.Mesh(sea,graph,mesh),box::near,mountains,curves,lakeRouting,lowland,climate.tall());
        terrain.rollingLand=lakeRouting;
        if(mountains!=null) links.replaceAll((p,l)->{
            if(!l.spring()) return l;
            var ridge=mountains.at(p.x(),p.z());
            if(ridge==null || ridge.x()!=p.x() || ridge.z()!=p.z()) return l;
            return new Link(l.next,l.stage+ridge.lift(),l.flow,l.floor+ridge.lift(),true);
        });
        return new Window(box,terrain,Map.copyOf(links),candidates,blocked,clipped,Map.copyOf(districts));
    }
    private static int id(Pos p,Box b,int w) {
        return (w/2+(p.z()-b.z)/STEP)*w+w/2+(p.x()-b.x)/STEP;
    }
}
