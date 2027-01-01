package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.AtlasTerrain.side;

/** Landward tidal shoulders and shallow sand margins around admitted outlets.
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
        double hand=RiverNoise.sample(tip.x(),tip.z(),47,2557)<0?-1:1;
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
                if(u< -46 || u>20 || Math.abs(v)>width+7 || !surface.contains(x,z))continue;
                var old=water.get(a);
                if(old!=null) {
                    if(own.contains(a))q.add(a);
                    continue;
                }
                if(t.protectedBed(a) || t.braid.bars.containsKey(a) || t.gravelFlat.columns.containsKey(a)
                        || t.bankRelief.columns.containsKey(a) || t.floodplain.columns.containsKey(a))continue;
                // The ocean is already connected. Never paint the axis footprint
                // onto submerged shelf, even when the solver tip lies offshore.
                int h=surface.height(x,z);
                if(h<sea) {open=true;continue;}
                if(h>sea+3)continue;
                var ground=t.column(x,z);
                if(ground.bed()<sea || ground.top()!=ground.bed() || ground.bed()>sea+3)continue;
                // Measure the local shoreline along the outlet heading. On
                // oblique coasts each bank opens at a different chainage.
                int inland=1;
                for(;inland<=36;inland++) {
                    int sx=x+(int)Math.round(dx*inland),sz=z+(int)Math.round(dz*inland);
                    if(!surface.contains(sx,sz) || surface.height(sx,sz)<sea)break;
                }
                double f=smooth(1-inland/37.);
                double shift=3.4*RiverNoise.sample(x,z,19,2543);
                double r=Math.abs(v-shift);
                double w=(2+width*f+1.5*RiverNoise.sample(x,z,8,2549))
                        *smooth((u+46)/18.)*smooth((20-u)/16.);
                // Opposite the point bar, a small tidal embayment follows
                // the local shoreline. Leave the old fairway untouched.
                double along=smooth(inland/5.)*smooth((30-inland)/17.);
                double bank=hand*(v-shift);
                w*=1+along*(bank<0?.28:-.16);
                if(w<=0 || r>=w)continue;
                boolean safe=true;
                for(int d=0;d<4;d++) {
                    var b=side(a,d);
                    var c=water.get(b);
                    if(c!=null && !own.contains(b)) {
                        safe=false;break;
                    }
                }
                if(!safe)continue;
                double core=smooth(1-r/w)*smooth((inland-1)/8.);
                boolean bar=bank>w*.28 && along>.33 && r/w<.83+.11*RiverNoise.sample(x,z,6,2561);
                int depth=bar?1:1+(int)Math.round((kind==RiverScale.Kind.GREAT?3:2)*core);
                accepted.put(a,new Cut(depth,depth==1 || r>w*.55));
                q.add(a);
            }
        }
        if(!open)return;
        accepted.forEach((p,cut)->{
            water.put(p,new RiverScale.Cell(sea,kind,cut.sand?RiverScale.Form.INNER:RiverScale.Form.WIDE));
            pools.put(p,cut.depth);
            if(cut.sand)t.oases.tidalSand.add(p);
        });
    }

    private static double smooth(double v) {
        double a=Math.clamp(v,0,1);
        return a*a*(3-2*a);
    }
}
