package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.*;
import net.minecraft.world.level.levelgen.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoiseBasedChunkGenerator.class)
abstract class DrySetup {
    @Inject(method="createNoiseChunk",at=@At("RETURN"))
    private void strata$mark(CallbackInfoReturnable<NoiseChunk> cir){
        if(HeightBands.enabled(this) && !Boolean.getBoolean("strata.noGrid"))((CellGrid.Target)cir.getReturnValue()).strata$enableGrid();
        if(HeightBands.enabled(this) && !Boolean.getBoolean("strata.noDryCells")
                && cir.getReturnValue().aquifer() instanceof DryBand band)band.strata$enableDryBand();
    }
}
