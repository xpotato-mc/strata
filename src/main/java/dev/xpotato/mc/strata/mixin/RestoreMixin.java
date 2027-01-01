package dev.xpotato.mc.strata.mixin;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkSerializer.class)
abstract class RestoreMixin {
 @Inject(method="read",at=@At("RETURN"),require=1)
 private static void strataHeight$restore(CallbackInfoReturnable<ProtoChunk> info){
  if(info.getReturnValue() instanceof ImposterProtoChunk p){
   LevelChunk c=p.getWrapped();
   if(c.getLevel() instanceof net.minecraft.server.level.ServerLevel w
      && dev.xpotato.mc.strata.HeightBands.enabled(w.getChunkSource().getGenerator()))dev.xpotato.mc.strata.HeightBands.compact(c);
  }
 }
}
