package dev.xpotato.mc.strata;

import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;

final class AtlasClimate {
    static WaterAtlas.Climate[] sample(Climate.Sampler sampler,int w) {
        var input=new WaterAtlas.Climate[w*w];
        for(int i=0;i<input.length;i++) {
            if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            var c=new DensityFunction.SinglePointContext((i%w-w/2)*64,64,(i/w-w/2)*64);
            input[i]=new WaterAtlas.Climate(sampler.continentalness().compute(c),sampler.erosion().compute(c),
                    (int)Math.clamp(10+12*sampler.humidity().compute(c),1,24));
        }
        return input;
    }
}
