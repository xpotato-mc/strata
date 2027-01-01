package dev.xpotato.mc.strata;

import java.util.*;
import java.util.function.BiPredicate;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Expand only admitted springs. The outlet, its stage and its receiver
 * are immutable. New water grows by four-connected flood fill from the head. */
final class SpringBowls {
    final Set<Pos> centers=new HashSet<>(),sand=new HashSet<>(),green=new HashSet<>();
    final Map<Pos,Integer> banks=new HashMap<>();

    void carve(AtlasTerrain t,Map<Pos,RiverScale.Cell> water,Map<Pos,Integer> pools,
               BiPredicate<Integer,Integer> desert) {
        var graph=t.plan.network();
        for(int id:graph.springs()) {
            var a=graph.points().get(id);
            var start=new Pos(a.x(),a.z());
            var head=water.get(start);
            if(head==null || a.next()<0 || head.y()<=t.plan.sea() ||
                    t.gorges.stream().anyMatch(r->r.x()==a.x() && r.z()==a.z()))continue;
            boolean oasis=desert.test(a.x(),a.z());
            if(!oasis && head.form()==RiverScale.Form.ROCK_SPRING)continue;
            var end=graph.points().get(a.next());
            double d=Math.hypot(end.x()-a.x(),end.z()-a.z());
            double dx=(end.x()-a.x())/d,dz=(end.z()-a.z())/d;
            double phase=RiverNoise.sample(a.x(),a.z(),39,3257);
            double length=oasis?10+phase*2:4+phase,width=oasis?6.5+phase:2.7;
            int stage=head.y();
            var same=new HashSet<Pos>();
            var pending=new ArrayDeque<Pos>();
            pending.add(start);
            while(!pending.isEmpty()) {
                var p=pending.remove();
                var c=water.get(p);
                if(c==null || c.y()!=stage || Math.abs(p.x()-a.x())>28 ||
                        Math.abs(p.z()-a.z())>28 || !same.add(p))continue;
                for(int k=0;k<4;k++)pending.add(AtlasTerrain.side(p,k));
            }
            var seen=new HashSet<Pos>();
            var added=new HashMap<Pos,Integer>();
            pending.add(start);
            while(!pending.isEmpty()) {
                var p=pending.remove();
                if(!seen.add(p))continue;
                int x=p.x(),z=p.z();
                double u=dx*(x-a.x())+dz*(z-a.z()),v=dx*(z-a.z())-dz*(x-a.x());
                double r=Math.hypot(u/length+.58,v/width+.31*Math.sin(u*.26+phase));
                if(r>1+.17*RiverNoise.sample(x,z,4,3221) || !t.plan.surface().contains(x,z))continue;
                var old=water.get(p);
                if(old!=null && !same.contains(p))continue;
                if(old==null && (!clear(t,p,stage) || !safe(t,p,water,stage,same)))continue;
                added.put(p,Math.max(1,(int)Math.round(1+(oasis?3:1.5)*(1-r))));
                for(int k=0;k<4;k++)pending.add(AtlasTerrain.side(p,k));
            }
            if(added.size()<(oasis?28:7))continue;
            if(oasis)centers.add(start);
            for(var e:added.entrySet()) {
                var p=e.getKey();
                water.putIfAbsent(p,new RiverScale.Cell(stage,head.kind(),RiverScale.Form.SPRING));
                same.add(p);
                pools.merge(p,e.getValue(),Math::max);
                if(oasis)sand.add(p);
            }
            // A damp irregular fringe, fading to the natural slope over six blocks.
            for(var p:added.keySet())for(int k=0;k<4;k++) {
                var edge=AtlasTerrain.side(p,k);
                if(water.containsKey(edge))continue;
                for(int i=-5;i<=5;i++)for(int j=-5;j<=5;j++) {
                    double radius=Math.hypot(i,j);
                    if(radius>=5.5)continue;
                    var q=new Pos(edge.x()+i,edge.z()+j);
                    if(water.containsKey(q) || !clear(t,q,stage) || !safe(t,q,water,stage,same))continue;
                    int y=t.plan.surface().height(q.x(),q.z());
                    double blend=radius/5.5;
                    int bed=stage+(int)Math.round((y-stage)*blend*blend*(3-2*blend));
                    banks.merge(q,Math.max(stage,bed),Math::min);
                    if(!oasis)continue;
                    double patch=RiverNoise.sample(q.x(),q.z(),5,3869);
                    if(radius<1.55+1.3*patch)green.add(q);
                }
            }
        }
    }
    private boolean clear(AtlasTerrain t,Pos p,int stage) {
        if(!t.plan.surface().contains(p.x(),p.z()) || t.protectedBed(p) ||
                t.gravelFlat.columns.containsKey(p) || t.floodplain.columns.containsKey(p) ||
                t.bankRelief.columns.containsKey(p) || t.braid.bars.containsKey(p))return false;
        int h=t.plan.surface().height(p.x(),p.z());
        return h>=stage-1 && h<=stage+9;
    }
    private boolean safe(AtlasTerrain t,Pos p,Map<Pos,RiverScale.Cell> water,int stage,Set<Pos> same) {
        for(int k=0;k<4;k++) {
            var q=AtlasTerrain.side(p,k);
            var cell=water.get(q);
            if(cell!=null) {
                if(!same.contains(q))return false;
            } else if(!t.plan.surface().contains(q.x(),q.z()) ||
                    t.plan.surface().height(q.x(),q.z())<stage-1)return false;
        }
        return true;
    }
}
