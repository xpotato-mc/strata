package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.Sample;

/** Plan the land and the water table on a shared terrain lattice. Input arrays
 * are row-major samples on a 64-block lattice. No noise column heights. */
final class WaterAtlas {
    record Climate(double continent,double erosion,int rain,int elevation,boolean tall) {
        Climate(double continent,double erosion,int rain,int elevation){this(continent,erosion,rain,elevation,false);}
        Climate(double continent,double erosion,int rain){this(continent,erosion,rain,Integer.MIN_VALUE);}
        boolean hasTerrain(){return elevation!=Integer.MIN_VALUE;}
    }
    enum Basin { LAND, OCEAN, LAKE }
    record Plan(int width,int sea,Sample[] grid,Basin[] basins,ValleyNetwork.Result network,
                ContinentalRelief surface,int lakes) {}
    private static double ramp(double x) {
        x=Math.clamp(x,0,1);return x*x*(3-2*x);
    }
    static int[] heights(int w,int sea,Climate[] climate) {
        if(w<5 || w%2!=1 || w*w!=climate.length) throw new IllegalArgumentException("atlas size");
        int n=climate.length;
        int[] height=new int[n];
        for(int i=0;i<n;i++) {
            int x=i%w,z=i/w;
            double coast=0,erosion=0,elevation=0;
            for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
                var a=climate[Math.clamp(x+dx,0,w-1)+w*Math.clamp(z+dz,0,w-1)];
                double weight=(dx==0?2:1)*(dz==0?2:1)/16.0;
                elevation+=a.elevation*weight;coast+=a.continent*weight;erosion+=a.erosion*weight;
            }
            double c=coast*.75+climate[i].continent*.25+.20;
            double ridge=ramp((.24-erosion)/.8)*ramp(c/.52);
            double land=30*c+86*ridge;
            double shelf=52*c-77*ramp((-c-.12)/.55);
            double relative=c>=0?land:shelf;
            if(climate[i].hasTerrain()) {
                // Preserve marine cores and exclude old inland valleys from the sea.
                double nativeY=.68*elevation+.32*climate[i].elevation;
                double weight=.70*ramp((c+.16)/.32);
                relative+=weight*(nativeY-sea-relative);
                if(c>.08)relative=Math.max(1,relative);
            }
            height[i]=sea+(int)Math.round(Math.clamp(relative,-110,climate[i].tall?640:160));
        }
        return height;
    }
    static Plan create(int w,int sea,Climate[] climate) {
        return create(w,sea,climate,null);
    }
    static Plan create(int w,int sea,Climate[] climate,Highlands.Gates gates) {
        int[] height=heights(w,sea,climate);
        int n=height.length;
        // Only connected components with a deep marine core
        // supply the ocean forest. Closed inland depressions own their water.
        Basin[] basins=new Basin[n];int lakes=0;
        for(int i=0;i<n;i++) {
            if(height[i]>=sea) {basins[i]=Basin.LAND;continue;}
            if(basins[i]!=null) continue;
            var cluster=new ArrayList<Integer>();
            cluster.add(i);basins[i]=Basin.LAKE;
            boolean marine=false;
            for(int t=0;t<cluster.size();t++) {
                int j=cluster.get(t);
                int deep=0;
                for(int k:new int[]{j-1,j+1,j-w,j+w}) {
                    if(k<0 || k>=n || Math.abs(k%w-j%w)>1 || height[k]>=sea) continue;
                    if(height[k]<=sea-8) deep++;
                    if(basins[k]==null) {cluster.add(k);basins[k]=Basin.LAKE;}
                }
                marine|=height[j]<=sea-12 && deep>=2;
            }
            if(marine) for(int j:cluster) basins[j]=Basin.OCEAN;
            else lakes++;
        }
        Sample[] grid=new Sample[n];
        for(int i=0;i<n;i++) grid[i]=new Sample(height[i],climate[i].rain,basins[i]!=Basin.LAND,basins[i]==Basin.OCEAN);
        var graph=new ValleyNetwork(w,sea,grid).solve(4,512,gates);
        if(graph.marine()!=Arrays.stream(basins).filter(b->b==Basin.OCEAN).count()) throw new IllegalStateException("marine mask");
        return new Plan(w,sea,grid,basins,graph,new ContinentalRelief(w,grid,graph),lakes);
    }
}
