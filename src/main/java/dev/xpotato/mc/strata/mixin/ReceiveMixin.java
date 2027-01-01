package dev.xpotato.mc.strata.mixin;
import dev.xpotato.mc.strata.HeightBands;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.level.chunk.*;
import net.minecraft.network.FriendlyByteBuf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(LevelChunk.class)
abstract class ReceiveMixin {
 @WrapOperation(method="replaceWithPacketData",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/chunk/LevelChunkSection;read(Lnet/minecraft/network/FriendlyByteBuf;)V"),require=1)
 private void strataHeight$receive(LevelChunkSection s,FriendlyByteBuf b,Operation<Void> next,@Share("labReader") LocalRef<HeightBands.Decode> ref){
  LevelChunk c=(LevelChunk)(Object)this;
  var d=ref.get();
  if(d==null){
   d=new HeightBands.Decode();d.client=true;ref.set(d);
   d.allowed=c.getLevel().isClientSide && HeightBands.target(c.getLevel()) && !Boolean.getBoolean("strata.height.noClient");
  }
  int i=d.index++;
  if(!d.allowed||!HeightBands.band(i)||c.getSections()[i]!=s || (s.getClass()!=LevelChunkSection.class&&!HeightBands.canRepeat(s))){
   d.previous=null;next.call(s,b);return;
  }
  int p=b.readerIndex();
  if(HeightBands.Decode.PACKET&&d.previous!=null&&d.len>0&&d.len<=1024&&b.readableBytes()>=d.len
     &&io.netty.buffer.ByteBufUtil.equals(b,d.pos,b,p,d.len)){
   c.getSections()[i]=HeightBands.duplicate(d.previous);
   b.skipBytes(d.len);return;
  }
  next.call(s,b);
  var replacement=HeightBands.receive(s,d);
  c.getSections()[i]=replacement;
  d.previous=HeightBands.canRepeat(replacement)?replacement:null;
  d.pos=p;d.len=b.readerIndex()-p;
 }
}
