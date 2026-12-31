package dev.xpotato.mc.strata;

import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Climate;

/** Opt-in long river experiment. Immutable once published. Coordinates in blocks. */
final class Mainstem {
    static final int SIZE=4096;
    private static final Map<Climate.Sampler,Map<Long,Mainstem>> CACHE=new WeakHashMap<>();
    static Mainstem at(Climate.Sampler sampler,int x,int z) {
        Map<Long,Mainstem> map;
        synchronized(CACHE) {
            map=CACHE.computeIfAbsent(sampler,k->new LinkedHashMap<>(16,.75f,true));
        }
        int a=Math.floorDiv(x,SIZE),b=Math.floorDiv(z,SIZE);
        synchronized(map) {
            var river=map.computeIfAbsent(ChunkPos.asLong(a,b),k->new Mainstem(sampler,a,b));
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

    // Route only to a patch of deep sea, never to a survey edge or isolated coast cell.
    Mainstem(Climate.Sampler sampler,int tx,int tz) {
        var c=new Catchment(65,tx*SIZE+SIZE/2,tz*SIZE+SIZE/2);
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
            double score=4*count+Math.min(130,c.sourceScore(i))-cost*2;
            if(count>=9 && end[j]!=-2 && score>best) { best=score; start=i; }
        }
        if(start<0) { length=0; return; }
        var path=new ArrayList<Point>();
        for(int i=start;i>=0;i=c.sea[i]?end[i]:c.next[i]) path.add(new Point(c.x(i),c.z(i)));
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
            for(int x=(int)Math.floor(Math.min(a.x,b.x)-48)>>4;x<=((int)Math.ceil(Math.max(a.x,b.x)+48)>>4);x++)
                for(int z=(int)Math.floor(Math.min(a.z,b.z)-48)>>4;z<=((int)Math.ceil(Math.max(a.z,b.z)+48)>>4);z++)
                    index.computeIfAbsent(ChunkPos.asLong(x,z),k->new ArrayList<>()).add(seg);
        }
    }

    record Cross(double offset,double radius,int stage,int depth,Direction heading) {
        Landform.Shape cut(Landform.Shape s) {
            double bank=offset-radius;
            if(bank>=32) return s;
            if(stage==62 && s.wet() && s.water()==62 && s.floor()<=stage-depth) return s;
            if(bank<0) {
                int bed=stage-Math.min(depth,1+(int)(-bank));
                if(s.wet() && s.water()==stage) bed=Math.min(bed,s.floor());
                return new Landform.Shape(Landform.Kind.RIVER,bed,stage);
            }
            if(s.wet() && s.water()==stage) return s;
            double t=bank/32;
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
    Cross cross(int x,int z) {
        var near=index.get(ChunkPos.asLong(x>>4,z>>4));
        if(near==null) return null;
        double best=48*48,along=0,height=0;
        Direction dir=null;
        for(var s:near) {
            double dx=s.b.x-s.a.x,dz=s.b.z-s.a.z,u=x-s.a.x,v=z-s.a.z;
            double t=Math.clamp((u*dx+v*dz)/(s.length*s.length),0,1);
            u-=dx*t; v-=dz*t;
            double dist=u*u+v*v;
            if(dist>=best) continue;
            best=dist;
            along=s.from+s.length*t;
            height=s.head+t*(s.tail-s.head);
            dir=Math.abs(dx)>Math.abs(dz)?(dx>0?Direction.EAST:Direction.WEST):(dz>0?Direction.SOUTH:Direction.NORTH);
        }
        if(dir==null) return null;
        double f=along/length;
        double width=4+6*f+1.4*Math.sin(along/37)*Math.sin(along/83)+5*Math.exp(-along*along/150);
        return new Cross(Math.sqrt(best),width,(int)Math.round(height),2+(int)(2.5*f),dir);
    }
}
