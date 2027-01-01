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
    record Shape(int width,int length,int breadth) {}
    final Map<Pos,Shape> dimensions=new HashMap<>();
    final List<Pos> trains=new ArrayList<>();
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
            // Avoid the linear hash's short cycles on a 64-block lattice.
            int tag=new SplittableRandom(((long)n.x()<<32) ^ Integer.toUnsignedLong(n.z())
                    ^ (0x9e3779b97f4a7c15L*n.flow())).nextInt();
            if(Math.floorMod(tag,c.kind()==Kind.GREAT?3:7)!=1)continue;
            var a=before.get(before.size()-21);var b=after.get(21);
            int dx=b.x()-a.x(),dz=b.z()-a.z();
            boolean east=Math.abs(dx)>=Math.abs(dz);
            var frame=new Frame(m,east?Integer.signum(dx):0,east?0:Integer.signum(dz));
            if(dx==0 && dz==0)continue;
            // Median of five wetted spans projected onto the channel normal.
            int[] spans=new int[5];
            for(int k=-2;k<=2;k++) {
                var p=k<0?before.get(before.size()+k*3):after.get(k*3);
                int size=1;
                for(int sign:new int[]{-1,1})for(int v=1;v<=12;v++) {
                    var w=t.cell(frame.at(frame.u(p),frame.v(p)+sign*v));
                    if(w==null || w.kind()!=c.kind())break;
                    size++;
                }
                spans[k+2]=(int)Math.round(size*Math.max(Math.abs(dx),Math.abs(dz))/Math.hypot(dx,dz));
            }
            Arrays.sort(spans);
            int width=Math.clamp(spans[2],3,15);
            // Signed distance from the local chord. Prefer the inside of bends.
            double bend=(dx*(double)(a.z()-m.z())-dz*(double)(a.x()-m.x()))/Math.hypot(dx,dz);
            double patch=RiverNoise.sample(m.x(),m.z(),173,731);
            double chance=Math.clamp(.57+.055*(width-5)+.21*patch+.045*Math.min(4,Math.abs(bend)),.30,.94);
            if(draw(tag,1)>=chance)continue;
            int radius=Math.clamp(4+width+width/2+Math.floorMod(tag/13,3),9,20);
            int sign=Math.abs(bend)>.9?(bend>0?1:-1):(draw(tag,2)<.5?1:-1);
            int dir=draw(tag,3)<.5?1:-1;
            int start=splits.size(),main=0;
            // Slide along the axis, keeping the original tile and safety checks.
            int drift=(int)Math.round((draw(tag,4)*2-1)*Math.min(10,26-radius));
            for(int r=radius;r>=9 && main==0;r-=2) {
                if(place(t,water,n,frame,before,after,c,sign,tag,width,drift,r))main=r;
                else if(place(t,water,n,frame,before,after,c,-sign,tag,width,drift,r)){
                    main=r;sign=-sign;
                }
            }
            if(main==0 || width<6 || draw(tag,5)>.43+.09*(width-6)+.26*patch)continue;
            // Short arms return independently. A third island needs a broad reach.
            int gap=2+(int)(draw(tag,6)*4);
            int shortR=Math.clamp(5+width/2+(int)(draw(tag,7)*3)-1,7,10);
            int centre=drift/3;
            boolean left=place(t,water,n,frame,before,after,c,-sign,tag+47,width,
                    centre+dir*(shortR+gap),shortR);
            int tail=7+(int)(draw(tag,8)*3);
            boolean right=(!left || width>=8 && draw(tag,9)<.55+.28*patch)
                    && place(t,water,n,frame,before,after,c,-sign,tag+73,width,
                    centre-dir*(tail+2+(int)(draw(tag,10)*4)),tail);
            if(!left && !right) {
                int shift=dir*(5+Math.floorMod(tag/23,4));
                place(t,water,n,frame,before,after,c,-sign,tag+47,width,shift,Math.max(7,main-4));
            }
            if(splits.size()>start+1)triples.add(m);
            if(left && right)trains.add(m);
        }
    }

    private static double draw(int tag,int salt) {
        return new SplittableRandom(((long)tag<<32) ^ salt).nextDouble();
    }

    private boolean place(AtlasTerrain t,Map<Pos,Cell> water,ValleyNetwork.Point n,Frame frame,
                          List<Pos> before,List<Pos> after,Cell c,int sign,int tag,int width,int shift,int radius) {
        var local=new Frame(frame.at(shift,0),frame.dx(),frame.dz());
        Pos[] axis=new Pos[2*radius+1];
        for(int k=-Math.min(before.size(),29);k<Math.min(after.size(),30);k++) {
            var p=k<0?before.get(before.size()+k):after.get(k);
            int u=local.u(p);
            if(Math.abs(u)<=radius)axis[u+radius]=p;
        }
        return open(t,water,n,local,axis,c,sign,tag,width);
    }

    private record Frame(Pos m,int dx,int dz) {
        int u(Pos p){return (p.x()-m.x())*dx+(p.z()-m.z())*dz;}
        int v(Pos p){return (p.z()-m.z())*dx-(p.x()-m.x())*dz;}
        Pos at(int u,int v){return new Pos(m.x()+dx*u-dz*v,m.z()+dz*u+dx*v);}
    }

    private boolean open(AtlasTerrain t,Map<Pos,Cell> water,ValleyNetwork.Point owner,
                         Frame f,Pos[] axis,Cell c,int side,int tag,int width) {
        int y=c.y(),r=axis.length/2;
        int rise=Math.clamp(3+width/3+Math.floorMod(tag/19,3),4,Math.min(7,r/2+1));
        int maxBreadth=0,head=r,tail=r;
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
            // Broad head, tapering tail and independently variable side arm.
            double skew=.34+.32*Math.floorMod(tag/11,9)/8.0;
            double lobes=rise+1.4*RiverNoise.sample(rim.x(),rim.z(),6,191+side);
            double profile=Math.sin(Math.PI*f0)*(1+skew*(1-2*f0));
            int tip=Math.min(i,2*r-i);
            int gap=tip==0?0:Math.max(tip>2?1:0,(int)Math.round(lobes*profile-.32));
            // A one-block-wide diagonal corner can isolate a tip. Start the
            // bar one row later rather than leaving detached grains in water.
            if(tip<=2 && gap<=1)gap=0;
            if(gap>0){head=Math.min(head,i);tail=Math.max(tail,i);}
            int extra=(int)Math.round(1.6+.14*width*Math.sin(Math.PI*f0)
                    +.8*RiverNoise.sample(rim.x(),rim.z(),5,440+side));
            int lo=edge+gap,hi=lo+Math.clamp(extra,tip<=3?2:1,4);
            if(i>0 && hi<prevLo && prevLo-hi<=2)hi=prevLo;
            if(i>0 && lo>prevHi && lo-prevHi<=2 && gap>lo-prevHi)lo=prevHi;
            maxBreadth=Math.max(maxBreadth,lo-edge);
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
                    int h=y+(v>edge && v<lo-1 && f0<.73+.13*RiverNoise.sample(q.x(),q.z(),7,776)?1:0);
                    bar.put(q,new AtlasTerrain.Column(h,h,false));
                    if(i==r && v==edge+(lo-edge)/2)island=q;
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
        dimensions.put(island,new Shape(width,tail-head+1,maxBreadth));
        bars.putAll(bar);sites.add(island);
        splits.add(new Split(inlet,outlet,island,y,Set.copyOf(arm)));
        return true;
    }
}
