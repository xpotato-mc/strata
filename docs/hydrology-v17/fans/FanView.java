package dev.xpotato.mc.strata;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Render the generated surface and the actual sediment horizon along the axis. */
public class FanView {
    static final boolean GORGES=true,CURVES=true;
    public static void main(String[] args)throws Exception {
        for(var arg:args)run(Path.of(arg));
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
        var wide=new RegionalAtlas(climate,62,GORGES,CURVES).window(new RegionalAtlas.Box(0,0,8192));
        var t=wide.terrain();
        for(var r:t.gorges)for(var l:t.fans.links) {
            var start=l.path().getFirst();
            if(!wide.box().contains(start) || !r.at(r.u(start.x(),start.z()),0).equals(start)
                || r.u(start.x(),start.z())<330 || r.u(start.x(),start.z())>335)continue;
            var img=new BufferedImage(800,850,BufferedImage.TYPE_INT_RGB);
            var g=img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(0x142a32));g.fillRect(0,0,800,850);
            g.setColor(Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,20));
            g.drawString(l.flow()==l.diverted()?"Losing stream   /   dry bed":"Partial infiltration   /   perennial channel",20,31);
            g.setFont(new Font("SansSerif",Font.PLAIN,16));
            g.drawString(seed+"     X "+start.x()+"   Z "+start.z()+"     /     Flow to the right",20,57);
            int datum=t.cell(start).y()+6;
            for(int i=0;i<96;i++)for(int j=-32;j<32;j++) {
                int index=304+i-r.u(start.x(),start.z());
                var p=r.at(304+i,j);
                var d=t.fans.material(p);
                var a=t.column(p.x(),p.z());
                int x=16+8*i;
                int colour=a.river()?0x187897:d==null?0x78976f:d.dryBed()?0xa89987:0xdcc595;
                if(d!=null && d.outlet())colour=0x56e6df;
                g.setColor(new Color(colour));g.fillRect(x,74+(j+32)*8,8,8);
                if(index>=0 && index<l.path().size() ? !p.equals(l.path().get(index)) : j!=0)continue;
                for(int k=0;k<23;k++) {
                    int y=datum-k;
                    if(y>a.top())continue;
                    int c0=y>a.bed()?0x249abd:0x5d514b;
                    if(d!=null && y<=a.bed() && y>a.bed()-d.depth())
                        c0=d.aquifer() && y==a.bed()-d.depth()+1?0x56e6df:0xdcc595;
                    g.setColor(new Color(c0));g.fillRect(x,625+8*k,8,8);
                }
            }
            g.setColor(Color.WHITE);
            g.drawString("Plan  /  blue = river     turquoise = return     tan = fan     grey = gravel traces",20,610);
            g.drawString("Section  /  turquoise = buried transfer marker     vertical scale 1 : 1",20,835);
            g.dispose();
            ImageIO.write(img,"png",new File("fan-"+seed+"-"+start.x()+".png"));
        }
    }
}
