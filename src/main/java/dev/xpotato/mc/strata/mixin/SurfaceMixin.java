package dev.xpotato.mc.strata.mixin;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(SurfaceSystem.class)
abstract class SurfaceMixin {
 @ModifyExpressionValue(method="buildSurface",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/chunk/ChunkAccess;getMinBuildHeight()I"),require=1)
 private int strataHeight$floor(int original,@Local(argsOnly=true) ChunkAccess chunk){
  return dev.xpotato.mc.strata.HeightBands.surfaceFloor(original,chunk);
 }
}
