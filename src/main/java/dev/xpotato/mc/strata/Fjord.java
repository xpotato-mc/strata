package dev.xpotato.mc.strata;

import java.lang.ref.WeakReference;
import net.minecraft.core.Direction;
import net.minecraft.world.level.biome.Climate;
import static dev.xpotato.mc.strata.Landform.*;

/** Layout 21. A glacial trough crosses the coast from negative to positive t.
 * The complete footprint, including its feathered ends, fits inside its owner cell. */
record Fjord(int x,int z,int dx,int dz,int bend,int depth) {
    private static final class Cache {
        WeakReference<Climate.Sampler> owner=new WeakReference<>(null);
        final Fjord[] sites=new Fjord[16];
        final HangingValley[] valleys=new HangingValley[16];
        int planned;
        final long[] keys=new long[16];
        int valid;
    }
    private static final ThreadLocal<Cache> LAST=ThreadLocal.withInitial(Cache::new);

    static Fjord at(Climate.Sampler sampler,int x,int z) {
        int a=x>>10,b=z>>10;
        var cache=LAST.get();
        if(cache.owner.get()!=sampler) {
            cache.owner=new WeakReference<>(sampler);
            cache.valid=0;
            cache.planned=0;
        }
        int i=(a&3)+4*(b&3);
        long key=((long)a<<32)|(b&0xffffffffL);
        if((cache.valid&(1<<i))==0 || cache.keys[i]!=key) {
            int hash=(a*73428767)^(b*912931);
            int u=a*1024+480+(hash&60),v=b*1024+480+((hash>>>9)&60);
            cache.planned&=~(1<<i);
            cache.sites[i]=locate(sampler,u,v);
            cache.keys[i]=key;
            cache.valid|=1<<i;
        }
        return cache.sites[i];
    }

    static HangingValley valley(Climate.Sampler sampler,int a,int b) {
        var f=at(sampler,a,b);
        if(f==null) return null;
        var cache=LAST.get();
        int i=((a>>10)&3)+4*((b>>10)&3);
        if((cache.planned&(1<<i))==0) {
            cache.valleys[i]=HangingValley.locate(sampler,f);
            cache.planned|=1<<i;
        }
        return cache.valleys[i];
    }

    private static Fjord locate(Climate.Sampler sampler,int x,int z) {
        var p=Point.sample(sampler,x,z);
        if(p.coast()<-.40 || p.coast()>.04 || p.erosion()>-.24
                || Math.abs(Math.abs(p.valley())-.49)>.23) return null;
        Fjord best=null;
        double score=0;
        for(var dir:Direction.Plane.HORIZONTAL) {
            int dx=dir.getStepX(),dz=dir.getStepZ();
            var f=new Fjord(x,z,dx,dz,p.valley()<0?-1:1,42+(int)(25*ramp(.24,.65,-p.erosion())));
            var mouth=f.sample(sampler,-352,0);
            var head=f.sample(sampler,304,0);
            double rise=head.coast()-mouth.coast();
            if(rise<=score || mouth.coast()>-.34 || head.coast()<-.10 || head.erosion()>.12
                    || f.sample(sampler,-448,0).coast()>-.30) continue;
            if(!f.clear(sampler)) continue;
            best=f;
            score=rise;
        }
        return best;
    }

    int offset(int t) { return bend*(int)Math.round(33*Math.sin(t*.009)+9*Math.sin(t*.023)); }
    int worldX(int t,int side) { return x+t*dx-(offset(t)+side)*dz; }
    int worldZ(int t,int side) { return z+t*dz+(offset(t)+side)*dx; }
    private Point sample(Climate.Sampler sampler,int t,int side) {
        return single(sampler,worldX(t,side),worldZ(t,side));
    }
    boolean overlaps(Cataract falls) {
        if(falls==null) return false;
        // Conservative projection: the falls and their rim extend at most 136
        // blocks along either world axis from their anchor.
        int along=(falls.x()-x)*dx+(falls.z()-z)*dz;
        int across=(falls.z()-z)*dx-(falls.x()-x)*dz;
        return along>=-432-136 && along<=408+136 && Math.abs(across)<=232+136;
    }

    private boolean clear(Climate.Sampler sampler) {
        // The four 512 m cataract cells are wholly contained in this 1024 m cell.
        for(int i=0;i<4;i++) {
            int a=(x&~1023)+256+512*(i&1),b=(z&~1023)+256+512*(i>>1);
            if(overlaps(Cataract.at(sampler,a,b))) return false;
        }
        // Reject land barriers offshore and crossings of existing inland river belts.
        for(int t=-416;t<=320;t+=16) for(int side=-32;side<=32;side+=32) {
            var p=sample(sampler,t,side);
            if((t<=-352 && p.coast()>-.29) || (p.coast()>-.22 && Math.abs(p.valley())<.26)
                    || (p.erosion()>.26 && Coasts.inShoreBand(p))) return false;
        }
        return true;
    }

    Shape apply(int a,int b,Point p,Shape base,int sea) {
        int t=(a-x)*dx+(b-z)*dz, lateral=(b-z)*dx-(a-x)*dz;
        if(t<=-432 || t>=408 || Math.abs(lateral)>232 || base.channel()
                || base.kind()==Kind.BANK || base.form()==Erosion.Form.FLAT) return base;
        double side=lateral-offset(t),d=Math.abs(side);
        double reach=ramp(-432,-352,t)*ramp(408,312,t);
        double width=51+23*ramp(96,-320,t)+6*Math.sin(t*.031)-13*ramp(220,350,t);
        double cut=reach*ramp(width+17,width-10,d);
        if(cut>0) {
            // A submerged sill near the mouth, deep basin inland and rounded shoulders.
            int bed=sea-depth+(int)Math.round(19*ramp(104,0,Math.abs(t+254))
                    +11*ramp(20,width,d)+8*ramp(192,350,t));
            int floor=base.floor()-(int)Math.round(cut*Math.max(0,base.floor()-bed));
            if(floor<base.floor()) return floor<sea?new Shape(Kind.SEA,floor,sea,Erosion.Form.TRENCH)
                    :new Shape(Kind.SHORE,floor,floor,Erosion.Form.CLIFF);
            return base;
        }
        // Keep submerged shelves intact. Vary the two rock shoulders independently.
        if(base.floor()<=sea || d>=186) return base;
        double wall=reach*ramp(-300,-64,t)*ramp(width+17,width+47,d)*ramp(186,width+54,d);
        int crest=sea+64+(int)Math.round(14*Math.sin(t*.027+Math.signum(side)*2)+10*Math.sin(d*.08));
        int lift=(int)Math.round(wall*Math.max(0,crest-base.floor())*ramp(0,6,base.floor()-sea));
        if(lift==0) return base;
        int top=base.floor()+lift;
        return new Shape(Kind.SHORE,top,top,Erosion.Form.CLIFF);
    }
}
