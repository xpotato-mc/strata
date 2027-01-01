package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** A distance field for joining the regional channels to the original terrain.
 * Each core is 1024 blocks. Its halo includes the full support of the filter.
 * Rasterize the same absolute 8-block cells on either side of a tile seam. */
final class WaterFootprint {
    static final int RADIUS=704;
    private static final int STEP=8, N=2*RADIUS/STEP+1, LIMIT=16;
    private final int left,top;
    private final int[] dist=new int[N*N];

    private final boolean rounded;
    WaterFootprint(RegionalAtlas.Window w,AtlasBlocks blocks) {this(w,blocks,false);}
    WaterFootprint(RegionalAtlas.Window w,AtlasBlocks blocks,boolean rounded) {
        this.rounded=rounded;
        left=w.box().x()-RADIUS;
        top=w.box().z()-RADIUS;
        Arrays.fill(dist,LIMIT);
        var t=w.terrain();
        for(var set:List.of(t.positions(),t.rocks.keySet(),t.braid.bars.keySet(),
                t.floodplain.columns.keySet(),t.gravelFlat.columns.keySet(),t.bankRelief.columns.keySet(),
                blocks.banks.cover.keySet(),blocks.banks.faces.keySet()))for(var p:set)mark(p);
        for(var link:t.fans.links)for(var p:link.path())mark(p);
        // Keep the complete footprint of each inland lake. Do not replace
        // an entire ocean basin with the laboratory bathymetry.
        for(int j=0;j<N;j++)for(int i=0;i<N;i++) {
            int x=left+i*STEP,z=top+j*STEP;
            var b=LakeDistricts.lookup(w.districts(),x,z);
            if(b!=null && (b.kind()==LakeDistricts.Kind.CLOSED || b.kind()==LakeDistricts.Kind.OVERFLOW))
                dist[j*N+i]=0;
            for(var r:t.gorges)if(r.u(x,z)>=-248 && r.u(x,z)<=392 && Math.abs(r.v(x,z))<=264)
                dist[j*N+i]=0;
        }
        if(rounded){
            // Exact squared Euclidean distances, separable truncated disk.
            int[] rows=new int[dist.length];
            Arrays.fill(rows,LIMIT*LIMIT);
            for(int i=0;i<dist.length;i++)if(dist[i]==0)
                for(int k=Math.max(-LIMIT,-(i%N));k<=Math.min(LIMIT,N-1-i%N);k++)
                    rows[i+k]=Math.min(rows[i+k],k*k);
            for(int i=0;i<dist.length;i++){
                int best=rows[i];
                for(int k=1;k*k<best;k++){
                    if(i>=k*N)best=Math.min(best,rows[i-k*N]+k*k);
                    if(i+k*N<rows.length)best=Math.min(best,rows[i+k*N]+k*k);
                }
                dist[i]=(int)Math.round(Math.sqrt(best)*256);
            }
            return;
        }
        // Multi-source eight-neighbour transform bounded to the blend band.
        var queue=new int[N*N];
        int size=0;
        for(int i=0;i<dist.length;i++)if(dist[i]==0)queue[size++]=i;
        for(int k=0;k<size;k++) {
            int p=queue[k],d=dist[p]+1;
            if(d>=LIMIT)continue;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                int q=p+dx+N*dz;
                if(q<0 || q>=dist.length || Math.abs(q%N-p%N)>1 || dist[q]<=d)continue;
                dist[q]=d;queue[size++]=q;
            }
        }
    }
    private void mark(Pos p) {
        int x=(p.x()-left)>>3,z=(p.z()-top)>>3;
        if(x<0 || x>=N-1 || z<0 || z>=N-1)return;
        int i=z*N+x;
        dist[i]=dist[i+1]=dist[i+N]=dist[i+N+1]=0;
    }
    double nativeWeight(int x,int z) {
        int i=((z-top)>>3)*N+((x-left)>>3);
        double u=(x&7)/8.,v=(z&7)/8.;
        double d=(1-v)*((1-u)*dist[i]+u*dist[i+1])+v*((1-u)*dist[i+N]+u*dist[i+N+1]);
        if(rounded)d/=256.;
        double a=Math.clamp((d-1)/(LIMIT-1),0,1);
        // Break up square distance contours within the transition only.
        // The kernel and the untouched exterior retain their exact weights.
        if(a>0 && a<1) {
            double warp=.29*RiverNoise.sample(x,z,32,8537)+.11*RiverNoise.sample(x,z,12,8539);
            a+=warp*a*(1-a);
        }
        return a*a*(3-2*a);
    }
}
