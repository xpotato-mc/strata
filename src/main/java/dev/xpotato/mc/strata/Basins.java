package dev.xpotato.mc.strata;

import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.*;

/** Rebuild only this generator's density graph. Never mutate the shared vanilla settings. */
final class Basins {
    static Holder<NoiseGeneratorSettings> expand(Holder<NoiseGeneratorSettings> base,int layout) {
        var s=base.value();
        var router=s.noiseRouter().mapAll(new DensityFunction.Visitor() {
            @Override public DensityFunction apply(DensityFunction f) {
                if(f instanceof DensityFunctions.ShiftedNoise n &&
                        n.noise().noiseData().is(Noises.CONTINENTALNESS_LARGE)) {
                    // A low-frequency backbone with a smaller contribution from local peninsulas.
                    var broad=DensityFunctions.shiftedNoise2d(n.shiftX(),n.shiftZ(),
                            n.xzScale()*.54,n.noise().noiseData());
                    if(layout>=3) {
                        // Only the negative lobe of the broad field can move a coastline.
                        var basin=DensityFunctions.min(broad,DensityFunctions.constant(0));
                        return DensityFunctions.add(DensityFunctions.constant(-.065),
                                DensityFunctions.add(n,DensityFunctions.mul(basin,DensityFunctions.constant(.72))));
                    }
                    return DensityFunctions.add(DensityFunctions.constant(-.085),
                            DensityFunctions.add(DensityFunctions.mul(broad,DensityFunctions.constant(.88)),
                                    DensityFunctions.mul(n,DensityFunctions.constant(.24))));
                }
                return f;
            }
        });
        return Holder.direct(new NoiseGeneratorSettings(s.noiseSettings(),s.defaultBlock(),s.defaultFluid(),
                router,s.surfaceRule(),s.spawnTarget(),s.seaLevel(),s.disableMobGeneration(),
                s.aquifersEnabled(),s.oreVeinsEnabled(),s.useLegacyRandomSource()));
    }
}
