package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Dry terrain first. Each climate tile has its own halo; no graph or carved
 * heights are available when deciding if the two ridges and sill exist. */
final class Highlands {
    enum Valley { SLOT, TROUGH, SPUR }
    record Ridge(int x,int z,int dx,int dz,int lift,int lip,int relief,int phase) {
        int u(int a,int b){return (a-x)*dx+(b-z)*dz;}
        int v(int a,int b){return (b-z)*dx-(a-x)*dz;}
        Pos at(int u,int v){return new Pos(x+dx*u-dz*v,z+dz*u+dx*v);}
        Valley valley() {
            if(relief>=76 && lift>=26)return Valley.TROUGH;
            return relief-lift>=38?Valley.SLOT:Valley.SPUR;
        }
        // A resistant lower bed crosses broad high-relief valleys. The dry
        // profile and its channel share the two crests and the total lift.
        int lowerLift() {return valley()==Valley.TROUGH && lift>=32 ? lift/2 : 0;}
        int footLip() {return lowerLift()==0?lip:lip+9+Math.floorMod(phase,4);}
        int datum(int u) {return u<=lip?lift:u<=footLip()?lowerLift():0;}
        int poolLength() {
            return switch(valley()) {case SLOT -> 15;case TROUGH -> 19;case SPUR -> 12;};
        }
        int raising(int a,int b) {return raising(a,b,false);}
        int raising(int a,int b,boolean varied) {
            int u=u(a,b),v=v(a,b);
            if(u< -240 || u>352 || Math.abs(v)>256) return 0;
            double shift=8*Math.sin(u*.026+phase)+4*Math.sin(u*.064-phase);
            double r=Math.abs(v);
            double flank=Math.signum(v);
            double fold=9*Math.sin(u*.11+flank*phase)+6*Math.sin(u*.31+v*.13);
            double ridge=ramp((r-6)/(46+flank*shift+7*Math.cos(u*.049)+fold));
            // V17.2. Preserve the spillway, plunge pool and exterior seams.
            // Vary the valley cross-section independently on the two flanks.
            if(varied && r>6 && r<128 && u>lip-48 && u<320) {
                double weight=ramp((u-lip+48)/48.0)*ramp((320-u)/80.0)*ramp((128-r)/48.0);
                double bend=flank*(4*Math.sin(u*.035+phase)+2*Math.cos(.081*u-phase));
                double toe=Math.max(6,10+bend+2*Math.sin(.11*u+flank*phase));
                double wall=switch(valley()) {
                    case SLOT -> {
                        // Short groups of jointed rock with a steep lower face.
                        int joint=Math.floorDiv(u+(int)(3*flank),4);
                        double offset=2*Math.sin(joint*1.72+phase+flank);
                        yield .72*ramp((r-Math.max(6,toe+offset))/9)+.28*ramp((r-7)/49);
                    }
                    case TROUGH -> {
                        double floor=toe+11+5*Math.cos(.025*u+flank);
                        yield .08*ramp((r-6)/floor)+.92*ramp((r-floor)/(28+flank*shift*.55));
                    }
                    case SPUR -> {
                        double spur=flank*12*Math.sin(u*.046+phase)+5*Math.cos(.079*u+r*.06);
                        yield ramp((r-6)/(41+spur+fold*.45));
                    }
                };
                ridge+=weight*(wall-ridge);
            }
            double end=ramp((352-u)/(95+shift))*ramp((u+240)/190.0);
            double side;
            double crest=relief+8*Math.sin((u+v)*.024+phase)+5*Math.cos(v*.073-u*.041);
            // Break up both flanks independently, leaving the spillway untouched.
            double ledge=ramp((r-7)/26.0);
            crest+=ledge*(4*Math.sin(v*.17+u*.081+phase)+2*Math.cos(u*.35-v*.12));
            side=ramp((256-r)/(174+shift+26*Math.sin(u*.034+phase+Math.signum(v))));
            // A notched, weathered rim with an apron of broken rock at its foot.
            double weather=ramp((r-2)/14.0);
            double fault=lip+(r>=2?2:0)+weather*(9+9*Math.sin(v*.28+phase)+3*Math.sin(v*.69));
            double bench=lift*ramp((u+176)/130.0);
            double rock=1+weather*(.16*Math.cos(v*.52+phase)+.12*Math.cos(u*.23-v*.18));
            if(u<=fault) bench*=rock;
            else bench*=weather*(.30+.14*Math.sin(v*.39-phase))*ramp(1-(u-fault)/16.0);
            if(varied && lowerLift()>0 && r<34 && u>lip && u<=footLip()+6) {
                double edge=footLip()+(r>=2?2:0)+ramp((r-4)/12)*(2+2*Math.cos(v*.52+phase));
                double support=ramp((34-r)/23)*ramp((u-lip+8)/8.0);
                if(u<=edge)bench=Math.max(bench,lowerLift()*support);
            }
            return (int)Math.round(end*side*(bench+ridge*(crest-bench)));
        }
        private static double ramp(double a){a=Math.clamp(a,0,1);return a*a*(3-2*a);}
    }
    private final RegionalAtlas.ClimateSource climate;
    private final int sea;
    private final Map<Pos,Optional<Ridge>> tiles=new LinkedHashMap<>(256,.75f,true) {
        protected boolean removeEldestEntry(Map.Entry<Pos,Optional<Ridge>> e) {return size()>4096;}
    };
    Highlands(RegionalAtlas.ClimateSource climate,int sea){this.climate=climate;this.sea=sea;}
    private Optional<Ridge> choose(Pos center) {
        var c=climate.sample(center.x(),center.z(),17);
        int[] h=WaterAtlas.heights(17,sea,c);
        int key=Objects.hash(center.x()/1024,center.z()/1024,c[144].continent(),c[144].erosion());
        if((key&3)!=0) return Optional.empty();
        Ridge best=null;
        int score=0;
        for(int j=-1;j<=1;j++) for(int i=-1;i<=1;i++) {
            int a=144+i+j*17;
            if(h[a]<sea+20 || h[a]>sea+105 || c[a].rain()<5) continue;
            for(int k=0;k<4;k++) {
                int dx=k==0?1:k==1?-1:0,dz=k==2?1:k==3?-1:0;
                int d=dx+17*dz;
                int fall=h[a]-h[a+6*d];
                if(fall<5 || fall>45) continue;
                boolean ok=true;
                for(int q=0;q<6;q++) {
                    int b=a+q*d;
                    if(h[b]-h[b+d]>9 || h[b]<h[b+d] || h[b+d]<sea+5) ok=false;
                }
                int merit=fall+Math.min(h[a]-sea,48)/2;
                if(!ok || merit<=score) continue;
                score=merit;
                int lift=16+Math.floorMod(key>>>4,25);
                best=new Ridge(center.x()+i*64,center.z()+j*64,dx,dz,lift,
                        23+Math.floorMod(key>>>9,19),50+Math.floorMod(key>>>14,42),key%137);
            }
        }
        if(best==null) return Optional.empty();
        var candidate=best;
        // Test the dry cliff at single-block resolution. The underlying
        // climate lattice is interpolated, never fitted to a planned channel.
        if(!GorgeProfile.sill((u,v)->{
            var p=candidate.at(u,v);
            double a=8+(p.x()-center.x())/64.0,b=8+(p.z()-center.z())/64.0;
            int idx=(int)a+17*(int)b;
            a-=Math.floor(a);b-=Math.floor(b);
            double base=(1-b)*((1-a)*h[idx]+a*h[idx+1])+b*((1-a)*h[idx+17]+a*h[idx+18]);
            return (int)Math.round(base)+candidate.raising(p.x(),p.z());
        },candidate.lip)) return Optional.empty();
        return Optional.of(candidate);
    }
    synchronized Ridge at(int x,int z) {
        var key=new Pos(Math.floorDiv(x,1024)*1024+512,Math.floorDiv(z,1024)*1024+512);
        return tiles.computeIfAbsent(key,this::choose).orElse(null);
    }
    // A 64-grid point on the tile edge is always outside both footprints.
    Gates gates(int cx,int cz,int w) {
        var gates=new Gates(new boolean[w*w],new int[w*w],new boolean[w*w]);
        for(int i=0;i<w*w;i++) {
            int x=cx+(i%w-w/2)*64,z=cz+(i/w-w/2)*64;
            if(x%1024==0 || z%1024==0) continue;
            Ridge r=at(x,z);
            if(r==null) continue;
            int u=r.u(x,z),v=r.v(x,z);
            if(u< -256 || u>320 || Math.abs(v)>256) continue;
            if(v==0 && u>=0) {
                gates.direction[i]=r.dx+r.dz*w;
                gates.head[i]=u==0;
            } else gates.blocked[i]=true;
        }
        return gates;
    }
    record Gates(boolean[] blocked,int[] direction,boolean[] head) {
        boolean allows(int from,int to) {
            return !blocked[from] && !head[to] && (direction[from]==0 || from+direction[from]==to)
                    && (direction[to]==0 || from+direction[to]==to);
        }
    }
}
