package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Read-only calibration probe for V15 output. No generation changes. */
public final class ReachSurvey {
    static double h(int[] raw,int w,double x,double z) {
        x=x/64+w/2;z=z/64+w/2;
        int i=(int)x+w*(int)z;
        double u=x-(int)x,v=z-(int)z;
        return (1-v)*((1-u)*raw[i]+u*raw[i+1])+v*((1-u)*raw[i+w]+u*raw[i+w+1]);
    }
    static int bank(int[] raw,int w,double x,double z,double nx,double nz,int start,int count) {
        double[] rises=new double[count];
        for(int i=0;i<count;i++) {
            int r=(i+start)*64;
            rises[i]=h(raw,w,x+r*nx,z+r*nz)-h(raw,w,x,z);
        }
        java.util.Arrays.sort(rises);
        return (int)Math.round(rises[count/2]);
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
        var wide=new RegionalAtlas(climate,62).window(new RegionalAtlas.Box(0,0,8192));
        int[] raw=WaterAtlas.heights(w,62,c);
        for(var e:wide.links().entrySet()) {
            var a=e.getKey();var b=e.getValue().next();
            if(b==null || !wide.box().contains(a) || !wide.box().contains(b)) continue;
            int dx=b.x()-a.x(),dz=b.z()-a.z();
            double len=Math.hypot(dx,dz),nx=-dz/len,nz=dx/len;
            int x=a.x()+dx/2,z=a.z()+dz/2;
            int l=bank(raw,w,x,z,nx,nz,1,3),r=bank(raw,w,x,z,-nx,-nz,1,3);
            int far=Math.min(bank(raw,w,x,z,nx,nz,4,3),bank(raw,w,x,z,-nx,-nz,4,3));
            int drop=e.getValue().stage()-wide.links().get(b).stage();
            var cell=wide.terrain().cell(new Pos(x,z));
            if(cell==null) continue;
            boolean narrow=false,fall=false;
            int plunge=0;
            for(int k=8;k<=56;k++){
                var v=wide.terrain().cell(new Pos(a.x()+dx*k/64,a.z()+dz*k/64));
                if(v==null)continue;
                switch(v.form()){
                    case FALL -> {
                        fall=true;narrow=true;
                        var below=wide.terrain().cell(new Pos(a.x()+dx*(k+1)/64,a.z()+dz*(k+1)/64));
                        if(below==null) throw new AssertionError("missing receiving column");
                        plunge=Math.max(plunge,v.y()-below.y());
                    }
                    case NARROWS,RAPID,TORRENT -> narrow=true;
                    default -> {}
                }
            }
            int best=Math.min(l,r),offset=0;
            for(int side:new int[]{-1,1,-2,2,-3,3}) {
                double xx=x+side*64*nx,zz=z+side*64*nz;
                double start=h(raw,w,xx-dx*.5,zz-dz*.5),end=h(raw,w,xx+dx*.5,zz+dz*.5);
                if(end<62 || start<end || start-end>len*0.15 || h(raw,w,xx,zz)>h(raw,w,x,z)) continue;
                int score=Math.min(bank(raw,w,xx,zz,nx,nz,1,3),bank(raw,w,xx,zz,-nx,-nz,1,3));
                if(score>best){best=score;offset=side*64;}
            }
            System.out.printf("%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%s,%d,%d,%d,%d,%d%n",seed,x,z,dx,dz,
                e.getValue().stage(),drop,l,r,far,cell.kind(),narrow?1:0,fall?1:0,best,offset,plunge);
        }
    }
    public static void main(String[] args)throws Exception {
        System.out.println("seed,x,z,dx,dz,stage,drop,left,right,far,kind,narrow,fall,best,offset,plunge");
        for(String path:args)run(Path.of(path));
    }
}
