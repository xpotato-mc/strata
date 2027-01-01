package dev.xpotato.mc.strata;

import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;

final class AtlasClimate {
    static WaterAtlas.Climate[] sample(Climate.Sampler sampler,int w) {
        return sample(sampler,0,0,w);
    }
    static WaterAtlas.Climate[] sample(Climate.Sampler sampler,int x,int z,int w) {
        return sample(sampler,x,z,w,null);
    }
    private static WaterAtlas.Climate[] sample(Climate.Sampler sampler,int x,int z,int w,Integer sea) {
        var input=new WaterAtlas.Climate[w*w];
        for(int i=0;i<input.length;i++) {
            if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            var c=new DensityFunction.SinglePointContext(x+(i%w-w/2)*64,64,z+(i/w-w/2)*64);
            double coast=sampler.continentalness().compute(c),erosion=sampler.erosion().compute(c);
            int rain=(int)Math.clamp(10+12*sampler.humidity().compute(c),1,24);
            if(sea==null)input[i]=new WaterAtlas.Climate(coast,erosion,rain);
            else {
                // Project the large_biomes density offset before caves or carving.
                int ground=(int)Math.round(64+128*sampler.depth().compute(c));
                int y=Watershed.relief(new Landform.Point(coast,erosion,0),c.blockX(),c.blockZ(),ground,sea,sampler);
                input[i]=new WaterAtlas.Climate(coast,erosion,rain,y);
            }
        }
        return input;
    }

    /** Bound retained samples per world. Noise is a pure function of position.
     * Cache only climate, never mutable chunks or a window-dependent result. */
    static RegionalAtlas.ClimateSource cached(Climate.Sampler sampler) {
        return cached(sampler,null);
    }
    static RegionalAtlas.ClimateSource cached(Climate.Sampler sampler,Integer sea) {
        return cached(sampler,sea,null);
    }
    static RegionalAtlas.ClimateSource cached(Climate.Sampler sampler,Integer sea,TallRelief relief) {
        return new RegionalAtlas.ClimateSource() {
            private static final int N=32;
            private final java.util.Map<Long,WaterAtlas.Climate[]> pages=
                    new java.util.LinkedHashMap<>(1024,.75f,true) {
                protected boolean removeEldestEntry(java.util.Map.Entry<Long,WaterAtlas.Climate[]> e) {
                    return size()>768;
                }
            };
            public synchronized WaterAtlas.Climate[] sample(int x,int z,int w) {
                if(x%64!=0 || z%64!=0) throw new IllegalArgumentException("off lattice");
                int left=x/64-w/2,top=z/64-w/2;
                var out=new WaterAtlas.Climate[w*w];
                for(int dz=0;dz<w;) {
                    int pz=Math.floorDiv(top+dz,N),iz=Math.floorMod(top+dz,N);
                    int rows=Math.min(N-iz,w-dz);
                    for(int dx=0;dx<w;) {
                        if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
                        int px=Math.floorDiv(left+dx,N),ix=Math.floorMod(left+dx,N);
                        int cols=Math.min(N-ix,w-dx);
                        long key=((long)px<<32)|(pz&0xffffffffL);
                        var page=pages.computeIfAbsent(key,k->{
                            var a=AtlasClimate.sample(sampler,(px*N+N/2)*64,(pz*N+N/2)*64,N,sea);
                            if(relief!=null)for(int j=0;j<a.length;j++){
                                var p=a[j];
                                double lift=relief.mountain((px*N+j%N)*64,(pz*N+j/N)*64,p.continent());
                                a[j]=new WaterAtlas.Climate(p.continent(),p.erosion(),p.rain(),
                                        p.elevation()+(int)Math.round(.84*lift),true);
                            }
                            return a;
                        });
                        for(int j=0;j<rows;j++)
                            System.arraycopy(page,(iz+j)*N+ix,out,(dz+j)*w+dx,cols);
                        dx+=cols;
                    }
                    dz+=rows;
                }
                return out;
            }
        };
    }
}
