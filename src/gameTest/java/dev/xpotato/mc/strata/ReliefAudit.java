package dev.xpotato.mc.strata;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;

/** Replay terrain changes at identical coordinates and fixed measured ocean anchors. */
public final class ReliefAudit {
    record Step(int index,int y) {}
    record Column(int raw,int relief,int ridge,int coast,int ground,double land,double valley,boolean ridgeKind) {}
    enum Model { RAW, UPLIFT, RIDGE, COAST, BASE, VALLEY, SADDLE, NO_LIFT }
    private final DrainageMesh mesh;
    private final int sea,fine;
    private final Column[] cols;
    private final int[][] links;
    private final Result baseline;
    private final int[] weights,saddles;
    private final List<OutletSurvey.Route> routes;
    private final String seed;
    private final Path file;
    private final List<ValleyRelief.Pass> passes;

    ReliefAudit(Path path) throws IOException {
        file=path;
        seed=path.getFileName().toString().replace(".grid","");
        var grid=DrainageAtlas.read(path);
        mesh=grid.mesh();sea=grid.sea();fine=grid.width()*grid.width();
        cols=new Column[mesh.size()];
        links=new int[mesh.size()][];
        var lines=Files.readAllLines(path.resolveSibling(seed+".relief"));
        if(lines.size()!=mesh.size()) throw new IOException("incomplete terrain trace "+seed);
        for(int i=0;i<mesh.size();i++) {
            String[] a=lines.get(i).split(" ");
            var v=mesh.at(i);
            var c=new Column(Integer.parseInt(a[2]),Integer.parseInt(a[3]),Integer.parseInt(a[4]),
                    Integer.parseInt(a[5]),Integer.parseInt(a[6]),Double.parseDouble(a[7]),
                    Double.parseDouble(a[9]),a[10].equals("RIDGE"));
            if(v.x()!=Integer.parseInt(a[0]) || v.z()!=Integer.parseInt(a[1]) || c.ground!=v.sample().ground())
                throw new IOException("different terrain "+seed+" at "+i);
            cols[i]=c;
            links[i]=mesh.neighbours(i);
        }
        routes=DrainageAtlas.detail(path.resolveSibling(seed+".detail"),grid);
        mesh.connect(routes,true,true);
        baseline=integrated(mesh,sea);
        var grades=ChannelProfile.solve(mesh,baseline,sea);
        boolean[] mask=new boolean[mesh.size()];
        int[] raw=new int[mesh.size()];
        for(int i=0;i<cols.length;i++) {
            mask[i]=cols[i].ridgeKind && cols[i].land>-.10;
            raw[i]=cols[i].raw;
        }
        var proposed=ValleyRelief.saddles(mesh,baseline,sea,raw,mask);
        saddles=proposed.heights();
        passes=proposed.passes();
        weights=new int[mesh.size()];
        var lakes=new HashMap<Integer,Lake>();
        for(var lake:baseline.lakes()) if(lake.stage()!=sea &&
                lake.cells().stream().anyMatch(i->mesh.at(i).sample().wet())) lakes.put(lake.id(),lake);
        for(int i=0;i<fine;i++) if(baseline.cells().get(i).river()) {
            for(int j=i;j>=0 && !grades.get(j).allowed();j=baseline.cells().get(j).next()) {
                var c=baseline.cells().get(j);
                if(lakes.containsKey(c.lake())) { weights[c.lake()]++;break; }
                if(c.river() && mesh.at(j).sample().marine()) break;
            }
        }
    }

    record Probe(Sample sample,int raw,boolean inlandRidge) {}
    interface Survey { Probe at(int x,int z); }

