package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Compare every column on four adjacent tiles, including negative coordinates.
 * Repeat after replacing the atlas and reordering concurrent requests. */
public final class CascadeCheck {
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
    static void check(String... args)throws Exception {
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
        var replay=new RegionalAtlas(climate,62,true,true);
        var field=new Highlands(climate,62);
        var boxes=new LinkedHashMap<RegionalAtlas.Box,int[]>();
        int checked=0;
        for(String row:Files.readAllLines(Path.of("docs/hydrology-v17/cascades/pools.csv"))) {
            String[] v=row.split(",");
            if(!args[0].endsWith("/"+v[0]+".climate15") || v[4].equals("lower"))continue;
            int x=Integer.parseInt(v[1]),z=Integer.parseInt(v[2]);
            var r=field.at(x,z);
            var box=new RegionalAtlas.Box(r.x(),r.z(),192);
            var w=atlas.window(box);
            boxes.put(box,read(atlas,box));
            int forks=0,shift=0;
            for(var split:w.terrain().splits) {
                if(!r.at(split.u(),split.v()).equals(split.center()))continue;
                forks++;
                int v0=split.v();
                for(int u=split.u()-split.radius()-1;u<=split.u()+split.radius()+1;u++) {
                    var mid=r.at(u,v0);
                    boolean edge=Math.abs(u-split.u())>split.radius();
                    if(w.column(mid.x(),mid.z()).river()!=edge)throw new AssertionError("rock "+mid);
                    for(int j=-2;j<=2;j++) {
                        var q=r.at(u,v0+j);
                        if((edge || Math.abs(j)==2) && !w.column(q.x(),q.z()).river())throw new AssertionError("branch "+q);
                    }
                }
            }
            int prev=Integer.MAX_VALUE;
            int first=Math.max(61,r.footLip()+r.poolLength()+3);
            int reach=1<<7;
            for(int k=0;k<=r.footLip()+104;k++) {
                var p=r.at(k,0);
                var center=w.column(p.x(),p.z());
                if(k<first) {
                    if(!center.river() || center.top()>prev || center.top()<=center.bed())
                        throw new AssertionError("profile "+p);
                    prev=center.top();
                } else {
                    if(!center.river())shift++;
                    int mask=0,stage=Integer.MIN_VALUE;
                    for(int j=-7;j<=7;j++) {
                        var q=r.at(k,j);var c=w.column(q.x(),q.z());
                        if(!c.river())continue;
                        if(c.top()<=c.bed() || c.top()>prev || stage!=Integer.MIN_VALUE && stage!=c.top())
                            throw new AssertionError("grade "+q);
                        stage=c.top();
                        mask|=1<<(j+7);
                    }
                    reach&=mask;
                    for(int n=0;n<14;n++)reach|=((reach<<1)|(reach>>1))&mask;
                    if(mask==0 || mask!=reach)throw new AssertionError("unfed lane "+p);
                    prev=stage;
                }
                for(int j=-7;j<=7;j++) {
                    var q=r.at(k,j);
                    var wet=w.column(q.x(),q.z());
                    if(!wet.river())continue;
                    int y=Math.max(wet.top(),w.terrain().fallingTop(q.x(),q.z()));
                    for(int side=0;side<4;side++) {
                        var n=AtlasTerrain.side(q,side);
                        var dry=w.column(n.x(),n.z());
                        if(!dry.river() && dry.bed()<y)throw new AssertionError("bank "+n);
                    }
                }
                checked++;
            }
            reach=1<<7;
            for(int k=r.footLip()+104;k>=first;k--) {
                int mask=0;
                for(int j=-7;j<=7;j++) {
                    var q=r.at(k,j);
                    if(w.column(q.x(),q.z()).river())mask|=1<<(j+7);
                }
                reach&=mask;
                for(int n=0;n<14;n++)reach|=((reach<<1)|(reach>>1))&mask;
                if(mask!=reach)throw new AssertionError("trapped lane "+r.at(k,0));
            }
            System.out.println("ROCK,"+v[0]+","+x+","+z+","+forks+","+shift+","+w.terrain().rocks.size());
        }
        try(var workers=Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<Future<?>>();
            for(var box:boxes.reversed().keySet())jobs.add(workers.submit(()->{
                if(!Arrays.equals(boxes.get(box),read(replay,box)))throw new AssertionError(box);
            }));
            for(var job:jobs)job.get();
        }
        if(checked==0)throw new AssertionError("no falls");
        System.out.println("OK "+boxes.size()+" "+checked+" "+args[0]);
    }
    public static void main(String[] args)throws Exception {
        for(String file:args)check(file);
    }
}
