package dev.xpotato.mc.strata.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.*;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.serialization.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkSerializer.class)
abstract class RestoreMixin {
 // One read operation only. Cache the decoded prototype, never return it
 // directly on a hit. Only native palettes can be copied independently.
 @WrapOperation(method="read",at=@At(value="INVOKE",target="Lcom/mojang/serialization/Codec;parse(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"),require=2,allow=2)
 private static DataResult<?> strataHeight$decode(Codec<?> codec,DynamicOps<?> ops,Object obj,Operation<DataResult<?>> next,
     @Local(argsOnly=true) ServerLevel world,@Local(argsOnly=true) CompoundTag root,
     @Share("strataCache") LocalRef<java.util.IdentityHashMap<Object,java.util.Map.Entry<CompoundTag,PalettedContainer<?>>>> ref){
  if(world.getMinBuildHeight()!=-1024 || !(obj instanceof CompoundTag tag)
     || !dev.xpotato.mc.strata.HeightBands.target(world) || !"minecraft:full".equals(root.getString("Status"))
     || Boolean.getBoolean("strata.height.noDiskReuse"))return next.call(codec,ops,obj);
  var cache=ref.get();
  if(cache==null){cache=new java.util.IdentityHashMap<>(2);ref.set(cache);}
  var old=cache.get(codec);
  if(old!=null && tag.equals(old.getKey()))return DataResult.success(old.getValue().copy());
  var result=next.call(codec,ops,obj);
  if(result.result().orElse(null) instanceof PalettedContainer<?> palette && palette.getClass()==PalettedContainer.class)
      cache.put(codec,java.util.Map.entry(tag,palette));
  return result;
 }
 @Inject(method="read",at=@At("RETURN"),require=1)
 private static void strataHeight$restore(CallbackInfoReturnable<ProtoChunk> info){
  if(info.getReturnValue() instanceof ImposterProtoChunk p){
   LevelChunk c=p.getWrapped();
   if(c.getLevel() instanceof net.minecraft.server.level.ServerLevel w
      && dev.xpotato.mc.strata.HeightBands.enabled(w.getChunkSource().getGenerator()))dev.xpotato.mc.strata.HeightBands.compact(c);
  }
 }
}
