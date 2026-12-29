package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.SpawnSettings;
import net.minecraft.world.entity.MobCategory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MobCategory.class)
abstract class MobCategoryMixin {
    @Shadow @Final private String name;

    // Both NaturalSpawner and LocalMobCapCalculator use this getter. Leave foreign caps untouched.
    @Inject(method="getMaxInstancesPerChunk",at=@At("HEAD"),cancellable=true)
    private void strata$cap(CallbackInfoReturnable<Integer> result) {
        if(name.startsWith("strata:")) {
            int cap=SpawnSettings.configuredCap(name);
            if(cap>=0) result.setReturnValue(cap);
        }
    }
}
