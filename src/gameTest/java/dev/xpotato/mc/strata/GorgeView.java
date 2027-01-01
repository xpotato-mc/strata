package dev.xpotato.mc.strata;

import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;

/** Diagnostic software projection of actual columns with illustrative colours.
 * Camera on the downstream side, looking back toward the lip. */
final class GorgeView {
    static void draw(AtlasTerrain t,Highlands.Ridge r,File out) throws IOException {
        int size=400,mid=size/2;
        int[] bed=new int[size*size],water=bed.clone(),top=bed.clone();
        for(int u=-mid;u<mid;u++) for(int v=-mid;v<mid;v++) {
            var p=r.at(r.lip()+1+u,v);
            int i=(u+mid)*size+v+mid;
            var c=t.column(p.x(),p.z());
            bed[i]=c.bed(); water[i]=c.top(); top[i]=Math.max(water[i],t.fallingTop(p.x(),p.z()));
        }
        int offset=t.curved()?r.footLip()-r.lip():0;
        int pool=water[(mid+offset)*size+mid];
        BufferedImage image=new BufferedImage(1200,800,BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<800;y++) for(int x=0;x<1200;x++) {
            double slope=(399.5-y)/765-(offset>0?.12:0), right=(x-599.5)/765;
            double u=62.5,v=6.5,h=pool+(offset>0?26:21);
            double du=-1,dv=right-6.0/62;
            int color=0xbdd6db,face=0;
            for(int k=0;k<800;k++) {
                int a=(int)Math.floor(u)+mid,b=(int)Math.floor(v)+mid;
                if(a<1 || a>=size-1 || b<1 || b>=size-1) break;
                int i=a*size+b,yy=(int)Math.floor(h);
                if(yy<=top[i]) {
                    int noise=Math.floorMod((a*53713^b*4969^yy*4093),13)-6;
                    double light=(face==0?1:face==1?.83:dv>0?.68:.52);
                    int base=0x958b81;
                    if(yy>bed[i]) {
                        base=yy>water[i]?0xb2ecfa:0x297997;
                        light=yy>water[i]?1.0:.93;
                    } else {
                        if(Math.floorMod(yy+(int)Math.round(1.7*Math.sin(a*.13+b*.08)),13)<2) base=0x796f67;
                        int occ=0;
                        for(int j=1;j<=24 && a+j<size && b+j<size;j++)
                            if(bed[i+j*size+j]>yy+1+j*.8){occ++;break;}
                        if(occ>0) light*=.72;
                    }
                    double fog=Math.clamp((62.5-u)/350.0,0,.7);
                    color=0;
                    for(int shift=0;shift<24;shift+=8) {
                        double ch=((base>>shift)&255)*light+noise;
                        color|=(int)Math.clamp(ch*(1-fog)+((0xbdd6db>>shift)&255)*fog,0,255)<<shift;
                    }
                    break;
                }
                double tu=(Math.floor(u)-u)/du;
                double tv=(Math.floor(v)+(dv>0?1:0)-v)/dv;
                double th=(Math.floor(h)+(slope>0?1:0)-h)/slope;
                double step=Math.min(tu,Math.min(tv,th));
                face=step==th?0:step==tu?1:2;
                step+=1e-6;
                u+=du*step;v+=dv*step;h+=slope*step;
            }
            image.setRGB(x,y,color);
        }
        ImageIO.write(image,"png",out);
    }
}