    // Inspect the actual intervening columns; the 64-grid proposal alone
    // is never a justification for changing land or adding a river.
    void checkPasses(Survey source) throws IOException {
        var cache=new HashMap<OutletSurvey.Pos,Probe>();
        for(var pass:passes) {
            var from=mesh.at(pass.from());
            var to=mesh.at(pass.to());
            for(boolean soften:new boolean[]{false,true}) {
                var survey=new OutletSurvey(mesh,sea,(x,z)->{
                    var p=cache.computeIfAbsent(new OutletSurvey.Pos(x,z),k->source.at(x,z));
                    var s=p.sample;
                    if(!soften || !p.inlandRidge || s.wet() || p.raw<=sea+1 || p.raw>sea+4 || s.ground()<=sea+4)
                        return s;
                    double weight=0;
                    for(int i:new int[]{pass.a(),pass.b()}) if(i>=0 && saddles[i]<cols[i].ground) {
                        var v=mesh.at(i);
                        double t=Math.max(0,1-Math.hypot(v.x()-x,v.z()-z)/48.);
                        weight=Math.max(weight,t*t*(3-2*t));
                    }
                    int y=s.ground()-(int)Math.round((s.ground()-sea-4)*weight);
                    return new Sample(y,s.runoff(),false,false);
                },2400);
                var line=survey.checkPass(pass.from(),pass.to());
                if(!soften && !line.isEmpty()) {
                    var copy=DrainageAtlas.read(file).mesh();
                    copy.connect(routes,true,true);
                    copy.connect(List.of(new OutletSurvey.Route(pass.from(),pass.to(),false,line)),true,true);
                    var plan=integrated(copy,sea);
                    DrainageChecks.verify(plan,129,sea,copy);
                    DrainageChecks.checkCurves(copy,plan,new ChannelCurve(copy,plan,Long.parseLong(seed),sea),sea);
                    var after=ChannelProfile.solve(copy,plan,sea);
                    var before=ChannelProfile.solve(mesh,baseline,sea);
                    int lost=0,fixed=0,added=0;
                    for(int i=0;i<fine;i++) {
                        boolean ok=plan.cells().get(i).river() && after.get(i).allowed();
                        if(!baseline.cells().get(i).river()) { if(ok) added++; }
                        else if(before.get(i).allowed() && !ok) lost++;
                        else if(!before.get(i).allowed() && ok) fixed++;
                    }
                    System.out.println("LINK,"+seed+","+from.x()+","+from.z()+","+lost+","+fixed+","+added+","
                            +(plan.cells().get(pass.from()).next()==pass.to() && after.get(pass.from()).allowed()));
                }
                System.out.println("PASS,"+seed+","+from.x()+","+from.z()+","+to.x()+","+to.z()+","
                        +pass.cost()+","+soften+","+survey.samples.size()+","+line.size());
            }
        }
    }

    int height(int i,Model mode) {
        var c=cols[i];
        return switch(mode) {
            case RAW -> c.raw;
            case UPLIFT -> c.relief;
            case RIDGE -> c.ridge;
            case COAST -> c.coast;
            case BASE -> c.ground;
            case VALLEY -> c.ridgeKind ? ValleyRelief.adjust(c.raw,c.ground,sea,c.land,c.valley):c.ground;
            case SADDLE -> saddles[i];
            case NO_LIFT -> c.ridgeKind && c.raw>sea+1 ? Math.min(c.raw,c.ground):c.ground;
        };
    }

    // Smallest possible maximum ground on any sampled path to an ocean.
    // Exclude artificial shortcuts and never treat the dry map edge as the sea.
    int[] spill(Model mode) {
        int[] y=new int[mesh.size()];
        Arrays.fill(y,Integer.MAX_VALUE);
        var q=new PriorityQueue<>(Comparator.comparingInt(Step::y).thenComparingInt(Step::index));
        for(int i=0;i<mesh.size();i++) if(baseline.cells().get(i).ocean()) {
            y[i]=sea;
            q.add(new Step(i,sea));
        }
        while(!q.isEmpty()) {
            var s=q.remove();
            for(int j:links[s.index]) if(y[j]==Integer.MAX_VALUE) {
                y[j]=Math.max(s.y,height(j,mode));
                q.add(new Step(j,y[j]));
            }
        }
        return y;
    }

