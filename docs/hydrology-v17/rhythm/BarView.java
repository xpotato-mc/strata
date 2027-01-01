package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
public final class BarView {
    private static void run(Path path,int cx,int cz,boolean old) throws Exception {
        var seed=path.getFileName().toString().replace(".climate15","");
        int u=Math.floorDiv(cx+32,64)*64,v=Math.floorDiv(cz+32,64)*64;
        var t=load(path,u,v,512).terrain();
        var out=Path.of("branches.png");
        int n=672;
        var img=old?javax.imageio.ImageIO.read(out.toFile()):
            new java.awt.image.BufferedImage(2*n+60,n+142,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g=img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if(!old){g.setColor(new java.awt.Color(0x122a33));g.fillRect(0,0,img.getWidth(),img.getHeight());}
        int offset=old?20:40+n;
        for(int i=0;i<96;i++)for(int j=0;j<96;j++) {
            int x=cx+i-48,z=cz+j-48;
            var p=new Pos(x,z);var col=t.column(x,z);
            int shade=Math.clamp(6*(t.column(x-1,z-1).bed()-t.column(x+1,z+1).bed()),-28,28);
            int rgb=((169+shade)<<16)|((193+shade)<<8)|(137+shade);
            if(col.river())rgb=switch(col.top()-col.bed()) {
                case 1 -> 0x8bdbd2;case 2 -> 0x43b7be;case 3 -> 0x20869e;
                case 4 -> 0x116282;default -> 0x103d62;
            };
            else if(t.floodplain.columns.containsKey(p))rgb=col.bed()<col.top()?0x177765:0x689251;
            else if(col.bed()<col.top())rgb=0x679ab0;
            else if(t.braid.bars.containsKey(p))rgb=col.top()>t.column(cx,cz).top()?0xe6b865:0xffdf9a;
            else if(t.gravelFlat.columns.containsKey(p))rgb=0xd8c8ad;
            else if(t.bankRelief.kinds.containsKey(p))rgb=switch(t.bankRelief.kinds.get(p)) {
                case CLIFF -> 0x61636c;case TALUS -> 0x9a918b;
                case LEVEE -> 0xc2a06b;case MARSH -> 0x567953;
            };
            g.setColor(new java.awt.Color(rgb));g.fillRect(offset+i*7,62+j*7,7,7);
        }
        g.setColor(java.awt.Color.WHITE);
        g.setFont(new java.awt.Font("SansSerif",1,24));
        g.drawString(old?"V17.6    /    alpha.13":"V17.7    /    alpha.14",offset,40);
        g.setFont(new java.awt.Font("SansSerif",0,18));
        g.drawString(old?"Seed  "+seed+"     X "+cx+"   Z "+cz+"     96 × 96 blocks":
                "Blue = water depth      Gold = bars      Grey = scarp and rubble",offset,n+96);
        if(!old)g.drawString("Beige = gravel flat      Ochre = levee      Green = wet ground",offset,n+124);
        g.dispose();
        javax.imageio.ImageIO.write(img,"png",out.toFile());
    }
    static RegionalAtlas.Window load(Path path,int u,int v,int radius) throws Exception {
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
        return new RegionalAtlas(climate,62,true,true).window(new RegionalAtlas.Box(u,v,radius));
    }
    public static void main(String[] args)throws Exception {
        run(Path.of(args[0]),Integer.parseInt(args[1]),Integer.parseInt(args[2]),args[3].equals("old"));
    }
}
