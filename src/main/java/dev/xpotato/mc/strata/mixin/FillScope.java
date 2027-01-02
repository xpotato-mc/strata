package dev.xpotato.mc.strata.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.xpotato.mc.strata.NoisePairs;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(RandomState.class)
abstract class FillScope {
    // Resolve the generator once, while constructing its noise graph.
    @WrapMethod(method="create(Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;Lnet/minecraft/core/HolderGetter;J)Lnet/minecraft/world/level/levelgen/RandomState;")
    private static RandomState strata$init(NoiseGeneratorSettings settings,
            HolderGetter<NormalNoise.NoiseParameters> registry,long seed,Operation<RandomState> original){
        boolean before=NoisePairs.active();
        NoisePairs.active(NoisePairs.ENABLED && NoisePairs.registered(settings));
        try{return original.call(settings,registry,seed);}
        finally{NoisePairs.active(before);}
    }
}
