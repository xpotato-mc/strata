package dev.xpotato.mc.strata.mixin;
import net.minecraft.core.Registry;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(ChunkAccess.class)
abstract class ChunkMixin {
 @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final protected LevelHeightAccessor levelHeightAccessor;
 @ModifyArg(method="<init>",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/chunk/ChunkAccess;replaceMissingSections(Lnet/minecraft/core/Registry;[Lnet/minecraft/world/level/chunk/LevelChunkSection;)V"),index=1,require=1)
 private LevelChunkSection[] strataHeight$init(Registry<Biome> registry,LevelChunkSection[] entries){
  if(entries.length==128 && ((Object)this).getClass()==ProtoChunk.class){
   dev.xpotato.mc.strata.HeightBands.initialize(levelHeightAccessor,registry,entries);
  }
  return entries;
 }
}
