package dev.xpotato.mc.strata;

import java.lang.ref.WeakReference;
import net.minecraft.world.level.biome.Climate;
import static dev.xpotato.mc.strata.Landform.*;
import static dev.xpotato.mc.strata.Erosion.Form;

/** Layout 31. Recess a low shore, retaining a curved tongue of sand on one side.
 * Positive u points inland. No existing water column is raised. */
record Cove(int x,int z,double dx,double dz,int hand,double width,double length,double curl) {
    private static final class Cache {
        WeakReference<Climate.Sampler> owner=new WeakReference<>(null);
        final Cove[] sites=new Cove[16];
        final long[] keys=new long[16];
        int valid;
    }
    private static final ThreadLocal<Cache> LAST=ThreadLocal.withInitial(Cache::new);

    static Cove at(Climate.Sampler sampler,int x,int z) {
        int a=x>>8,b=z>>8,i=(a&3)+4*(b&3);
        long key=((long)a<<32)|(b&0xffffffffL);
        Cache c=LAST.get();
        if(c.owner.get()!=sampler) {
            c.owner=new WeakReference<>(sampler);
            c.valid=0;
        }
        if((c.valid&(1<<i))==0 || c.keys[i]!=key) {
            c.keys[i]=key;
            c.sites[i]=locate(sampler,a,b);
            c.valid|=1<<i;
        }
        return c.sites[i];
    }

    private static Cove locate(Climate.Sampler sampler,int a,int b) {
        int hash=a*73428767 ^ b*912931;
        hash^=hash>>>13;
        int x=a*256+112+(hash&31),z=b*256+112+((hash>>>5)&31);
        var p=Point.sample(sampler,x,z);
        if(p.coast()<-.26 || p.coast()>-.10 || p.erosion()<-.19 || p.erosion()>.48
                || Math.abs(p.valley())<.21) return null;
        double gx=Point.sample(sampler,x+48,z).coast()-Point.sample(sampler,x-48,z).coast();
        double gz=Point.sample(sampler,x,z+48).coast()-Point.sample(sampler,x,z-48).coast();
        double norm=Math.hypot(gx,gz);
        if(norm<.038) return null;
        return new Cove(x,z,gx/norm,gz/norm,(hash&1024)==0?1:-1,
                39+((hash>>>11)&15),42+((hash>>>15)&15),6+((hash>>>19)&7));
    }

    int worldX(double u,double v) { return x+(int)Math.round(u*dx-v*hand*dz); }
    int worldZ(double u,double v) { return z+(int)Math.round(u*dz+v*hand*dx); }

    static Shape shape(Climate.Sampler sampler,Point p,Shape s,int sea,int x,int z) {
        if(s.kind()!=Kind.SHORE || s.form()!=Form.BEACH || s.wet() || s.floor()>sea+6
                || Math.abs(p.valley())<.16) return s;
        Cove site=at(sampler,x,z);
        return site==null?s:site.carve(p,s,sea,x,z);
    }

    // A one-block inlet incision changes BEACH to CLIFF. Do not let that
    // material switch abruptly cancel an overlapping, deeper cove incision.
    static Shape merge(Climate.Sampler sampler,Point p,Shape beach,Shape result,int sea,int x,int z) {
        if(result.form()==Form.CLIFF && beach.form()==Form.BEACH && result.floor()<beach.floor()
                && result.equals(Region.inlet(p,beach,sea))) {
            Shape cut=shape(sampler,p,beach,sea,x,z);
            if(cut.floor()<result.floor()) return cut;
        }
        return shape(sampler,p,result,sea,x,z);
    }

    private Shape carve(Point p,Shape s,int sea,int a,int b) {
        double u=(a-x)*dx+(b-z)*dz,v=hand*((b-z)*dx-(a-x)*dz);
        // The footprint ends at radius 96, inside every jittered 256-block cell.
        double r2=u*u+v*v;
        if(r2>=96*96) return s;
        double edge=ramp(96*96,74*74,r2)*ramp(.16,.23,Math.abs(p.valley()))*ramp(7,4,s.floor()-sea);
        double t=(v+width)/(width*1.28);
        double hook=4+curl*t*t+3*Math.sin(t*4);
        double ridge=ramp(-.12,.08,t)*ramp(1.06,.89,t)*ramp(10,3,Math.abs(u-hook));
        double side=v-7*Math.sin(u*.055+p.valley()*3);
        double d=Math.hypot((u-7)/(u<7?78:length),side/width);
        double bay=ramp(1.15,.62,d);
        double cape=ramp(1,.35,Math.hypot((u-2)/31,(v-width-5)/19));
        double target=s.floor()+edge*(bay*(sea-2-3*bay-s.floor())+cape*4);
        target+=edge*ridge*(sea+1-target);
        int y=(int)Math.round(target);
        if(y==s.floor() && cape<.5) return s;
        if(y<sea) return new Shape(Kind.SEA,y,sea,Form.SHELF);
        return new Shape(Kind.SHORE,y,y,cape>.48?Form.CLIFF:Form.BEACH);
    }
}
