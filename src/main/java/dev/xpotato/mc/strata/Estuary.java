package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.AtlasTerrain.side;

/** Sea-level shoulders and submerged sand tongues around admitted outlets.
 * Run once before releasing the rasterized axes, only for integrated terrain. */
final class Estuary {
    private record Cut(int depth,boolean sand) {}

    static void carve(AtlasTerrain t,Map<Pos,RiverScale.Cell> water,Map<Pos,Integer> pools) {
        var graph=t.plan.network();
        int sea=t.plan.sea();
        for(var entry:RiverScale.groups(graph).entrySet()) {
            int last=entry.getKey();
            if(!t.axis.containsKey(last))continue; // rejected or outside this window
            var reach=graph.points().get(last);
            var mouth=graph.points().get(reach.next());
            // The solver trims the submerged tail, sometimes even the entire
            // last edge. Start at the real shoreline, never the offshore node.
            Pos tip=null;
            int best=129;
            for(int source:entry.getValue()) {
                for(int j=source;j>=0;j=graph.points().get(j).next()) {
                    var v=graph.points().get(j);
                    if(v.distance()>192 || v.next()<0)continue;
                    var line=t.axis.get(j);
                    if(line==null)continue;
                    for(var p:line) {
                        int d=Math.abs(mouth.x()-p.x())+Math.abs(mouth.z()-p.z());
                        if(d>=best)continue;
                        var c=water.get(p);
                        if(c!=null && c.y()==sea) {best=d;tip=p;}
                    }
                }
            }
            if(tip==null)continue;
            int dx=mouth.x()-tip.x(),dz=mouth.z()-tip.z();
            if(dx==0 && dz==0){dx=mouth.x()-reach.x();dz=mouth.z()-reach.z();}
            double length=Math.hypot(dx,dz);
            if(length>0)flare(t,water,pools,tip,dx/length,dz/length,reach.flow());
        }
    }

    private static void flare(AtlasTerrain t,Map<Pos,RiverScale.Cell> water,Map<Pos,Integer> pools,
                              Pos tip,double dx,double dz,int flow) {
        int sea=t.plan.sea();
        var kind=water.get(tip).kind();
        var surface=t.plan.surface();
        double width=7+Math.min(11,Math.sqrt(flow*.065));
        var own=new HashSet<Pos>();
        var lane=new ArrayDeque<Pos>();
        own.add(tip);lane.add(tip);
        while(!lane.isEmpty()) {
            var p=lane.remove();
            for(int k=0;k<4;k++) {
                var a=side(p,k);var c=water.get(a);
                if(c!=null && c.y()==sea && Math.abs(a.x()-tip.x())<=48
                        && Math.abs(a.z()-tip.z())<=48 && own.add(a))lane.add(a);
            }
        }
        var accepted=new HashMap<Pos,Cut>();
        var seen=new HashSet<Pos>();
        var q=new ArrayDeque<Pos>();
        q.add(tip);seen.add(tip);
        boolean open=false;
        while(!q.isEmpty()) {
            var p=q.remove();
            for(int k=0;k<4;k++) {
                var a=side(p,k);
                if(!seen.add(a))continue;
                int x=a.x(),z=a.z();
                double u=(x-tip.x())*dx+(z-tip.z())*dz;
                double v=(z-tip.z())*dx-(x-tip.x())*dz;
                if(u< -36 || u>24 || Math.abs(v)>width+6 || !surface.contains(x,z))continue;
                var old=water.get(a);
                if(old!=null) {
                    if(own.contains(a))q.add(a);
                    continue;
                }
                if(t.protectedBed(a) || t.braid.bars.containsKey(a) || t.gravelFlat.columns.containsKey(a)
                        || t.bankRelief.columns.containsKey(a) || t.floodplain.columns.containsKey(a))continue;
                int h=surface.height(x,z);
                if(u>=0 && h<sea)open=true;
                // Stop before high bluffs or deep water. Do not bridge two
                // independent mouths, nor expose a side outlet above sea level.
                if(h>sea+3 || h<sea-5)continue;
                double f=Math.clamp((u+36)/46.,0,1);
                double shift=3.4*RiverNoise.sample(x,z,19,2543);
                double r=Math.abs(v-shift);
                double w=1.5+width*f*(1-.38*Math.max(0,(u-9)/15.))
                        +1.5*RiverNoise.sample(x,z,8,2549);
                if(r>w)continue;
                boolean safe=true;
                for(int d=0;d<4;d++) {
                    var b=side(a,d);
                    var c=water.get(b);
                    if(c!=null && !own.contains(b)) {
                        safe=false;break;
                    }
                }
                if(!safe)continue;
                boolean sand=r>w*.48;
                int depth=sand?1+(r<w*.73?1:0):kind==RiverScale.Kind.GREAT?4:3;
                // Limit sediment accumulation to one block below the shoal;
                // the navigation lane and original bed remain untouched.
                accepted.put(a,new Cut(Math.max(depth,sea-h-(sand?1:0)),sand));
                q.add(a);
            }
        }
        if(!open)return;
        accepted.forEach((p,cut)->{
            water.put(p,new RiverScale.Cell(sea,kind,cut.sand?RiverScale.Form.INNER:RiverScale.Form.WIDE));
            pools.put(p,cut.depth);
        });
    }
}
