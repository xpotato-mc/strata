package dev.xpotato.mc.strata;

import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;

/** A five-by-five lattice is shared by all 256 columns. Coordinates are world aligned. */
final class Landform {
    private RiverStage support;
    private int stageSample(int x,int z,int sea) {
        int a=originX+x,b=originZ+z;
        if(Cataract.at(climate,(a&~15)+8,(b&~15)+8)!=null || Fjord.valley(climate,a,b)!=null) return 0;
        Point raw=Point.sample(climate,a,b);
        var p=Watershed.route(raw,a,b);
        if(Math.abs(p.valley())>.04) return 0;
        // Mirror the existing valley width on a fixed world lattice.
        if(p.coast()>-.20) {
            double influence=ramp(-.20,-.06,p.coast())*ramp(.085,.04,Math.abs(p.valley()));
            double width=1+influence*(.55*Catchment.flow(climate,a,b)-.15);
            p=new Point(p.coast(),p.erosion(),p.valley()/width);
        }
        var s=shape(p,sea,sea,true,true);
        if(s.kind()!=Kind.RIVER) return 0;
        if(s.water()<=sea) return sea;
        return stage(p,grade(climate,p,s,sea,sea,a,b),x,z,sea).water();
    }
    private Shape supported(Shape s,int x,int z,int sea) {
        if(layout<43 || s.kind()!=Kind.RIVER || !s.wet() || s.water()<=sea
                || s.form()==Erosion.Form.POOL || cataract!=null || valley!=null) return s;
        if(support==null) support=RiverStage.at(climate,originX,originZ,sea,(a,b)->stageSample(a,b,sea));
        return support.limit(s,x,z,sea);
    }
    private final int[] spill={-1,-1,-1,-1};
    private Shape stage(Point p,Shape s,int x,int z,int sea) {
        if(layout<38 || s.kind!=Kind.RIVER && s.kind!=Kind.BANK || p.coast<=.04 || s.water<=sea
                || Math.abs(p.valley)>.074) return s;
        int a=originX+x,b=originZ+z;
        double u=(a&15)/16.0,v=(b&15)/16.0,delta=0;
        for(int i=0;i<=1;i++) for(int j=0;j<=1;j++) {
            int nx=(a&~15)+16*i,nz=(b&~15)+16*j;
            double weight=(i==0?1-u:u)*(j==0?1-v:v);
            if(weight==0) continue;
            int k=(nx-originX)/16+2*((nz-originZ)/16);
            if(nx<originX || nx>originX+16 || nz<originZ || nz>originZ+16)
                delta+=weight*Spillway.node(climate,nx,nz);
            else {
                if(spill[k]<0) spill[k]=Spillway.node(climate,nx,nz);
                delta+=weight*spill[k];
            }
        }
        if(cataract!=null) delta*=ramp(120,152,Math.max(Math.abs(a-cataract.x()),Math.abs(b-cataract.z())));
        if(valley!=null) {
            int along=valley.along(a,b),across=Math.abs(valley.across(a,b));
            delta*=ramp(0,20,Math.max(across-160,Math.max(48-along,along-416)));
        }
        int rise=(int)Math.round(delta*ramp(.04,.12,p.coast)*ramp(.074,.034,Math.abs(p.valley))
                *ramp(.5,.1,ramp(.30,.61,p.erosion)*ramp(.05,.27,p.coast))*ramp(-.36,-.18,p.erosion));
        if(rise==0) return s;
        return new Shape(s.kind,s.kind==Kind.BANK?s.floor+rise:s.floor,s.water+rise,s.form);
    }
    private final double[] runoff=new double[4];
    private boolean drained;
    private double discharge(int x,int z) {
        if(!drained || x<0 || z<0 || x>16 || z>16) {
            if(x<0 || z<0 || x>16 || z>16) return Catchment.flow(climate,originX+x,originZ+z);
            for(int k=0;k<4;k++) runoff[k]=Catchment.flow(climate,originX+16*(k%2),originZ+16*(k/2));
            drained=true;
        }
        return ((16-z)*((16-x)*runoff[0]+x*runoff[1])+z*((16-x)*runoff[2]+x*runoff[3]))/256;
    }
    record Point(double coast,double erosion,double valley) {
        static Point sample(Climate.Sampler sampler,int x,int z) {
            var p=new DensityFunction.SinglePointContext(x,64,z);
            return new Point(sampler.continentalness().compute(p),sampler.erosion().compute(p),
                    sampler.weirdness().compute(p));
        }
        Point mix(Point b,double f) {
            if(f==0) return this;
            if(f==1) return b;
            return new Point(coast+(b.coast-coast)*f,erosion+(b.erosion-erosion)*f,
                    valley+(b.valley-valley)*f);
        }
    }
    enum Kind { BASE, SEA, RIDGE, BANK, RIVER, LAKE, GORGE, SHORE }
    /** Absolute topmost solid and liquid block heights. A dry column has water==floor. */
    record Shape(Kind kind,int floor,int water,Erosion.Form form) {
        Shape(Kind kind,int floor,int water) { this(kind,floor,water,Erosion.Form.NONE); }
        boolean wet() { return water>floor; }
        boolean channel() { return kind==Kind.RIVER || kind==Kind.LAKE || kind==Kind.GORGE; }
    }

