package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

public final class RegionalAudit {
    // Reproduce the alpha.18 plains report. Count only land samples and
    // incoming links actually inside the survey, not adjacent cached trees.
    static void plainsReport(RegionalAtlas.Window view,boolean enforce) {
        var t=view.terrain();
        int x=-176,z=-1486,land=0,flat=0,range=0;
        for(int i=x-256;i<x+256;i+=4)for(int j=z-256;j<z+256;j+=4) {
            var c=t.column(i,j);
            if(c.river() || c.bed()!=c.top())continue;
            int lo=c.bed(),hi=lo;
            for(int u=-16;u<=16;u+=8)for(int v=-16;v<=16;v+=8) {
                var b=t.column(i+u,j+v);
                if(b.river() || b.bed()!=b.top())continue;
                lo=Math.min(lo,b.bed());hi=Math.max(hi,b.bed());
            }
            land++;if(hi-lo<=1)flat++;
            range+=hi-lo;
        }
        var incoming=new java.util.HashMap<Pos,Integer>();
        for(var l:view.links().values()) if(l.next()!=null && view.box().contains(l.next())
                && view.links().get(l.next()).next()!=null)incoming.merge(l.next(),1,Integer::sum);
        int joins=0,nearest=Integer.MAX_VALUE;
        for(var e:incoming.entrySet())if(e.getValue()>1) {
            joins++;
            nearest=Math.min(nearest,(int)Math.round(Math.hypot(x-e.getKey().x(),z-e.getKey().z())));
        }
        // Shorter of two perpendicular grid spans, sampled on the centreline.
        var widths=new java.util.ArrayList<Integer>();
        for(var line:t.axis.values())for(var p:line)if(Math.hypot(x-p.x(),z-p.z())<=256) {
            int width=81;
            for(int d=0;d<2;d++) {
                int len=1;
                for(int sign:new int[]{-1,1})for(int k=1;k<=40;k++) {
                    if(t.cell(new Pos(p.x()+sign*d*k,p.z()+sign*(1-d)*k))==null)break;
                    len++;
                }
                width=Math.min(width,len);
            }
            widths.add(width);
        }
        widths.sort(Integer::compare);
        if(land<1000 || widths.size()<100)throw new AssertionError("missing plains or channel");
        int n=widths.size(),low=widths.get(n/10),high=widths.get(n*9/10);
        System.out.println("PLAINS19 land="+land+" flat="+flat+" mean="+(double)range/land+
                " joins="+joins+" nearest="+nearest+" widths="+n+" p10="+low+" median="+widths.get(n/2)+" p90="+high);
        if(enforce && (flat*3>land || nearest>1100 || high-low<5 || widths.get(n/2)<6))
            throw new AssertionError("flat land, sparse tributaries or uniform channel");
    }

