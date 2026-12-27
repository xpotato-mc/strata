package dev.xpotato.atlas;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.zip.*;

/** Only the compact D8 direction hints enter the optional server data pack. */
final class RiverExport {
    private static void entry(ZipOutputStream zip,String name) throws IOException {
        var entry=new ZipEntry(name);
        entry.setTime(0);
        zip.putNextEntry(entry);
    }
    static void write(Path path,Watershed grid,long seed,int x0,int z0) throws IOException {
        int n=grid.side-2;
        if(n<1 || n>1024 || (x0|z0)%64!=0 || Math.abs((long)x0)>30_000_000
                || Math.abs((long)z0)>30_000_000) throw new IllegalArgumentException("invalid river survey");
        for(int d=0;d<8;d++) {
            double angle=d*Math.PI/4;
            if(Watershed.DX[d]!=Math.round(Math.cos(angle)) || Watershed.DZ[d]!=Math.round(Math.sin(angle)))
                throw new IllegalStateException("unexpected D8 layout");
        }
        try(var zip=new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(path)))) {
            entry(zip,"pack.mcmeta");
            zip.write(("{\"pack\":{\"pack_format\":48,\"description\":\"Strata river directions / "+
                    seed+"\"}}").getBytes(StandardCharsets.UTF_8));
            entry(zip,"data/strata/worldgen/configured_feature/riverbed.json");
            zip.write(("{\"type\":\"strata:riverbed\",\"config\":{\"seed\":"+seed+",\"width\":"+n+
                    ",\"x\":"+x0+",\"z\":"+z0+",\"cells\":\"").getBytes(StandardCharsets.UTF_8));
            byte[] row=new byte[n];
            for(int z=0;z<n;z++) {
                for(int x=0;x<n;x++) {
                    int i=x+1+(z+1)*grid.side;
                    boolean river=grid.area[i]>=LocalFlow.CAP && grid.direction[i]>=0 && !grid.sea(i)
                            && grid.water[i]<=grid.ground[i]+5;
                    row[x]=(byte)(river?'0'+grid.direction[i]:'.');
                }
                zip.write(row);
            }
            zip.write("\"}}".getBytes(StandardCharsets.UTF_8));
        }
    }
}
