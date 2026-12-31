package dev.xpotato.mc.strata;

import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

public final class AxisAudit {
    static void check(Path file,String seed,ValleyNetwork.Result plan,int sea,ContinentalRelief surface) throws Exception {
        var map=SlopeAudit.read(file.resolveSibling(seed+".axis12"));
        var used=new HashSet<Pos>();
        for(int id:plan.springs()) {
            var path=new ArrayList<Integer>();
            int i=id;
            while(plan.points().get(i).next()>=0) {
                var a=plan.points().get(i);
                i=a.next();
                var b=plan.points().get(i);
                for(int k=0;k<64;k+=4) {
                    var pos=new Pos(a.x()+(b.x()-a.x())*k/64,a.z()+(b.z()-a.z())*k/64);
                    used.add(pos);
                    int h=map.get(pos).floor();
                    if(k==0 && h!=a.raw()) throw new AssertionError("terrain mismatch "+seed+" "+pos+" "+h+" "+a.raw());
                    path.add(h);
                }
            }
            var end=plan.points().get(i);
            used.add(new Pos(end.x(),end.z()));
            // Ceiling for the entire path. Zero rise downstream, at most
            // one drop per sample. Independent paths give optimistic bounds.
            while(!path.isEmpty() && path.getLast()<sea) path.removeLast();
            if(path.stream().allMatch(h->h>=sea)) {
                var band=file.resolveSibling(seed+"_"+id+".band12");
                ValleyBandAudit.audit(band,seed,id,plan,sea,null);
            }
            ValleyBandAudit.audit(file,seed,id,plan,sea,surface);
            int n=path.size(),low=0,deep=0,worst=0;
            int[] y=new int[n+1];y[n]=sea;
            for(int j=0;j<n;j++) {
                int h=path.get(j);
                if(h<sea) low++;
                y[j]=j==0?h:Math.min(h,y[j-1]);
            }
            for(int j=n-1;j>=0;j--) {
                y[j]=Math.min(y[j],y[j+1]+1);
                int cut=path.get(j)-y[j];
                if(cut>6) deep++;
                worst=Math.max(cut,worst);
            }
            System.out.printf("AXIS,%s,%d,%d,%d,%d,%d,%d,%d%n",seed,id,i,n,low,deep,worst,y[0]-sea);
        }
        for(int detail:new int[]{100,50,25,12,0}) {
            var edges=ValleyGrade.solve(plan,sea,p->map.get(p).floor(),detail);
            var blocked=new HashSet<Integer>();
            var joins=new HashMap<Pos,ValleyGrade.Station>();
            int modified=0,under=0,over=0,count=0,max=0,total=0,tidal=0;
            for(var e:edges) {
                int prev=Integer.MAX_VALUE,width=0;
                for(var v:e.line()) {
                    if(v.level()>prev || prev!=Integer.MAX_VALUE && prev-v.level()>1 || v.width()<width)
                        throw new AssertionError("grade");
                    prev=v.level();width=v.width();
                    if(v.tidal()) {
                        if(prev!=sea) throw new AssertionError("estuary");
                        continue;
                    }
                    var old=joins.putIfAbsent(v.pos(),v);
                    if(old!=null && !old.equals(v)) throw new AssertionError("join");
                    int delta=v.terrain()-v.level();
                    if(delta<0 || delta>2) blocked.add(e.from());
                    if(old!=null) continue;
                    if(delta<0) under++;
                    if(delta>2) over++;
                    int change=Math.abs(v.terrain()-v.original());
                    if(change>0) modified++;
                    max=Math.max(max,change);total+=change;count++;
                }
                if(e.line().getFirst().tidal()) tidal++;
            }
            int ok=0;
            for(int source:plan.springs()) {
                int i=source;
                while(i>=0 && !blocked.contains(i)) i=plan.points().get(i).next();
                if(i<0) ok++;
            }
            System.out.printf("DETAIL,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",seed,detail,
                    count,under,over,modified,total,max,ok,plan.springs().size(),tidal);
        }
        if(!used.equals(map.keySet())) throw new AssertionError("axis coverage");
    }
}