    void audit() {
        var base=spill(Model.BASE);
        for(var mode:Model.values()) {
            var y=mode==Model.BASE?base:spill(mode);
            int near=0,high=0,open=0,lower=0,higher=0,missing=0;
            for(var lake:baseline.lakes()) {
                int w=weights[lake.id()];
                if(w==0) continue;
                int a=Integer.MAX_VALUE,b=Integer.MAX_VALUE;
                for(int i:lake.cells()) if(mesh.at(i).sample().wet()) {
                    a=Math.min(a,base[i]); b=Math.min(b,y[i]);
                }
                if(b==Integer.MAX_VALUE) missing+=w;
                else if(b==sea) open+=w;
                else if(b-sea<=4) near+=w;
                else high+=w;
                if(b<a) lower+=w;
                if(b>a) higher+=w;
            }
            System.out.printf("SPILL,%s,%s,%d,%d,%d,%d,%d,%d%n",seed,mode,open,near,high,missing,lower,higher);
        }
        for(var mode:List.of(Model.BASE,Model.VALLEY,Model.SADDLE,Model.NO_LIFT)) score(mode);
    }

    void score(Model mode) {
        // Keep every measured outlet fixed for this ablation. No changed
        // column can be wet or lower than the original pre-uplift surface.
        DrainageMesh copy=null;
        int changed=0,removed=0;
        for(int step:new int[]{64,256,1024}) {
            int w=step==64?129:65;
            Sample[] samples=new Sample[w*w];
            for(int i=0;i<mesh.size();i++) {
                var p=mesh.at(i);
                if(p.step()!=step) continue;
                var s=p.sample();
                int ground=height(i,mode);
                if(ground!=s.ground()) {
                    if(s.wet() || ground<=sea+1 || ground<cols[i].raw || ground>s.ground())
                        throw new AssertionError("unexpected terrain edit");
                    changed++;removed+=s.ground()-ground;
                }
                samples[(p.z()/step+w/2)*w+p.x()/step+w/2]=new Sample(ground,s.runoff(),s.wet(),s.marine());
            }
            if(copy==null) copy=new DrainageMesh(w,step,samples);
            else copy.surround(w,step,samples);
        }
        copy.connect(routes,true,true);
        var r=integrated(copy,sea);
        if(mode==Model.BASE && !r.equals(baseline)) throw new AssertionError("replay drift");
        DrainageChecks.verify(r,129,sea,copy);
        DrainageChecks.checkCurves(copy,r,new ChannelCurve(copy,r,Long.parseLong(seed),sea),sea);
        var a=ChannelProfile.solve(copy,r,sea);
        var b=ChannelProfile.solve(mesh,baseline,sea);
        int accepted=0,held=0,lost=0,recovered=0,unknown=0,cut=0;
        int starts=0,seaEnds=0;
        var upstream=new boolean[mesh.size()];
        for(var cell:baseline.cells()) if(cell.river() || cell.lake()>=0)
            if(cell.next()>=0) upstream[cell.next()]=true;
        for(int i=0;i<fine;i++) {
            var c=r.cells().get(i);
            boolean ok=c.river() && a.get(i).allowed();
            if(ok) {
                accepted++;
                cut+=Math.max(0,c.ground()-a.get(i).y());
            } else if(c.river()) held++;
            if(c.end()==End.UNKNOWN) unknown++;
            if(!baseline.cells().get(i).river()) continue;
            if(!upstream[i]) {
                starts++;
                if(ok && c.end()==End.SEA) seaEnds++;
            }
            if(b.get(i).allowed() && !ok) lost++;
            if(!b.get(i).allowed() && ok) recovered++;
        }
        System.out.printf("PLAN,%s,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",
                seed,mode,accepted,held,lost,recovered,unknown,cut,starts,seaEnds,changed,removed);
    }

    public static void main(String[] args) throws IOException {
        for(String arg:args) new ReliefAudit(Path.of(arg)).audit();
    }
}
