package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.RiverOverworld;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Biome.class)
abstract class RiverIceMixin {
    @Inject(method="shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
            at=@At("RETURN"),cancellable=true)
    private void strata$rapids(LevelReader level,BlockPos p,boolean edges,CallbackInfoReturnable<Boolean> result) {
        if(result.getReturnValueZ() && RiverOverworld.rapid(level,p)) result.setReturnValue(false);
    }
}