    // Split at the coast. Inland, the second arm converges on the trunk as
    // continentalness falls. Both use the same stage to avoid steps at junctions.
    static Point network(Point p) {
        double w=p.valley,c=p.coast;
        if(c<=-.22 || Math.abs(w)>.30) return p;
        double mouth=ramp(.04,-.12,c);
        double branch=ramp(.14,.36,c)*ramp(-.18,.15,p.erosion);
        double offset=.092*mouth+.135*branch;
        if(offset==0) return p;
        double arm=(w-Math.copySign(offset,w))*(1.4-.25*mouth);
        if(mouth==0 && w<0) return p;
        return Math.abs(arm)<Math.abs(w)?new Point(c,p.erosion,arm):p;
    }
    private final Climate.Sampler climate;
    final Cataract cataract;
    final HangingValley valley;
    private final Fjord fjord;
    private final boolean modern;
    final boolean inlandFlow,relief;
    private static final net.minecraft.world.level.levelgen.synth.SimplexNoise RELIEF=
            new net.minecraft.world.level.levelgen.synth.SimplexNoise(net.minecraft.util.RandomSource.create(35107L));

    // A side channel has a finite reach. Its signed separation goes to zero
    // at both ends instead of mirroring the main channel on both banks.
    static Point distributary(Point p,int x,int z) {
        if(p.coast<=-.22 || Math.abs(p.valley)>.30) return p;
        double delta=ramp(.04,-.12,p.coast);
        double inland=ramp(.14,.36,p.coast)*ramp(-.18,.15,p.erosion);
        if(delta+inland==0) return p;
        double n=RELIEF.getValue(x*.0037+p.erosion,z*.0037+p.coast)
                +.23*RELIEF.getValue(z*.0091,x*.0091);
        if(n*p.valley<=0) return p;
        double gap=(.105*delta+.135*inland)*ramp(.23,.89,Math.abs(n));
        double branch=(p.valley-Math.copySign(gap,n))*1.48;
        return Math.abs(branch)<Math.abs(p.valley)?new Point(p.coast,p.erosion,branch):p;
    }
    private Point route(Point p,int x,int z) {
        if(layout==46)return p;
        if(layout<35) return modern?network(p):p;
        var next=layout>=36?Watershed.route(p,originX+x,originZ+z):distributary(p,originX+x,originZ+z);
        if(layout>=37 && next.coast>-.20 && Math.abs(next.valley)<.085) {
            double influence=ramp(-.20,-.06,next.coast)*ramp(.085,.04,Math.abs(next.valley));
            double width=1+influence*(.55*discharge(x,z)-.15);
            next=new Point(next.coast,next.erosion,next.valley/width);
        }
        if(cataract==null) return next;
        double distance=Math.max(Math.abs(originX+x-cataract.x()),Math.abs(originZ+z-cataract.z()));
        return network(p).mix(next,ramp(120,152,distance));
    }

    static Shape hills(Point p,Shape s,int ground,int sea,int x,int z) {
        if(s.kind!=Kind.BASE && s.kind!=Kind.RIDGE || ground<=sea+1 || p.coast<=-.12) return s;
        double weight=ramp(-.12,.06,p.coast)*ramp(.12,.26,Math.abs(p.valley))
                *ramp(1,10,ground-sea)*ramp(104,35,ground-sea);
        double large=RELIEF.getValue(x*.0039+17+p.coast,z*.0039+11+p.erosion);
        double small=RELIEF.getValue(z*.011+7,x*.011-19);
        int rise=(int)Math.round(weight*(13*ramp(-.42,.83,large)+4*ramp(-.2,.86,small)));
        int y=ground+rise+(int)Math.round((s.floor-ground)*.43);
        return y==ground?new Shape(Kind.BASE,ground,ground):new Shape(Kind.RIDGE,y,y);
    }

