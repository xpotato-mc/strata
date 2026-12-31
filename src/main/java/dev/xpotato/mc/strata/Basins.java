package dev.xpotato.mc.strata;

import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.*;

/** Rebuild only this generator's density graph. Never mutate the shared vanilla settings. */
final class Basins {
    static Holder<NoiseGeneratorSettings> expand(Holder<NoiseGeneratorSettings> base,int layout) {
        var s=base.value();
        var router=s.noiseRouter().mapAll(new DensityFunction.Visitor() {
            @Override public DensityFunction apply(DensityFunction f) {
                // Keep the landmass scale. Shorten climate zones independently of relief.
                if(layout>=38 && f instanceof DensityFunctions.ShiftedNoise n &&
                        (n.noise().noiseData().is(Noises.TEMPERATURE_LARGE) || n.noise().noiseData().is(Noises.VEGETATION_LARGE)))
                    return DensityFunctions.shiftedNoise2d(n.shiftX(),n.shiftZ(),n.xzScale()*4,n.noise().noiseData());
                if(f instanceof DensityFunctions.ShiftedNoise n &&
                        n.noise().noiseData().is(Noises.CONTINENTALNESS_LARGE)) {
                    // A low-frequency backbone with a smaller contribution from local peninsulas.
                    var broad=DensityFunctions.shiftedNoise2d(n.shiftX(),n.shiftZ(),
                            n.xzScale()*.54,n.noise().noiseData());
                    if(layout>=3) {
                        // Only the negative lobe of the broad field can move a coastline.
                        var basin=DensityFunctions.min(broad,DensityFunctions.constant(0));
                        var expanded=DensityFunctions.add(DensityFunctions.constant(-.065),
                                DensityFunctions.add(n,DensityFunctions.mul(basin,DensityFunctions.constant(.72))));
                        if(layout<34) return expanded;
                        // Deepening an ocean must not turn it into mushroom fields.
                        // Retain the original noise at the far end of the biome scale.
                        var deep=DensityFunctions.add(DensityFunctions.constant(-.72),
                                DensityFunctions.mul(expanded,DensityFunctions.constant(.1)));
                        return DensityFunctions.min(n,DensityFunctions.max(expanded,deep.clamp(-.99,1)));
                    }
                    return DensityFunctions.add(DensityFunctions.constant(-.085),
                            DensityFunctions.add(DensityFunctions.mul(broad,DensityFunctions.constant(.88)),
                                    DensityFunctions.mul(n,DensityFunctions.constant(.24))));
                }
                return f;
            }
        });
        if(layout>=35) {
            // Above the cave belt, favour a single height crossing. Keep small
            // variations in the original rock face without lifting a detached roof.
            var inland=DensityFunctions.add(router.continents(),DensityFunctions.constant(.16));
            var strength=DensityFunctions.mul(DensityFunctions.yClampedGradient(49,84,0,1),
                    DensityFunctions.mul(inland,DensityFunctions.constant(6.25)).clamp(0,1));
            var ground=DensityFunctions.add(router.depth(),DensityFunctions.mul(
                    router.finalDensity().clamp(-.32,.32),DensityFunctions.constant(.11)));
            var density=DensityFunctions.lerp(strength,router.finalDensity(),ground);
            router=new NoiseRouter(router.barrierNoise(),router.fluidLevelFloodednessNoise(),
                    router.fluidLevelSpreadNoise(),router.lavaNoise(),router.temperature(),router.vegetation(),
                    router.continents(),router.erosion(),router.depth(),router.ridges(),
                    router.initialDensityWithoutJaggedness(),density,router.veinToggle(),router.veinRidged(),router.veinGap());
        }
        var original=s.noiseSettings();
        var size=layout>=37?NoiseSettings.create(-96,416,original.noiseSizeHorizontal(),original.noiseSizeVertical()):original;
        return Holder.direct(new NoiseGeneratorSettings(size,s.defaultBlock(),s.defaultFluid(),
                router,s.surfaceRule(),s.spawnTarget(),s.seaLevel(),s.disableMobGeneration(),
                s.aquifersEnabled(),s.oreVeinsEnabled(),s.useLegacyRandomSource()));
    }
}
