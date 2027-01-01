package dev.xpotato.mc.strata;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;

// A short, non-ticking line of FULL requests can progress even when all
// player acquisition slots are waiting for unrelated generation futures.
public final class FlightPath {
    private static final TicketType<ChunkPos> PATH=TicketType.create("strata_path",
            Comparator.comparingLong(ChunkPos::toLong),24);
    private static final boolean OFF=Boolean.getBoolean("strata.noPath");
    private static final int LEVEL=ChunkLevel.byStatus(FullChunkStatus.FULL);
    private Set<ChunkPos> active=Set.of();
    private FlightBias.Heading last,previous;

    static Set<ChunkPos> targets(FlightBias.Heading h,int view){
        if(h==null)return Set.of();
        int length=Math.min(8,(view-1)/(h.dx()!=0 && h.dz()!=0?2:1));
        Set<ChunkPos> result=new LinkedHashSet<>();
        for(int i=1;i<=length;i++)result.add(new ChunkPos(h.x()+i*h.dx(),h.z()+i*h.dz()));
        return result;
    }

    public void update(DistanceManager manager,ServerChunkCache cache,FlightBias.Heading h,int view){
        if(OFF)return;
        var prior=previous;
        previous=h;
        // Slow movement, a new player or a gap in movement cannot start a path.
        if(h!=null && (prior==null || h.time()-prior.time()>100_000_000L))h=null;
        if(h!=null && view>=6 && !VillageAhead.OFF)
            ((VillageAhead)cache).strata$warm(h,view);
        if(h==null && active.isEmpty())return;
        if(h!=null && last!=null && h.x()==last.x() && h.z()==last.z()
                && h.dx()==last.dx() && h.dz()==last.dz()
                && h.time()-last.time()<400_000_000L)return;
        Set<ChunkPos> next=targets(h,view);
        for(var pos:active)if(!next.contains(pos))manager.removeTicket(PATH,pos,LEVEL,pos);
        for(var pos:next)manager.addTicket(PATH,pos,LEVEL,pos);
        last=h;
        active=next;
    }
}