    private final int originX,originZ;
    // A one-node halo. No neighbouring chunk reads. The corners are only
    // needed when checking the far side of a waterfall across a seam.
    private Point[] halo;
    private Point node(int a,int b) {
        if(a>=0 && a<=4 && b>=0 && b<=4) return nodes[a+5*b];
        if(halo==null) halo=new Point[24];
        int i=b<0?a+1:b>4?a+8:a<0?14+b:19+b;
        if(halo[i]==null) halo[i]=Point.sample(climate,originX+4*a,originZ+4*b);
        return halo[i];
    }
    Point border(int x,int z) {
        if(x>=0 && z>=0 && x<=16 && z<=16) return at(x,z);
        int a=x>>2,b=z>>2;
        double u=(x&3)*.25,v=(z&3)*.25;
        Point top=node(a,b);
        if(u!=0) top=top.mix(node(a+1,b),u);
        if(v==0) return route(top,x,z);
        Point bottom=node(a,b+1);
        if(u!=0) bottom=bottom.mix(node(a+1,b+1),u);
        return route(top.mix(bottom,v),x,z);
    }
    private final boolean eroded,coastal,dunes,inlets,abyss,transitions;
    final int layout;
    final Mainstem.Window window;
    boolean organicSediment() { return layout>=34; }
    Mainstem.Cross crossing(int x,int z) {
        int a=originX+x,b=originZ+z;
        if(window!=null) {
            var view=(a>>4)==(originX>>4) && (b>>4)==(originZ>>4)?window:Mainstem.window(climate,a,b,true,layout);
            return view.cross(a,b,layout>=43);
        }
        return layout>=39?Mainstem.at(climate,a,b,layout>=40).cross(a,b):null;
    }
    // Raise only depressions in the old inland drainage. A broad, shallow
    // valley is still useful; retain its low centre and let the natural
    // slopes take over wherever they are higher than this local minimum.
    static int dryValleyFloor(Point p,int x,int z,int sea) {
        double inland=ramp(-.11,.07,p.coast);
        double valley=ramp(.19,.06,Math.abs(p.valley));
        double flank=ramp(.015,.11,Math.abs(p.valley));
        double upland=ramp(.36,-.34,p.erosion);
        double fold=RELIEF.getValue(x*.012+p.erosion,z*.012+p.coast);
        double bar=RELIEF.getValue(z*.033+23,x*.033-19);
        double rise=2.5+flank*(1.5+2*upland)+1.6*fold+.7*bar;
        return sea+1+(int)Math.round(inland*valley*rise);
    }

