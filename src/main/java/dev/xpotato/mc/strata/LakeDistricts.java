package dev.xpotato.mc.strata;

import java.util.Map;
import static dev.xpotato.mc.strata.RegionalAtlas.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** V17 climate water bodies. Four-connected wet cells share one stage.
 * Survey-edge fragments are not closed lakes. Only the canonical owner
 * serves point queries, regardless of the requested render window. */
final class LakeDistricts {
    enum Kind { OCEAN, CLOSED, OVERFLOW, UNKNOWN }
    // Area in lattice cells. The outlet is the lowest sea-level saddle
    // touching marine water, not permission to excavate a new channel.
    record Body(Kind kind,Pos id,int stage,Pos outlet,int sill,int area) {}
    record Survey(LakeDistricts district,ValleyNetwork.Result graph) {}
    private final Body[] cells;
    private final Pos center;
    private final int w;
    private final Body ocean;
    private static final int MIN_SEA_SPAN=32; // 2 km connected water, plus a deep core

    static Survey survey(Pos center,int sea,WaterAtlas.Climate[] climate,Highlands.Gates gates) {
        int[] h=WaterAtlas.heights(WIDTH,sea,climate);
        var district=new LakeDistricts(center,WIDTH,sea,h);
        var grid=new DrainagePlan.Sample[h.length];
        for(int i=0;i<h.length;i++)
            grid[i]=new DrainagePlan.Sample(h[i],climate[i].rain(),h[i]<sea,district.cells[i]==district.ocean);
        return new Survey(district,new ValleyNetwork(WIDTH,sea,grid,climate[0].tall()).solve(4,512,gates,true,climate[0].hasTerrain()));
    }

    LakeDistricts(Pos center,int w,int sea,int[] h) {
        this.center=center;this.w=w;
        cells=new Body[h.length];
        ocean=new Body(Kind.OCEAN,null,sea,null,sea,0);
        var unknown=new Body(Kind.UNKNOWN,null,sea,null,sea,0);
        int[] q=new int[h.length],offset={-1,1,-w,w};
        for(int i=0;i<h.length;i++) {
            if(h[i]>=sea || cells[i]!=null)continue;
            q[0]=i;cells[i]=unknown;
            int size=1,minX=w,minZ=w,maxX=0,maxZ=0,sill=Integer.MAX_VALUE;
            boolean deep=false;
            for(int k=0;k<size;k++) {
                int j=q[k],x=j%w,z=j/w,neighbors=0;
                minX=Math.min(minX,x);maxX=Math.max(maxX,x);
                minZ=Math.min(minZ,z);maxZ=Math.max(maxZ,z);
                for(int delta:offset) {
                    int a=j+delta;
                    if(a<0 || a>=h.length || Math.abs(a%w-x)>1)continue;
                    if(h[a]>=sea) {sill=Math.min(sill,h[a]);continue;}
                    if(h[a]<=sea-8)neighbors++;
                    if(cells[a]==null) {q[size++]=a;cells[a]=unknown;}
                }
                deep|=h[j]<=sea-12 && neighbors>=2;
            }
            // The outermost climate ring has incomplete smoothing support.
            boolean edge=minX<=1 || minZ<=1 || maxX>=w-2 || maxZ>=w-2;
            boolean broad=Math.max(maxX-minX,maxZ-minZ)>=MIN_SEA_SPAN;
            Body body=deep && broad && edge ? ocean : edge ? unknown :
                    new Body(Kind.CLOSED,pos(i),sea,null,sill,size);
            for(int k=0;k<size;k++)cells[q[k]]=body;
        }
        // Evaluate saddles only after all marine components are known.
        // Equal-height ties go to the first absolute z,x in survey order.
        var spills=new java.util.IdentityHashMap<Body,Body>();
        for(int i=w+1;i<h.length-w-1;i++) {
            if(h[i]!=sea || i%w==0 || i%w==w-1)continue;
            boolean marine=false;
            for(int delta:offset)marine|=cells[i+delta]==ocean;
            if(!marine)continue;
            for(int delta:offset) {
                var b=cells[i+delta];
                if(b!=null && b.kind==Kind.CLOSED && !spills.containsKey(b))
                    spills.put(b,new Body(Kind.OVERFLOW,b.id,sea,pos(i),sea,b.area));
            }
        }
        if(!spills.isEmpty())for(int i=0;i<h.length;i++)
            if(cells[i]!=null)cells[i]=spills.getOrDefault(cells[i],cells[i]);
    }

    private Pos pos(int i) {
        return new Pos(center.x()+(i%w-w/2)*STEP,center.z()+(i/w-w/2)*STEP);
    }
    Body at(int x,int z) {
        return cells[(w/2+(z-center.z())/STEP)*w+w/2+(x-center.x())/STEP];
    }

    // A wet interpolated column can be nearer to a dry corner. Pick
    // the nearest wet lattice witness, with stable z,x tie breaking.
    static Body lookup(Map<Pos,LakeDistricts> districts,int x,int z) {
        Body result=null;
        int distance=Integer.MAX_VALUE;
        int x0=Math.floorDiv(x,STEP)*STEP,z0=Math.floorDiv(z,STEP)*STEP;
        for(int v=z0;v<=z0+STEP;v+=STEP) for(int u=x0;u<=x0+STEP;u+=STEP) {
            int d=(x-u)*(x-u)+(z-v)*(z-v);
            if(d>=distance)continue;
            var owner=new Pos(Math.floorDiv(u+TILE/2,TILE)*TILE,Math.floorDiv(v+TILE/2,TILE)*TILE);
            var district=districts.get(owner);
            if(district==null)continue;
            var b=district.at(u,v);
            if(b!=null) {result=b;distance=d;}
        }
        return result;
    }
}
