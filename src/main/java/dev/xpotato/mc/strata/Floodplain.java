package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Remnant meanders beside low-gradient middle/lower reaches. Lakes are
 * isolated basins, never sources or additional edges in the river graph. */
final class Floodplain {
    final Map<Pos,AtlasTerrain.Column> columns=new HashMap<>();
    final List<Pos> lakes=new ArrayList<>();

    Floodplain(AtlasTerrain t) {
        if(!t.curved())return;
        var nodes=t.plan.network().points();
        var upstream=new HashMap<Integer,Integer>();
        for(int j:t.axis.keySet())upstream.merge(nodes.get(j).next(),j,(a,b)->-1);
        for(var e:t.axis.entrySet()) {
            int j=e.getKey(),i=upstream.getOrDefault(j,-1);
            if(i<0)continue;
            var n=nodes.get(j);
            // The 64 m drainage vertices own disjoint footprints. No winner
            // depends on which trees a neighbouring window happened to load.
            int tag=Objects.hash(n.x()/64,n.z()/64,n.flow());
            if(n.distance()<128 || Math.floorMod(tag,4)!=0)continue;
            var before=t.axis.get(i);var after=e.getValue();
            if(before.size()<22 || after.size()<23)continue;
            var a=before.get(before.size()-22);var m=after.getFirst();var b=after.get(22);
            var ca=t.cell(a);var cm=t.cell(m);var cb=t.cell(b);
            if(ca==null || cm==null || cb==null || ca.kind()==RiverScale.Kind.STREAM ||
                    cm.kind()==RiverScale.Kind.STREAM || cb.kind()==RiverScale.Kind.STREAM ||
                    ca.y()<cm.y() || cm.y()<cb.y() || ca.y()-cb.y()>1 ||
                    cm.y()>t.plan.sea()+18)continue;
            double dx=b.x()-a.x(),dz=b.z()-a.z(),len=Math.hypot(dx,dz);
            if(len<30)continue;
            dx/=len;dz/=len;
            double bend=(m.z()-a.z())*dx-(m.x()-a.x())*dz;
            if(Math.abs(bend)<1.25)continue;
            int sign=bend>0?-1:1;
            for(int side:new int[]{sign,-sign}) {
                if(make(t,n,m,cm.y(),dx,dz,side,tag))break;
            }
        }
    }

    private boolean make(AtlasTerrain t,ValleyNetwork.Point owner,Pos m,int y,
                         double dx,double dz,int side,int tag) {
        double radius=9+Math.floorMod(tag/4,5);
        double offset=10+Math.floorMod(tag/20,3);
        double bulge=6+Math.floorMod(tag/60,4);
        var basin=new HashMap<Pos,AtlasTerrain.Column>();
        // Deposit a continuous tube about an arched former channel. Sample
        // in local coordinates so diagonal and cardinal arcs have equal width.
        for(int x=-26;x<=26;x++)for(int z=-26;z<=26;z++) {
            double u=(x*dx+z*dz)/radius,v=side*(z*dx-x*dz);
            if(Math.abs(u)>1.2 || v<7 || v>25)continue;
            double f=Math.clamp(u,-1.0,1.0);
            double line=offset+bulge*(1-f*f)+1.15*f;
            int wx=m.x()+x,wz=m.z()+z;
            double width=2.65-1.15*f*f+.55*RiverNoise.sample(wx,wz,6,287);
            double distance=Math.hypot((u-f)*radius,v-line);
            if(distance>width)continue;
            if(Math.abs(wx-owner.x())>27 || Math.abs(wz-owner.z())>27)return false;
            basin.put(new Pos(wx,wz),new AtlasTerrain.Column(y-(distance<width*.52?2:1),y,false));
        }
        if(basin.size()<45)return false;
        // Retain two dry blocks around every pool. Never lower the levee
        // below the water table or build a wall to rescue an unsuitable site.
        var area=new HashMap<Pos,AtlasTerrain.Column>();
        for(var p:basin.keySet())for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++) {
            var q=new Pos(p.x()+x,p.z()+z);
            if(area.containsKey(q))continue;
            if(t.cell(q)!=null || t.braid.bars.containsKey(q) || t.fans.material(q)!=null || t.rocks.containsKey(q) ||
                    !t.plan.surface().contains(q.x(),q.z()))return false;
            var c=t.column(q.x(),q.z());
            if(c.river() || c.top()!=c.bed() || c.top()<y || c.top()>y+4)return false;
            area.put(q,c);
        }
        var anchor=basin.keySet().stream().min(Comparator.comparingInt(Pos::x).thenComparingInt(Pos::z)).orElseThrow();
        var queue=new ArrayDeque<Pos>();queue.add(anchor);
        var remaining=new HashSet<>(basin.keySet());remaining.remove(anchor);
        while(!queue.isEmpty()) {
            var p=queue.remove();
            for(int i=0;i<4;i++) {
                var q=AtlasTerrain.side(p,i);
                if(remaining.remove(q))queue.add(q);
            }
        }
        if(!remaining.isEmpty())return false;
        // Reserve the entire validated two-block rim, including columns
        // where no bench is cut. Later bank and shoreline passes consult
        // this map and could otherwise lower a skipped cell below the lake.
        columns.putAll(area);
        for(var e:area.entrySet()) {
            var p=e.getKey();int h=e.getValue().top();
            if(h>y+2 || RiverNoise.sample(p.x(),p.z(),5,719)<-.45)continue;
            // Preserve any high bank shared with an adjacent reach.
            for(int k=0;k<4;k++) {
                var n=t.cell(AtlasTerrain.side(p,k));
                if(n!=null && n.y()>y)h=-1;
            }
            if(h<y)continue;
            int bench=Math.max(y,h-1);
            columns.put(p,new AtlasTerrain.Column(bench,bench,false));
        }
        columns.putAll(basin);
        lakes.add(anchor);
        return true;
    }
}
