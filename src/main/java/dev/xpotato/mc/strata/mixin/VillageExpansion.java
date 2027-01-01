package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.VillageTrial;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets="net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement$Placer")
abstract class VillageExpansion {
    @Shadow @Final private List<PoolElementStructurePiece> pieces;

    @Inject(method="tryPlacingChildren",at=@At("HEAD"),cancellable=true)
    private void strata$skipFailedTrial(CallbackInfo ci){
        if(VillageTrial.stop(pieces))ci.cancel();
    }
}
