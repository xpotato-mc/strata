package dev.xpotato.mc.strata;

import java.util.*;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

public interface VillageAhead {
    boolean OFF=Boolean.getBoolean("strata.noVillageAhead");
    TicketType<ChunkPos> START=TicketType.create("strata_village_start",
            Comparator.comparingLong(ChunkPos::toLong),120);
    void strata$warm(FlightBias.Heading h,int view);

    // Only consider actual village grid candidates, never scan a disk of chunks.
    static Set<ChunkPos> sites(RandomSpreadStructurePlacement spread,long seed,FlightBias.Heading h,int view){
        int step=spread.spacing(),r=Math.min(30,view+16);
        if(step<24)return Set.of();
        Set<ChunkPos> result=new LinkedHashSet<>();
        for(int i=Math.floorDiv(h.x()-r,step);i<=Math.floorDiv(h.x()+r,step);i++)
            for(int j=Math.floorDiv(h.z()-r,step);j<=Math.floorDiv(h.z()+r,step);j++){
                var pos=spread.getPotentialStructureChunk(seed,i*step,j*step);
                int x=pos.x-h.x(),z=pos.z-h.z();
                int distance=Math.max(Math.abs(x),Math.abs(z));
                if(distance>view && distance<=r && x*h.dx()+z*h.dz()>0)result.add(pos);
            }
        return result;
    }
}
