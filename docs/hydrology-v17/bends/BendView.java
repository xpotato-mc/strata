package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
public final class BendView {
    private static void run(Path path,boolean old) throws Exception {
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
        var box=new RegionalAtlas.Box(0,0,4096);
        var t=new RegionalAtlas(climate,62,true,true).window(box).terrain();
        var coords=Path.of("site.txt");
        if(!old) {
            var p=t.floodplain.lakes.stream().filter(box::contains)
                    .min(java.util.Comparator.comparingDouble(q->Math.hypot(q.x(),q.z()))).orElseThrow();
            Files.writeString(coords,p.x()+" "+p.z());
        }
        var site=Files.readString(coords).trim().split(" ");
        int cx=Integer.parseInt(site[0]),cz=Integer.parseInt(site[1]);
        int n=672;
        var out=Path.of("comparison.png");
        var img=old?javax.imageio.ImageIO.read(out.toFile()):
            new java.awt.image.BufferedImage(2*n+60,n+130,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g=img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if(!old){g.setColor(new java.awt.Color(0x112931));g.fillRect(0,0,img.getWidth(),img.getHeight());}
        int offset=old?20:40+n;
        for(int i=0;i<n/3;i++)for(int j=0;j<n/3;j++) {
            int x=cx+i-n/6,z=cz+j-n/6;
            var c0=t.column(x,z);
            int h=Math.clamp(c0.bed()-62,0,50);
            int shade=Math.clamp((t.column(x-1,z-1).bed()-t.column(x+1,z+1).bed())*5,-24,18);
            int rgb=((171+h+shade)<<16)|((197+shade)<<8)|(139+h+shade);
            if(c0.river())rgb=switch(c0.top()-c0.bed()) {
                case 1 -> 0x8bdbd2;case 2 -> 0x43b7be;case 3 -> 0x20869e;
                case 4 -> 0x116282;default -> 0x103d62;
            };
            else if(!old && t.floodplain.columns.containsKey(new Pos(x,z)))
                rgb=c0.top()>c0.bed()?0x158575:0x789251;
            else if(c0.top()>c0.bed())rgb=0x679ab0;
            g.setColor(new java.awt.Color(rgb));g.fillRect(offset+i*3,62+j*3,3,3);
        }
        g.setColor(java.awt.Color.WHITE);
        g.setFont(new java.awt.Font("SansSerif",1,24));
        g.drawString(old?"V17.3    /    alpha.10":"V17.4    /    alpha.11",offset,40);
        g.setFont(new java.awt.Font("SansSerif",0,18));
        g.drawString(old?"Seed  "+seed+"      X "+cx+"   Z "+cz+"      224 × 224 m":
                "Darker blue = deeper water      Teal = oxbow      Olive = marsh",offset,n+104);
        g.dispose();
        javax.imageio.ImageIO.write(img,"png",out.toFile());
    }
    public static void main(String[] args)throws Exception{run(Path.of(args[0]),args[1].equals("old"));}
}
