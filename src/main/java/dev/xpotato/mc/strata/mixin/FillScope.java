package dev.xpotato.mc.strata.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.xpotato.mc.strata.*;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(NoiseBasedChunkGenerator.class)
abstract class FillScope {
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="doFill",
            at=@org.spongepowered.asm.mixin.injection.At(value="INVOKE",
            target="Lnet/minecraft/world/level/chunk/ChunkAccess;getOrCreateNoiseChunk(Ljava/util/function/Function;)Lnet/minecraft/world/level/levelgen/NoiseChunk;"))
    private NoiseChunk strata$reference(NoiseChunk noise){
        if(NoisePairs.active() && !((CellGrid.Target)noise).strata$reuseBuffers())NoisePairs.active(false);
        return noise;
    }

    @WrapMethod(method="doFill")
    private ChunkAccess strata$fill(Blender blender,StructureManager structures,RandomState state,
                                      ChunkAccess chunk,int start,int count,Operation<ChunkAccess> original){
        boolean before=NoisePairs.active();
        boolean use=NoisePairs.ENABLED && HeightBands.enabled(this);
        NoisePairs.active(use);
        try{return original.call(blender,structures,state,chunk,start,count);}
        finally{NoisePairs.active(before);}
    }
}
