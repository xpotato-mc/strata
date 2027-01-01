package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
public final class CascadeView {
    private static void run(Path path,int x0,int z0,int col,java.awt.Graphics2D pen) throws Exception {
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
        var f=Files.createTempFile("gorge-", ".png");
        try {
            GorgeView.draw(t,r,f.toFile());
            pen.drawImage(javax.imageio.ImageIO.read(f.toFile()),16+col*496,60,480,320,null);
        } finally {Files.deleteIfExists(f);}
        int left=16+col*496;
        int y0=t.column(x0,z0).top();
        int upper=t.fallingTop(x0,z0);
        pen.setColor(new java.awt.Color(0xcce3e6));pen.fillRect(left,437,480,207);
        for(int k=-6;k<114;k++) {
            var p=r.at(r.lip()+1+k,0);
            var c0=t.column(p.x(),p.z());
            int top=Math.max(c0.top(),t.fallingTop(p.x(),p.z()));
            int x=left+(k+6)*4;
            int bottom=453+3*(upper-c0.bed());
            pen.setColor(new java.awt.Color(0x917e6b));
            if(bottom<644)pen.fillRect(x,bottom,4,644-bottom);
            pen.setColor(new java.awt.Color(0x177592));
            int surface=453+3*(upper-c0.top());
            pen.fillRect(x,surface,4,bottom-surface);
            pen.setColor(new java.awt.Color(0x50b9de));pen.fillRect(x,453+3*(upper-top),4,3*(top-c0.top()));
            for(int v=-8;v<=8;v++) {
                var q=r.at(r.lip()+1+k,v);
                var tile=t.column(q.x(),q.z());
                int depth=tile.top()-tile.bed();
                int rgb=!tile.river()?0xaca390:depth<=1?0x73c5ce:depth<=2?0x288fa9:depth<=4?0x156581:0x073758;
                pen.setColor(new java.awt.Color(rgb));pen.fillRect(x,658+4*(v+8),4,4);
            }
        }
        pen.setColor(java.awt.Color.WHITE);
        pen.setFont(new java.awt.Font("SansSerif",1,22));
        pen.drawString(r.valley().name()+"    /    "+(upper-y0)+(r.lowerLift()==0?" m":" + "+(t.fallingTop(r.at(r.footLip()+1,0).x(),r.at(r.footLip()+1,0).z())-t.column(r.at(r.footLip()+1,0).x(),r.at(r.footLip()+1,0).z()).top())+" m"),16+col*496,40);
        pen.setFont(new java.awt.Font("SansSerif",0,16));
        pen.drawString("Seed "+seed+"     X "+x0+"    Z "+z0,16+col*496,412);
    }
    public static void main(String[] args)throws Exception {
        var image=new java.awt.image.BufferedImage(1504,734,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var pen=image.createGraphics();
        pen.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        pen.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        pen.setColor(new java.awt.Color(0x112433));pen.fillRect(0,0,1504,734);
        var dir=Path.of("build/hydro-survey/hydrology");
        run(dir.resolve("3153243115628326228.climate15"),7713,2624,0,pen);
        run(dir.resolve("-3846172975890130645.climate15"),-6692,-5568,1,pen);
        run(dir.resolve("4993134318917478869.climate15"),-4634,-4544,2,pen);
        pen.dispose();
        javax.imageio.ImageIO.write(image,"png",new File("docs/hydrology-v17/cascades/examples.png"));
    }
}
