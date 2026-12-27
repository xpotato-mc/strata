package dev.xpotato.atlas;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Optional snapshot for one survey. No registry, biome or world objects on workers. */
final class GeologySamples {
    private record Point(int x,int z) {}
    private static boolean bit(String value) {
        return switch(value) {
            case "1" -> true;
            case "0" -> false;
            default -> throw new IllegalArgumentException("expected 0 or 1");
        };
    }
    static SiteProfile.Geology read(Path file,long seed) throws IOException {
        if(Files.size(file)>512*1024) throw new IOException("snapshot exceeds 512 KiB");
        Map<Point,SiteProfile.Strata> samples=new HashMap<>();
        try(var reader=Files.newBufferedReader(file)) {
            String header=reader.readLine();
            if(header!=null && header.startsWith("\ufeff")) header=header.substring(1);
            if(!("seed="+seed).equals(header)) throw new IOException("snapshot seed mismatch");
            for(String row;(row=reader.readLine())!=null;) {
                if(row.isBlank()) continue;
                String[] f=row.split("\t",-1);
                if(f.length!=5 || samples.size()>=8192) throw new IOException("invalid snapshot size");
                var point=new Point(Integer.parseInt(f[0]),Integer.parseInt(f[1]));
                if(point.x%64!=0 || point.z%64!=0) throw new IOException("unaligned sample");
                var strata=new SiteProfile.Strata(Double.parseDouble(f[2]),bit(f[3]),bit(f[4]));
                if(samples.putIfAbsent(point,strata)!=null) throw new IOException("duplicate sample");
            }
        }
        return (x,y,z)->Optional.ofNullable(samples.get(new Point(x,z)));
    }
}
