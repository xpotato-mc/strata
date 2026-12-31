package dev.xpotato.mc.strata;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import static dev.xpotato.mc.strata.DrainagePlan.*;

/** Offline reader. Keep java.desktop out of production generation. */
public final class DrainageAtlas {
    public static void main(String[] args) throws IOException {
        for(String arg:args) render(Path.of(arg));
    }
    static void render(Path file) throws IOException {
        var lines=Files.readAllLines(file);
        int[] header=parse(lines.getFirst());
        int w=header[0],h=header[1],step=header[2],sea=header[3];
        if(lines.size()!=1+w*h) throw new IOException("incomplete survey "+file);
        var input=new Sample[w*h];
        for(int i=0;i<input.length;i++) {
            var a=parse(lines.get(i+1));
            input[i]=new Sample(a[0],a[1],a[2]>0,a[2]==2);
        }
        var r=solve(w,h,sea,input,240,18);
        DrainageChecks.verify(r,w,sea);
        var cells=r.cells();
        int open=0,unknown=0,rivers=0,closed=0,seaCells=0;
        var types=new EnumMap<Type,Integer>(Type.class);
        for(var l:r.lakes()) types.merge(l.type(),1,Integer::sum);
        var parents=new int[w*h];
        for(var c:cells) {
            if(c.ocean()) seaCells++;
            else if(c.end()==End.UNKNOWN) unknown++;
            else if(c.end()==End.SEA) open++;
            else closed++;
            if(c.river()) { rivers++; parents[c.next()]++; }
        }
        var longest=new ArrayList<Integer>();
        for(int i=0;i<cells.size();i++) if(cells.get(i).river() && parents[i]==0) {
            var path=new ArrayList<Integer>();
            for(int j=i;j>=0;j=cells.get(j).next()) path.add(j);
            if(path.size()>longest.size()) longest=path;
        }
        String seed=file.getFileName().toString().replace(".grid","");
        System.out.printf("%s ocean=%d coastDrainage=%d inland=%d unknown=%d river=%d lakes=%s longest=%d%n",
                seed,seaCells,open,closed,unknown,rivers,types,longest.size());
        var image=new BufferedImage(1440,1030,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x101f2b)); g.fillRect(0,0,1440,1030);
        label(g,"STRATA    /    DRAINAGE STUDY",44,50,27);
        label(g,seed+"    |    "+step+" m grid    |    "+(w-1)*step+" m across",810,48,18);
        label(g,"01   Base elevation & planned drainage",44,99,21);
        label(g,"02   Catchments by outlet",750,99,21);
        int scale=5;
        for(int i=0;i<cells.size();i++) {
            var c=cells.get(i);
            int x=i%w*scale,y=i/w*scale+119;
            float t=(float)Math.clamp((c.ground()-sea)/100.,0.,1.);
            g.setColor(c.ocean()?new Color(0x153e58):new Color(.25f+.65f*t,.39f+.44f*t,.31f+.42f*t));
            g.fillRect(44+x,y,scale,scale);
            g.setColor(c.ocean()?new Color(0x153e58):c.end()==End.UNKNOWN?new Color(0x32414b):
                    Color.getHSBColor((float)((c.basin()*.618034)%1),.46f,c.end()==End.SEA?.74f:.51f));
            g.fillRect(750+x,y,scale,scale);
        }
        for(int i=0;i<cells.size();i++) {
            var c=cells.get(i);
            int x=44+i%w*scale,y=119+i/w*scale;
            if(c.lake()>=0 && c.end()!=End.UNKNOWN) {
                g.setColor(new Color(c.end()==End.CLOSED?0xffb864:0x53beff));
                g.fillRect(x,y,scale,scale);
            }
            if(!c.river()) continue;
            int j=c.next();
            g.setColor(new Color(0x89f7ff));
            g.setStroke(new BasicStroke((float)Math.min(4,Math.sqrt(c.runoff()/220.))));
            g.drawLine(x+2,y+2,46+j%w*scale,121+j/w*scale);
        }
        g.setColor(new Color(0xffffff));
        for(int i:longest) if(cells.get(i).river()) g.fillOval(44+i%w*scale,119+i/w*scale,4,4);
        label(g,"White: profile    Cyan: river    Blue: lake    Amber: closed lake",44,797,16);
        label(g,"Slate: unresolved     Navy: ocean candidate",750,797,16);
        label(g,"03   Longest mapped route   /   sampled water Y by downstream node",44,849,20);
        if(longest.isEmpty()) label(g,"No confirmed channel in this window",44,924,18);
        else {
            int top=cells.get(longest.getFirst()).stage(),bottom=cells.get(longest.getLast()).stage();
            label(g,"Y "+top,44,888,17); label(g,"Y "+bottom,44,989,17);
            g.setStroke(new BasicStroke(3));
            g.setColor(new Color(0x89f7ff));
            int px=121,py=882;
            for(int i=0;i<longest.size();i++) {
                int x=121+1260*i/(longest.size()-1);
                int y=882+100*(top-cells.get(longest.get(i)).stage())/Math.max(1,top-bottom);
                g.drawLine(px,py,x,y); px=x; py=y;
            }
        }
        g.dispose();
        ImageIO.write(image,"png",file.resolveSibling(seed+".png").toFile());
    }
    private static void label(Graphics2D g,String text,int x,int y,int size) {
        g.setColor(new Color(0xe0ecec)); g.setFont(new Font("SansSerif",Font.PLAIN,size));g.drawString(text,x,y);
    }
    private static int[] parse(String line) {
        return Arrays.stream(line.split(" ")).mapToInt(Integer::parseInt).toArray();
    }
}
