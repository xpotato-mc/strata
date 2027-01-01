package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.ValleyNetwork.Point;

/** Per-tree geometry. Sampling and tie-breaking depend only on world positions. */
final class ReachCurve {
    private final Map<Integer,List<Pos>> lines=new TreeMap<>();
    private final Map<Integer,Integer> prior=new HashMap<>();
    private final ValleyNetwork.Result graph;
    private final ContinentalRelief relief;
    private final Highlands mountains;
    private final double strength;
    private final Set<Integer> fixed=new HashSet<>();
    private record D(double x,double z) {}
    private static D mix(D a,D b,double f){return new D(a.x+(b.x-a.x)*f,a.z+(b.z-a.z)*f);}
    private static D xy(Point a){return new D(a.x(),a.z());}
    private Point node(int i){return graph.points().get(i);}
    private boolean rocky(int x,int z) {
        if(mountains==null)return false;
        var r=mountains.at(x,z);
        // Ridge raising ends at u=352. Keep the 21-block routing envelope
        // and three more blocks for bank checks, but release the u=384 row.
        return r!=null && Math.abs(r.v(x,z))<310 && r.u(x,z)>-300 && r.u(x,z)<376;
    }
    ReachCurve(ValleyNetwork.Result g,List<Integer> sources,ContinentalRelief relief,Highlands mountains,double strength) {
        this(g,sources,relief,mountains,strength,Integer.MIN_VALUE);
    }
    ReachCurve(ValleyNetwork.Result g,List<Integer> sources,ContinentalRelief relief,Highlands mountains,double strength,int sea) {
        graph=g;this.relief=relief;this.mountains=mountains;this.strength=strength;
        var edges=new TreeSet<Integer>();
        fixed.addAll(sources);
        for(int s:sources) for(int j=s;node(j).next()>=0 && edges.add(j);j=node(j).next()) {
            var a=node(j);int b=a.next();
            if(prior.putIfAbsent(b,j)!=null) fixed.add(b);
            if(node(b).next()<0 || rocky(a.x(),a.z()) || rocky(node(b).x(),node(b).z())) {
                fixed.add(j);fixed.add(b);
            }
        }
        // Before falling back to a straight lattice for a whole drainage
        // tree, route only gentle uninterrupted diagonals. Leave difficult
        // reaches exactly on their original path for the stage solver.
        if(strength<0) {
            for(int i:edges) {
                var a=node(i);var b=node(a.next());
                int dx=Integer.signum(b.x()-a.x()),dz=Integer.signum(b.z()-a.z());
                var path=new ArrayList<Pos>();
                boolean diagonal=dx!=0 && dz!=0;
                double start=diagonal?room(i):0,end=diagonal?room(a.next()):0;
                for(int k=0;k<=64;k++) {
                    var base=ValleyGrade.at(a,b,k);
                    double f=k/64.;
                    double gain=start+(end-start)*f*f*(3-2*f);
                    double phase=(a.distance()+(b.distance()-a.distance())*f)*.034;
                    int off=gain>0?(int)Math.round(7*gain*Math.sin(phase+.9*RiverNoise.sample(base.x(),base.z(),144,625))):0;
                    var q=new Pos(base.x()-dz*off,base.z()+dx*off);
                    if(!path.isEmpty()) {
                        var last=path.getLast();
                        int sx=q.x()-last.x(),sz=q.z()-last.z();
                        int steps=Math.max(Math.abs(sx),Math.abs(sz));
                        for(int step=1;step<steps;step++)
                            path.add(new Pos(last.x()+Math.round((float)sx*step/steps),last.z()+Math.round((float)sz*step/steps)));
                    }
                    if(k<64)path.add(q);
                }
                lines.put(i,path);
            }
            return;
        }
        var controls=new HashMap<Integer,D>();
        for(int i:edges) {
            var a=node(i);
            if(fixed.contains(i) || !prior.containsKey(i)) {controls.put(i,xy(a));continue;}
            var before=node(prior.get(i));var after=node(a.next());
            var middle=mix(xy(before),xy(after),.5);
            controls.put(i,choose(xy(a),mix(xy(a),middle,.31),xy(before),xy(after),a.stage(),a.distance(),room(i)));
        }
        var sections=new TreeMap<Integer,D[]>();
        for(int i:edges) {
            var a=node(i);var b=node(a.next());
            var start=controls.get(i);var end=controls.getOrDefault(a.next(),xy(b));
            var samples=new D[5];samples[0]=start;samples[4]=end;
            if(fixed.contains(i)&&fixed.contains(a.next())) {
                for(int k=1;k<4;k++)samples[k]=mix(start,end,k*.25);
            } else route(samples,a,b,room(i),room(a.next()));
            sections.put(i,samples);
        }
        // Smooth through internal graph nodes, sharing exactly one rounded
        // endpoint between the incoming and outgoing sections at every pass.
        for(int pass=0;pass<5;pass++) {
            var next=new TreeMap<Integer,D[]>();
            for(int i:edges) {
                var q=sections.get(i);var r=q.clone();
                int dest=node(i).next();
                if(!fixed.contains(i))r[0]=round(sections.get(prior.get(i))[3],q[0],q[1]);
                if(!fixed.contains(dest))r[4]=round(q[3],q[4],sections.get(dest)[1]);
                if(!fixed.contains(i) || !fixed.contains(dest))
                    for(int k=1;k<4;k++)r[k]=round(q[k-1],q[k],q[k+1]);
                next.put(i,r);
            }
            sections=next;
        }
        // Ease only tight bends across reach boundaries. Fixed anchors and the
        // straight sections at gorges and mouths must keep their coordinates.
        for(int pass=0;pass<5;pass++) {
            var next=new TreeMap<Integer,D[]>();
            for(int i:edges) {
                var q=sections.get(i);var r=q.clone();int dest=node(i).next();
                if(fixed.contains(i) && fixed.contains(dest)){next.put(i,r);continue;}
                var prev=fixed.contains(i)?null:sections.get(prior.get(i));
                var post=fixed.contains(dest)?null:sections.get(dest);
                if(prev!=null)r[0]=ease(prev[2],q[0],q[2]);
                if(post!=null)r[4]=ease(q[2],q[4],post[2]);
                if(prev!=null)r[1]=ease(prev[3],q[1],q[3]);
                r[2]=ease(q[0],q[2],q[4]);
                if(post!=null)r[3]=ease(q[1],q[3],post[1]);
                next.put(i,r);
            }
            sections=next;
        }
        for(int i:edges) {
            var samples=sections.get(i);var end=samples[4];
            // Preserve shared junctions and outlet anchors. Vary the walk
            // between them before validating the whole drainage tree.
            var a=node(i);var b=node(a.next());
            if(a.stage()<=sea+6 && Math.abs(a.stage()-b.stage())<=2 &&
                    !rocky(a.x(),a.z()) && !rocky(b.x(),b.z())){
                double dx=end.x-samples[0].x,dz=end.z-samples[0].z;
                double len=Math.max(1,Math.hypot(dx,dz));
                double n=RiverNoise.sample(a.x(),a.z(),83,2957);
                double bend=Math.copySign(4+Math.min(5,8*Math.abs(n)),n)*strength;
                for(int k=1;k<4;k++){
                    var v=samples[k];
                    double offset=bend*(k==2?1:.48)+strength*RiverNoise.sample((int)v.x,(int)v.z,26,2958);
                    samples[k]=new D(v.x-dz/len*offset,v.z+dx/len*offset);
                }
            }
            var path=new ArrayList<Pos>();
            for(int k=0;k<4;k++) {
                var u=samples[k];var v=samples[k+1];
                int steps=(int)Math.ceil(Math.max(Math.abs(u.x-v.x),Math.abs(u.z-v.z)));
                for(int j=0;j<steps;j++) {
                    var p=mix(u,v,(double)j/steps);
                    var q=new Pos((int)Math.round(p.x),(int)Math.round(p.z));
                    if(path.isEmpty() || !path.getLast().equals(q)) path.add(q);
                }
            }
            var tail=new Pos((int)Math.round(end.x),(int)Math.round(end.z));
            if(!path.isEmpty() && path.getLast().equals(tail)) path.removeLast();
            lines.put(i,path);
        }
    }
    private static D ease(D a,D b,D c) {
        double x=b.x-a.x,z=b.z-a.z,u=c.x-b.x,v=c.z-b.z;
        double cosine=(x*u+z*v)/Math.max(1,Math.hypot(x,z)*Math.hypot(u,v));
        return mix(b,mix(a,c,.5),Math.clamp((.82-cosine)*.56,0,.34));
    }
    private D round(D a,D b,D c) {
        return mix(b,mix(a,c,.5),.47*strength);
    }
    // Retain the incoming direction as well as the position. For each
    // pair of samples keep only the cheapest route reaching that pair.
    private record Option(D pos,double cost) {}
    private static double bend(D a,D b,D c) {
        double dx=a.x-2*b.x+c.x,dz=a.z-2*b.z+c.z;
        return .09*(dx*dx+dz*dz);
    }
    // Across a straight alluvial reach use distance to the outlet as a shared
    // phase. Fall back to terrain routing at a junction, gorge or steep bank.
    private double room(int i) {
        if(fixed.contains(i) || !prior.containsKey(i))return 0;
        var m=node(i);var a=node(prior.get(i));var b=node(m.next());
        if(a.stage()-b.stage()>3 || m.distance()<160)return 0;
        double dx=b.x()-a.x(),dz=b.z()-a.z();
        if(Math.abs(dx*(m.z()-a.z())-dz*(m.x()-a.x()))>1)return 0;
        int lo=m.stage(),hi=lo;
        for(int x=-32;x<=32;x+=32)for(int z=-32;z<=32;z+=32) {
            if(!relief.contains(m.x()+x,m.z()+z))return 0;
            int h=relief.height(m.x()+x,m.z()+z);
            lo=Math.min(lo,h);hi=Math.max(hi,h);
        }
        return Math.clamp((10.-hi+lo)/5,0,1);
    }
    private void route(D[] samples,Point a,Point b,double startRoom,double endRoom) {
        var layers=new ArrayList<List<Option>>();
        layers.add(List.of(new Option(samples[0],0)));
        for(int k=1;k<4;k++) {
            double f=k*.25;
            layers.add(options(mix(xy(a),xy(b),f),mix(samples[0],samples[4],f),xy(a),xy(b),
                    (int)Math.round(a.stage()+(b.stage()-a.stage())*f),
                    a.distance()+(b.distance()-a.distance())*f,startRoom+(endRoom-startRoom)*f));
        }
        layers.add(List.of(new Option(samples[4],0)));
        var back=new int[5][][];
        double[][] scores=new double[1][layers.get(1).size()];
        for(int i=0;i<scores[0].length;i++)scores[0][i]=layers.get(1).get(i).cost;
        for(int k=2;k<=4;k++) {
            var prev=layers.get(k-2);var mid=layers.get(k-1);var next=layers.get(k);
            var trial=new double[mid.size()][next.size()];
            back[k]=new int[mid.size()][next.size()];
            for(int i=0;i<mid.size();i++)for(int j=0;j<next.size();j++) {
                double best=Double.POSITIVE_INFINITY;
                for(int h=0;h<prev.size();h++) {
                    double cost=scores[h][i]+bend(prev.get(h).pos,mid.get(i).pos,next.get(j).pos);
                    if(cost<best){best=cost;back[k][i][j]=h;}
                }
                trial[i][j]=best+next.get(j).cost;
            }
            scores=trial;
        }
        int i=0,j=0;
        for(int k=1;k<scores.length;k++)if(scores[k][0]<scores[i][0])i=k;
        for(int k=4;k>=2;k--) {
            samples[k-1]=layers.get(k-1).get(i).pos;
            int h=back[k][i][j];j=i;i=h;
        }
    }
    private D choose(D raw,D target,D a,D b,int y,double distance,double room) {
        return options(raw,target,a,b,y,distance,room).stream().min(Comparator.comparingDouble(Option::cost)).orElseThrow().pos;
    }
    private List<Option> options(D raw,D target,D a,D b,int y,double distance,double room) {
        double dx=b.x-a.x,dz=b.z-a.z,len=Math.hypot(dx,dz);
        if(len==0)return List.of(new Option(raw,0));
        double nx=-dz/len,nz=dx/len;
        // Let the bend wavelength vary along the valley.
        double warp=RiverNoise.sample(raw.x,raw.z,111,51);
        double x0=raw.x+26*warp,z0=raw.z+24*RiverNoise.sample(raw.x,raw.z,139,52);
        double wave=13*Math.sin(x0*.026+z0*.022+y*.013)
                +9*Math.cos(z0*.034-x0*.027)+8*RiverNoise.sample(x0,z0,44,53);
        if(room>0) {
            double phase=distance*.025+1.5*RiverNoise.sample(raw.x,raw.z,203,615);
            wave+=room*.68*(17*Math.sin(phase)-wave);
        }
        wave=Math.clamp(wave,-19,19);
        var choices=new ArrayList<Option>();
        for(int i=-20;i<=20;i+=2) {
            D p=mix(raw,new D(target.x+i*nx,target.z+i*nz),strength);
            int x=(int)Math.round(p.x),z=(int)Math.round(p.z);
            if(!relief.contains(x-4,z-4)||!relief.contains(x+4,z+4)||Math.hypot(x-raw.x,z-raw.z)>21)continue;
            int h=relief.height(x,z),low=h;
            for(int side:new int[]{-3,3})low=Math.min(low,relief.height((int)Math.round(x+nx*side),(int)Math.round(z+nz*side)));
            double cost=(i-wave)*(i-wave)*.065+4*Math.pow(Math.max(0,y-low),2)+3*Math.pow(Math.max(0,h-y-2),2);
            choices.add(new Option(p,cost));
        }
        return choices.isEmpty()?List.of(new Option(raw,0)):choices;
    }
    List<Pos> line(int edge){return lines.get(edge);}
    boolean simple(){
        var seen=new HashSet<Pos>();
        for(var path:lines.values()) for(var p:path) if(!seen.add(p)) return false;
        return true;
    }
    void record(Map<Integer,List<Pos>> out){out.putAll(lines);}
}
