package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

public final class RegionalAudit {
    private static int compare(RegionalAtlas.Window a,RegionalAtlas.Window b,RegionalAtlas.Box core) {
        int shared=0;
        for(var p:a.terrain().positions()) if(core.contains(p)) {
            if(!a.terrain().cell(p).equals(b.terrain().cell(p))) throw new AssertionError("water "+p);
            shared++;
            for(int i=0;i<4;i++) {
                var n=AtlasTerrain.side(p,i);
                if(a.box().contains(n) && b.box().contains(n)) match(a,b,n.x(),n.z());
            }
        }
        for(var p:b.terrain().positions()) if(core.contains(p) && a.terrain().cell(p)==null)
            throw new AssertionError("extra "+p);
        for(int x=core.x()-core.radius();x<=core.x()+core.radius();x+=64)
            for(int z=core.z()-core.radius();z<=core.z()+core.radius();z+=64) {
                var p=new Pos(x,z);
                if(!java.util.Objects.equals(a.links().get(p),b.links().get(p))) throw new AssertionError("link "+p);
                match(a,b,x,z);
            }
        return shared;
    }
    private static void match(RegionalAtlas.Window a,RegionalAtlas.Window b,int x,int z) {
        if(!a.column(x,z).equals(b.column(x,z))) throw new AssertionError("column "+x+","+z);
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
        var other=new RegionalAtlas(climate,62);
        var corner=new RegionalAtlas.Box(-4096,4096,512);
        var small=other.window(corner);
        compare(wide,small,corner);
        var core=new RegionalAtlas.Box(0,0,4096);
        compare(wide,other.window(new RegionalAtlas.Box(0,0,6144)),core);
        var shifted=other.window(new RegionalAtlas.Box(1024,-1024,6144));
        int shared=compare(wide,shifted,core);
        if(System.getProperty("strata.regional.map")!=null && seed.equals("4993134318917478869"))
            map(wide,Path.of(System.getProperty("strata.regional.map")));
        int cross=0,longest=0;
        for(var e:wide.links().entrySet()) {
            var p=e.getKey();var next=e.getValue().next();
            if(!wide.box().contains(p) || next==null) continue;
            if(owner(p.x())!=owner(next.x()) || owner(p.z())!=owner(next.z())) cross++;
            if(!e.getValue().spring()) continue;
            int length=0;
            while(next!=null) {
                length+=next.x()==p.x() || next.z()==p.z()?64:91;
                p=next;next=wide.links().get(p).next();
            }
            longest=Math.max(longest,length);
        }
        var s=wide.terrain().stats;
        System.out.printf("REGION,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",seed,wide.candidates(),wide.blocked(),
                wide.clipped(),s.chosen(),s.admitted(),s.trees(),shared,cross,longest);
        if(s.chosen()!=s.admitted()) throw new AssertionError(s);
    }
    // Diagnostic relief and water footprint. A river pixel represents any
    // occupied column in the 16 by 16 square, retaining the largest class.
    private static void map(RegionalAtlas.Window view,Path path) throws IOException {
        int n=1024;
        var image=new java.awt.image.BufferedImage(n,n,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var ink=new byte[n*n];
        for(var p:view.terrain().positions()) {
            int i=(p.x()>>4)+n/2,j=(p.z()>>4)+n/2;
            if(i<0 || j<0 || i>=n || j>=n) continue;
            ink[i+n*j]=(byte)Math.max(ink[i+n*j],view.terrain().cell(p).kind().ordinal()+1);
        }
        int[] colours={0,0x348c99,0x125c86,0x082b69};
        for(int j=0;j<n;j++) for(int i=0;i<n;i++) {
            int x=16*i-8184,z=16*j-8184;
            var c=view.column(x,z);
            int colour=colours[ink[i+n*j]];
            if(colour==0) {
                int y=c.bed();
                if(c.top()>y) colour=y<20?0x76acc8:0x9fcfdc;
                else {
                    int shade=Math.clamp((view.column(x-8,z-8).bed()-view.column(x+8,z+8).bed())*4,-40,24);
                    int h=Math.clamp(y-62,0,110);
                    colour=((184+h/2+shade)<<16)|((205-h/6+shade)<<8)|(161+h/3+shade);
                }
                if((i==256 || i==768 || j==256 || j==768) && (i+j)%12<7) colour=0x835537;
            }
            image.setRGB(i,j,colour);
        }
        javax.imageio.ImageIO.write(image,"png",path.toFile());
    }
    private static int owner(int i) {return Math.floorDiv(i+4096,8192);}
    public static void main(String[] args) throws Exception {
        if(args.length==0) throw new AssertionError("missing climate");
        for(String f:args) run(Path.of(f));
    }
}
