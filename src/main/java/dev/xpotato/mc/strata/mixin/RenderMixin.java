package dev.xpotato.mc.strata.mixin;
import java.util.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;

import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(RenderSection.class)
abstract class RenderMixin {
 @Unique private boolean strataHeight$lazy;
 @Shadow @Final private Map<RenderType,VertexBuffer> buffers;
 @Redirect(method="<init>",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/RenderType;chunkBufferLayers()Ljava/util/List;"),require=1)
 private List<RenderType> strataHeight$layers(){
  var w=Minecraft.getInstance().level;
  if(w!=null && dev.xpotato.mc.strata.HeightBands.target(w)
     && !ModList.get().isLoaded("sodium") && !ModList.get().isLoaded("embeddium")
     && !ModList.get().isLoaded("iris")){strataHeight$lazy=true;return List.of();}
  return RenderType.chunkBufferLayers();
 }
 // Publish the complete map on the render thread before dispatching a mesh job.
 @Inject(method="createCompileTask",at=@At("HEAD"))
 private void strataHeight$prepare(CallbackInfoReturnable<?> ci){
  if(strataHeight$lazy && buffers.isEmpty()){
   RenderSystem.assertOnRenderThread();
   for(var layer:RenderType.chunkBufferLayers())buffers.put(layer,new VertexBuffer(VertexBuffer.Usage.STATIC));
  }
 }
}
