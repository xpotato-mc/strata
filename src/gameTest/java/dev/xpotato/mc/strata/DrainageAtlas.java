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
        for(String arg:args) {
            var file=Path.of(arg);
            if(Files.exists(file.resolveSibling(file.getFileName().toString().replace(".grid",".detail")))) compare(file);
            render(file);
        }
    }
    record Grid(DrainageMesh mesh,int width,int step,int sea) {}
    static Grid read(Path file) throws IOException {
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
        return new Grid(mesh,w,step,sea);
    }
    static List<OutletSurvey.Route> detail(Path file,Grid grid) throws IOException {
        var samples=new HashMap<OutletSurvey.Pos,Sample>();
        for(String line:Files.readAllLines(file)) {
            var a=parse(line);
            samples.put(new OutletSurvey.Pos(a[0],a[1]),new Sample(a[2],0,a[3]>0,a[3]==2));
        }
        var survey=new OutletSurvey(grid.mesh,grid.sea,(x,z)->
                Objects.requireNonNull(samples.get(new OutletSurvey.Pos(x,z)),"missing terrain sample"),12000);
        return survey.collect(continents(grid.mesh,grid.sea),grid.width*grid.width);
    }
    private static int state(Cell cell,ChannelProfile.Surface surface) {
        return !cell.river()?0:surface.allowed()?2:1;
    }
    static void compare(Path file) throws IOException {
        var source=read(file);
        int w=source.width,sea=source.sea;
        long seed=Long.parseLong(file.getFileName().toString().replace(".grid",""));
        var raw=continents(source.mesh,sea);
        var original=ChannelProfile.solve(source.mesh,raw,sea);
        var routes=detail(file.resolveSibling(seed+".detail"),source);
        for(int mode=0;mode<6;mode++) {
            var grid=read(file);
            var mesh=grid.mesh;
            mesh.connect(routes,mode==4 || (mode&1)!=0,mode>=2);
            long start=System.nanoTime();
            var r=mode==4?integrated(mesh,sea):continents(mesh,sea);
            if(mode==5) {
                var chosen=BasinChecks.replay(file);
                mesh=chosen.mesh();
                r=chosen.plan();
                var merged=new ArrayList<>(routes);
                merged.addAll(chosen.accepted());
                routes=List.copyOf(merged);
            }
            var grades=ChannelProfile.solve(mesh,r,sea);
            long time=System.nanoTime()-start;
            DrainageChecks.verify(r,w,sea,mesh);
            DrainageChecks.checkCurves(mesh,r,new ChannelCurve(mesh,r,seed,sea),sea);
            int[][] diff=new int[3][3];
            int basins=0,unknown=0,seaLost=0,wetLost=0,landLost=0;
            for(int i=0;i<w*w;i++) {
                var old=raw.cells().get(i);
                var c=r.cells().get(i);
                diff[state(old,original.get(i))][state(c,grades.get(i))]++;
                if(state(old,original.get(i))==2 && !c.river()) {
                    if(c.ocean()) seaLost++;
                    else if(mesh.at(i).sample().wet()) wetLost++;
                    else landLost++;
                }
                if(old.river() && c.river() && c.basin()!=old.basin()) basins++;
                if(c.end()==End.UNKNOWN) unknown++;
            }
            System.out.printf(Locale.ROOT,"%s %d %d routes=%d/%d ok=%d held=%d fixed=%d lost=%d gone=%d new=%d newHeld=%d basin=%d unknown=%d ms=%.1f%n",
                mode==5?"V6C":mode==4?"V6A":"CONTROL",seed,mode,routes.stream().filter(v->!v.ocean()).count(),routes.stream().filter(OutletSurvey.Route::ocean).count(),
                diff[0][2]+diff[1][2]+diff[2][2],diff[0][1]+diff[1][1]+diff[2][1],diff[1][2],diff[2][0]+diff[2][1],
                diff[1][0],diff[0][2],diff[0][1]+diff[2][1],basins,unknown,time/1e6);
            if(mode==3 || mode==4) {
                raw=r;
                original=grades;
            }
            if(mode==5) {
                System.out.println("CHANGES "+seed+" sea="+seaLost+" wet="+wetLost+" dry="+landLost);

                var snapshot=DrainageSnapshot.capture(seed,45,sea,mesh,r,routes);
                Path cache=file.resolveSibling(seed+".cache");
                start=System.nanoTime();
                snapshot.save(cache);
                long write=System.nanoTime()-start;
                var times=new long[21];
                for(int k=0;k<times.length;k++) {
                    start=System.nanoTime();
                    var loaded=DrainageSnapshot.load(cache,seed,45,sea).orElseThrow();
                    times[k]=System.nanoTime()-start;
                    if(!snapshot.equals(loaded)) throw new AssertionError("cache mismatch");
                }
                var lookup=new HashMap<OutletSurvey.Pos,Sample>();
                for(int i=0;i<mesh.size();i++) {
                    var p=mesh.at(i);
                    lookup.put(new OutletSurvey.Pos(p.x(),p.z()),p.sample());
                }
                for(var suffix:List.of(".detail",".gaps")) for(var line:Files.readAllLines(file.resolveSibling(seed+suffix))) {
                    var a=parse(line);
                    lookup.putIfAbsent(new OutletSurvey.Pos(a[0],a[1]),new Sample(a[2],0,a[3]>0,a[3]==2));
                }
                var replay=DrainageSnapshot.plan(seed,45,sea,(x,z)->
                        Objects.requireNonNull(lookup.get(new OutletSurvey.Pos(x,z))));
                if(!snapshot.equals(replay)) throw new AssertionError("startup planner diverged");
                var hot=DrainageSnapshot.open(cache,seed,45,sea,()->{ throw new AssertionError("recomputed cache"); });
                if(!hot.equals(replay)) throw new AssertionError("reloaded plan diverged");
                Arrays.sort(times);
                System.out.printf(Locale.ROOT,"CACHE %d bytes=%d write=%.2f load=%.2f p95=%.2f%n",
                        seed,Files.size(cache),write/1e6,times[10]/1e6,times[19]/1e6);
            }
        }
    }
    static void render(Path file) throws IOException {
        var grid=read(file);
        int w=grid.width(),h=w,step=grid.step(),sea=grid.sea();
        String seed=file.getFileName().toString().replace(".grid","");
        var detailFile=file.resolveSibling(seed+".detail");
        var gridForComparison=read(file).mesh;
        var repaired=Files.exists(detailFile)?BasinChecks.replay(file):null;
        var mesh=repaired==null?grid.mesh():repaired.mesh();
        var r=repaired==null?integrated(mesh,sea):repaired.plan();
        DrainageChecks.verify(r,w,sea,mesh);
        var cells=r.cells();
        var curves=new ChannelCurve(mesh,r,Long.parseLong(seed),sea);
        var surface=ChannelProfile.solve(mesh,r,sea);
        int bends=DrainageChecks.checkCurves(mesh,r,curves,sea);
        var old=solve(gridForComparison,sea,240,18,6);
        var untreated=continents(gridForComparison,sea,false);
        int changes=0;
        for(int i=0;i<w*h;i++) if(untreated.cells().get(i).next()!=cells.get(i).next()) changes++;
        System.out.printf("seed=%s generic=%s dedicated=%s rerouted=%d curves=%d%n",
                seed,metrics(gridForComparison,old,w*h,sea),metrics(gridForComparison,untreated,w*h,sea),changes,bends);
        int open=0,unknown=0,rivers=0,closed=0,seaCells=0;
        var types=new EnumMap<Type,Integer>(Type.class);
        for(var l:r.lakes()) if(l.cells().stream().anyMatch(i->i<w*h)) types.merge(l.type(),1,Integer::sum);
        var parents=new int[cells.size()];
        int held=0,existing=0,marineRiver=0;
        for(int i=0;i<w*h;i++) {
            if(cells.get(i).lake()>=0 && !surface.get(i).allowed()) held++;
            if(cells.get(i).river() && surface.get(i).allowed() && mesh.at(i).sample().wet()) {
                existing++;
                if(mesh.at(i).sample().marine()) marineRiver++;
            }
        }
        System.out.printf("heldLakeCells=%d wetChannels=%d marineChannels=%d%n",held,existing,marineRiver);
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
        label(g,"STRATA    /    CONTINENTS & DEEP OCEAN",44,50,27);
        label(g,seed+"    |    "+step+" m grid    |    "+(w-1)*step+" m across",810,48,18);
        label(g,"01   Strata terrain & planned drainage",44,99,21);
        label(g,"02   Catchments by outlet",750,99,21);
        int scale=5;
        for(int i=0;i<w*h;i++) {
            var c=cells.get(i);
            int x=i%w*scale,y=i/w*scale+119;
            float t=(float)Math.clamp((c.ground()-sea)/100.,0.,1.);
            float depth=(float)Math.clamp((sea-c.ground())/100.,0.,1.);
            g.setColor(c.ocean()?new Color(.06f,.35f-.22f*depth,.50f-.24f*depth):
                    new Color(.25f+.65f*t,.39f+.44f*t,.31f+.42f*t));
            g.fillRect(44+x,y,scale,scale);
            g.setColor(c.ocean()?new Color(0x153e58):c.end()==End.UNKNOWN?new Color(0x32414b):
                    Color.getHSBColor((float)((c.basin()*.618034)%1),.46f,c.end()==End.SEA?.74f:.51f));
            g.fillRect(750+x,y,scale,scale);
        }
        for(int i=0;i<w*h;i++) {
            var c=cells.get(i);
            int x=44+i%w*scale,y=119+i/w*scale;
            if(mesh.at(i).sample().wet() && !c.ocean()) {
                g.setColor(new Color(0x32678b));
                g.fillRect(x,y,scale,scale);
            }
            if(c.lake()>=0 && !surface.get(i).allowed()) {
                g.setColor(new Color(0x725675));
                g.fillRect(750+i%w*scale,y,scale,scale);
            }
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
            if(arc==null) {
                var measured=mesh.route(i,j);
                if(measured!=null) {
                    var line=new java.awt.geom.Path2D.Double();
                    for(var p:measured.path()) {
                        double a=44+w*scale*.5+(double)scale*p.x()/step,b=119+h*scale*.5+(double)scale*p.z()/step;
                        if(line.getCurrentPoint()==null) line.moveTo(a,b); else line.lineTo(a,b);
                    }
                    g.setColor(new Color(0xffcf72));
                    g.draw(line);
                }
                continue;
            }
            var path=new java.awt.geom.Path2D.Double();
            double cx=44+w*scale*.5,cz=119+h*scale*.5,k=(double)scale/step;
            path.moveTo(cx+k*arc.start().x(),cz+k*arc.start().z());
            path.curveTo(cx+k*arc.a().x(),cz+k*arc.a().z(),cx+k*arc.b().x(),cz+k*arc.b().z(),
                    cx+k*arc.end().x(),cz+k*arc.end().z());
            g.draw(path);
        }
        g.setColor(new Color(0xffffff));
        for(int i:longest) if(i<w*h && curves.arc(i)!=null) g.fillOval(44+i%w*scale,119+i/w*scale,4,4);
        label(g,"White: profile    Cyan: river    Blue: lake    Amber: closed    Steel: existing",44,797,16);
        label(g,"Slate: unknown    Navy: sea    Purple: lake on hold    Coral: river on hold",750,797,16);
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
    private static String metrics(DrainageMesh mesh,Result result,int count,int sea) {
        int river=0,blocked=0,unresolved=0;
        var surface=ChannelProfile.solve(mesh,result,sea);
        for(int i=0;i<count;i++) {
            var c=result.cells().get(i);
            if(c.end()==End.UNKNOWN) unresolved++;
            if(c.river()) {
                river++;
                if(!surface.get(i).allowed()) blocked++;
            }
        }
        return river+"/"+blocked+"/"+unresolved;
    }
    private static void label(Graphics2D g,String text,int x,int y,int size) {
        g.setColor(new Color(0xe0ecec)); g.setFont(new Font("SansSerif",Font.PLAIN,size));g.drawString(text,x,y);
    }
    private static int[] parse(String line) {
        return Arrays.stream(line.split(" ")).mapToInt(Integer::parseInt).toArray();
    }
}
