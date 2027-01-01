package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.RiverScale.*;

/** Open a second thread around a low gravel bar without narrowing the old lane. */
final class Braid {
    record Split(Pos inlet,Pos outlet,Pos island,int stage,Set<Pos> branch) {}
    final Map<Pos,AtlasTerrain.Column> bars=new HashMap<>();
    final List<Pos> sites=new ArrayList<>();
    final List<Pos> triples=new ArrayList<>();
    final List<Split> splits=new ArrayList<>();

    Braid(AtlasTerrain t,Map<Pos,Cell> water) {
        if(!t.curved())return;
        var nodes=t.plan.network().points();
        var upstream=new HashMap<Integer,Integer>();
        for(int j:t.axis.keySet())upstream.merge(nodes.get(j).next(),j,(a,b)->-1);
        for(var e:t.axis.entrySet()) {
            var n=nodes.get(e.getKey());
            int i=upstream.getOrDefault(e.getKey(),-1);
            if(i<0 || n.distance()<128)continue;
            var before=t.axis.get(i);var after=e.getValue();
            if(before.size()<21 || after.size()<22)continue;
            var m=after.getFirst();var c=t.cell(m);
            if(c==null || c.kind()==Kind.STREAM)continue;
            int tag=Objects.hash(n.x(),n.z(),n.flow()*37);
            if(Math.floorMod(tag,c.kind()==Kind.GREAT?3:7)!=1)continue;
            var a=before.get(before.size()-21);var b=after.get(21);
            int dx=b.x()-a.x(),dz=b.z()-a.z();
            boolean east=Math.abs(dx)>=Math.abs(dz);
            var frame=new Frame(m,east?Integer.signum(dx):0,east?0:Integer.signum(dz));
            int radius=9+Math.floorMod(tag/13,6);
            Pos[] axis=new Pos[2*radius+1];
            for(int k=-21;k<=21;k++) {
                var p=k<0?before.get(before.size()+k):after.get(k);
                int u=frame.u(p);
                if(Math.abs(u)<=radius)axis[u+radius]=p;
            }
            int sign=Math.floorMod(tag/31,2)*2-1;
            // On broad reaches two independent arms can share the same main
            // channel. Offset the second island so the pair is not a mirror.
            if(!open(t,water,n,frame,axis,c,sign,tag)) {
                open(t,water,n,frame,axis,c,-sign,tag);
            } else if(c.kind()==Kind.GREAT && radius>=11) {
                int trim=1+Math.floorMod(tag/29,2);
                int shift=(6+Math.floorMod(tag/23,3))*(tag%2==0?1:-1);
                var staggered=new Frame(frame.at(shift,0),frame.dx(),frame.dz());
                int span=radius-trim;
                var branch=new Pos[2*span+1];
                for(int k=-21;k<=21;k++) {
                    var p=k<0?before.get(before.size()+k):after.get(k);
                    int u=staggered.u(p);
                    if(Math.abs(u)<=span)branch[u+span]=p;
                }
                if(open(t,water,n,staggered,branch,c,-sign,tag+47))triples.add(m);
            }
        }
    }

    private record Frame(Pos m,int dx,int dz) {
        int u(Pos p){return (p.x()-m.x())*dx+(p.z()-m.z())*dz;}
        int v(Pos p){return (p.z()-m.z())*dx-(p.x()-m.x())*dz;}
        Pos at(int u,int v){return new Pos(m.x()+dx*u-dz*v,m.z()+dz*u+dx*v);}
    }

    private boolean open(AtlasTerrain t,Map<Pos,Cell> water,ValleyNetwork.Point owner,
                         Frame f,Pos[] axis,Cell c,int side,int tag) {
        int y=c.y(),r=axis.length/2;
        int rise=4+Math.floorMod(tag/19,4);
        var arm=new LinkedHashSet<Pos>();
        var bar=new HashMap<Pos,AtlasTerrain.Column>();
        var bank=new HashSet<Pos>();
        Pos inlet=null,outlet=null,island=null;
        int prevLo=0,prevHi=0;
        for(int i=0;i<axis.length;i++) {
            var a=axis[i];
            if(a==null || t.cell(a)==null)return false;
            int u=i-r,edge=side*f.v(a);
            while(true) {
                var q=f.at(u,side*edge);var wet=t.cell(q);
                if(wet==null)break;
                if(wet.kind()!=c.kind() || wet.y()!=y || t.fans.material(q)!=null)return false;
                bank.add(q);edge++;
            }
            var rim=f.at(u,side*(edge-1));
            if(i==0)inlet=rim;
            if(i==2*r)outlet=rim;
            double f0=(double)i/(2*r);
            double skew=(.16+.18*Math.floorMod(tag,11)/10.0)*(tag%2==0?1:-1);
            double lobes=rise+1.3*RiverNoise.sample(rim.x(),rim.z(),7,191+side);
            int gap=Math.max(0,(int)Math.round(lobes*Math.sin(Math.PI*f0)*(1+skew*(2*f0-1)))-1);
            int lo=edge+gap,hi=lo+(c.kind()==Kind.GREAT?3:2);
            if(i>0 && (lo>prevHi || hi<prevLo))return false;
            prevLo=lo;prevHi=hi;
            for(int v=edge;v<=hi;v++) {
                var q=f.at(u,side*v);
                // Keep the footprint inside its own node's drainage tile.
                if(Math.abs(q.x()-owner.x())>27 || Math.abs(q.z()-owner.z())>27 ||
                   t.cell(q)!=null || bars.containsKey(q) || t.fans.material(q)!=null || t.rocks.containsKey(q))return false;
                var dry=t.column(q.x(),q.z());
                if(dry.top()!=dry.bed() || dry.bed()<y || dry.bed()>y+4)return false;
                if(v>=lo)arm.add(q);
                else {
                    int h=y+(v>edge && v<lo-1 && Math.abs(u)<r*.6?1:0);
                    bar.put(q,new AtlasTerrain.Column(h,h,false));
                    if(i==r && v==edge+gap/2)island=q;
                }
            }
        }
        if(island==null || inlet==null || outlet==null)return false;
        // Each contact must face the same reach near one end, and every
        // neighbouring dry column must already retain the design water level.
        for(var q:arm)for(int k=0;k<4;k++) {
            var p=AtlasTerrain.side(q,k);
            if(arm.contains(p))continue;
            if(t.cell(p)!=null) {
                if(!bank.contains(p) || Math.abs(f.u(p))<r-3)return false;
            } else if(t.column(p.x(),p.z()).bed()<y)return false;
        }
        for(var q:bar.keySet())for(int k=0;k<4;k++) {
            var p=AtlasTerrain.side(q,k);
            if(!arm.contains(p) && !bar.containsKey(p) && !bank.contains(p))return false;
        }
        var reached=new HashSet<Pos>();
        var queue=new ArrayDeque<Pos>();queue.add(island);
        while(!queue.isEmpty()) {
            var q=queue.remove();
            if(!reached.add(q))continue;
            for(int k=0;k<4;k++) {
                var p=AtlasTerrain.side(q,k);
                if(bar.containsKey(p))queue.add(p);
            }
        }
        if(reached.size()!=bar.size())return false;
        for(var p:arm)water.put(p,new Cell(y,c.kind(),Form.WIDE));
        bars.putAll(bar);sites.add(island);
        splits.add(new Split(inlet,outlet,island,y,Set.copyOf(arm)));
        return true;
    }
}
