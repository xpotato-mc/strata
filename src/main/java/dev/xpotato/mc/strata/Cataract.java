package dev.xpotato.mc.strata;

import java.lang.ref.WeakReference;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.biome.Climate;
import static dev.xpotato.mc.strata.Landform.*;

/** One candidate tributary per 512 m cell. The anchor lies in the receiving river. */
record Cataract(int x,int z,int dx,int dz,int level,int height,int radius) {
    private static final class Cache {
        WeakReference<Climate.Sampler> owner=new WeakReference<>(null);
        int x,z;
        Cataract site;
    }
    private static final ThreadLocal<Cache> LAST=ThreadLocal.withInitial(Cache::new);

    static Cataract at(Climate.Sampler sampler,int x,int z) {
        int a=x>>9,b=z>>9;
        int hash=(a*73428767)^(b*912931);
        hash^=hash>>>13;
        int u=a*512+192+(hash&124),v=b*512+192+((hash>>>8)&124);
        if(Math.abs(u-x)>152 || Math.abs(v-z)>152) return null;
        var cache=LAST.get();
        if(cache.owner.get()!=sampler || cache.x!=u || cache.z!=v) {
            var found=locate(sampler,u,v);
            if(cache.owner.get()!=sampler) cache.owner=new WeakReference<>(sampler);
            cache.x=u; cache.z=v; cache.site=found;
        }
        return cache.site;
    }

    private static Cataract locate(Climate.Sampler sampler,int x,int z) {
        var p=network(Point.sample(sampler,x,z));
        if(p.coast()<.16 || p.erosion()>.16) return null;
        var river=shape(p,75,62,true,true);
        if(!river.channel() || river.water()-river.floor()<2) return null;
        double best=.042;
        Cataract site=null;
        for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            int dx=dir.getStepX(),dz=dir.getStepZ();
            var cliff=network(Point.sample(sampler,x+48*dx,z+48*dz));
            var head=network(Point.sample(sampler,x+84*dx,z+84*dz));
            double score=Math.min(Math.abs(cliff.valley()),Math.abs(head.valley()));
            if(score<=best || cliff.valley()*head.valley()<=0 || Math.min(cliff.coast(),head.coast())<.12) continue;
            var candidate=new Cataract(x,z,dx,dz,river.water(),32+(int)(16*ramp(.1,.65,-head.erosion())),
                    24+(int)(12*ramp(.04,.18,score)));
            // Use the seed's depth field at the intended headwater elevation, before surface carving.
            var headwater=new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(
                    x+84*dx,candidate.level+candidate.height,z+84*dz);
            if(sampler.depth().compute(headwater)<0 || !candidate.clear(sampler)) continue;
            best=score;
            site=candidate;
        }
        return site;
    }

    // Inspect the upper catchment only for qualified anchors. Four-block interpolation is
    // identical to Landform.single, including the nonlinear branch split after interpolation.
    boolean clear(Climate.Sampler sampler) {
        for(int t=1;t<48;t++) {
            var p=network(single(sampler,x+t*dx,z+t*dz));
            var s=shape(p,75,62,true,true);
            if(s.channel() && s.water()!=level) return false;
        }
        int x0=x+dx*88-64,z0=z+dz*88-64;
        for(int a=x0;a<x0+128;a+=16) for(int b=z0;b<z0+128;b+=16) {
            var grid=new Landform(sampler,a,b,16);
            for(int i=0;i<256;i++) {
                int u=a+(i&15),v=b+(i>>4);
                int t=along(u,v),s=across(u,v);
                if(t>=136 || Math.abs(s)>radius+26 || t<lip(s)-1) continue;
                var p=grid.at(i&15,i>>4);
                if(Math.abs(p.valley())<.103 && shape(p,75,62,true,true).channel()) return false;
            }
        }
        return true;
    }

    int along(int a,int b) { return (a-x)*dx+(b-z)*dz; }
    int across(int a,int b) { return (b-z)*dx-(a-x)*dz; }
    int lip(int side) { return 48+side*side/112+(int)Math.round(2*Math.sin(side*.23)); }

    boolean spray(int a,int y,int b) {
        int t=along(a,b),s=across(a,b);
        if(t<16 || t>72 || Math.abs(s)>radius+12) return false;
        int d=t-lip(s);
        return y>=level+(d>4?height-6:-8) && y<=level+(d< -8?12:height+4);
    }

    Shape apply(int a,int b,Shape original) {
        int t=along(a,b),s=across(a,b),w=Math.abs(s);
        if(t<=0 || t>=136 || w>radius+32) return original;
        // Retain the main river at the mouth. Expand the outlet into a plunge basin.
        if(original.channel()) return original;
        int edge=lip(s);
        double width=4+(radius-4)*ramp(4,38,t);
        if(t>=edge) width=radius-10*ramp(edge,82,t);
        double distance=Math.hypot(w,Math.max(0,t-78))-width;
        boolean upper=t>=edge;
        int stage=level+(upper?height:0);
        if(distance<=0) {
            int depth=upper?3:3+(int)Math.round(6*ramp(16,44,t)*ramp(0,9,-distance));
            return new Shape(Kind.GORGE,stage-depth,stage,!upper && depth>=5?Erosion.Form.POOL:Erosion.Form.NONE);
        }
        if(distance>=26 || (original.channel() && !upper)) return original;
        double blend=ramp(26,4,distance)*ramp(0,10,t);
        int rim=stage+2+(int)Math.round(5*ramp(1,12,distance));
        int floor=(int)Math.round(original.floor()+(rim-original.floor())*blend);
        return new Shape(Kind.BANK,floor,floor,Erosion.Form.WALL);
    }

    // Only exposed mineral rims in the splash zone. No replacement of ore, trees or water.
    void green(net.minecraft.world.level.chunk.ChunkAccess chunk,Shape[] shapes,int x0,int z0) {
        var pos=new net.minecraft.core.BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++) {
            var s=shapes[i];
            if(s.form()!=Erosion.Form.WALL) continue;
            int u=x0+(i&15),v=z0+(i>>4);
            if(!spray(u,s.floor(),v)) continue;
            pos.set(u,s.floor(),v);
            var old=chunk.getBlockState(pos);
            if(!(old.is(Blocks.STONE) || old.is(Blocks.ANDESITE)) || !chunk.getBlockState(pos.above()).isAir()) continue;
            long patch=net.minecraft.util.Mth.getSeed(u>>2,0,v>>2);
            if((patch&3)==0) continue;
            chunk.setBlockState(pos,Blocks.MOSS_BLOCK.defaultBlockState(),false);
            long scatter=net.minecraft.util.Mth.getSeed(u,0,v);
            if((scatter&7)==0) chunk.setBlockState(pos.above(),Blocks.FERN.defaultBlockState(),false);
        }
    }
}
