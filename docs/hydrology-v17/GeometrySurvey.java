package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import java.util.*;

/** Read-only baseline for V17. Count each complete grid edge in the box
 * exactly once. Split straight runs at confluences and at the window edge. */
public final class GeometrySurvey {
    static int direction(Pos a,Pos b) {
        return Integer.signum(b.x()-a.x())+3*Integer.signum(b.z()-a.z());
    }
    private static void run(Path path) throws Exception {
        var seed=path.getFileName().toString().replace(".climate15","");
        int w;
        WaterAtlas.Climate[] c;
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            w=in.readInt();if(w!=769 || in.readInt()!=62) throw new AssertionError("grid");
            c=new WaterAtlas.Climate[w*w];
            for(int i=0;i<c.length;i++) c[i]=new WaterAtlas.Climate(in.readDouble(),in.readDouble(),in.readInt());
        }
        RegionalAtlas.ClimateSource climate=(x,z,n)->{
            int dx=w/2+x/64-n/2,dz=w/2+z/64-n/2;
            if(dx<0 || dz<0 || dx+n>w || dz+n>w) throw new AssertionError("climate bounds");
            var out=new WaterAtlas.Climate[n*n];
            for(int j=0;j<n;j++) System.arraycopy(c,(dz+j)*w+dx,out,j*n,n);
            return out;
        };
        var wide=new RegionalAtlas(climate,62,true).window(new RegionalAtlas.Box(0,0,8192));
        var edges=new HashMap<Pos,Pos>();
        var degree=new HashMap<Pos,Integer>();
        for(var e:wide.links().entrySet()) {
            var a=e.getKey();var b=e.getValue().next();
            if(b!=null) degree.merge(b,1,Integer::sum);
            if(b!=null && wide.box().contains(a) && wide.box().contains(b)) edges.put(a,b);
        }
        var continuations=new HashSet<Pos>();
        int straight=0,right=0,bends=0;
        for(var e:edges.entrySet()) {
            var a=e.getKey();var b=e.getValue();var dest=edges.get(b);
            if(dest==null || degree.get(b)!=1) continue;
            bends++;
            if(direction(a,b)==direction(b,dest)){straight++;continuations.add(b);}
            if((b.x()-a.x())*(dest.x()-b.x())+(b.z()-a.z())*(dest.z()-b.z())==0) right++;
        }
        double max=0,total=0,longLength=0;
        int n=0;
        for(var start:edges.keySet()) if(!continuations.contains(start)) {
            double length=0;
            var a=start;
            do {
                var b=edges.get(a);
                length+=Math.hypot(b.x()-a.x(),b.z()-a.z()); n++;
                a=b;
            } while(continuations.contains(a));
            max=Math.max(max,length);total+=length;
            if(length>=256)longLength+=length;
        }
        if(n!=edges.size()) throw new AssertionError();
        int ridges=0,wet=0,falls=0;
        var field=new Highlands(climate,62);
        for(int x=-7680;x<8192;x+=1024)for(int z=-7680;z<8192;z+=1024) {
            var r=field.at(x,z);if(r==null) continue;
            ridges++;
            var foot=r.at(r.lip()+1,0);
            if(wide.terrain().drops().contains(foot)) falls++;
            for(int k=0;k<=320;k++) if(wide.terrain().cell(r.at(k,0))!=null) {wet++;break;}
        }
        System.out.printf(Locale.ROOT,"%s,%d,%d,%d,%d,%.2f,%.2f,%.2f,%d,%d,%d%n",
                seed,n,bends,straight,right,total,longLength,max,ridges,wet,falls);
    }
    public static void main(String[] args)throws Exception {
        System.out.println("seed,edges,internal,straight,right_angle,length,straight_256,longest,ridges,axis_water,falls");
        for(String f:args)run(Path.of(f));
    }
}
