package dev.xpotato.mc.strata;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;

// ChunkHolder.getChunkToSend needs a ticking chunk with its full 3x3
// neighbourhood. Use the normal promotion path and leave simulation tickets alone.
public final class FlightPath {
    private static final TicketType<ChunkPos> PATH=TicketType.create("strata_path",
            Comparator.comparingLong(ChunkPos::toLong),24);
    private static final boolean OFF=Boolean.getBoolean("strata.noPath");
    private static final boolean LINE=Boolean.getBoolean("strata.linePath");
    private static final int LEVEL=ChunkLevel.byStatus(LINE?FullChunkStatus.FULL:FullChunkStatus.BLOCK_TICKING);
    private static final boolean LEGACY=Boolean.getBoolean("strata.legacyCorridor");
    private int lastView;
    private long lastFast;
    private Set<ChunkPos> active=Set.of();
    private FlightBias.Heading last,previous;

    static Set<ChunkPos> targets(FlightBias.Heading h,int view){
        if(h==null)return Set.of();
        int length=Math.min(8,(view-1)/(h.dx()!=0 && h.dz()!=0?2:1));
        Set<ChunkPos> result=new LinkedHashSet<>();
        for(int i=1;i<=length;i++)result.add(new ChunkPos(h.x()+i*h.dx(),h.z()+i*h.dz()));
        return result;
    }

    static Set<ChunkPos> corridor(FlightBias.Heading h,int view){
        if(h==null || view<3)return Set.of();
        int radius=Math.min(9,view-1);
        boolean diagonal=h.dx()!=0 && h.dz()!=0;
        int end=diagonal?11:8;
        int width=diagonal?4:3;
        Set<ChunkPos> result=new LinkedHashSet<>();
        for(int z=-radius;z<=radius;z++)for(int x=-radius;x<=radius;x++){
            if(x*x+z*z>radius*radius)continue;
            int along=x*h.dx()+z*h.dz();
            int across=Math.abs(x*h.dz()-z*h.dx());
            boolean front=along>0 && along<=end && across<=width;
            boolean side=Math.abs(along)<=1 && across<=2*width;
            // Prepare the outer flanks before the player reaches the turn.
            // Shift the rear strip forward, keeping the same ticket budget.
            if(!LEGACY && !diagonal && across>width && across<=2*width)
                side=along>=0 && along<=2;
            if(front || side)result.add(new ChunkPos(h.x()+x,h.z()+z));
        }
        return result;
    }

    // Only bridge a delayed sample on an already established fast path.
    // Repeated slow samples cannot extend the grace period.
    boolean tracking(FlightBias.Heading h){
        var prior=previous;
        previous=h;
        if(h==null || prior==null){lastFast=0;return false;}
        if(h.time()-prior.time()<=100_000_000L){
            lastFast=h.time();
            return true;
        }
        return !LEGACY && lastFast!=0 && h.time()-lastFast<=350_000_000L;
    }

    public void update(DistanceManager manager,FlightBias.Heading h,int view){
        if(OFF)return;
        if(!tracking(h))h=null;
        if(h==null && active.isEmpty())return;
        if(h!=null && last!=null && lastView==view && h.x()==last.x() && h.z()==last.z()
                && h.dx()==last.dx() && h.dz()==last.dz()
                && h.time()-last.time()<400_000_000L)return;
        lastView=view;
        Set<ChunkPos> next=LINE?targets(h,view):corridor(h,view);
        for(var pos:active)if(!next.contains(pos))manager.removeTicket(PATH,pos,LEVEL,pos);
        for(var pos:next)manager.addTicket(PATH,pos,LEVEL,pos);
        last=h;
        active=next;
    }
}
