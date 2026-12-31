package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;

import static dev.xpotato.mc.strata.Landform.*;

/** Layout 4. Heights are shared by single-column queries and the surface pass. */
final class Erosion {
    enum Form { NONE, POOL, BAR, TERRACE, WALL, BEACH, FLAT, CLIFF, SHELF, TRENCH, SUBMARINE_CANYON, SEAMOUNT, GRAVEL_BAR, SILT, BRAID }

    private static Point sample(Landform grid,Climate.Sampler climate,int x,int z) {
        return grid!=null?grid.border(x,z):network(single(climate,x,z));
    }

    static Shape shape(Point p,int ground,int sea,Landform grid,Climate.Sampler climate,int x,int z,boolean relief) {
        var s=Landform.shape(p,ground,sea,true,relief,grid!=null && grid.layout>=44);
        if(s.channel()) return pool(p,s,sea,grid,climate,x,z,relief);
        if(s.kind()!=Kind.BANK || s.wet() || p.coast()<=.04 || p.erosion()>.30) return s;
        double incision=ramp(.18,.56,-p.erosion())*ramp(.05,.30,p.coast());
        double edge=Math.abs(p.valley())-(.023-.009*incision);
        if(edge<0 || edge>.065) return s;
        int stage=Landform.shape(new Point(p.coast(),p.erosion(),0),ground,sea,true,relief,grid!=null && grid.layout>=44).water();
        if(s.floor()<=stage) return s;
        if(incision>.55 && edge>.006 && edge<.046 && s.floor()>stage+2) {
            // Steepen the inside face while tapering the uplift back to zero.
            int lift=(int)Math.round(4*incision*ramp(.006,.016,edge)*ramp(.046,.026,edge));
            return bank(s.floor()+lift,Form.WALL);
        }
        if(incision>.25) return s;
        if(edge<=.011 && s.floor()==stage+1 && p.erosion()>-.16) {
            // Curvature of the signed valley field along its approximate tangent.
            double w=sample(grid,climate,x-4,z).valley(),e=sample(grid,climate,x+4,z).valley();
            double n=sample(grid,climate,x,z-4).valley(),b=sample(grid,climate,x,z+4).valley();
            if(inside(p.valley(),w,e,n,b)) return bank(stage,Form.BAR);
        }
        if(edge>.013 && edge<.060 && s.floor()>stage+1) {
            int bench=edge<.032?2:5;
            double weight=ramp(.013,.021,edge)*ramp(.060,.043,edge);
            int cut=Math.clamp(stage+bench-s.floor(),-3,3);
            int y=s.floor()+(int)Math.round(cut*weight);
            if(y!=s.floor()) return bank(y,Form.TERRACE);
        }
        return s;
    }

    static boolean inside(double v,double w,double e,double n,double s) {
        double dx=e-w,dz=s-n,g=dx*dx+dz*dz;
        double curve=(w+e-2*v)*dz*dz+(n+s-2*v)*dx*dx;
        return g>1e-10 && Math.signum(v)*curve<-.00012*g;
    }
    private static Shape bank(int y,Form form) { return new Shape(Kind.BANK,y,y,form); }

    static Shape pool(Point p,Shape s,int sea,Landform grid,Climate.Sampler climate,int x,int z,boolean relief) {
        boolean legacy=p.coast()>=.34 && p.coast()<.38 && s.kind()==Kind.GORGE;
        if(!legacy && !(relief && p.coast()>.05 && p.erosion()<-.18 && s.kind()!=Kind.LAKE)) return s;
        if(!lip(sample(grid,climate,x-1,z),s,sea,relief,grid!=null && grid.layout>=44) && !lip(sample(grid,climate,x+1,z),s,sea,relief,grid!=null && grid.layout>=44)
                && !lip(sample(grid,climate,x,z-1),s,sea,relief,grid!=null && grid.layout>=44) && !lip(sample(grid,climate,x,z+1),s,sea,relief,grid!=null && grid.layout>=44)) return s;
        return scour(s);
    }
    static Shape scour(Shape s) {
        if(s.water()-s.floor()>=4) return s;
        return new Shape(s.kind(),Math.max(s.water()-4,s.floor()-2),s.water(),Form.POOL);
    }
    private static boolean lip(Point p,Shape s,int sea,boolean relief,boolean smooth) {
        if(!relief && p.coast()<.38) return false;
        Shape up=Landform.shape(p,sea,sea,true,relief,smooth);
        return up.channel() && up.water()-s.water()>=3;
    }

    static void surface(ChunkAccess chunk,Shape[] shapes,int x0,int z0) {
        var pos=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++) {
            var s=shapes[i];
            if(s.kind()!=Kind.SHORE && s.form()!=Form.BAR && s.form()!=Form.WALL) continue;
            pos.set(x0+(i&15),s.floor(),z0+(i>>4));
            var old=chunk.getBlockState(pos);
            if(!old.is(Blocks.STONE) && !old.is(Blocks.DIRT) && !old.is(Blocks.GRASS_BLOCK)
                    && !old.is(Blocks.GRAVEL) && !old.is(Blocks.SAND)) continue;
            if(!chunk.getBlockState(pos.below()).blocksMotion()) continue;
            var material=switch(s.form()) {
                case BAR, BEACH -> Blocks.SAND;
                case FLAT -> Blocks.CLAY;
                default -> (s.floor()&7)<2?Blocks.ANDESITE:Blocks.STONE;
            };
            chunk.setBlockState(pos,material.defaultBlockState(),false);
        }
    }
}