    Shape column(int x,int z,int ground,int sea) {
        var basePoint=x>=0 && z>=0 && x<=16 && z<=16?raw(x,z):null;
        var p=basePoint==null?border(x,z):route(basePoint,x,z);
        int natural=ground;
        if(layout>=36 && basePoint!=null)
            ground=Watershed.relief(basePoint,originX+x,originZ+z,ground,sea,climate);
        var s=eroded?Erosion.shape(p,ground,sea,this,climate,x,z,relief):shape(p,ground,sea,modern);
        if(layout==46 && (s.channel() || s.kind==Kind.BANK))
            s=new Shape(Kind.BASE,ground,ground);
        if(layout>=32 && layout!=46) s=TerrainIntegrity.mouth(p,s,ground,sea);
        if(layout>=29 && s.kind()==Kind.BANK) s=Alluvium.bank(p,s,sea,originX+x,originZ+z,
                basePoint!=null?basePoint:single(climate,originX+x,originZ+z));
        if(layout>=36 && basePoint!=null) {
            if(s.kind==Kind.BANK) s=Watershed.bar(p,basePoint,s,sea);
            if(s.kind==Kind.RIDGE) {
                int y=ground+(int)Math.round((s.floor-ground)*.22);
                s=new Shape(Kind.RIDGE,y,y);
            }
            if(s.kind==Kind.BASE && ground!=natural) s=new Shape(Kind.RIDGE,ground,ground);
        }
        var base=coastal?Coasts.profile(p,s,sea,originX+x,originZ+z,dunes):s;
        if(transitions && !(layout>=36 && base.kind==Kind.RIDGE)) base=transition(p,base,ground,sea);
        if(layout==35) base=hills(p,base,ground,sea,originX+x,originZ+z);
        var result=inlets?Region.inlet(p,base,sea):base;
        if(abyss) result=Abyss.shape(p,result,sea,originX+x,originZ+z);
        if(fjord!=null) result=fjord.apply(originX+x,originZ+z,p,result,sea);
        if(valley!=null) result=valley.profile(originX+x,originZ+z,result,sea,layout,climate);
        if(cataract!=null) result=cataract.apply(originX+x,originZ+z,result);
        if(layout>=30) result=Coasts.finish(p,s,base,result,sea,originX+x,originZ+z);
        if(layout>=32) {
            result=Cove.merge(climate,p,base,result,sea,originX+x,originZ+z);
            if(layout==46) {
                // Keep coasts, fiords and mountain uplift. The atlas alone
                // owns inland water, including former vanilla river valleys.
                if(result.channel() || result.kind==Kind.BANK)result=new Shape(Kind.BASE,ground,ground);
                if(result.floor<sea+10 && p.coast>-.11 && result.kind!=Kind.SEA
                        && (result.floor<sea || (result.kind==Kind.BASE || result.kind==Kind.RIDGE)
                        && Math.abs(p.valley)<.19)) {
                    int y=dryValleyFloor(p,originX+x,originZ+z,sea);
                    if(y>result.floor)return new Shape(Kind.RIDGE,y,y);
                }
                if(result.kind==Kind.BASE && result.floor<sea)
                    return new Shape(Kind.SEA,result.floor,sea);
                return reef(p,result,ground,sea);
            }
            if(layout>=34) result=grade(climate,p,result,ground,sea,originX+x,originZ+z);
            if(layout>=38) result=supported(stage(p,result,x,z,sea),x,z,sea);
            if(layout>=37 && result.kind==Kind.RIVER && result.wet() && p.coast>-.20) {
                int cut=(int)Math.round(2.5*discharge(x,z)*ramp(0,4,result.water-result.floor)*ramp(-.20,-.06,p.coast));
                result=new Shape(result.kind,result.floor-cut,result.water,result.form);
            }
            if(layout>=36) result=reef(p,result,ground,sea);
            if(layout>=45 && valley==null && cataract==null && p.coast>-.20)
                result=valleyFloor(result,natural,sea);
            var span=crossing(x,z);
            if(span==null) return result;
            if(layout>=43 && span.stage()==sea && result.kind()==Kind.BASE && result.floor()<sea) {
                // BASE stores ground in both fields. It says nothing about the
                // vanilla water above it. Never turn the seabed into a dry bank.
                // Keep untouched columns (including aquifers) unless the lane
                // actually needs to be deepened.
                if(span.offset()>=span.radius() || result.floor()<=sea-span.depth()) return result;
                result=new Shape(Kind.SEA,result.floor(),sea);
            }
            var cut=span.cut(result);
            if(layout<44) return cut;
            int a=originX+x,b=originZ+z;
            for(var river:window.rivers()) cut=river.detail(a,b,span,cut);
            return cut;
        }
        return layout>=31?Cove.shape(climate,p,result,sea,originX+x,originZ+z):result;
    }
    // Existing flooded valley floors already have an outlet datum. A later
    // climate-derived stage must not build an aqueduct on top of this water.
    static Shape valleyFloor(Shape s,int ground,int sea) {
        if(s.kind!=Kind.RIVER && s.kind!=Kind.LAKE && s.kind!=Kind.BANK) return s;
        if(ground<sea) {
            int bed=Math.min(ground,s.wet()?sea-Math.min(4,s.water-s.floor):ground);
            // Don't open a deep aquifer below an overhanging valley.
            if(ground<sea-16) return new Shape(Kind.BASE,ground,ground);
            return new Shape(s.kind,bed,sea,s.form);
        }
        if(s.kind==Kind.BANK && !s.wet() && s.floor>ground+2)
            return new Shape(Kind.BANK,ground+2,ground+2,s.form);
        return s;
    }

