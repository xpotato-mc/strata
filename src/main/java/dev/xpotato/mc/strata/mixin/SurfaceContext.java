package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.SurfacePass;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SurfaceRules.Context.class)
abstract class SurfaceContext {
    @Shadow @Final private Function<BlockPos,Holder<Biome>> biomeGetter;
    @Shadow long lastUpdateY;
    @Shadow int blockY,waterHeight,stoneDepthBelow,stoneDepthAbove;
    @Shadow Supplier<Holder<Biome>> biome;
    @Unique private SurfacePass.Lookup strata$lookup;

    @Inject(method="<init>",at=@At("RETURN"))
    private void strata$init(CallbackInfo ci){
        if(SurfacePass.active())strata$lookup=new SurfacePass.Lookup(biomeGetter);
    }

    @Inject(method="updateY",at=@At("HEAD"),cancellable=true)
    private void strata$update(int above,int below,int water,int x,int y,int z,CallbackInfo ci){
        if(strata$lookup==null)return;
        lastUpdateY++;
        strata$lookup.move(x,y,z);
        biome=strata$lookup;
        blockY=y;
        waterHeight=water;
        stoneDepthBelow=below;
        stoneDepthAbove=above;
        ci.cancel();
    }
}
