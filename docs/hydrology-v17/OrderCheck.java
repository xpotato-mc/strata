package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Compare every column on four adjacent tiles, including negative coordinates.
 * Repeat after replacing the atlas and reordering concurrent requests. */
public final class OrderCheck {
    private static int[] read(RegionalAtlas atlas,RegionalAtlas.Box box) {
        var w=atlas.window(box);var t=w.terrain();
        int n=box.radius()*2+1;
        var result=new int[n*n*5];
        int k=0;
        for(int z=box.z()-box.radius();z<=box.z()+box.radius();z++)
            for(int x=box.x()-box.radius();x<=box.x()+box.radius();x++) {
                var c=w.column(x,z);
                var water=t.cell(new OutletSurvey.Pos(x,z));
                result[k++]=c.bed();result[k++]=c.top();result[k++]=t.fallingTop(x,z);
                result[k++]=water==null?-1:water.kind().ordinal();
                result[k++]=water==null?-1:water.form().ordinal();
            }
        return result;
    }
    public static void main(String[] args)throws Exception {
        WaterAtlas.Climate[] input=new WaterAtlas.Climate[769*769];
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(args[0]))))) {
            if(in.readInt()!=769 || in.readInt()!=62)throw new IOException("bad dimensions");
            for(int i=0;i<input.length;i++)input[i]=new WaterAtlas.Climate(in.readDouble(),in.readDouble(),in.readInt());
        }
        RegionalAtlas.ClimateSource climate=(x,z,n)->{
            int dx=384+x/64-n/2,dz=384+z/64-n/2;
            if(dx<0 || dz<0 || dx+n>769 || dz+n>769)throw new AssertionError("bounds");
            var result=new WaterAtlas.Climate[n*n];
            for(int j=0;j<n;j++)System.arraycopy(input,(dz+j)*769+dx,result,j*n,n);
            return result;
        };
        var atlas=new RegionalAtlas(climate,62,true,true);
        var reference=new LinkedHashMap<RegionalAtlas.Box,int[]>();
        for(int x:new int[]{-1024,0})for(int z:new int[]{0,1024}) {
            var box=new RegionalAtlas.Box(x,z,512);
            reference.put(box,read(atlas,box));
        }
        var replay=new RegionalAtlas(climate,62,true,true);
        try(var workers=Executors.newFixedThreadPool(4)) {
            var jobs=new ArrayList<Future<?>>();
            for(var box:reference.reversed().keySet())jobs.add(workers.submit(()->{
                int mismatch=Arrays.mismatch(reference.get(box),read(replay,box));
                if(mismatch!=-1)throw new AssertionError(box+" index "+mismatch);
            }));
            for(var job:jobs)job.get();
        }
        System.out.println("ORDER_OK "+args[0]+" "+reference.size()*1025*1025);
    }
}