    // Cheap conservative screen for village sites, including the original
    // density valleys which are not indexed as Mainstem segments.
    static boolean valleySite(Point raw,int x,int z) {
        var p=Watershed.route(raw,x,z);
        return p.coast>-.20 && Math.abs(p.valley)<.063+.08*ramp(.30,.61,p.erosion);
    }

    // Keep reef crests while tapering the extra shelf incision up their flanks.
    // Deep-ocean weight matches the dry side of grade at the waterline.
    static Shape reef(Point p,Shape s,int ground,int sea) {
        int depth=sea-ground;
        if(depth<1 || depth>=20 || p.coast<=-.405 || s.kind!=Kind.SEA || s.floor>=ground
                || s.form!=Erosion.Form.SHELF && s.form!=Erosion.Form.NONE) return s;
        double release=ramp(.405,.36,-p.coast)*ramp(20,1,depth);
        int y=s.floor+(int)Math.round((ground-s.floor)*release);
        return y==s.floor?s:new Shape(Kind.SEA,y,s.water,s.form);
    }
    Shape localNeighbour(int x,int z,int sea) {
        var p=border(x,z);
        var s=shape(p,sea,sea,modern,relief,layout>=44);
        // Only wet channels enter routing. Banks need no decoration outside this chunk.
        var result=eroded && s.channel()?Erosion.pool(p,s,sea,this,climate,x,z,relief):s;
        if(valley!=null) result=valley.profile(originX+x,originZ+z,result,sea,layout,climate);
        if(cataract!=null) result=cataract.apply(originX+x,originZ+z,result);
        if(layout>=34 && result.channel()) result=grade(climate,p,result,sea,sea,originX+x,originZ+z);
        return layout>=38?supported(stage(p,result,x,z,sea),x,z,sea):result;
    }
    static Shape grade(Climate.Sampler climate,Point p,Shape s,int ground,int sea,int x,int z) {
        // Mushroom fields occupy the far end of continentalness. Fade the extra
        // ocean cut on BOTH sides of sea level, leaving the original island intact.
        double ocean=ramp(-1.04,-.76,p.coast);
        if(ocean<1 && s.kind==Kind.SEA && ground<sea && s.floor<ground) {
            int bed=ground+(int)Math.round((s.floor-ground)*ocean);
            return new Shape(Kind.SEA,bed,sea,s.form);
        }
        // Extend the submerged profile through the old one-block sea-level switch.
        // A substantial island can still emerge. Small bumps follow the surrounding shelf.
        if(p.coast<-.36 && ground>=sea && ground<sea+48 && (s.kind==Kind.BASE || s.kind==Kind.SHORE)) {
            var wet=shape(p,sea-1,sea,true,true);
            wet=transition(p,Coasts.profile(p,wet,sea,x,z,true),sea-1,sea);
            wet=Abyss.shape(p,wet,sea,x,z);
            double weight=ocean*ramp(.36,.405,-p.coast)*ramp(48,0,ground-sea);
            int y=s.floor-(int)Math.round((sea-1-wet.floor)*weight);
            if(y<sea) return new Shape(Kind.SEA,y,sea);
            if(y<s.floor) return new Shape(Kind.SHORE,y,y,Erosion.Form.BEACH);
        }
        if((s.kind!=Kind.RIVER && s.kind!=Kind.BANK) || p.coast<=.04 || s.water<=sea) return s;
        // A common stage for banks and channel, independent of individual floor holes.
        var axis=shape(new Point(p.coast,p.erosion,0),sea,sea,true,true);
        if(axis.kind!=Kind.RIVER || axis.water<=sea) return s;
        double lake=ramp(.30,.61,p.erosion)*ramp(.05,.27,p.coast);
        double weight=ramp(.04,.10,p.coast)*ramp(.52,.08,lake)*ramp(-.33,-.10,p.erosion);
        var falls=Cataract.at(climate,x,z);
        if(falls!=null) weight*=ramp(120,152,Math.max(Math.abs(x-falls.x()),Math.abs(z-falls.z())));
        var valley=Fjord.valley(climate,x,z);
        if(valley!=null) {
            int u=valley.along(x,z),v=Math.abs(valley.across(x,z));
            weight*=ramp(0,20,Math.max(v-160,Math.max(48-u,u-416)));
        }
        if(weight<=0) return s;
        double terrain=climate.depth().compute(new DensityFunction.SinglePointContext(x,sea+2,z));
        double excess=axis.water-sea-Math.max(0,terrain*110-2);
        int lower=(int)Math.round(Math.max(0,excess)*weight);
        if(s.kind==Kind.BANK) {
            double edge=Math.abs(p.valley)-(.023+.079*lake);
            lower=(int)Math.round(lower*ramp(.085,.018,edge));
        }
        lower=Math.min(lower,s.water-sea);
        return lower<=0?s:new Shape(s.kind,s.floor-lower,s.water-lower,s.form);
    }