    private static final boolean CURVES=Boolean.getBoolean("strata.curves");
    // Count overlapping 16-column contour runs on dry ground, in four directions.
    private static void upland(String seed,RegionalAtlas.Window a,RegionalAtlas.Window b) {
        var t=a.terrain();int sea=t.plan.sea(),land=0,changes=0;
        int n=96;int[][] beds=new int[2][n*n];
        int[] runs=new int[2],ledges=new int[2],steep=new int[2];
        for(int z=-3072;z<=3072;z+=768)for(int x=-3072;x<=3072;x+=768) {
            for(int j=0;j<n;j++)for(int i=0;i<n;i++) {
                int u=x+i-48,v=z+j-48,k=j*n+i;
                var original=t.baseColumn(u,v);var c=t.column(u,v);
                beds[0][k]=beds[1][k]=0;
                if(original.river() || original.bed()<=sea || original.bed()!=original.top())continue;
                if(c.river() || c.bed()!=c.top() || c.bed()<=sea || Math.abs(c.bed()-original.bed())>(t.rollingLand?8:2) ||
                        !c.equals(b.column(u,v)))throw new AssertionError("dry surface "+u+","+v);
                land++;beds[0][k]=original.bed();beds[1][k]=c.bed();
                if(!original.equals(c)) {
                    if(!t.shoreRoom(u,v) || (u%64==0 && v%64==0))throw new AssertionError("anchor");
                    changes++;
                }
            }
            for(int mode=0;mode<2;mode++) {
                var h=beds[mode];
                for(int j=1;j<n-1;j++)for(int i=1;i<n-1;i++) {
                    int k=j*n+i;
                    if(h[k]==0)continue;
                    for(int side:new int[]{1,n}) {
                        int diff=h[k+side]-h[k];
                        if(h[k+side]==0 || diff==0)continue;
                        ledges[mode]++;
                        if(Math.abs(diff)>=3)steep[mode]++;
                        int along=side==1?n:1;
                        if((along==1?i:j)+15>=n-1)continue;
                        for(int slope=-1;slope<=1;slope++) {
                            int end=(along==1?j:i)+15*slope;
                            if(end<1 || end>=n-1)continue;
                            int stride=along+slope*side,r=1;
                            while(r<16 && h[k+r*stride]==h[k] && h[k+r*stride+side]==h[k+side])r++;
                            if(r==16)runs[mode]++;
                        }
                    }
                }
            }
        }
        System.out.printf("LAND,%s,%d,%d,%d,%d,%d,%d,%d,%d%n",seed,land,changes,ledges[0],ledges[1],runs[0],runs[1],steep[0],steep[1]);
    }
    // Sample a fixed square at the origin plus dispersed shoreline windows.
    // Count horizontal/vertical lengths and both diagonal orientations.
    private static void coast(String seed,RegionalAtlas.Window wide,RegionalAtlas.Window shifted) {
        var t=wide.terrain();var surface=t.plan.surface();
        int sea=t.plan.sea(),samples=0,changed=0;
        long[] straight=new long[2],edges=new long[2];
        for(int z=-3584;z<=3584;z+=512)for(int x=-3584;x<=3584;x+=512) {
            if(Math.abs(surface.height(x,z)-sea)>9 && (x!=3072 || z!=512))continue;
            int n=128;var masks=new boolean[2][n*n];
            samples++;
            for(int j=0;j<n;j++)for(int i=0;i<n;i++) {
                int px=x+i-64,pz=z+j-64;
                var raw=t.baseColumn(px,pz);var col=t.column(px,pz);
                if(!col.equals(shifted.column(px,pz)))throw new AssertionError("shore seam "+px+","+pz);
                if(!col.equals(raw) && raw.bed()<=sea) {
                    if(raw.river() || !t.shoreRoom(px,pz) || col.top()!=sea || raw.top()!=sea ||
                            Math.abs(raw.bed()-col.bed())!=1)throw new AssertionError("shore level");
                    changed++;
                }
                masks[0][j*n+i]=!raw.river() && raw.top()==sea && raw.bed()<sea;
                masks[1][j*n+i]=!col.river() && col.top()==sea && col.bed()<sea;
            }
            for(int mode=0;mode<2;mode++) {
                var a=masks[mode];
                for(int j=1;j<n-1;j++)for(int i=1;i<n-1;i++) {
                    int k=j*n+i;
                    if(!a[k])continue;
                    for(int side:new int[]{1,-1,n,-n}) {
                        if(a[k+side])continue;
                        edges[mode]++;
                        int along=Math.abs(side)==1?n:1;
                        if((along==1?i:j)+15>=n-1)continue;
                        for(int slope=-1;slope<=1;slope++) {
                            int end=(along==1?j:i)+15*slope;
                            if(end<1 || end>=n-1)continue;
                            int stride=along+slope*(along==1?n:1),r=1;
                            while(r<16 && a[k+r*stride] && !a[k+r*stride+side])r++;
                            if(r==16)straight[mode]++;
                        }
                    }
                }
            }
        }
        System.out.printf("COAST,%s,%d,%d,%d,%d,%d,%d%n",seed,samples,changed,edges[0],edges[1],straight[0],straight[1]);
    }
    private static final boolean GORGES=CURVES || Boolean.getBoolean("strata.gorges");
    private static int compare(RegionalAtlas.Window a,RegionalAtlas.Window b,RegionalAtlas.Box core) {
        int shared=0;
        if(CURVES) {
            var left=a.terrain().fans.links.stream().filter(l->l.path().stream().anyMatch(core::contains)).toList();
            var right=b.terrain().fans.links.stream().filter(l->l.path().stream().anyMatch(core::contains)).toList();
            if(!new java.util.HashSet<>(left).equals(new java.util.HashSet<>(right)))
                throw new AssertionError("fan connectivity changed across windows "+core);
            for(var l:left)for(var p:l.path())if(core.contains(p)) {
                match(a,b,p.x(),p.z());
                if(!java.util.Objects.equals(a.terrain().fans.material(p),b.terrain().fans.material(p)))
                    throw new AssertionError("fan deposit seam "+p);
            }
        }
        for(var p:a.terrain().positions()) if(core.contains(p)) {
            if(!a.terrain().cell(p).equals(b.terrain().cell(p)) || a.terrain().fallingTop(p.x(),p.z())!=b.terrain().fallingTop(p.x(),p.z())) throw new AssertionError("water "+p);
            shared++;
            for(int i=0;i<4;i++) {
                var n=AtlasTerrain.side(p,i);
                if(a.box().contains(n) && b.box().contains(n)) match(a,b,n.x(),n.z());
            }
        }
        for(var p:b.terrain().positions()) if(core.contains(p) && a.terrain().cell(p)==null)
            throw new AssertionError("extra "+p);
        for(int x=core.x()-core.radius();x<=core.x()+core.radius();x+=64)
            for(int z=core.z()-core.radius();z<=core.z()+core.radius();z+=64) {
                var p=new Pos(x,z);
                if(!java.util.Objects.equals(a.links().get(p),b.links().get(p))) throw new AssertionError("link "+p);
                match(a,b,x,z);
            }
        return shared;
    }
    private static void match(RegionalAtlas.Window a,RegionalAtlas.Window b,int x,int z) {
        if(!a.column(x,z).equals(b.column(x,z))) throw new AssertionError("column "+x+","+z);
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
        var wide=new RegionalAtlas(climate,62,GORGES,CURVES,CURVES && Boolean.getBoolean("strata.lakes")).window(new RegionalAtlas.Box(0,0,8192));
        if(CURVES && Boolean.getBoolean("strata.lakes") && seed.equals("7803732016140075732"))
            plainsReport(new RegionalAtlas(climate,62,true,true,true).window(new RegionalAtlas.Box(0,0,4096)),true);
        if(CURVES) CurveAudit.run(seed,wide);
        if(CURVES) ShoalProfileAudit.run(seed,wide);
        if(GORGES) measure(seed,wide,new Highlands(climate,62));
        var other=new RegionalAtlas(climate,62,GORGES,CURVES,CURVES && Boolean.getBoolean("strata.lakes"));
        var corner=new RegionalAtlas.Box(-4096,4096,512);
        var small=other.window(corner);
        compare(wide,small,corner);
        var core=new RegionalAtlas.Box(0,0,4096);
        compare(wide,other.window(new RegionalAtlas.Box(0,0,6144)),core);
        var shifted=other.window(new RegionalAtlas.Box(1024,-1024,6144));
        int shared=compare(wide,shifted,core);
        if(CURVES){coast(seed,wide,shifted);upland(seed,wide,shifted);}
        if(System.getProperty("strata.regional.map")!=null && seed.equals("4993134318917478869"))
            map(wide,Path.of(System.getProperty("strata.regional.map")));
        int cross=0,longest=0;
        for(var e:wide.links().entrySet()) {
            var p=e.getKey();var next=e.getValue().next();
            if(!wide.box().contains(p) || next==null) continue;
            if(owner(p.x())!=owner(next.x()) || owner(p.z())!=owner(next.z())) cross++;
            if(!e.getValue().spring()) continue;
            int length=0;
            while(next!=null) {
                length+=next.x()==p.x() || next.z()==p.z()?64:91;
                p=next;next=wide.links().get(p).next();
            }
            longest=Math.max(longest,length);
        }
        var s=wide.terrain().stats;
        System.out.printf("REGION,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",seed,wide.candidates(),wide.blocked(),
                wide.clipped(),s.chosen(),s.admitted(),s.trees(),shared,cross,longest);
        if(s.chosen()!=s.admitted()) throw new AssertionError(s);
    }
    // Diagnostic relief and water footprint. A river pixel represents any
    // occupied column in the 16 by 16 square, retaining the largest class.
    private static void map(RegionalAtlas.Window view,Path path) throws IOException {
        int n=1024;
        var image=new java.awt.image.BufferedImage(n,n,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var ink=new byte[n*n];
        for(var p:view.terrain().positions()) {
            int i=(p.x()>>4)+n/2,j=(p.z()>>4)+n/2;
            if(i<0 || j<0 || i>=n || j>=n) continue;
            ink[i+n*j]=(byte)Math.max(ink[i+n*j],view.terrain().cell(p).kind().ordinal()+1);
        }
        int[] colours={0,0x348c99,0x125c86,0x082b69};
        for(int j=0;j<n;j++) for(int i=0;i<n;i++) {
            int x=16*i-8184,z=16*j-8184;
            var c=view.column(x,z);
            int colour=colours[ink[i+n*j]];
            if(colour==0) {
                int y=c.bed();
                if(c.top()>y) colour=y<20?0x76acc8:0x9fcfdc;
                else {
                    int shade=Math.clamp((view.column(x-8,z-8).bed()-view.column(x+8,z+8).bed())*4,-40,24);
                    int h=Math.clamp(y-62,0,110);
                    colour=((184+h/2+shade)<<16)|((205-h/6+shade)<<8)|(161+h/3+shade);
                }
                if((i==256 || i==768 || j==256 || j==768) && (i+j)%12<7) colour=0x835537;
            }
            image.setRGB(i,j,colour);
        }
        javax.imageio.ImageIO.write(image,"png",path.toFile());
    }
    private static void fans(String seed,RegionalAtlas.Window wide) {
        var t=wide.terrain();
        var used=new java.util.HashSet<Pos>();
        for(var link:t.fans.links) {
            var path=link.path();
            if(path.size()<3 || link.diverted()<=0 || link.diverted()>link.flow())
                throw new AssertionError("invalid fan budget "+link);
            boolean full=link.flow()==link.diverted();
            if(full && link.kind()!=RiverScale.Kind.STREAM)
                throw new AssertionError("navigable channel lost "+link);
            var intake=path.getFirst();
            var end=path.getLast();
            int stage=Integer.MAX_VALUE;
            for(int i=0;i<path.size();i++) {
                var p=path.get(i);
                if(!used.add(p))throw new AssertionError("duplicate groundwater path "+p);
                if(i>0) {
                    var prev=path.get(i-1);
                    if(Math.max(Math.abs(prev.x()-p.x()),Math.abs(prev.z()-p.z()))!=1)
                        throw new AssertionError("groundwater gap "+p);
                }
                var layer=t.fans.material(p);
                if(layer==null || !layer.aquifer() || layer.depth()<2 ||
                        (p.equals(end) && !layer.outlet()))
                    throw new AssertionError("missing aquifer or outlet "+p);
                boolean dry=full && i>0 && i<path.size()-1;
                var c=t.column(p.x(),p.z());
                if(dry) {
                    if(!layer.dryBed() || c.river() || t.cell(p)!=null || c.bed()!=c.top())
                        throw new AssertionError("submerged dry bed "+p);
                } else {
                    if(!c.river() || c.bed()>=c.top() || t.cell(p)==null || c.top()!=t.cell(p).y() || c.top()>stage)
                        throw new AssertionError("missing or uphill surface water "+p);
                    stage=c.top();
                }
            }
            // Cross-check the physical channel independently of the groundwater edge.
            int dx=Integer.signum(end.x()-intake.x()),dz=Integer.signum(end.z()-intake.z());
            int prior=Integer.MAX_VALUE;
            for(int i=0;i<path.size();i++) {
                var p=path.get(i);
                var col=t.column(p.x(),p.z());
                if(col.top()>prior)throw new AssertionError("reverse fan grade "+p);
                prior=col.top();
                for(int k=-12;k<=12;k++) {
                    var q=new Pos(intake.x()+dx*i-dz*k,intake.z()+dz*i+dx*k);
                    var c=t.column(q.x(),q.z());
                    if(!c.river())continue;
                    if(full && i>0 && i<path.size()-1)throw new AssertionError("wet bypass "+q);
                    for(int j=0;j<4;j++) {
                        var n=AtlasTerrain.side(q,j);
                        var bank=t.column(n.x(),n.z());
                        if(!bank.river() && bank.bed()<c.top())throw new AssertionError("low margin "+q);
                    }
                }
                if(!full && i>0) {
                    var prev=path.get(i-1);
                    var bridge=new Pos(prev.x()+dx,prev.z()+dz);
                    if(!t.column(bridge.x(),bridge.z()).river())throw new AssertionError("diagonal gap "+p);
                }
            }
            int pool=0;
            for(int x=end.x()-18;x<=end.x()+18;x++)for(int z=end.z()-18;z<=end.z()+18;z++) {
                var p=new Pos(x,z);var layer=t.fans.material(p);
                if(layer==null || !layer.outlet())continue;
                pool++;
                var mouth=t.column(x,z);
                if(!mouth.river() || mouth.top()!=stage)throw new AssertionError("outlet level");
                for(int k=0;k<4;k++) {
                    var q=AtlasTerrain.side(p,k);var bank=t.column(q.x(),q.z());
                    if(!bank.river() && bank.bed()<stage)throw new AssertionError("spring spill");
                }
            }
            if(wide.box().contains(intake))System.out.printf("TOE,%s,%d,%d,%d%n",seed,end.x(),end.z(),pool);
            if(wide.box().contains(intake))System.out.printf("FAN,%s,%d,%d,%d,%d,%s,%d,%d,%d%n",
                    seed,intake.x(),intake.z(),end.x(),end.z(),link.kind(),link.flow(),link.diverted(),path.size()-1);
        }
    }
    private static void bars(String seed,RegionalAtlas.Window w) {
        var t=w.terrain();int count=0,length=0;
        for(var split:t.braid.splits) {
            if(!w.box().contains(split.island()))continue;
            var arm=new java.util.HashSet<>(split.branch());
            var todo=new java.util.ArrayDeque<Pos>();todo.add(split.inlet());
            boolean joined=false;
            while(!todo.isEmpty()) {
                var p=todo.remove();
                var c=t.column(p.x(),p.z());
                if(!c.river() || c.top()!=split.stage() || c.bed()>=c.top())
                    throw new AssertionError("blocked side arm "+p);
                for(int k=0;k<4;k++) {
                    var n=AtlasTerrain.side(p,k);
                    if(arm.remove(n))todo.add(n);
                    if(n.equals(split.outlet()))joined=true;
                    var b=t.column(n.x(),n.z());
                    if(!b.river() && b.bed()<c.top())throw new AssertionError("arm spill "+n);
                }
            }
            if(!joined || !arm.isEmpty() || !t.braid.bars.containsKey(split.island()) ||
                    t.cell(split.outlet()).y()!=split.stage())throw new AssertionError("split "+split.island());
            count++;length+=split.branch().size();
        }
        for(var p:t.braid.bars.keySet()) {
            if(t.cell(p)!=null || t.floodplain.columns.containsKey(p))throw new AssertionError("flooded bar "+p);
            for(int k=0;k<4;k++) {
                var n=AtlasTerrain.side(p,k);
                if(t.cell(n)==null && !t.braid.bars.containsKey(n))throw new AssertionError("bar attached "+p);
            }
        }
        for(var p:t.braid.trains)if(w.box().contains(p))System.out.printf("TRAIN,%s,%d,%d%n",seed,p.x(),p.z());
        for(var e:t.braid.dimensions.entrySet())if(w.box().contains(e.getKey())) {
            var v=e.getValue();
            System.out.printf("SHOAL,%s,%d,%d,%d,%d,%d%n",seed,e.getKey().x(),e.getKey().z(),v.width(),v.length(),v.breadth());
        }
        int flats=0;
        for(var e:t.gravelFlat.columns.entrySet())if(w.box().contains(e.getKey())) {
            var p=e.getKey();flats++;
            if(t.cell(p)!=null || t.braid.bars.containsKey(p) || t.bankRelief.columns.containsKey(p) ||
               t.floodplain.columns.containsKey(p) || e.getValue().bed()!=e.getValue().top())throw new AssertionError("wet apron "+p);
            for(int k=0;k<4;k++) {
                var c=t.cell(AtlasTerrain.side(p,k));
                if(c!=null && c.y()>e.getValue().bed())throw new AssertionError("apron spill "+p);
            }
        }
        System.out.println("FLAT,"+seed+","+flats);
        int[] kinds=new int[4];
        for(var e:t.bankRelief.kinds.entrySet()) {
            var p=e.getKey();if(!w.box().contains(p))continue;
            if(t.cell(p)!=null || t.floodplain.columns.containsKey(p) || t.braid.bars.containsKey(p)
                    || t.fans.material(p)!=null)throw new AssertionError("bank overlap "+p);
            int h=t.column(p.x(),p.z()).bed();
            for(int k=0;k<4;k++) {
                var n=t.cell(AtlasTerrain.side(p,k));
                if(n!=null && n.y()>h)throw new AssertionError("low bank "+p);
            }
            kinds[e.getValue().ordinal()]++;
        }
        var triples=t.braid.triples.stream().filter(w.box()::contains).toList();
        for(var p:triples) {
            var c=t.column(p.x(),p.z());
            if(!c.river() || c.top()-c.bed()<2)throw new AssertionError("lost primary lane "+p);
        }
        System.out.println("TRIPLE,"+seed+","+triples.size()+","+(triples.isEmpty()?"":triples.getFirst()));
        System.out.printf("BAR,%s,%d,%d,%d,%d,%d,%d%n",seed,count,length,kinds[0],kinds[1],kinds[2],kinds[3]);
    }
    private static void plains(String seed,RegionalAtlas.Window w) {
        var t=w.terrain();
        int lakes=0,wet=0,marsh=0;
        for(var p:t.floodplain.lakes)if(w.box().contains(p)) {
            if(lakes++==0)System.out.println("REMNANT,"+seed+","+p.x()+","+p.z());
        }
        for(var e:t.floodplain.columns.entrySet()) {
            var p=e.getKey();var c=e.getValue();
            if(t.cell(p)!=null || t.fans.material(p)!=null || c.river())throw new AssertionError("floodplain overlap "+p);
            if(!w.box().contains(p))continue;
            if(c.bed()==c.top()){marsh++;continue;}
            wet++;
            for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++) {
                var n=t.column(p.x()+x,p.z()+z);
                if(n.river() || n.top()<c.top() || n.bed()!=n.top() && n.top()!=c.top())
                    throw new AssertionError("unsealed oxbow "+p);
            }
        }
        long inner=0,outer=0,di=0,do1=0,channel=0,shallow=0;
        for(var p:t.positions()) {
            var b=t.cell(p);
            if(b.kind()==RiverScale.Kind.STREAM || !w.box().contains(p))continue;
            var c=t.column(p.x(),p.z());
            int depth=c.top()-c.bed();
            if(b.form()==RiverScale.Form.WIDE){shallow++;continue;}
            if(depth<2)throw new AssertionError("shoal on navigation lane "+p);
            channel++;
            if(b.form()==RiverScale.Form.INNER){inner++;di+=depth;}
            if(b.form()==RiverScale.Form.OUTER){outer++;do1+=depth;}
        }
        if(inner>0 && outer>0 && di*outer>=do1*inner)throw new AssertionError("reversed scour");
        System.out.printf("PLAIN,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",seed,lakes,wet,marsh,channel,shallow,inner,di,outer,do1);
    }
    private static void measure(String seed,RegionalAtlas.Window wide,Highlands field) {
        if(CURVES)fans(seed,wide);
        if(CURVES){plains(seed,wide);bars(seed,wide);}
        var terrain=wide.terrain();
        for(var s:terrain.springs) {
            var cells=new java.util.HashSet<>(s.path());
            int y=s.stage()+s.drop(),contacts=0;
            if(s.drop()!=0 && s.drop()<16)throw new AssertionError("short fall");
            if(!s.source().equals(s.path().getFirst()) || !s.foot().equals(s.path().get(1)))
                throw new AssertionError("spring origin");
            var prev=s.source();
            for(var q:s.path()) {
                if(Math.abs(prev.x()-q.x())+Math.abs(prev.z()-q.z())>1)throw new AssertionError("gap");
                var c=terrain.column(q.x(),q.z());
                if(!c.river() || c.top()!=y || c.bed()>=y)throw new AssertionError("tributary profile "+q);
                if(q.equals(s.foot()) && s.drop()>0 && terrain.fallingTop(q.x(),q.z())!=s.stage()+s.drop())
                    throw new AssertionError("curtain");
                for(int k=0;k<4;k++) {
                    var n=AtlasTerrain.side(q,k);
                    if(cells.contains(n))continue;
                    var bank=terrain.column(n.x(),n.z());
                    if(bank.river()) {
                        if(!n.equals(s.join()) || bank.top()!=s.stage())throw new AssertionError("unexpected join");
                        contacts++;
                    } else if(bank.bed()<y)throw new AssertionError("low bank "+q);
                }
                prev=q;y=s.stage();
            }
            if(contacts!=1)throw new AssertionError("join count");
            if(wide.box().contains(s.source()))System.out.printf("FEEDER,%s,%d,%d,%d,%d,%d,%d,%d%n",
                    seed,s.source().x(),s.source().z(),s.stage()+s.drop(),s.join().x(),s.join().z(),s.drop(),s.path().size());
        }
        int count=0;
        for(var p:terrain.drops()) {
            if(!wide.box().contains(p)) continue;
            var ridge=field.at(p.x(),p.z());
            if(ridge.v(p.x(),p.z())!=0) continue;
            int lip=ridge.u(p.x(),p.z())-1;
            boolean stepped=CURVES && ridge.lowerLift()>0;
            if(lip!=ridge.lip() && !(stepped && lip==ridge.footLip()))throw new AssertionError("unexpected lip");
            var base=terrain.column(p.x(),p.z());
            if(seed.equals("3153243115628326228") && System.getProperty("strata.gorge.view")!=null) {
                try {GorgeView.draw(terrain,ridge,new File(System.getProperty("strata.gorge.view")));}
                catch(IOException ex) {throw new UncheckedIOException(ex);}
            }
            int top=terrain.fallingTop(p.x(),p.z());
            int height=top-base.top();
            if(height<16 || terrain.cell(p).kind()!=RiverScale.Kind.STREAM) throw new AssertionError("cascade");
            for(int sign:new int[]{-1,1}) {
                var q=ridge.at(lip+1,2*sign);
                if(terrain.column(q.x(),q.z()).bed()<top) throw new AssertionError("bank "+q);
            }
            for(int k=0;k<60;k++) {
                var a=ridge.at(k,0);var b=ridge.at(k+1,0);
                int drop=terrain.cell(a).y()-terrain.cell(b).y();
                if(drop<0 || (drop>1)!=(k==ridge.lip() || stepped && k==ridge.footLip())) throw new AssertionError("profile "+a);
            }
            if(CURVES) {
                int widest=0,deepest=0;
                int len=lip==ridge.footLip()?ridge.poolLength():ridge.footLip()-lip-2;
                for(int k=1;k<=len;k++) {
                    int width=0;
                    for(int j=-7;j<=7;j++) {
                        var q=ridge.at(lip+k,j);
                        var c=terrain.column(q.x(),q.z());
                        if(c.river()){width++;deepest=Math.max(deepest,c.top()-c.bed());}
                    }
                    widest=Math.max(widest,width);
                }
                if(deepest<4)throw new AssertionError("shallow pool "+p);
                System.out.printf("PLUNGE,%s,%d,%d,%s,%s,%d,%d,%d%n",seed,p.x(),p.z(),ridge.valley(),
                        stepped?(lip==ridge.lip()?"upper":"lower"):"single",height,widest,deepest);
                int changed=0;
                for(int u=-240;u<=352;u+=4)for(int v=-256;v<=256;v++) {
                    var q=ridge.at(u,v);
                    int old=ridge.raising(q.x(),q.z()),now=ridge.raising(q.x(),q.z(),true);
                    if(old==now)continue;
                    if((Math.abs(v)<=6 && !(stepped && u>ridge.lip() && u<=ridge.footLip()+6)) || Math.abs(v)>=128 || u>=320 || u<=ridge.lip()-48)
                        throw new AssertionError("valley seam "+q);
                    changed++;
                }
                if(changed==0)throw new AssertionError("unchanged valley");
                System.out.printf("VALLEY,%s,%d,%d,%s,%d%n",seed,p.x(),p.z(),ridge.valley(),changed);
            }
            var grade=GorgeProfile.classify((u,v)->{
                var q=ridge.at(u,v);
                var col=terrain.column(q.x(),q.z());
                return col.river()?col.top():col.bed();
            });
            System.out.printf("FALL16,%s,%d,%d,%d,%d,%d,%s%n",seed,p.x(),p.z(),top,base.top(),height,grade);
            count++;
        }
        System.out.println("COUNT16,"+seed+","+count);
    }
    private static int owner(int i) {return Math.floorDiv(i+4096,8192);}
    public static void main(String[] args) throws Exception {
        if(CURVES) {
            for(int flow=1;flow<=4096;flow++)for(var kind:RiverScale.Kind.values()) {
                int through=FanPlan.transfer(kind,flow,60);
                if(through<0 || through>Math.min(flow,60) ||
                   kind==RiverScale.Kind.GREAT && through>flow/8 ||
                   kind==RiverScale.Kind.RIVER && through>flow/3 ||
                   kind==RiverScale.Kind.STREAM && through!=Math.min(flow,60))
                    throw new AssertionError("surface flow reserve");
            }
        }
        if(GORGES) {
            if(GorgeProfile.classify((u,v)->0)!=GorgeProfile.Kind.OPEN ||
               GorgeProfile.classify((u,v)->Math.max(0,v))!=GorgeProfile.Kind.OPEN ||
               GorgeProfile.classify((u,v)->Math.abs(v)<12?0:48)!=GorgeProfile.Kind.DEEP ||
               GorgeProfile.sill((u,v)->120-u/4,31) ||
               !GorgeProfile.sill((u,v)->u<=31?90:66,31)) throw new AssertionError("terrain controls");
        }
        if(args.length==0) throw new AssertionError("missing climate");
        for(String f:args) run(Path.of(f));
    }
}
