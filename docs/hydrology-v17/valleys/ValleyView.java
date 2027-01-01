package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
public final class ValleyView {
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
        pen.setColor(java.awt.Color.WHITE);
        pen.setFont(new java.awt.Font("SansSerif",1,22));
        pen.drawString(r.valley().name(),16+col*496,40);
        pen.setFont(new java.awt.Font("SansSerif",0,16));
        pen.drawString("Seed "+seed+"     X "+x0+"    Z "+z0,16+col*496,412);
    }
    public static void main(String[] args)throws Exception {
        var image=new java.awt.image.BufferedImage(1504,436,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var pen=image.createGraphics();
        pen.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        pen.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        pen.setColor(new java.awt.Color(0x112433));pen.fillRect(0,0,1504,436);
        var dir=Path.of("build/hydro-survey/hydrology");
        run(dir.resolve("-3846172975890130645.climate15"),-6656,-3609,0,pen);
        run(dir.resolve("-3846172975890130645.climate15"),-6692,-5568,1,pen);
        run(dir.resolve("-731.climate15"),-5696,-5726,2,pen);
        pen.dispose();
        javax.imageio.ImageIO.write(image,"png",new File("docs/hydrology-v17/valleys/examples.png"));
    }
}