    private final Point[] nodes=new Point[25];
    Landform(Climate.Sampler sampler,int x,int z) {
        this(sampler,x,z,false);
    }
    Landform(Climate.Sampler sampler,int x,int z,boolean modern) {
        this(sampler,x,z,modern?3:1);
    }
    Landform(Climate.Sampler sampler,int x,int z,int layout) {
        valley=layout>=22 && layout!=46?Fjord.valley(sampler,x+8,z+8):null;
        fjord=layout>=21?Fjord.at(sampler,x+8,z+8):null;
        cataract=layout>=17 && layout!=46?Cataract.at(sampler,x+8,z+8):null;
        eroded=layout>=4;
        inlandFlow=layout>=15;
        relief=layout>=16;
        coastal=layout>=5;
        dunes=layout>=6;
        inlets=layout>=7;
        abyss=layout>=23;
        transitions=layout>=26;
        this.layout=layout;
        window=layout>=41 && layout!=46?Mainstem.window(sampler,x,z,true,layout):null;
        this.modern=layout>=2;
        climate=sampler;
        originX=x; originZ=z;
        for(int b=0;b<5;b++) for(int a=0;a<5;a++) nodes[a+5*b]=Point.sample(sampler,x+4*a,z+4*b);
    }
    boolean matches(Climate.Sampler sampler,int x,int z) { return climate==sampler && originX==x && originZ==z; }
    Point at(int x,int z) { return route(raw(x,z),x,z); }
    private Point raw(int x,int z) {
        int a=Math.min(3,x/4),b=Math.min(3,z/4),i=a+5*b;
        double u=(x-4*a)*.25,v=(z-4*b)*.25;
        return nodes[i].mix(nodes[i+1],u).mix(nodes[i+5].mix(nodes[i+6],u),v);
    }
    static Point single(Climate.Sampler sampler,int x,int z) {
        int a=x & ~3,b=z & ~3;
        double u=(x-a)*.25,v=(z-b)*.25;
        Point top=Point.sample(sampler,a,b);
        if(u!=0) top=top.mix(Point.sample(sampler,a+4,b),u);
        if(v==0) return top;
        Point bottom=Point.sample(sampler,a,b+4);
        if(u!=0) bottom=bottom.mix(Point.sample(sampler,a+4,b+4),u);
        return top.mix(bottom,v);
    }
    static double ramp(double a,double b,double t) {
        double v=Math.clamp((t-a)/(b-a),0,1);
        return v*v*(3-2*v);
    }

    // Isolines of an existing continuous field keep the belts aligned across chunk borders.
    static double oceanRidge(Point p) {
        return ramp(.48,.68,-p.coast)*(1-ramp(.012,.105,Math.abs(p.erosion)));
    }
    // Layout 26. Blend only the extra relief, never the original terrain.
    // Do this before inlets and special sites so navigation cuts keep their depth.
    static Shape transition(Point p,Shape s,int ground,int sea) {
        if(s.kind==Kind.RIDGE && ground<sea+44) {
            int lift=(int)Math.round((s.floor-ground)*ramp(4,44,ground-sea));
            return new Shape(Kind.RIDGE,ground+lift,ground+lift,s.form);
        }
        int depth=sea-ground;
        if(s.kind!=Kind.SEA || depth>=16 || s.floor>=ground || p.coast<=-.42 || p.erosion<=-.35) return s;
        // Fade into cliff coasts and the open ocean, retain the deepest original channels.
        double ease=ramp(-.42,-.36,p.coast)*ramp(-.35,-.15,p.erosion)*ramp(16,1,depth);
        int bed=s.floor+(int)Math.round((ground-s.floor)*ease);
        return bed==s.floor?s:new Shape(Kind.SEA,bed,sea,s.form);
    }

