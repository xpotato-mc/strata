package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.RiverScale.*;

/** One conserved transfer on an existing reach. No new catchment or tick simulation. */
final class FanPlan {
    record Link(Kind kind,int flow,int diverted,List<Pos> path) {}
    record Deposit(int depth,double progress,boolean dryBed,boolean aquifer,boolean outlet) {}
    final List<Link> links=new ArrayList<>();
    private final Map<Pos,Deposit> deposits=new HashMap<>();
    private final Map<Pos,Integer> levels=new HashMap<>();
    Deposit material(Pos p){return deposits.get(p);}
    Integer level(Pos p){return levels.get(p);}

    // Relative runoff scores, not SI discharge. Reserve a continuous main channel.
    static int transfer(Kind kind,int flow,int capacity) {
        return Math.min(capacity,switch(kind){
            case STREAM -> flow;
            case RIVER -> flow/3;
            case GREAT -> flow/8;
        });
    }

    void build(AtlasTerrain t,Highlands.Ridge r,Map<Pos,Cell> water) {
        // The last constrained 64 m reach opens at u=320. Check the actual
        // graph: a ridge near a coast can discharge into the sea before here.
        var apex=r.at(320,0);
        var nodes=t.plan.network().points();
        ValleyNetwork.Point a=null;
        for(var n:nodes.values())if(n.x()==apex.x() && n.z()==apex.z()){a=n;break;}
        if(a==null || a.next()<0 || a.flow()<=0)return;
        var b=nodes.get(a.next());
        if(b.next()<0 || !r.at(384,0).equals(new Pos(b.x(),b.z())))return;
        int start=330+Math.floorMod(r.phase(),6),end=368+Math.floorMod(r.phase(),7);
        var path=new ArrayList<Pos>();
        var first=water.get(r.at(start,0));
        if(first==null)return;
        int last=first.y();
        var strand=new HashMap<Pos,Integer>();
        for(int u=start;u<=end;u++) {
            var p=r.at(u,0);
            var c=water.get(p);
            if(c==null || c.kind()!=first.kind() || c.y()>last || c.y()<last-1 || c.y()<=t.plan.sea())return;
            path.add(p);last=c.y();
            // Require a single cross-section with dry margins, away from joins.
            for(int sign:new int[]{-1,1}) {
                boolean bank=false;
                for(int j=0;j<=12;j++) {
                    var q=r.at(u,j*sign);
                    var v=water.get(q);
                    if(v==null){bank=true;continue;}
                    if(bank || v.kind()!=c.kind() || v.y()!=last || v.form()==Form.FALL)return;
                    if(u>start && u<end)strand.put(q,last);
                }
                if(!bank)return;
            }
        }
        int capacity=38+Math.min(22,r.lift()/2);
        int amount=transfer(first.kind(),a.flow(),capacity);
        if(amount==0)return;
        boolean full=amount==a.flow();
        // Move only narrow stream sections. Keep both ends anchored and
        // require overlapping wet lanes and support on both banks.
        int[] offsets=new int[64];
        if(first.kind()==Kind.STREAM) {
            var shifted=new HashMap<Pos,Cell>();
            boolean fits=true;
            int previous=0;
            for(int u=start+1;u<end;u++) {
                double f=(double)(u-start)/(end-start);
                int offset=(int)Math.round(3.5*Math.sin(Math.PI*f)*Math.sin(2*Math.PI*f+r.phase()));
                offsets[u-320]=offset;
                if(Math.abs(offset-previous)>1)fits=false;
                previous=offset;
                var c=water.get(r.at(u,0));
                for(int v=-1;v<=1;v++) {
                    var q=r.at(u,v+offset);
                    if(!strand.containsKey(r.at(u,v)))fits=false;
                    if(!strand.containsKey(q)) {
                        var ground=t.column(q.x(),q.z());
                        if(ground.river() || ground.bed()<c.y() || ground.bed()>c.y()+5)fits=false;
                    }
                    shifted.put(q,c);
                }
            }
            if(fits && shifted.size()==strand.size()) {
                for(var q:strand.keySet())if(!shifted.containsKey(q)) {
                    int y=water.remove(q).y();
                    for(int i=0;i<4;i++){
                        var neighbor=shifted.get(AtlasTerrain.side(q,i));
                        if(neighbor!=null)y=Math.max(y,neighbor.y());
                    }
                    levels.put(q,y);
                }
                strand.clear();
                water.putAll(shifted);
                shifted.forEach((q,c)->strand.put(q,c.y()));
                for(int u=start+1;u<end;u++)path.set(u-start,r.at(u,offsets[u-320]));
            } else Arrays.fill(offsets,0);
        }
        if(full) {
            // The first dry row must retain water even across a one-block step.
            for(var e:strand.entrySet()) {
                var p=e.getKey();
                for(int k=0;k<4;k++){
                    var n=AtlasTerrain.side(p,k);
                    if(!strand.containsKey(n) && water.containsKey(n))e.setValue(Math.max(e.getValue(),water.get(n).y()));
                }
            }
            levels.putAll(strand);
            strand.keySet().forEach(water::remove);
        }
        // Re-emergence may widen into a shallow lateral spring pool. Only
        // reclaim a low shoulder, never cut through a sill or join another reach.
        var toe=new LinkedHashSet<Pos>();
        int side=(r.phase()&1)==0?1:-1;
        int reach=4+Math.floorMod(r.phase(),5);
        for(int sign:new int[]{side,-side}) {
            int edge=0;
            while(edge<12 && water.containsKey(r.at(end,sign*(edge+1))))edge++;
            for(int j=1;j<=reach;j++) {
                var p=r.at(end,sign*(edge+j));
                if(!safe(t,p,last,end,r))break;
                toe.add(p);
                int breadth=(int)Math.round((1.5+Math.floorMod(r.phase(),3))*Math.sin(Math.PI*j/reach));
                for(int du=1;du<=breadth;du++) {
                    var n=r.at(end+du,sign*(edge+j));
                    if(!safe(t,n,last,end,r))break;
                    toe.add(n);
                }
            }
            if(toe.size()>=4)break;
            toe.clear();
        }
        for(var p:toe)water.put(p,new Cell(last,Kind.STREAM,Form.ROCK_SPRING));
        links.add(new Link(first.kind(),a.flow(),amount,List.copyOf(path)));
        for(int u=316;u<=383;u++) {
            double f=(u-316)/67.0;
            double bend=3*Math.sin(.11*u+r.phase())*f;
            int shift=u<320?0:offsets[u-320];
            var axis=r.at(u,shift);
            var stream=water.get(axis);
            if(stream==null && !strand.containsKey(axis))continue;
            int y=stream==null?strand.get(axis):stream.y();
            double width=5+26*f+2*Math.sin(.19*u+r.phase());
            for(int v=-35;v<=35;v++) {
                var p=r.at(u,v);
                boolean channel=strand.containsKey(p);
                double w=Math.abs(v-bend)/width;
                if(!channel && (w>1 || f*f+.24*w*w>1.04))continue;
                boolean wet=water.containsKey(p);
                boolean core=u>=start && u<=end && Math.abs(v-shift)<=1;
                if(!wet && !channel && !levels.containsKey(p)) {
                    var ground=t.column(p.x(),p.z());
                    if(ground.bed()<t.plan.sea() || ground.bed()>y+6 || ground.bed()<y-2)continue;
                    // Thin lobes taper out at the toe. Never lower a bank.
                    double lobe=Math.sin(.57*v+.13*u+r.phase());
                    int lift=(int)Math.round((1-w)*(1-f)*(2+lobe));
                    levels.put(p,ground.bed()+Math.max(0,lift));
                }
                // Split the gravel apron into relic flood channels.
                double trace=2+f*(10+4*Math.sin(.16*u+r.phase()));
                boolean relic=!wet && Math.abs(Math.abs(v-bend)-trace)<1.4 && f<.87;
                int depth=core?(channel?8:6):2+(int)Math.round(3*(1-f));
                deposits.put(p,new Deposit(depth,f,channel || relic,core,u==end && v==0));
            }
        }
        for(var p:toe)deposits.put(p,new Deposit(6,.95,false,true,true));
    }
    private boolean safe(AtlasTerrain t,Pos p,int stage,int end,Highlands.Ridge r) {
        var c=t.column(p.x(),p.z());
        if(c.river() || c.bed()<stage || c.bed()>stage+3 || levels.containsKey(p))return false;
        for(int i=0;i<4;i++) {
            var n=AtlasTerrain.side(p,i);
            var b=t.column(n.x(),n.z());
            if(b.river() ? b.top()!=stage || r.u(n.x(),n.z())!=end : b.bed()<stage)return false;
        }
        return true;
    }
}
