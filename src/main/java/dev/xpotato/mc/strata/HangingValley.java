package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.chunk.ChunkAccess;
import static dev.xpotato.mc.strata.Landform.*;

/** A hanging tributary at right angles to the fjord. u increases uphill. */
record HangingValley(int x,int z,int dx,int dz,int drop,int step,int bend) {
    static final int COAST=60, SECOND=92, THIRD=124, OUTLET=156;
    int a(int u,int v) { return x+dx*u-dz*v; }
    int b(int u,int v) { return z+dz*u+dx*v; }
    int along(int a,int b) { return (a-x)*dx+(b-z)*dz; }
    int across(int a,int b) { return (b-z)*dx-(a-x)*dz; }

    static HangingValley locate(Climate.Sampler sampler,Fjord f) {
        for(int t:new int[]{232,168,288}) for(int sign:new int[]{f.bend(),-f.bend()}) {
            var h=new HangingValley(f.worldX(t,0),f.worldZ(t,0),-sign*f.dz(),sign*f.dx(),
                    30+f.depth()%13,10+f.depth()%5,sign);
            var lake=single(sampler,h.a(218,0),h.b(218,0));
            if(lake.coast()<-.10 || lake.erosion()>.12) continue;
            if(h.clear(sampler,f)) return h;
        }
        return null;
    }
    private boolean clear(Climate.Sampler sampler,Fjord f) {
        // Check lattice corners, not just the centre line. A constant sign and
        // margin keep every interpolated column away from the river network.
        for(int u=44;u<=312;u+=4) {
            int w=u<148?40:80;
            for(int v=-w;v<=w;v+=4) {
                int a=a(u,v),b=b(u,v);
                if((a>>10)!=(x>>10) || (b>>10)!=(z>>10)) return false;
                var p=Point.sample(sampler,a,b);
                if(f.bend()*p.valley()<.31 || p.erosion()>.27 || u>=160 && p.coast()<-.20) return false;
            }
        }
        for(int i=0;i<4;i++) {
            var c=Cataract.at(sampler,(x&~1023)+256+512*(i&1),(z&~1023)+256+512*(i>>1));
            if(c!=null && Math.abs(along(c.x(),c.z())-178)<=270 && Math.abs(across(c.x(),c.z()))<=216)
                return false;
        }
        return true;
    }
    int level(int u,int sea) {
        return u<COAST?sea:sea+drop+step*Math.min(3,(u-COAST)/32);
    }
    boolean lip(int u) { return u>=COAST && u<=OUTLET && (u-COAST)%32==0; }
    private double centre(int u) {
        if(lip(u) || lip(u+1)) return 0;
        return bend*(u<OUTLET?2.4*Math.sin((u-COAST)*Math.PI/32):6*Math.sin((u-OUTLET)*.034));
    }
    private double radius(int u) {
        if(u<COAST) return 9;
        if(u<OUTLET) return 3+7*ramp(4,18,(u-COAST)%32)*ramp(31,23,(u-COAST)%32);
        return 3+31*ramp(162,204,u)*ramp(279,238,u);
    }
    boolean moraine(int u,int v) {
        return u>=150 && u<=180 && Math.abs(u-167+.009*v*v)<=6 && Math.abs(v)<=38;
    }

    Shape apply(int a,int b,Shape original,int sea) {
        int u=along(a,b),v=across(a,b);
        if(u<48 || u>=308 || Math.abs(v)>=76 || original.channel() || original.kind()==Kind.BANK) return original;
        double d=Math.abs(v-centre(u)),r=radius(u);
        double edge=d-r;
        if(u<COAST) {
            if(d>9) return original;
            // The foot opens directly into the deep sea. Never backfill it.
            int floor=Math.min(original.floor(),sea-12);
            return new Shape(Kind.SEA,floor,sea,Erosion.Form.TRENCH);
        }
        int level=level(u,sea);
        if(u<=279 && edge<=0) {
            boolean lake=u>=170;
            double deep=lake?19*ramp(170,212,u)*ramp(279,239,u):6*ramp(9,0,Math.abs((u-60)%32-24));
            int depth=2+(int)Math.round((1+deep)*ramp(0,Math.max(2,r*.67),-edge));
            return new Shape(lake?Kind.LAKE:Kind.GORGE,level-depth,level,
                    lake?Erosion.Form.NONE:depth>4?Erosion.Form.POOL:Erosion.Form.WALL);
        }
        double distance=Math.hypot(Math.max(0,edge),Math.max(0,u-279));
        double blend=ramp(24,4,distance)*ramp(308,284,u);
        if(blend<=0) return original;
        // At each lip the cheeks must contain the higher water stage.
        int rim=level(u+1,sea)+2+(int)Math.round(9*ramp(1,14,distance));
        if(moraine(u,v)) rim+=5+(int)Math.round(2*Math.sin(.63*v));
        int ground=(int)Math.round(original.floor()+(rim-original.floor())*blend);
        if(ground<=sea) return new Shape(Kind.SEA,ground,sea,Erosion.Form.SHELF);
        return new Shape(Kind.BANK,ground,ground,Erosion.Form.WALL);
    }

    void finish(ChunkAccess chunk,Shape[] shapes,int x0,int z0,int sea) {
        var p=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++) {
            int a=x0+(i&15),b=z0+(i>>4),u=along(a,b),v=across(a,b);
            var s=shapes[i];
            if(s.kind()==Kind.BANK && moraine(u,v)) {
                p.set(a,s.floor(),b);
                var old=chunk.getBlockState(p);
                if((old.is(Blocks.STONE) || old.is(Blocks.DIRT) || old.is(Blocks.GRASS_BLOCK)
                        || old.is(Blocks.GRAVEL)) && chunk.getBlockState(p.below()).blocksMotion()) {
                    var rock=switch((int)(net.minecraft.util.Mth.getSeed(a,0,b)&7)) {
                        case 0,1 -> Blocks.ANDESITE;
                        case 2 -> Blocks.COBBLESTONE;
                        default -> Blocks.GRAVEL;
                    };
                    chunk.setBlockState(p,rock.defaultBlockState(),false);
                }
            }
            if(!lip(u+1) || Math.abs(v)>3 || !s.wet() || s.water()!=level(u,sea)) continue;
            int high=level(u+1,sea);
            if(!chunk.getBlockState(p.set(a,s.water(),b)).is(Blocks.WATER)) continue;
            boolean clear=true;
            for(int y=s.water()+1;y<=high;y++)
                if(!chunk.getBlockState(p.setY(y)).isAir()) { clear=false; break; }
            if(!clear) continue;
            // Place flowing water only. The source is the upper channel, not the curtain.
            for(int y=s.water()+1;y<=high;y++) {
                p.setY(y);
                chunk.setBlockState(p,Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,y==high?1:8),false);
            }
            chunk.markPosForPostprocessing(p.immutable());
        }
    }
}
