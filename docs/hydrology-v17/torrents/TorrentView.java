package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
public final class TorrentView {
    private static void run(Path path,int x0,int z0,boolean old,java.awt.Graphics2D pen) throws Exception {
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
        var area=new RegionalAtlas.Box(Math.floorDiv(x0,64)*64,Math.floorDiv(z0,64)*64,320);
        var t=new RegionalAtlas(climate,62,true,true).window(area).terrain();
        var r=new Highlands(climate,62).at(x0,z0);
        if(t.fallingTop(x0,z0)<62)throw new AssertionError();
        pen.setColor(new java.awt.Color(0x142832));
        pen.fillRect(0,0,1408,406);
        pen.setColor(new java.awt.Color(0xf1f6f4));
        pen.setFont(new java.awt.Font("SansSerif",1,24));
        pen.drawString(old?"01   /   0.64.0-alpha.7":"02   /   0.64.0-alpha.8",32,42);
        pen.setFont(new java.awt.Font("SansSerif",0,18));
        pen.drawString("Seed  "+seed+"      X "+x0+"   Z "+z0+"      /      112 blocks downstream",600,42);
        for(int j=-13;j<=13;j++)for(int i=0;i<112;i++) {
            int u=r.footLip()+1+i;
            var p=r.at(u,j);
            var c0=t.column(p.x(),p.z());
            int x=32+i*12,y=78+(j+13)*11;
            boolean stone=!old && t.rocks.containsKey(p);
            int depth=c0.top()-c0.bed();
            int color=stone?0x666d71:0xd5cbb9;
            if(c0.river())color=depth<2?0x70c6c7:depth<3?0x389eac:depth<5?0x196e87:0x144260;
            var tint=new java.awt.Color(color);
            if(!c0.river()) {
                var n=r.at(u-1,j-1);
                int delta=c0.bed()-t.column(n.x(),n.z()).bed();
                if(delta<0)tint=tint.darker();
                if(delta>0 && stone)tint=tint.brighter();
            }
            pen.setColor(tint.darker());
            pen.fillRect(x,y,12,11);
            pen.setColor(tint);
            pen.fillRect(x,y,12,stone?9:11);
        }
    }
    public static void main(String[] args)throws Exception {
        boolean old=args[0].equals("before");
        var im=new java.awt.image.BufferedImage(1408,old?406:812,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g=im.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if(!old) {
            g.drawImage(javax.imageio.ImageIO.read(new File(args[1])),0,0,null);
            g.translate(0,406);
        }
        run(Path.of("build/hydro-survey/hydrology/3153243115628326228.climate15"),7713,2624,old,g);
        g.dispose();
        javax.imageio.ImageIO.write(im,"png",new File(old?args[1]:"docs/hydrology-v17/torrents/compare.png"));
    }
}
