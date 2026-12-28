package dev.xpotato.mc.strata;

import java.lang.ref.WeakReference;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.biome.Climate;
import static dev.xpotato.mc.strata.Landform.*;

/** One candidate tributary per 512 m cell. The anchor lies in the receiving river. */
record Cataract(int x,int z,int dx,int dz,int level,int height,int radius) {
    private static final class Cache {
        WeakReference<Climate.Sampler> owner=new WeakReference<>(null);
        final int[] x=new int[16],z=new int[16];
        final Cataract[] sites=new Cataract[16];
    }
    private static final ThreadLocal<Cache> LAST=ThreadLocal.withInitial(Cache::new);

    static Cataract at(Climate.Sampler sampler,int x,int z) {
        int a=x>>9,b=z>>9;
        int hash=(a*73428767)^(b*912931);
        hash^=hash>>>13;
        int u=a*512+192+(hash&124),v=b*512+192+((hash>>>8)&124);
        if(Math.abs(u-x)>152 || Math.abs(v-z)>152) return null;
        var cache=LAST.get();
        if(cache.owner.get()!=sampler) {
            cache.owner=new WeakReference<>(sampler);
            java.util.Arrays.fill(cache.x,0); // anchor X is always nonzero
            java.util.Arrays.fill(cache.sites,null);
        }
        int i=(a&3)+4*(b&3);
        if(cache.x[i]!=u || cache.z[i]!=v) {
            cache.sites[i]=locate(sampler,u,v);
            cache.x[i]=u; cache.z[i]=v;
        }
        return cache.sites[i];
    }

    private static Cataract locate(Climate.Sampler sampler,int x,int z) {
        var p=network(Point.sample(sampler,x,z));
        if(p.coast()<.16 || p.erosion()>.16) return null;
        var river=new Landform(sampler,x&~15,z&~15,16).column(x&15,z&15,75,62);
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

    // A pre-existing stream may join the lower basin only at the same stage.
    boolean accepts(int t,int side,Shape existing) {
        if(!existing.channel()) return true;
        return t<lip(side)-1 && existing.water()==level;
    }

    // Inspect the complete basin and upper rim plus one block around the outlet.
    boolean clear(Climate.Sampler sampler) {
        int a0=(x+dx*68-68)&~15,b0=(z+dz*68-68)&~15;
        for(int a=a0;a<=x+dx*68+68;a+=16) for(int b=b0;b<=z+dz*68+68;b+=16) {
            var grid=new Landform(sampler,a,b,16);
            for(int i=0;i<256;i++) {
                int u=a+(i&15),v=b+(i>>4);
                int along=along(u,v),s=across(u,v);
                if(along<0 || along>=136 || Math.abs(s)>radius+26) continue;
                if(!accepts(along,s,grid.column(i&15,i>>4,75,62))) return false;
            }
        }
        return true;
    }

    int along(int a,int b) { return (a-x)*dx+(b-z)*dz; }
    int across(int a,int b) { return (b-z)*dx-(a-x)*dz; }
    int lip(int side) {
        side=Math.clamp(side,-radius,radius);
        return 48+side*side/112+(int)Math.round(2*Math.sin(side*.23));
    }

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
        if(distance>=26) return original;
        double blend=ramp(26,4,distance)*ramp(0,10,t);
        int rim=stage+2+(int)Math.round(5*ramp(1,12,distance));
        int floor=(int)Math.round(original.floor()+(rim-original.floor())*blend);
        return new Shape(Kind.BANK,floor,floor,distance<6?Erosion.Form.WALL:Erosion.Form.NONE);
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
