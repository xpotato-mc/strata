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
        for(int t:new int[]{232,168,288,120,264,200}) for(int sign:new int[]{f.bend(),-f.bend()}) {
            var h=new HangingValley(f.worldX(t,0),f.worldZ(t,0),-sign*f.dz(),sign*f.dx(),
                    30+f.depth()%13,10+f.depth()%5,sign);
            var lake=single(sampler,h.a(218,0),h.b(218,0));
            if(lake.coast()<-.155 || lake.erosion()>.27) continue;
            if(h.clear(sampler)) return h;
        }
        return null;
    }
    private boolean clear(Climate.Sampler sampler) {
        // The origin can be off the climate lattice. Check the actual protected
        // corridor and its banks using the same interpolated values as terrain.
        for(int u=48;u<=282;u+=4) {
            var p=network(single(sampler,a(u,0),b(u,0)));
            if(p.coast()>-.22 && Math.abs(p.valley())<.08) return false;
        }
        // Reuse the 5x5 climate lattice along one chunk row. The protected
        // strip is narrower than eight chunks. Never request a world chunk.
        Landform[] row=new Landform[8];
        int previous=Integer.MIN_VALUE;
        for(int u=48;u<=282;u++) {
            int line=(dx==0?b(u,0):a(u,0))>>4;
            if(line!=previous) {
                java.util.Arrays.fill(row,null);
                previous=line;
            }
            int w=(int)Math.ceil(radius(u))+4;
            int mid=(int)Math.round(centre(u));
            for(int v=mid-w;v<=mid+w;v++) {
                int ax=a(u,v),bz=b(u,v);
                int slot=((dx==0?ax:bz)>>4)&7;
                if(row[slot]==null) row[slot]=new Landform(sampler,ax&~15,bz&~15,3);
                var p=row[slot].at(ax&15,bz&15);
                if(p.coast()>-.22 && Math.abs(p.valley())<.20) {
                    var s=shape(p,75,62,true,true);
                    if(s.channel() || s.kind()==Kind.BANK) return false;
                }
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
    double centre(int u) {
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

    boolean contains(int a,int b,int layout) {
        int u=along(a,b);
        if(layout>=28 && u>170 && u<416 && Math.abs(across(a,b))<160) return true;
        return u>=48 && u<308 && Math.abs(across(a,b))<76;
    }
    // The owner cell has at least 480 blocks of clearance from the fjord
    // anchor. Even with its 42-block bend and the 288-block tributary offset
    // the head and both flanks stay within that cell (458 and 448 blocks).
    Shape profile(int a,int b,Shape original,int sea,int layout,Climate.Sampler sampler) {
        Shape shore=apply(a,b,original,sea,layout>=26,layout>=27);
        if(layout<28 || shore.channel() || original.channel() || original.kind()==Kind.BANK) return shore;
        int u=along(a,b),v=across(a,b);
        if(u<=170 || u>=416 || Math.abs(v)>=160) return shore;
        // The headwall continues inland past the lake. The two spurs taper
        // independently towards the outlet, leaving the downstream view open.
        double phase=((31*x+17*z)&255)*(Math.PI/128);
        double side=v-8*Math.sin(.039*u+phase);
        double head=u-289-11*Math.sin(.051*v-phase);
        double lateral=Math.abs(side);
        double weight=ramp(170,235,u)*ramp(416,320,u)*ramp(160,75,Math.abs(v));
        double flank=ramp(26,63,lateral)*ramp(345,274,u);
        double back=ramp(-27,21,head)*ramp(128,53,lateral);
        double crest=Math.max(flank,back);
        // Do not build a wall across existing river corridors.
        double clearance=CirqueClearance.factor(sampler,this,u,v);
        double relief=26+10*Math.sin(.063*u+.041*v+phase)
                +7*Math.cos(.091*v-.035*u)+4*Math.sin(.17*v+.13*u);
        double target=level(OUTLET,sea)+6+crest*(relief+16*back);
        double fade=Math.max(ramp(13,43,lateral)*ramp(360,276,u),ramp(-37,-4,head));
        double support=weight*fade*clearance;
        // Follow the old submerged slope all the way to the outer boundary.
        // Never restore peaks cut away by the pre-existing lake profile.
        int base=Math.min(shore.floor(),original.floor());
        double foundation=base+ramp(0,.55,support)*Math.max(0,sea-8-base);
        int y=(int)Math.round(foundation+support*Math.max(0,target-foundation));
        if(y<=shore.floor()) return shore;
        return y<=sea?new Shape(Kind.SEA,y,sea,Erosion.Form.SHELF):
                new Shape(Kind.BANK,y,y,Erosion.Form.WALL);
    }

    Shape apply(int a,int b,Shape original,int sea) {
        return apply(a,b,original,sea,false);
    }
    Shape apply(int a,int b,Shape original,int sea,boolean rockSpurs) {
        return apply(a,b,original,sea,rockSpurs,false);
    }
    Shape apply(int a,int b,Shape original,int sea,boolean rockSpurs,boolean glacial) {
        int u=along(a,b),v=across(a,b);
        if(u<48 || u>=308 || Math.abs(v)>=76 || original.channel() || original.kind()==Kind.BANK) return original;
        double d=Math.abs(v-centre(u)),r=radius(u);
        // Only retreat inside the surveyed shoreline. Preserve the outlet,
        // centreline, lake head and a solid buffer to unrelated river channels.
        boolean basin=glacial && u>170;
        double phase=0;
        if(basin) {
            phase=((x*31+z*17)&255)*(Math.PI/128)+.75*(2*ramp(-8,8,v-centre(u))-1);
            double lobe=3.6+2.4*Math.sin(.116*u+phase)+1.2*Math.sin(.267*u-phase);
            r-=lobe*ramp(170,201,u)*ramp(273,235,u);
        }
        double edge=d-r;
        if(u<COAST) {
            // Keep the seven-wide curtain and its plunge channel open. Vary the
            // length of each buttress across the lip, fading out inside the site.
            if(rockSpurs && Math.abs(v)>3 && Math.abs(v)<27 && u>48) {
                double side=Math.abs(v);
                double reach=8+2.5*Math.sin(.62*v+bend)+1.5*Math.sin(1.37*v);
                double blend=ramp(COAST-reach,COAST+1,u)*ramp(3,8,side)*ramp(27,9,side);
                int bed=d>9?original.floor():Math.min(original.floor(),sea-12);
                int rim=level(COAST,sea)+2+(int)Math.round(9*ramp(4,17,side));
                int y=bed+(int)Math.round((rim-bed)*blend);
                if(y!=bed) return y>sea?new Shape(Kind.BANK,y,y,Erosion.Form.WALL):
                        new Shape(Kind.SEA,y,sea,Erosion.Form.SHELF);
            }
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
        if(blend<=0 && !basin) return original;
        // At each lip the cheeks must contain the higher water stage.
        int rim=level(u+1,sea)+2+(int)Math.round(9*ramp(1,14,distance));
        if(basin && distance>1) {
            // Broaden the eroded apron and vary exposed bedrock independently
            // on either shore. Fade to the legacy rim beside the moraine.
            double weight=ramp(170,194,u)*ramp(1,6,distance);
            double spur=Math.sin(.123*u+phase)+.55*Math.sin(.154*v-.091*u+phase);
            double apron=ramp(34+2*spur,5,distance)*ramp(308,284,u)*ramp(76,68,Math.abs(v));
            blend+=(apron-blend)*weight;
            rim+=(int)Math.round(weight*(4*spur-3));
        }
        if(blend<=0) return original;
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
