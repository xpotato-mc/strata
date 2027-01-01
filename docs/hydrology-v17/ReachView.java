package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
public final class ReachView {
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
        var area=new RegionalAtlas.Box(0,0,4096);
        var a=new RegionalAtlas(climate,62,true).window(area);
        var b=new RegionalAtlas(climate,62,true,true).window(area);
        var incoming=new java.util.HashMap<Pos,Integer>();
        for(var l:a.links().values())if(l.next()!=null)incoming.merge(l.next(),1,Integer::sum);
        Pos center=incoming.keySet().stream().filter(p->incoming.get(p)>1 && Math.max(Math.abs(p.x()),Math.abs(p.z()))<3660)
                .min(java.util.Comparator.comparingInt((Pos p)->p.x()*p.x()+p.z()*p.z()).thenComparingInt(Pos::x).thenComparingInt(Pos::z)).orElseThrow();
        int n=704;
        var im=new java.awt.image.BufferedImage(2*n+60,n+118,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g=im.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new java.awt.Color(0x102634));g.fillRect(0,0,im.getWidth(),im.getHeight());
        for(int k=0;k<2;k++) {
            var view=k==0?a:b;
            int offset=20+k*(n+20);
            for(int i=0;i<n;i++)for(int j=0;j<n;j++) {
                int x=i+center.x()-n/2,z=j+center.z()-n/2;
                var col=view.column(x,z);
                int shade=Math.clamp(6*(view.column(x-3,z-3).bed()-view.column(x+3,z+3).bed()),-37,25);
                int h=Math.clamp(col.bed()-62,0,65);
                int rgb=((182+h/2+shade)<<16)|((208-h/3+shade)<<8)|(150+h/2+shade);
                if(col.river())rgb=switch(col.top()-col.bed()) {
                    case 1 -> 0x4aa7af;
                    case 2 -> 0x14789b;
                    default -> 0x004267;
                };
                else if(col.bed()<col.top())rgb=0x73b8c7;
                im.setRGB(offset+i,64+j,rgb);
            }
            g.setColor(java.awt.Color.WHITE);
            g.setFont(new java.awt.Font("SansSerif",1,25));
            g.drawString(k==0?"V16":"V17",offset,42);
            g.setFont(new java.awt.Font("SansSerif",0,18));
            g.drawString(k==0?"Seed  "+seed:"Center  X "+center.x()+"   Z "+center.z()+"      /      704 x 704 blocks",offset,n+98);
        }
        g.dispose();
        javax.imageio.ImageIO.write(im,"png",Path.of("docs/hydrology-v17/reach.png").toFile());
        System.out.println(center);
    }
    public static void main(String[] args)throws Exception {run(Path.of(args[0]));}
}
