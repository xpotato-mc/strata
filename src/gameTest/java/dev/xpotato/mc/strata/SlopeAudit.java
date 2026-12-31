package dev.xpotato.mc.strata;

import java.nio.file.*;
import dev.xpotato.mc.strata.GradePreview.Column;
import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.SlopeSurvey.*;

public final class SlopeAudit {
    static Pos move(Pos p,int dx,int dz) {return new Pos(p.x()+dx,p.z()+dz);}
    static final int[] D={1,0,-1,0,1};
    static Pos side(Pos p,int k) {return move(p,D[k],D[k+1]);}
    static Map<Pos,Column> read(Path file) throws Exception {
        var map=new HashMap<Pos,Column>();
        for(var line:Files.readAllLines(file)) {
            var t=line.split(" ");
            map.put(new Pos(Integer.parseInt(t[0]),Integer.parseInt(t[1])),new Column(Integer.parseInt(t[2]),t[3]));
        }
        return map;
    }
    static Map<Pos,Integer> flood(Map<Pos,Integer> wet,Pos root,int sign) {
        var out=new HashMap<Pos,Integer>();
        var q=new PriorityQueue<Node>(Comparator.comparingInt(n->sign*n.stage()));
        out.put(root,wet.get(root));q.add(new Node(root,wet.get(root)));
        while(!q.isEmpty()) {
            var v=q.remove();
            for(int k=0;k<4;k++) {
                Pos p=side(v.p(),k);
                if(!wet.containsKey(p) || out.containsKey(p)) continue;
                int value=sign*Math.max(sign*v.stage(),sign*wet.get(p));
                q.add(new Node(p,value));
                out.put(p,value);
            }
        }
        return out;
    }
    static void audit(long seed,Candidate link,Map<Pos,Column> map) {
        var path=link.line();
        int n=path.size();
        var owner=new LinkedHashMap<Pos,Integer>();
        for(int i=0;i<n;i++) {
            var p=path.get(i).p();
            if(owner.put(p,i)!=null) throw new AssertionError("cycle");
        }
        for(int k=1;k<=2;k++) for(int i=0;i<n;i++) {
            var p=path.get(i).p();
            for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++)
                if(Math.abs(x)+Math.abs(z)==k) owner.putIfAbsent(move(p,x,z),i);
        }
        int[] y=new int[n];
        int end=path.getLast().stage();
        var wet=new LinkedHashMap<Pos,Integer>();
        for(var p:owner.keySet()) wet.put(p,Math.max(end,map.get(p).floor()-2));
        var cap=new LinkedHashMap<Pos,Integer>();
        for(var p:owner.keySet()) {
            int high=map.get(p).floor()+2;
            for(int k=0;k<4;k++) {
                var b=side(p,k);
                if(!owner.containsKey(b)) high=Math.min(high,map.get(b).floor());
            }
            cap.put(p,high);
        }
        cap.put(path.getLast().p(),end);
        cap.put(path.getFirst().p(),map.get(path.getFirst().p()).floor());
        boolean again;
        do {
            again=false;
            var drained=flood(wet,path.getLast().p(),1);
            var supplied=flood(cap,path.getFirst().p(),-1);
            for(var p:owner.keySet()) {
                if(wet.get(p)<drained.get(p)) {wet.put(p,drained.get(p));again=true;}
                if(cap.get(p)>supplied.get(p)) {cap.put(p,supplied.get(p));again=true;}
            }
            for(int i=n-2;i>=0;i--) {
                var p=path.get(i).p();
                int downstream=wet.get(path.get(i+1).p());
                if(cap.get(path.get(i+1).p())>cap.get(p)) {cap.put(path.get(i+1).p(),cap.get(p));again=true;}
                if(wet.get(p)<downstream) {wet.put(p,downstream);again=true;}
            }
            for(var p:owner.keySet()) for(int k=0;k<4;k++) {
                var q=side(p,k);
                if(!wet.containsKey(q)) continue;
                if(cap.get(q)>cap.get(p)+1) {cap.put(q,cap.get(p)+1);again=true;}
                int need=wet.get(p)-1;
                if(wet.get(q)<need) { wet.put(q,need);again=true; }
            }
        } while(again);
        int infeasible=0;
        for(var p:wet.keySet()) if(wet.get(p)>cap.get(p)) infeasible++;
        var supplied=flood(wet,path.getFirst().p(),-1);
        int high=0;
        for(var p:wet.keySet()) if(wet.get(p)>supplied.get(p)) high++;

        for(int i=0;i<n;i++) y[i]=wet.get(path.get(i).p());
        int banks=0,holes=0,shorts=0,volume=0,depth=0;
        for(var e:owner.entrySet()) {
            var p=e.getKey();
            int i=e.getValue(),s=wet.get(p);
            var m=map.get(p);
            int cut=Math.max(0,m.floor()-s+2);
            depth=Math.max(depth,cut);volume+=cut;
            if(m.at(s-2)!='S') holes++;
            for(int k=0;k<4;k++) {
                var q=side(p,k);
                var j=owner.get(q);
                if(j==null) {
                    var b=map.get(q);
                    if(b.at(s)!='S'||b.at(s-1)!='S') banks++;
                } else if(Math.abs(i-j)>4) shorts++;
            }
        }
        System.out.printf("WIDTH,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",
            seed,link.start(),link.end(),n-1,y[0],y[n-1],end,depth,volume,banks,holes,shorts,owner.size(),infeasible,high);
    }
    public static void main(String[] args)throws Exception {
        for(String f:args) {
            Path file=Path.of(f),dir=file.getParent();
            long seed=Long.parseLong(file.getFileName().toString().replace(".slope10",""));
            SlopeSurvey.replay(dir,seed,62,(route,heights)->{
                var masks=dir.resolve(seed+"_"+route.start()+".faces10");
                audit(seed,route,read(masks));
            });
        }
    }
}
