package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.RiverNavigation;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Boat.class)
abstract class BoatMixin {
    // Runs only on the simulation owner, between vanilla buoyancy and move().
    @Inject(method="floatBoat",at=@At("TAIL"))
    private void strata$surface(CallbackInfo ci) {
        RiverNavigation.resurface((Boat)(Object)this);
    }
}
