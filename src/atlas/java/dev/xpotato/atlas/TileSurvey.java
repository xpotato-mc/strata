package dev.xpotato.atlas;

import java.util.ArrayDeque;
import java.util.concurrent.ExecutionException;
import static dev.xpotato.atlas.FlowTile.*;

/** Offline consumer. Only this CLI thread waits for tickets, never a generation callback. */
final class TileSurvey {
    private record Part(int x,int z,TileCache.Ticket ticket) {}
    static void render(Watershed w,long seed,int x0,int z0) throws InterruptedException,ExecutionException {
        int n=w.side-2;
        // Only shading needs the outer one-cell border.
        Relief relief=new Relief(seed);
        for(int a=0;a<w.side;a++) for(int b:new int[]{0,n+1}) {
            w.ground[a+b*w.side]=(short)Math.round(10*relief.elevation(x0+(a-1)*STEP,z0+(b-1)*STEP));
            w.ground[b+a*w.side]=(short)Math.round(10*relief.elevation(x0+(b-1)*STEP,z0+(a-1)*STEP));
        }
        var parts=new ArrayDeque<Part>();
        try(var cache=new TileCache(seed)) {
            for(int z=0;z<n;) {
                int v=Math.min(n-z,WIDTH-Math.floorMod(z0/STEP+z,WIDTH));
                for(int x=0;x<n;) {
                    var job=cache.request(x0+x*STEP,z0+z*STEP).orElseThrow();
                    parts.addLast(new Part(x,z,job));
                    if(parts.size()==4) copy(w,x0,z0,parts.removeFirst());
                    x+=WIDTH-Math.floorMod(x0/STEP+x,WIDTH);
                }
                z+=v;
            }
            while(!parts.isEmpty()) copy(w,x0,z0,parts.removeFirst());
            System.out.println(cache.stats());
        }
    }
    private static void copy(Watershed w,int x0,int z0,Part p) throws InterruptedException,ExecutionException {
        FlowTile t=p.ticket.await();
        int right=Math.min(w.side-2,p.x+WIDTH-Math.floorMod(x0/STEP+p.x,WIDTH));
        int bottom=Math.min(w.side-2,p.z+WIDTH-Math.floorMod(z0/STEP+p.z,WIDTH));
        for(int z=p.z;z<bottom;z++) for(int x=p.x;x<right;x++) {
            int i=x+1+(z+1)*w.side;
            long a=t.node(x0+x*STEP,z0+z*STEP);
            w.ground[i]=(short)a;
            w.water[i]=(short)(a>>>16);
            w.direction[i]=(byte)(((a>>>32)&15)-1);
            w.area[i]=(int)(a>>>36)&127;
            w.order[i]=(int)(a>>>43);
        }
    }
}
