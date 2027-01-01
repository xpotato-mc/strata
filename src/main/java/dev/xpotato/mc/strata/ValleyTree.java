package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Solve the whole wetted footprint of one mouth. All tributaries share
 * the same downstream cells, including water levels around bends. */
final class ValleyTree {
    private static final int[] D={1,0,-1,0,1};
    private final Map<Pos,Integer> ids=new LinkedHashMap<>();
    private final Map<Pos,Integer> wet=new LinkedHashMap<>();
    private final List<Pos> line=new ArrayList<>();
    private final List<Integer> next=new ArrayList<>();
    private final BitSet heads=new BitSet();
    private final ContinentalRelief relief;
    private final int sea;
    private record Saddle(int center,int a,int b) {}
    private record Bound(int to,int loss) {}
    record Result(Map<Pos,Integer> water,int raise,int lower,int opposed) {}
    private int id(Pos p) {
        return ids.computeIfAbsent(p,k->{line.add(k);next.add(-1);return line.size()-1;});
    }
    ValleyTree(ValleyNetwork.Result network,List<Integer> springs,ContinentalRelief relief,int sea) {
        this(network,springs,relief,sea,null);
    }
    ValleyTree(ValleyNetwork.Result network,List<Integer> springs,ContinentalRelief relief,int sea,ReachCurve curve) {
        this.relief=relief;this.sea=sea;
        for(int s:springs) {
            var path=new ArrayList<Pos>();
            for(int j=s;network.points().get(j).next()>=0;j=network.points().get(j).next()) {
                var a=network.points().get(j);var b=network.points().get(a.next());
                if(curve!=null) path.addAll(curve.line(j));
                else for(int k=0;k<64;k++) path.add(ValleyGrade.at(a,b,k));
            }
            while(!path.isEmpty() && height(path.getLast())<sea) path.removeLast();
            int prev=-1;
            for(var p:path) {
                int i=id(p);
                if(prev<0) heads.set(i);
                else {
                    if(next.get(prev)!=-1 && next.get(prev)!=i) throw new IllegalStateException("split");
                    next.set(prev,i);
                }
                prev=i;
            }
        }
        wet.putAll(ids);
        // Resolve ties by world position, independent of spring enumeration.
        var sorted=new ArrayList<>(line);
        sorted.sort(Comparator.comparingInt(Pos::x).thenComparingInt(Pos::z));
        for(var p:sorted) for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++)
            wet.putIfAbsent(new Pos(p.x()+x,p.z()+z),ids.get(p));
    }
    private int height(Pos p) {return relief.height(p.x(),p.z());}
    private static Pos side(Pos p,int k) {return new Pos(p.x()+D[k],p.z()+D[k+1]);}
    boolean inside() {
        for(var p:wet.keySet()) if(!relief.contains(p.x()-1,p.z()-1) || !relief.contains(p.x()+1,p.z()+1)) return false;
        return true;
    }
    static int export(java.nio.file.Path file,ValleyNetwork.Result network,ContinentalRelief relief,int sea)
            throws java.io.IOException {
        var groups=new TreeMap<Integer,List<Integer>>();
        for(int s:network.springs()) {
            int i=s;
            while(network.points().get(network.points().get(i).next()).next()>=0) i=network.points().get(i).next();
            groups.computeIfAbsent(i,k->new ArrayList<>()).add(s);
        }
        var tmp=java.nio.file.Files.createTempFile(file.getParent(),"water-", ".tmp");
        int count=0;
        try {
            try(var out=java.nio.file.Files.newBufferedWriter(tmp)) {
                out.write("mouth,x,z,water,terrain,raiseMax,lowerMax\n");
                for(var entry:groups.entrySet()) {
                    if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
                    var tree=new ValleyTree(network,entry.getValue(),relief,sea);
                    if(!tree.inside()) continue;
                    var solved=tree.solve(0,0).or(()->tree.solve(1,1));
                    if(solved.isEmpty()) continue;
                    var r=solved.get();
                    for(var e:r.water.entrySet()) {
                        var p=e.getKey();
                        out.write(entry.getKey()+","+p.x()+","+p.z()+","+e.getValue()+","+
                                tree.height(p)+","+r.raise+","+r.lower+"\n");
                    }
                    count++;
                }
            }
            java.nio.file.Files.move(tmp,file,java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {java.nio.file.Files.deleteIfExists(tmp);}
        return count;
    }
    private boolean open(int i) {return next.get(i)<0 || next.get(next.get(i))<0;}
    Optional<Result> solve(int lift,int cut) {
        var cell=new HashMap<>(ids);
        for(var p:wet.keySet()) if(!cell.containsKey(p)) cell.put(p,cell.size());
        int n=cell.size();
        int[] lo=new int[n],hi=new int[n];
        var edges=new ArrayList<List<Bound>>();
        for(int i=0;i<n;i++) {
            lo[i]=sea+(heads.get(i)?8:0);
            hi[i]=i<line.size() && open(i)?sea:Integer.MAX_VALUE;
            edges.add(new ArrayList<>());
        }
        for(int i=0;i<line.size();i++) {
            int j=next.get(i);
            if(j<0) continue;
            edges.get(j).add(new Bound(i,0));
            for(int k=1;k<4 && next.get(j)>=0;k++) j=next.get(j);
            edges.get(i).add(new Bound(j,1));
        }
        // A diagonal step needs a face-connected route at intermediate
        // height. Both elbows lie inside the three-wide footprint.
        for(int i=0;i<line.size();i++) {
            int j=next.get(i);
            if(j<0) continue;
            var a=line.get(i);var b=line.get(j);
            if(a.x()==b.x() || a.z()==b.z()) continue;
            for(var p:List.of(new Pos(a.x(),b.z()),new Pos(b.x(),a.z()))) {
                int bridge=cell.get(p);
                edges.get(j).add(new Bound(bridge,0));
                edges.get(bridge).add(new Bound(i,0));
            }
        }
        var saddles=new ArrayList<Saddle>();
        for(var e:wet.entrySet()) {
            var p=e.getKey();int owner=e.getValue(),i=cell.get(p),h=height(p);
            if(owner!=i) {
                if(open(owner)) hi[i]=sea;
                edges.get(i).add(new Bound(owner,1));
                edges.get(owner).add(new Bound(i,1));
                // Each lateral column has an upstream supply and a route
                // back to the spine. At outside corners, use a side cell.
                int first=-1,last=-1;
                for(int k=0;k<4;k++) {
                    var j=ids.get(side(p,k));
                    if(j==null) continue;
                    if(first<0 || next.get(j)==first) first=j;
                    if(last<0 || next.get(last).intValue()==j.intValue()) last=j;
                }
                if(first<0) {
                    var a=line.get(owner);
                    first=last=cell.get(new Pos(a.x(),p.z()));
                }
                edges.get(i).add(new Bound(first,0));
                edges.get(last).add(new Bound(i,0));
            }
            for(int k=0;k<2;k++) {
                var a=cell.get(side(p,k));var b=cell.get(side(p,k+2));
                if(a!=null && b!=null && a.intValue()!=i && b.intValue()!=i) saddles.add(new Saddle(i,a,b));
            }
            lo[i]=Math.max(lo[i],h-2-cut);
            hi[i]=Math.min(hi[i],h+2+lift);
            for(int k=0;k<4;k++) {
                var q=side(p,k);
                var j=cell.get(q);
                if(j==null) {
                    if(!open(e.getValue())) hi[i]=Math.min(hi[i],height(q)+lift);
                } else if(i!=j) edges.get(i).add(new Bound(j,1));
            }
        }
        var q=new ArrayDeque<Integer>();
        for(int i=0;i<n;i++) q.add(i);
        do {
          while(!q.isEmpty()) {
            int i=q.remove();
            if(lo[i]>hi[i]) return Optional.empty();
            for(var edge:edges.get(i)) if(lo[edge.to]<lo[i]-edge.loss) {
                lo[edge.to]=lo[i]-edge.loss;
                q.add(edge.to);
            }
          }
          // A cell cannot lie below both opposite neighbours. This is a
          // monotone lower bound, so updating it cannot discard a solution.
          for(var s:saddles) {
              int y=Math.min(lo[s.a],lo[s.b]);
              if(lo[s.center]<y) {lo[s.center]=y;q.add(s.center);}
          }
        } while(!q.isEmpty());
        int opposed=0,raise=0,lower=0;
        var water=new LinkedHashMap<Pos,Integer>();
        for(var e:wet.entrySet()) {
            var p=e.getKey();int i=cell.get(p),y=lo[i];
            int h=height(p);
            raise=Math.max(raise,y-2-h);lower=Math.max(lower,h-y-2);
            for(int k=0;k<4;k++) {
                var b=side(p,k);var j=cell.get(b);
                if(j==null) {
                    if(!open(e.getValue())) raise=Math.max(raise,y-height(b));
                } else if(k<2 && lo[j]>y) {
                    var other=cell.get(side(p,k+2));
                    if(other!=null && lo[other]>y) opposed++;
                }
            }
            water.put(p,y);
        }
        if(raise>lift || lower>cut) throw new AssertionError("terrain bound");
        return Optional.of(new Result(Collections.unmodifiableMap(water),raise,lower,opposed));
    }
}
