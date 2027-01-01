package dev.xpotato.mc.strata;

import java.nio.file.*;
import java.util.*;

/** Replay exactly the climate fields, without the legacy elevation and water columns. */
public final class AtlasReplay {
    public static void main(String[] args) throws Exception {
        for(String f:args) {
            var path=Path.of(f);
            String seed=path.getFileName().toString().replace(".climate14","");
            int w;
            WaterAtlas.Climate[] c;
            try(var in=new java.io.DataInputStream(new java.io.BufferedInputStream(Files.newInputStream(path)))) {
                w=in.readInt();if(w!=257 || in.readInt()!=62) throw new AssertionError("grid");
                c=new WaterAtlas.Climate[w*w];
                for(int i=0;i<c.length;i++) c[i]=new WaterAtlas.Climate(in.readDouble(),in.readDouble(),in.readInt());
            }
            var p=WaterAtlas.create(w,62,c);
            var terrain=new AtlasTerrain(p);
            var s=terrain.stats;
            if(s.chosen()!=s.admitted()+s.boundary()+s.rejected()+s.failures()) throw new AssertionError();
            var point=terrain.column(-372,884);
            System.out.printf("ATLAS,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",seed,p.network().marine(),p.lakes(),
                    s.chosen(),s.admitted(),s.boundary(),s.rejected(),s.failures(),s.trees(),s.wet(),point.bed(),point.top());
            int n=193, offset=(w-n)/2;
            var inner=new WaterAtlas.Climate[n*n];
            for(int z=0;z<n;z++) System.arraycopy(c,(z+offset)*w+offset,inner,z*n,n);
            var small=new AtlasTerrain(WaterAtlas.create(n,62,inner));
            int added=0,lost=0,both=0,changed=0,max=0;
            for(var a:terrain.positions()) {
                if(Math.max(Math.abs(a.x()),Math.abs(a.z()))>4096) continue;
                if(!small.positions().contains(a)) {added++;continue;}
                both++;
                int dy=Math.abs(terrain.column(a.x(),a.z()).top()-small.column(a.x(),a.z()).top());
                if(dy>0) {changed++;max=Math.max(max,dy);}
            }
            for(var a:small.positions()) if(Math.max(Math.abs(a.x()),Math.abs(a.z()))<=4096 &&
                    !terrain.positions().contains(a)) lost++;
            System.out.printf("EXTENT,%s,%d,%d,%d,%d,%d%n",seed,added,lost,both,changed,max);
        }
    }
}