    static double fault(Point p) {
        return (1-ramp(.008,.065,Math.abs(p.erosion+.48)))*ramp(.04,.24,p.coast);
    }
    static Shape shape(Point p,int ground,int sea) {
        return shape(p,ground,sea,false);
    }
    static Shape shape(Point p,int ground,int sea,boolean modern) {
        return shape(p,ground,sea,modern,false);
    }
    static Shape shape(Point p,int ground,int sea,boolean modern,boolean relief) {
        return shape(p,ground,sea,modern,relief,false);
    }
    static Shape shape(Point p,int ground,int sea,boolean modern,boolean relief,boolean smooth) {
        double c=p.coast,e=p.erosion,w=Math.abs(p.valley);
        if(c<-.22 && ground<sea) {
            double deep=ramp(.22,.76,-c);
            int floor=Math.min(ground,sea-4-(int)Math.round(deep*(72+26*ramp(-.55,.65,e))));
            if(modern) floor=Math.min(ground,floor+(int)Math.round(17*oceanRidge(p)));
            return new Shape(Kind.SEA,Math.max(-48,floor),sea);
        }
        if(c>(modern?-.22:-.10) && w<.20) {
            Shape river=channel(c,e,w,ground,sea,relief,smooth);
            if(river!=null && modern && c<=-.10 && river.kind()==Kind.BANK) {
                // Blend the end of the delta back to the original beach.
                int y=(int)Math.round(ground+(river.floor()-ground)*ramp(-.22,-.10,c));
                return new Shape(Kind.BANK,y,Math.max(sea,y));
            }
            if(river!=null) return river;
        }
        if(c>.02 && e<-.14 && w>.32 && ground>sea+4) {
            double crest=ramp(.02,.34,c)*ramp(.14,.68,-e)
                    *(1-ramp(.02,.34,Math.abs(w-.67)));
            double slip=modern?8*fault(p)*ramp(-.49,-.47,e):0;
            int lift=(int)Math.round(crest*(55-slip));
            if(lift>0 && ground<296) {
                int top=Math.min(296,ground+lift);
                return new Shape(Kind.RIDGE,top,top);
            }
        }
        return new Shape(Kind.BASE,ground,ground);
    }
    private static Shape channel(double c,double e,double w,int ground,int sea,boolean relief,boolean smooth) {
        double lake=ramp(.30,.61,e)*ramp(.05,.27,c);
        double gorge=ramp(.18,.56,-e)*ramp(.05,.30,c);
        double width=.023+.079*lake-.009*gorge;
        double edge=w-width;
        if(edge>.085) return null;
        // A connected lake core has a single stage. Blend the tributaries into it.
        double rise=34*ramp(.01,.82,c);
        // Terrace a continuous height field. Keep the legacy sill in its own transition band.
        // No dependence on lateral distance: both banks and every tributary use the same stage.
        if(!smooth && relief && e<-.08 && rise>=1 && (rise<12 || rise>=16)) {
            double strength=ramp(.08,.32,-e);
            double ledge=rise>=4?ramp(.29,.47,-e):0;
            double steps=2*Math.round(rise/2);
            steps+=(4*Math.round(rise/4)-steps)*ledge;
            rise+=(steps-rise)*strength;
        }
        int level=sea+(int)Math.round(rise+(12-rise)*ramp(.05,.55,lake));
        // A resistant sill creates a discrete change of stage in deeply incised valleys.
        if(smooth && gorge>0) {
            // A continuous longitudinal grade through the old five-block
            // sill. Round once so two independent steps cannot coincide.
            level=sea+(int)Math.round(rise+5*gorge*ramp(.30,.48,c));
        } else if(c>=.38) level+=(int)Math.round(5*gorge);
        if(edge<0) {
            int depth=1+(int)Math.round((2+5*lake)*ramp(0,width*.70,-edge));
            Kind k=lake>.55?Kind.LAKE:gorge>.55?Kind.GORGE:Kind.RIVER;
            if(relief && k==Kind.LAKE) {
                // Keep the littoral shelf intact. Deepen the basin only beyond the existing shallows.
                double inner=ramp(.30,.78,-edge/width);
                depth+=(int)Math.round(6*ramp(.55,.95,lake)*inner);
            }
            return new Shape(k,level-depth,level);
        }
        double bank=level+1+gorge*18*ramp(.003,.045,edge)+4*ramp(0,.06,edge);
        int y=(int)Math.round(bank+(ground-bank)*ramp(.018,.085,edge));
        return new Shape(Kind.BANK,y,Math.max(sea,y));
    }
}
