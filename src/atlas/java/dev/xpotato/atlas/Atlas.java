package dev.xpotato.atlas;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Base64;
import java.util.Locale;
import javax.imageio.ImageIO;

/** Standalone preview tool, deliberately absent from the Minecraft JAR. */
public final class Atlas {
    static final int PAD=32;
    private static final int[] STOPS={-2770,-1450,-500,-120,-1,0,45,190,480,900,1300,1700,2120,2460};
    private static final int[] RGB={0x07172f,0x103556,0x146489,0x3099a0,0x93d5c4,0xeee2ac,0xb4c87d,0x6f9f66,
            0x40765b,0x587452,0xab995d,0x99745e,0xc9c5bb,0xf9f8ec};
    private static int channel(int a,int b,int shift,double t,double shade) {
        double lo=(a>>>shift)&255;
        return (int)Math.max(0,Math.min(255,(lo+(((b>>>shift)&255)-lo)*t)*shade))<<shift;
    }
    static int color(Watershed w,int i) {
        int y=w.ground[i];
        double shade=1+.32*Math.tanh((w.ground[i+1]+w.ground[i+w.side]
                -w.ground[i-1]-w.ground[i-w.side])/130.);
        if(!w.sea(i) && w.water[i]>y+5) return 0x438eab;
        int k=1;
        while(k<STOPS.length-1 && y>=STOPS[k]) k++;
        int a=RGB[k-1],b=RGB[k];
        double t=(double)(y-STOPS[k-1])/(STOPS[k]-STOPS[k-1]);
        return channel(a,b,16,t,shade)|channel(a,b,8,t,shade)|channel(a,b,0,t,shade);
    }

    public static void main(String[] args) throws IOException {
        if(args.length>5) throw new IllegalArgumentException("seed [pixels [centerX [centerZ [directory]]]]");
        long seed=args.length==0 ? 42 : Long.parseLong(args[0]);
        int n=args.length<2 ? 512 : Integer.parseInt(args[1]);
        int x=args.length<3 ? 0 : Integer.parseInt(args[2]);
        int z=args.length<4 ? 0 : Integer.parseInt(args[3]);
        if(n<128 || n>1024 || n%2!=0 || Math.abs((long)x)>29_900_000 || Math.abs((long)z)>29_900_000)
            throw new IllegalArgumentException("even size 128..1024, center within ±29900000");
        Path dir=Path.of(args.length<5?"preview":args[4]);
        Files.createDirectories(dir);
        var w=new Watershed(n+2*PAD);
        int x0=x-n*32,z0=z-n*32;
        w.sample(seed,x0-PAD*64,z0-PAD*64,64);
        w.route();
        var image=new BufferedImage(n,n,BufferedImage.TYPE_INT_RGB);
        int sea=0,river=0,lake=0;
        String name="atlas-"+seed+"-"+n+"-"+x+"-"+z;
        String template;
        try(var in=Atlas.class.getResourceAsStream("/viewer.html")) {
            template=new String(in.readAllBytes(),StandardCharsets.UTF_8);
        }
        var html=template.replace("@SIZE@",Integer.toString(n)).replace("@SEED@",Long.toString(seed))
                .replace("@X@",Integer.toString(x0)).replace("@Z@",Integer.toString(z0));
        int marker=html.indexOf("@DATA@");
        try(var file=new BufferedOutputStream(Files.newOutputStream(dir.resolve(name+".html")))) {
            file.write(html.substring(0,marker).getBytes(StandardCharsets.UTF_8));
            var out=new DataOutputStream(new BufferedOutputStream(Base64.getEncoder().wrap(file)));
            for(int j=0;j<n;j++) for(int k=0;k<n;k++) {
                int i=(j+PAD)*w.side+k+PAD;
                int c=color(w,i);
                boolean stream=!w.sea(i) && w.water[i]<=w.ground[i]+5 && w.area[i]>=150;
                if(w.sea(i)) sea++;
                else if(w.water[i]>w.ground[i]+5) lake++;
                else if(stream) river++;
                image.setRGB(k,j,stream?0x69d5ee:c);
                // One 12-byte record per visible location, always aligned to a Base64 triplet.
                out.writeInt(c<<8 | (w.direction[i]&255));
                out.writeShort(w.ground[i]); out.writeShort(w.water[i]); out.writeInt(w.area[i]);
            }
            out.flush();
            file.write(html.substring(marker+6).getBytes(StandardCharsets.UTF_8));
        }
        ImageIO.write(image,"png",dir.resolve(name+".png").toFile());
        System.out.printf(Locale.ROOT,"%s | %.1f%% sea | %.1f%% lakes | %d stream cells%n",
                name,100.*sea/(n*n),100.*lake/(n*n),river);
    }
}
