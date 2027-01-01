package dev.xpotato.mc.strata;

import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;

final class AtlasClimate {
    // Only cold pages in a tall RandomState use these helpers. Never submit
    // chunk tasks or acquire the atlas lock from a worker.
    static final int HELPERS=Math.clamp(Integer.getInteger("strata.climateWorkers",
        Runtime.getRuntime().availableProcessors()/3),0,2);
    private static final java.util.concurrent.ExecutorService WORKERS=workers();
    private static java.util.concurrent.ExecutorService workers(){
        var pool=new java.util.concurrent.ThreadPoolExecutor(2,2,15,java.util.concurrent.TimeUnit.SECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(8),
            Thread.ofPlatform().daemon().name("Strata climate ",0).factory(),
            new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }
    static WaterAtlas.Climate[] sample(Climate.Sampler sampler,int w) {
        return sample(sampler,0,0,w);
    }
    static WaterAtlas.Climate[] sample(Climate.Sampler sampler,int x,int z,int w) {
        return sample(sampler,x,z,w,null);
    }
    private static WaterAtlas.Climate[] sample(Climate.Sampler sampler,int x,int z,int w,Integer sea) {
        var input=new WaterAtlas.Climate[w*w];
        fill(sampler,x,z,w,sea,input,0,input.length);
        return input;
    }
    private static void fill(Climate.Sampler sampler,int x,int z,int w,Integer sea,
                             WaterAtlas.Climate[] input,int from,int end){
        for(int i=from;i<end;i++) {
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
    }

    static WaterAtlas.Climate[] page(Climate.Sampler sampler,int x,int z,int w,Integer sea,boolean tall){
        if(!tall || HELPERS==0)return sample(sampler,x,z,w,sea);
        var result=new WaterAtlas.Climate[w*w];
        var jobs=new java.util.concurrent.CompletableFuture<?>[HELPERS];
        int split=result.length/(HELPERS+1);
        for(int i=0;i<HELPERS;i++){
            int start=split*i;
            jobs[i]=java.util.concurrent.CompletableFuture.runAsync(
                ()->fill(sampler,x,z,w,sea,result,start,start+split),WORKERS);
        }
        fill(sampler,x,z,w,sea,result,split*HELPERS,result.length);
        for(var job:jobs)job.join();
        return result;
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
            public boolean tall(){return relief!=null;}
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
                            var a=page(sampler,(px*N+N/2)*64,(pz*N+N/2)*64,N,sea,relief!=null);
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
