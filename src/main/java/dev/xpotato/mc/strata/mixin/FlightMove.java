package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.FlightTracker;
import net.minecraft.server.level.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
abstract class FlightMove {
    @Shadow @Final private DistanceManager distanceManager;

    @Inject(method="move",at=@At("TAIL"))
    private void strata$sample(ServerPlayer player,CallbackInfo ci){
        ((FlightTracker)distanceManager).strata$track(player);
    }
}
