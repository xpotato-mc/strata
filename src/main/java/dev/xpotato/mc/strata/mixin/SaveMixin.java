package dev.xpotato.mc.strata.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.serialization.*;
import net.minecraft.nbt.*;
import java.util.IdentityHashMap;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(ChunkSerializer.class)
abstract class SaveMixin {
 // Only the NBT encoder sees these per-thread palettes. Never publish to a live chunk.
 @Unique private static final ThreadLocal<PalettedContainer<BlockState>> strataHeight$air=ThreadLocal.withInitial(
   ()->new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,Blocks.AIR.defaultBlockState(),PalettedContainer.Strategy.SECTION_STATES));
 @Unique private static final ThreadLocal<PalettedContainer<BlockState>> strataHeight$stone=ThreadLocal.withInitial(
   ()->new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,Blocks.DEEPSLATE.defaultBlockState(),PalettedContainer.Strategy.SECTION_STATES));
 @Redirect(method="write",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/chunk/LevelChunkSection;getStates()Lnet/minecraft/world/level/chunk/PalettedContainer;"),require=1)
 private static PalettedContainer<BlockState> strataHeight$readOnly(LevelChunkSection s){
  var block=dev.xpotato.mc.strata.HeightBands.pristine(s);
  if(block==null)return s.getStates();
  if(block==Blocks.AIR.defaultBlockState())return strataHeight$air.get();
  if(block==Blocks.DEEPSLATE.defaultBlockState())return strataHeight$stone.get();
  return new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,block,PalettedContainer.Strategy.SECTION_STATES);
 }
 // Cache for this single chunk write only. Never share a mutable NBT subtree
 // between sections or keep a reference across a registry/world transition.
 @WrapOperation(method="write",
   slice=@Slice(from=@At(value="FIELD",target="Lnet/minecraft/world/level/chunk/storage/ChunkSerializer;BLOCK_STATE_CODEC:Lcom/mojang/serialization/Codec;")),
   at=@At(value="INVOKE",target="Lcom/mojang/serialization/Codec;encodeStart(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"),
   require=2,allow=2)
 private static DataResult<?> strataHeight$encode(Codec<?> codec,DynamicOps<?> ops,Object value,
    Operation<DataResult<?>> next,@com.llamalad7.mixinextras.sugar.Local(argsOnly=true) ChunkAccess chunk,@Share("heightlabEncoded") LocalRef<IdentityHashMap<Object,CompoundTag>> ref){
  if(chunk.getMinBuildHeight()!=-1024 || chunk.getMaxBuildHeight()!=1024 || !(value instanceof PalettedContainerRO<?>))return next.call(codec,ops,value);
  if(!dev.xpotato.mc.strata.HeightBands.reusableBiome(value) && value!=strataHeight$air.get() && value!=strataHeight$stone.get())
   return next.call(codec,ops,value);
  var cache=ref.get();
  if(cache==null){cache=new IdentityHashMap<>(5);ref.set(cache);}
  var packed=cache.get(value);
  if(packed!=null)return DataResult.success(packed.copy());
  var result=next.call(codec,ops,value);
  if(result.result().orElse(null) instanceof CompoundTag tag)cache.put(value,tag.copy());
  return result;
 }
}
