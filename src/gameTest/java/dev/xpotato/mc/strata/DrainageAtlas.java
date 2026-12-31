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
        String seed=file.getFileName().toString().replace(".grid","");
        var mesh=new DrainageMesh(w,step,input);
        for(int spacing:new int[]{256,1024}) {
            var ring=Files.readAllLines(file.resolveSibling(seed+"."+spacing+".ring"));
            int[] rh=parse(ring.getFirst());
            if(rh[0]!=rh[1] || rh[2]!=spacing || rh[3]!=sea || ring.size()!=1+rh[0]*rh[1])
                throw new IOException("misaligned ring "+seed);
            Sample[] outer=new Sample[ring.size()-1];
            for(int i=0;i<outer.length;i++) if(!ring.get(i+1).startsWith("- ")) {
                var a=parse(ring.get(i+1));
                outer[i]=new Sample(a[0],a[1],a[2]>0,a[2]==2);
            }
            mesh.surround(rh[0],spacing,outer);
        }
        var r=solve(mesh,sea,240,18,6);
        DrainageChecks.verify(r,w,sea,mesh);
        var cells=r.cells();
        var curves=new ChannelCurve(mesh,r,Long.parseLong(seed),sea);
        var surface=ChannelProfile.solve(mesh,r,sea);
        int bends=DrainageChecks.checkCurves(mesh,r,curves,sea);
        int baseline=(int)solve(w,h,sea,input,240,18).cells().stream().filter(c->c.end()==End.UNKNOWN).count();
        int original=(int)solve(mesh,sea,240,18,2).lakes().stream()
                .filter(l->l.cells().stream().anyMatch(i->i<w*h)).count();
        System.out.printf("seed=%s baselineUnknown=%d unfilteredLakes=%d curves=%d%n",seed,baseline,original,bends);
        int open=0,unknown=0,rivers=0,closed=0,seaCells=0;
        var types=new EnumMap<Type,Integer>(Type.class);
        for(var l:r.lakes()) if(l.cells().stream().anyMatch(i->i<w*h)) types.merge(l.type(),1,Integer::sum);
        var parents=new int[cells.size()];
        int rejected=0;
        for(int i=0;i<cells.size();i++) if(cells.get(i).river()) {
            if(surface.get(i).allowed()) parents[cells.get(i).next()]++;
            else if(i<w*h) rejected++;
        }
        for(var c:cells.subList(0,w*h)) {
            if(c.ocean()) seaCells++;
            else if(c.end()==End.UNKNOWN) unknown++;
            else if(c.end()==End.SEA) open++;
            else closed++;
            if(c.river()) rivers++;
        }
        var longest=new ArrayList<Integer>();
        for(int i=0;i<w*h;i++) if(cells.get(i).river() && surface.get(i).allowed() && parents[i]==0) {
            var path=new ArrayList<Integer>();
            for(int j=i;j>=0;j=cells.get(j).next()) {
                path.add(j);
                if(j>=w*h) break;
            }
            if(path.size()>longest.size()) longest=path;
        }
        System.out.printf("%s ocean=%d coastDrainage=%d inland=%d unknown=%d river=%d rejected=%d lakes=%s longest=%d%n",
                seed,seaCells,open,closed,unknown,rivers,rejected,types,longest.size());
        var image=new BufferedImage(1440,1030,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x101f2b)); g.fillRect(0,0,1440,1030);
        label(g,"STRATA    /    DRAINAGE STUDY",44,50,27);
        label(g,seed+"    |    "+step+" m grid    |    "+(w-1)*step+" m across",810,48,18);
        label(g,"01   Base elevation & planned drainage",44,99,21);
        label(g,"02   Catchments by outlet",750,99,21);
        int scale=5;
        for(int i=0;i<w*h;i++) {
            var c=cells.get(i);
            int x=i%w*scale,y=i/w*scale+119;
            float t=(float)Math.clamp((c.ground()-sea)/100.,0.,1.);
            g.setColor(c.ocean()?new Color(0x153e58):new Color(.25f+.65f*t,.39f+.44f*t,.31f+.42f*t));
            g.fillRect(44+x,y,scale,scale);
            g.setColor(c.ocean()?new Color(0x153e58):c.end()==End.UNKNOWN?new Color(0x32414b):
                    Color.getHSBColor((float)((c.basin()*.618034)%1),.46f,c.end()==End.SEA?.74f:.51f));
            g.fillRect(750+x,y,scale,scale);
        }
        for(int i=0;i<w*h;i++) {
            var c=cells.get(i);
            int x=44+i%w*scale,y=119+i/w*scale;
            if(c.lake()>=0 && surface.get(i).allowed()) {
                g.setColor(new Color(c.end()==End.CLOSED?0xffb864:0x53beff));
                g.fillRect(x,y,scale,scale);
            }
            if(!c.river()) continue;
            if(!surface.get(i).allowed()) {
                g.setColor(new Color(0xff987d));
                g.fillRect(750+i%w*scale+1,y+1,3,3);
                continue;
            }
            int j=c.next();
            if(j>=w*h) continue;
            g.setColor(new Color(0x89f7ff));
            g.setStroke(new BasicStroke((float)Math.min(4,Math.sqrt(c.runoff()/220.))));
            var arc=curves.arc(i);
            if(arc==null) continue;
            var path=new java.awt.geom.Path2D.Double();
            double cx=44+w*scale*.5,cz=119+h*scale*.5,k=(double)scale/step;
            path.moveTo(cx+k*arc.start().x(),cz+k*arc.start().z());
            path.curveTo(cx+k*arc.a().x(),cz+k*arc.a().z(),cx+k*arc.b().x(),cz+k*arc.b().z(),
                    cx+k*arc.end().x(),cz+k*arc.end().z());
            g.draw(path);
        }
        g.setColor(new Color(0xffffff));
        for(int i:longest) if(i<w*h && curves.arc(i)!=null) g.fillOval(44+i%w*scale,119+i/w*scale,4,4);
        label(g,"White: profile    Cyan: river    Blue: lake    Amber: closed lake",44,797,16);
        label(g,"Slate: unresolved    Navy: ocean candidate    Coral: grade rejected",750,797,16);
        label(g,"03   Longest local path   /   sampled water Y by downstream node",44,849,20);
        if(longest.isEmpty()) label(g,"No confirmed channel in this window",44,924,18);
        else {
            int top=surface.get(longest.getFirst()).y(),bottom=surface.get(longest.getLast()).y();
            label(g,"Y "+top,44,888,17); label(g,"Y "+bottom,44,989,17);
            g.setStroke(new BasicStroke(3));
            g.setColor(new Color(0x89f7ff));
            int px=121,py=882;
            for(int i=0;i<longest.size();i++) {
                int x=121+1260*i/(longest.size()-1);
                int y=882+100*(top-surface.get(longest.get(i)).y())/Math.max(1,top-bottom);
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
