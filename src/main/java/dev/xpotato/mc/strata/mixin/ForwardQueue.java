package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.FlightBias;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ChunkTaskPriorityQueue.class)
abstract class ForwardQueue<T> implements FlightBias {
    @Shadow @Final private List<Long2ObjectLinkedOpenHashMap<List<Optional<T>>>> taskQueue;
    @Unique private volatile Heading strata$heading;
    @Unique private int strata$turn;
    public void strata$heading(Heading value){strata$heading=value;}

    // Select an existing bucket on the sorter's own thread. Never move a
    // ticket between levels or bypass acquisition and release bookkeeping.
    @ModifyVariable(method="pop",at=@At("STORE"),ordinal=0,require=1)
    private int strata$select(int first){
        var h=strata$heading;
        if(h==null || first==0 || first>12 || (++strata$turn&3)==0 ||
                System.nanoTime()-h.time()>850_000_000L)return first;
        int winner=first,best=0;
        long key=0;
        for(int i=first;i<=Math.min(first+3,taskQueue.size()-1);i++){
            var row=taskQueue.get(i);
            if(row.isEmpty())continue;
            var it=row.keySet().iterator();
            for(int count=0;it.hasNext() && count<64;count++){
                long id=it.nextLong();
                int x=ChunkPos.getX(id)-h.x(),z=ChunkPos.getZ(id)-h.z();
                int ahead=x*h.dx()+z*h.dz(),side=Math.abs(x*h.dz()-z*h.dx());
                if(ahead<=0 || side>ahead)continue;
                int score=80-5*side-2*(i-first);
                if(score>best){best=score;winner=i;key=id;}
            }
        }
        if(best>0)taskQueue.get(winner).getAndMoveToFirst(key);
        return winner;
    }
}
