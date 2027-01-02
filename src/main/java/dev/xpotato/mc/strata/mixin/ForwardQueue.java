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
    @Unique private static final boolean STRATA_TILES=!Boolean.getBoolean("strata.legacyGroups");
    @Unique private volatile Heading strata$heading;
    @Unique private int strata$turn;
    @Unique private long strata$seenTurn;
    public void strata$heading(Heading value){strata$heading=value;}

    // Generation tasks and player acquisition have separate sorters. Within
    // one generation level, complete successive three-wide neighbourhoods
    // instead of chasing the centre line. Leave a third of selections FIFO.
    @Unique private void strata$group(int first,Heading h){
        var row=taskQueue.get(first);
        if(row.size()<2 || ++strata$turn%3==0)return;
        var iter=row.keySet().iterator();
        long key=0;
        // Keep equally distant left and right tiles from interleaving.
        // A missing adjacent column can hold up an entire row of sends.
        int best=Integer.MAX_VALUE;
        for(int i=0;i<40 && iter.hasNext();i++){
            long id=iter.nextLong();
            int x=ChunkPos.getX(id)-h.x(),z=ChunkPos.getZ(id)-h.z();
            int along=x*h.dx()+z*h.dz();
            int across=Math.abs(x*h.dz()-z*h.dx());
            int scale=h.dx()!=0 && h.dz()!=0?2:1;
            if(along< -scale || along>10*scale || across>5*scale)continue;
            int score=(Math.max(0,along)/ (3*scale))*6+((across+scale)/(3*scale))*5
                    +(along<0?4:0);
            if(STRATA_TILES && scale==1){
                int cross=x*h.dz()-z*h.dx();
                // Rank compact tiles centred on the path and both flanks.
                // A fixed side per three-chunk strip breaks mirror ties.
                int band=Math.floorDiv(along+1,3);
                int lane=(across+1)/3;
                int strip=h.dx()!=0?h.x():h.z();
                int preference=(Math.floorDiv(strip,3)&1)==0?1:-1;
                score=band*12+lane*10+(lane!=0 && cross*preference<0?1:0);
            }
            if(score<best){key=id;best=score;if(best==0)break;}
        }
        if(best!=Integer.MAX_VALUE)row.getAndMoveToFirst(key);
    }

    // Select an existing bucket on the sorter's own thread. Never move a
    // ticket between levels or bypass acquisition and release bookkeeping.
    @ModifyVariable(method="pop",at=@At("STORE"),ordinal=0,require=1)
    private int strata$select(int first){
        var h=strata$heading;
        if(h==null || first==0)return first;
        if(first>12){
            if(first>=31 && first<=35 && System.nanoTime()-h.time()<850_000_000L)
                strata$group(first,h);
            return first;
        }
        long now=System.nanoTime();
        if(now-h.time()>=850_000_000L)return first;
        boolean turning=h.turned()!=0 && now-h.turned()<1_300_000_000L;
        if(turning && strata$seenTurn!=h.turned()){
            strata$turn=0;
            strata$seenTurn=h.turned();
        }
        int slot=strata$turn++&15;
        if((slot&3)==3)return first; // keep vanilla FIFO service
        // One slot per flank per 16 selections, doubled while turning.
        int flank=turning ? ((slot&3)==1?((slot&4)==0?1:-1):0)
                          : (slot==5?1:slot==13?-1:0);
        int winner=first,best=0;
        long key=0;
        int end=Math.min(first+(turning?4:3),taskQueue.size()-1);
        for(int i=first;i<=end;i++){
            var row=taskQueue.get(i);
            if(row.isEmpty())continue;
            var it=row.keySet().iterator();
            for(int count=0;it.hasNext() && count<96;count++){
                long id=it.nextLong();
                int x=ChunkPos.getX(id)-h.x(),z=ChunkPos.getZ(id)-h.z();
                int ahead=x*h.dx()+z*h.dz(),cross=x*h.dz()-z*h.dx();
                int side=Math.abs(cross),radius=Math.max(Math.abs(x),Math.abs(z));
                int score;
                // Keep the server's immediate path ahead of speculative work.
                if(radius<=2 && ahead>=0 && side<=ahead)
                    score=300-12*radius-4*side;
                else if(flank*cross>=3 && Math.abs(ahead)<=3 && radius<=8)
                    score=400-9*radius-3*Math.abs(ahead-1);
                else if(ahead>0 && side<=ahead)
                    score=80-5*side-2*(i-first);
                else continue;
                if(score>best){best=score;winner=i;key=id;}
            }
        }
        if(best>0)taskQueue.get(winner).getAndMoveToFirst(key);
        return winner;
    }
}
