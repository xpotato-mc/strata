package dev.xpotato.mc.strata;

import java.util.*;

import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Expand only admitted springs. The outlet, its stage and its receiver
 * are immutable. New water grows by four-connected flood fill from the head. */
final class SpringBowls {
    final Set<Pos> centers=new HashSet<>(),sand=new HashSet<>(),green=new HashSet<>();
    final Map<Pos,Integer> banks=new HashMap<>();

    enum Style { OASIS, SNOW, ROCK, WOODS, JUNGLE, MEADOW, FEN, MESA }
    interface Site { Style at(int x,int y,int z); }
    final Map<Pos,Style> basins=new HashMap<>(),rims=new HashMap<>();
    final Set<Pos> tidalSand=new HashSet<>();

    static Style climate(String name) {
        if(name.equals("desert"))return Style.OASIS;
        if(name.contains("badlands"))return Style.MESA;
        if(name.contains("snow") || name.contains("frozen") || name.equals("grove") || name.equals("ice_spikes"))return Style.SNOW;
        if(name.contains("swamp") || name.contains("marsh"))return Style.FEN;
        if(name.contains("jungle") || name.equals("lush_caves"))return Style.JUNGLE;
        if(name.contains("peak") || name.contains("stony") || name.contains("windswept") || name.equals("dripstone_caves"))return Style.ROCK;
        if(name.contains("forest") || name.contains("taiga") || name.contains("woods") || name.contains("grove"))return Style.WOODS;
        return Style.MEADOW;
    }

    // Local coordinates follow the first reach. Negative u is behind the spring.
    static double radius(Style style,double u,double v,double phase) {
        double bend=Math.sin(u*.26+phase);
        double side=phase<0?-1:1;
        return switch(style) {
            case OASIS -> Math.hypot(u/(10+phase*2)+.58,v/(6.5+phase)+.31*bend);
            case SNOW -> Math.hypot(u/8+.64,v/1.85+.56*bend);
            case ROCK -> Math.hypot(u/4+.46,(v+.42*u*side)/1.55);
            case MESA -> Math.hypot(u/3+.42,v/5+.19*bend);
            case WOODS -> Math.hypot(u/5+.47,v/3.65+.50*bend);
            case JUNGLE -> Math.min(Math.hypot(u/6+.5,v/4+.3*bend),Math.hypot((u+6)/3,(v-side*3)/3));
            case MEADOW -> Math.hypot(u/7+.54,(Math.abs(v)-Math.max(0,-u)*.35)/1.95);
            case FEN -> Math.hypot(u/8+.4,v/7+.34*bend);
        };
    }

    void carve(AtlasTerrain t,Map<Pos,RiverScale.Cell> water,Map<Pos,Integer> pools,
               Site site) {
        var graph=t.plan.network();
        for(int id:graph.springs()) {
            var a=graph.points().get(id);
            var start=new Pos(a.x(),a.z());
            var head=water.get(start);
            if(head==null || a.next()<0 || head.y()<=t.plan.sea() ||
                    t.gorges.stream().anyMatch(r->r.x()==a.x() && r.z()==a.z()))continue;
            var style=site.at(a.x(),head.y(),a.z());
            boolean oasis=style==Style.OASIS;
            if(!oasis && head.form()==RiverScale.Form.ROCK_SPRING)continue;
            var end=graph.points().get(a.next());
            double d=Math.hypot(end.x()-a.x(),end.z()-a.z());
            double dx=(end.x()-a.x())/d,dz=(end.z()-a.z())/d;
            double phase=RiverNoise.sample(a.x(),a.z(),39,3257);
            var relief=t.plan.surface();
            int high=0;
            for(int k=0;k<4;k++) {
                int sx=a.x()+(int)Math.round(9*Math.cos(k*Math.PI/2));
                int sz=a.z()+(int)Math.round(9*Math.sin(k*Math.PI/2));
                if(relief.contains(sx,sz))high=Math.max(high,relief.height(sx,sz)-head.y());
            }
            if(high>=8 && (style==Style.MEADOW || style==Style.FEN))style=Style.ROCK;
            double depth=switch(style) {
                case OASIS,JUNGLE -> 3;
                case FEN,MEADOW -> .85;
                case SNOW -> 1.2;
                case ROCK,WOODS,MESA -> 2.3;
            };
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
                double r=radius(style,u,v,phase);
                if(r>1+.17*RiverNoise.sample(x,z,4,3221) || !t.plan.surface().contains(x,z))continue;
                var old=water.get(p);
                if(old!=null && !same.contains(p))continue;
                if(old==null && (!clear(t,p,stage) || !safe(t,p,water,stage,same)))continue;
                added.put(p,Math.max(1,(int)Math.round(1+depth*(1-r))));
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
                else basins.put(p,style);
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
                    if(!oasis) {
                        if(radius<1.3+RiverNoise.sample(q.x(),q.z(),4,3869))
                            rims.put(q,style);
                        continue;
                    }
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
