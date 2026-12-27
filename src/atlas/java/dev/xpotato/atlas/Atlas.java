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

    public static void main(String[] args) throws IOException,InterruptedException,java.util.concurrent.ExecutionException {
        boolean tiles=(args.length==6 || args.length==7) && args[5].equals("tiles");
        boolean local=tiles || args.length==6 && args[5].equals("local");
        if(args.length>5 && !local) throw new IllegalArgumentException("seed [pixels [centerX [centerZ [directory [local|tiles [snapshot.tsv]]]]]]");
        long seed=args.length==0 ? 42 : Long.parseLong(args[0]);
        SiteProfile.Geology geology=args.length==7?GeologySamples.read(Path.of(args[6]),seed):SiteProfile.Geology.UNKNOWN;
        int n=args.length<2 ? 512 : Integer.parseInt(args[1]);
        int x=args.length<3 ? 0 : Integer.parseInt(args[2]);
        int z=args.length<4 ? 0 : Integer.parseInt(args[3]);
        if(n<128 || n>1024 || n%2!=0 || Math.abs((long)x)>29_900_000 || Math.abs((long)z)>29_900_000)
            throw new IllegalArgumentException("even size 128..1024, center within ±29900000");
        Path dir=Path.of(args.length<5?"preview":args[4]);
        Files.createDirectories(dir);
        if(local && (x%64!=0 || z%64!=0)) throw new IllegalArgumentException("align centre to 64 m");
        int pad=tiles ? 1 : local ? LocalFlow.PAD : PAD;
        var w=new Watershed(n+2*pad);
        int x0=x-n*32,z0=z-n*32;
        if(tiles) TileSurvey.render(w,seed,x0,z0);
        else {
            w.sample(seed,x0-pad*64,z0-pad*64,64);
            if(local) new LocalFlow(w).route(); else w.route();
        }
        var image=new BufferedImage(n,n,BufferedImage.TYPE_INT_RGB);
        int sea=0,river=0,lake=0,falls=0,springs=0;
        String name=(tiles?"tiles-":local?"flow-":"atlas-")+seed+"-"+n+"-"+x+"-"+z;
        String template;
        try(var in=Atlas.class.getResourceAsStream("/viewer.html")) {
            template=new String(in.readAllBytes(),StandardCharsets.UTF_8);
        }
        var html=template.replace("@LOCAL@",Boolean.toString(local)).replace("@SIZE@",Integer.toString(n)).replace("@SEED@",Long.toString(seed))
                .replace("@X@",Integer.toString(x0)).replace("@Z@",Integer.toString(z0));
        int marker=html.indexOf("@DATA@");
        var terrain=new Relief(seed);
        try(var file=new BufferedOutputStream(Files.newOutputStream(dir.resolve(name+".html")));
            var sites=tiles?Files.newBufferedWriter(dir.resolve(name+"-sites.csv")):null) {
            if(tiles) sites.write("x,z,fall_candidate,max_downhill_grade,spring_status\n");
            file.write(html.substring(0,marker).getBytes(StandardCharsets.UTF_8));
            var out=new DataOutputStream(new BufferedOutputStream(Base64.getEncoder().wrap(file)));
            for(int j=0;j<n;j++) for(int k=0;k<n;k++) {
                int i=(j+pad)*w.side+k+pad;
                int c=color(w,i);
                boolean stream=!w.sea(i) && w.water[i]<=w.ground[i]+5 && w.area[i]>=(local?LocalFlow.CAP:150);
                if(w.sea(i)) sea++;
                else if(w.water[i]>w.ground[i]+5) lake++;
                else if(stream) river++;
                int flags=tiles?w.order[i]:local?LocalFlow.features(w,i):0;
                if(tiles && flags!=0) {
                    int bx=x0+k*64,bz=z0+j*64;
                    var profile=SiteProfile.inspect(terrain,geology,bx,bz,w.direction[i],flags);
                    sites.write(bx+","+bz+","+((flags&1)!=0)+","+profile.maxGrade()+","+profile.spring()+"\n");
                }
                if((flags&1)!=0) falls++;
                if((flags&2)!=0) springs++;
                image.setRGB(k,j,(flags&1)!=0?0xffbe5c:flags!=0?0xf3f9e1:stream?0x69d5ee:c);
                // One 12-byte record per visible location, always aligned to a Base64 triplet.
                out.writeInt(c<<8 | (w.direction[i]&255));
                out.writeShort(w.ground[i]); out.writeShort(w.water[i]); out.writeInt(w.area[i] | (flags<<24));
            }
            out.flush();
            file.write(html.substring(marker+6).getBytes(StandardCharsets.UTF_8));
        }
        if(local) System.out.println("candidate falls="+falls+" springs="+springs);
        if(tiles) RiverExport.write(dir.resolve(name+"-rivers.zip"),w,seed,x0,z0);
        ImageIO.write(image,"png",dir.resolve(name+".png").toFile());
        System.out.printf(Locale.ROOT,"%s | %.1f%% sea | %.1f%% lakes | %d stream cells%n",
                name,100.*sea/(n*n),100.*lake/(n*n),river);
    }
}
