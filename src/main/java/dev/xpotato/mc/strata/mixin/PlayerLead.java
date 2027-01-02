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
abstract class PlayerLead implements FlightTracker {
    @Shadow @Final private ChunkTaskPriorityQueueSorter ticketThrottler;
    @Shadow @Final private Long2ObjectMap<ObjectSet<ServerPlayer>> playersPerChunk;
    @Unique private static final boolean STRATA_LEAD=!Boolean.getBoolean("strata.noLead");
    @Unique private static final boolean STRATA_GROUP=!Boolean.getBoolean("strata.noGroup");
    @Unique private FlightPath strata$path;
    @Unique private FlightBias.Motion strata$motion;
    @Unique private FlightBias.Heading strata$sent;

    @Inject(method="addPlayer",at=@At("TAIL"))
    private void strata$move(SectionPos pos,ServerPlayer player,CallbackInfo ci){
        strata$track(player);
    }

    public void strata$track(ServerPlayer player){
        if(!STRATA_LEAD || player==null)return;
        var players=playersPerChunk.size()==1?playersPerChunk.get(player.chunkPosition().toLong()):null;
        FlightBias.Heading next=null;
        if(players!=null && players.size()==1 && players.contains(player)
                && HeightBands.enabled(player.serverLevel().getChunkSource().getGenerator())){
            if(strata$motion==null)strata$motion=new FlightBias.Motion();
            next=strata$motion.update(player.getId(),player.getX(),player.getZ(),System.nanoTime());
        }else strata$motion=null;
        if(next==strata$sent)return;
        var manager=(DistanceManager)(Object)this;
        if(strata$path==null)strata$path=new FlightPath();
        strata$path.update(manager,next,Math.min(player.requestedViewDistance(),
                player.serverLevel().getServer().getPlayerList().getViewDistance()));
        strata$sent=next;
        for(var queue:((SorterAccess)ticketThrottler).strata$queues().values())
            ((FlightBias)queue).strata$heading(next);
        if(STRATA_GROUP){
            var map=player.serverLevel().getChunkSource().chunkMap;
            var sorter=((GenerationAccess)map).strata$generationSorter();
            for(var entry:((SorterAccess)sorter).strata$queues().entrySet()){
                if(entry.getKey() instanceof net.minecraft.util.thread.ProcessorHandle<?> handle
                        && "worldgen".equals(handle.name()))
                    ((FlightBias)entry.getValue()).strata$heading(next);
            }
        }
    }
}
