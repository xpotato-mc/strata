package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.CellGrid;
import dev.xpotato.mc.strata.CellScratch;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions.TwoArgumentSimpleFunction.Type;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets="net.minecraft.world.level.levelgen.DensityFunctions$Ap2")
abstract class DensitySum {
    @Shadow @Final private Type type;
    @Shadow @Final private DensityFunction argument1,argument2;

    @Inject(method="fillArray",at=@At("HEAD"),cancellable=true)
    private void strata$sum(double[] out,DensityFunction.ContextProvider provider,CallbackInfo ci){
        if(type!=Type.ADD || out.length!=128 || !(provider instanceof CellGrid.Target grid)
                || !grid.strata$reuseBuffers())return;
        argument1.fillArray(out,provider);
        CellScratch.add(out,argument2,provider);
        ci.cancel();
    }
}
