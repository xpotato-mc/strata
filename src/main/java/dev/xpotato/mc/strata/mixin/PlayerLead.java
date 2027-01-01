package dev.xpotato.mc.strata.mixin;
import dev.xpotato.mc.strata.*;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DistanceManager.class)
abstract class PlayerLead {
    @Shadow @Final private ChunkTaskPriorityQueueSorter ticketThrottler;
    @Shadow @Final private Long2ObjectMap<ObjectSet<ServerPlayer>> playersPerChunk;
    @Unique private int strata$x,strata$z,strata$id;
    @Unique private static final boolean STRATA_LEAD=!Boolean.getBoolean("strata.noLead");
    @Unique private long strata$last;
    @Inject(method="addPlayer",at=@At("TAIL"))
    private void strata$move(SectionPos pos,ServerPlayer player,CallbackInfo ci){
        if(!STRATA_LEAD || player==null ||
                !HeightBands.enabled(player.serverLevel().getChunkSource().getGenerator()))return;
        long now=System.nanoTime();
        boolean one=playersPerChunk.size()==1 && playersPerChunk.get(pos.chunk().toLong()).size()==1;
        int dx=pos.x()-strata$x,dz=pos.z()-strata$z;
        boolean same=strata$id==player.getId();
        if(one && same && dx==0 && dz==0 && strata$last!=0)return;
        boolean valid=one && same && strata$last!=0 && now-strata$last<850_000_000L
                && Math.max(Math.abs(dx),Math.abs(dz))==1;
        var h=valid?new FlightBias.Heading(pos.x(),pos.z(),dx,dz,now):null;
        for(var queue:((SorterAccess)ticketThrottler).strata$queues().values())
            ((FlightBias)queue).strata$heading(h);
        strata$id=player.getId();strata$x=pos.x();strata$z=pos.z();strata$last=one?now:0;
    }
}
