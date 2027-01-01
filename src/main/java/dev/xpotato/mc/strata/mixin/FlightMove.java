package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.server.level.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
abstract class FlightMove implements VillageAhead {
    @Shadow @Final private DistanceManager distanceManager;

    @Shadow private CompletableFuture<ChunkResult<ChunkAccess>> getChunkFutureMainThread(
            int x,int z,ChunkStatus status,boolean create){throw new AssertionError();}
    @Unique private FlightBias.Heading strata$last;
    @Unique private Set<ChunkPos> strata$pending=Set.of();

    public void strata$warm(FlightBias.Heading h,int view){
        // Request only from an already installed holder, one movement sample
        // after ticking the ticket graph. Never join or force distance updates.
        for(var pos:strata$pending)
            getChunkFutureMainThread(pos.x,pos.z,ChunkStatus.STRUCTURE_STARTS,false);
        strata$pending=Set.of();
        var prev=strata$last;
        if(prev!=null && prev.x()==h.x() && prev.z()==h.z() &&
                prev.dx()==h.dx() && prev.dz()==h.dz() && h.time()-prev.time()<800_000_000L)return;
        strata$last=h;
        var state=((ServerChunkCache)(Object)this).getGeneratorState();
        for(var set:state.possibleStructureSets()){
            if(!set.is(BuiltinStructureSets.VILLAGES) ||
                    !(set.value().placement() instanceof RandomSpreadStructurePlacement grid))continue;
            strata$pending=VillageAhead.sites(grid,state.getLevelSeed(),h,view);
            for(var pos:strata$pending)
                distanceManager.addTicket(VillageAhead.START,pos,ChunkLevel.byStatus(ChunkStatus.STRUCTURE_STARTS),pos);
            break;
        }
    }

    @Inject(method="move",at=@At("TAIL"))
    private void strata$sample(ServerPlayer player,CallbackInfo ci){
        ((FlightTracker)distanceManager).strata$track(player);
    }
}
