package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.SurfacePass;
import java.util.List;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="net.minecraft.world.level.levelgen.SurfaceRules$SequenceRuleSource")
abstract class SurfaceSequence {
    @Shadow @Final private List<SurfaceRules.RuleSource> sequence;
    @Inject(method="apply(Lnet/minecraft/world/level/levelgen/SurfaceRules$Context;)Lnet/minecraft/world/level/levelgen/SurfaceRules$SurfaceRule;",
            at=@At("HEAD"),cancellable=true)
    private void strata$compile(SurfaceRules.Context context,CallbackInfoReturnable<SurfaceRules.SurfaceRule> cir){
        if(sequence.size()>1 && SurfacePass.active())cir.setReturnValue(SurfacePass.compile(sequence,context));
    }
}
