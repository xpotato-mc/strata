package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Surface finishing inside the current chunk only. */
final class Channels {
    private static final Direction[] CARDINAL={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};

    static Direction direction(Landform grid,int x,int z) {
        int a=x&~3,b=z&~3;
        var p=grid.at(a,b);
        var east=grid.at(a+4,b);
        var south=grid.at(a,b+4);
        return RiverFeature.heading(east.valley()-p.valley(),south.valley()-p.valley(),
                east.coast()-p.coast(),south.coast()-p.coast(),-1);
    }

    record Route(Direction downstream,int flow,boolean spill) {}

    private static Landform.Shape adjacent(Landform grid,Landform.Shape[] shapes,int x,int z,int sea) {
        if(x>=0 && x<16 && z>=0 && z<16) return shapes[x+16*z];
        return grid.localNeighbour(x,z,sea);
    }

    // A weak continental gradient leaves the valley axis usable even when its sign is unknown.
    private static Direction.Axis valleyAxis(Landform grid,int x,int z) {
        double dx=Math.abs(grid.border(x+1,z).valley()-grid.border(x-1,z).valley());
        double dz=Math.abs(grid.border(x,z+1).valley()-grid.border(x,z-1).valley());
        if(Math.max(dx,dz)<1e-8) return null;
        return dx<dz?Direction.Axis.X:Direction.Axis.Z;
    }

    // Follow stage before the estimated valley tangent. On a terrace require a
    // strict decrease in continentalness, preventing two-way pushes and cycles.
    static Route route(Landform grid,Landform.Shape[] shapes,int x,int z,int sea) {
        var here=shapes[x+16*z];
        var span=grid.crossing(x,z);
        if(span!=null && span.offset()<span.radius() && here.water()==span.stage())
            return new Route(span.heading(),1,false);
        Direction tangent=direction(grid,x,z),out=null,in=null;
        Direction.Axis axis=grid.inlandFlow && tangent==null && here.water()>sea
                && here.kind()!=Landform.Kind.LAKE?valleyAxis(grid,x,z):null;
        Direction gentle=null;
        int drop=0,rise=0;
        double coast=grid.at(x,z).coast(),best=coast;
        for(Direction d:CARDINAL) {
            int nx=x+d.getStepX(),nz=z+d.getStepZ();
            var next=adjacent(grid,shapes,nx,nz,sea);
            if(!next.channel()) continue;
            // Beyond the chunk we know the climate stage, but not whether
            // the unmodified valley was already submerged. An estimated
            // *incoming* rise is not evidence for a waterfall on a sea-level
            // reach. The high side still owns and records actual outflow.
            boolean outside=nx<0 || nx>=16 || nz<0 || nz>=16;
            if(grid.layout>=45 && outside && here.water()==sea && next.water()>sea
                    && (next.kind()==Landform.Kind.RIVER || next.kind()==Landform.Kind.LAKE)
                    && grid.cataract==null && grid.valley==null) continue;
            int delta=here.water()-next.water();
            if(-delta>rise) { rise=-delta; in=d; }
            if(delta>drop || (delta==drop && delta>0 && d==tangent)) {
                drop=delta;
                out=d;
            } else if(delta==0 && drop==0 && d.getAxis()==axis && next.floor()<=here.floor()
                    && next.kind()!=Landform.Kind.LAKE) {
                double c=grid.border(nx,nz).coast();
                if(c<best) { best=c; gentle=d; }
            } else if(delta==0 && drop==0 && tangent!=null && d!=tangent.getOpposite()) {
                double c=grid.border(nx,nz).coast();
                if(c<coast && (d==tangent || (out!=tangent && c<best && next.floor()<=here.floor()))) {
                    best=c;
                    out=d;
                }
            }
        }
        int step=Math.max(rise,drop);
        // Never infer an outlet by reversing an incoming drop at a blind pool.
        if(grid.layout>=38 && (here.kind()==Landform.Kind.LAKE || step>=3 && out==null)) return null;
        // At a plunge pool the incoming face is known even if no onward path
        // is resolved. Flow 4 disables both propulsion and assisted climbing.
        if(step>=3) return new Route(out!=null?out:in.getOpposite(),4,drop>=3);
        if(out==null && step<=1) out=gentle;
        if(out==null || here.kind()==Landform.Kind.LAKE) return null;
        return new Route(out,step==2?3:here.kind()==Landform.Kind.GORGE?2:1,false);
    }

    static void finish(ChunkAccess chunk,Landform grid,Landform.Shape[] shapes,int x0,int z0,int sea) {
        var pos=new BlockPos.MutableBlockPos();
        boolean beds=RiverNavigation.generate();
        boolean edges=RiverNavigation.waterEdges();
        for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
            var s=shapes[x+16*z];
            if(edges && (s.kind()==Landform.Kind.BANK || s.kind()==Landform.Kind.LAKE))
                WaterEdges.decorate(chunk,grid,shapes,x,z,x0,z0,sea);
            if(s.kind()==Landform.Kind.BANK && s.floor()>sea+2 && grid.crossing(x,z)==null)
                spring(chunk,grid,shapes,x,z,x0,z0,s.floor(),sea);
            if(!s.channel()) continue;
            if(grid.layout>=44) for(var r:grid.window.rivers()) r.finishSpring(chunk,x0+x,z0+z,s);
            int a=x0+x,b=z0+z;
            // Surface rules can flood a bank or remove the top substrate. Seal
            // only channel floors, before carvers and ore features run.
            pos.set(a,s.floor(),b);
            if(!chunk.getBlockState(pos).blocksMotion())
                chunk.setBlockState(pos,Blocks.STONE.defaultBlockState(),false);
            var route=route(grid,shapes,x,z,sea);
            if(route==null || !chunk.getBlockState(pos.set(a,s.water(),b)).is(Blocks.WATER)) continue;
            if(route.spill() || (grid.relief && route.flow()==3 && s.water()-adjacent(grid,shapes,
                    x+route.downstream().getStepX(),z+route.downstream().getStepZ(),sea).water()==2))
                chunk.markPosForPostprocessing(pos.immutable());
            if(!beds || s.kind()==Landform.Kind.LAKE) continue;
            if(!chunk.getBlockState(pos.set(a,s.floor()+1,b)).is(Blocks.WATER)) continue;
            var old=chunk.getBlockState(pos.set(a,s.floor(),b));
            if(!old.is(Blocks.GRAVEL) && !old.is(Blocks.STONE) && !old.is(Blocks.DIRT)) continue;
            chunk.setBlockState(pos,Strata.BED.get().defaultBlockState()
                    .setValue(Riverbed.DOWNSTREAM,route.downstream())
                    .setValue(Riverbed.FLOW,route.flow()).setValue(Riverbed.NATURAL,true),false);
        }
    }

    // A small surface seep on an exposed bank. One candidate per 128 bank columns on average.
    static boolean springCandidate(int x,int z) {
        long k=x*0x9e3779b97f4a7c15L+z*0xd1b54a32d192ed03L;
        k=(k^(k>>>29))*0xbf58476d1ce4e5b9L;
        return (k>>>57)==7;
    }
    private static void spring(ChunkAccess chunk,Landform grid,Landform.Shape[] shapes,
            int x,int z,int x0,int z0,int y,int sea) {
        int a=x0+x,b=z0+z;
        if(!springCandidate(a,b)) return;
        for(Direction d:CARDINAL) {
            int nx=x+d.getStepX(),nz=z+d.getStepZ();
            var next=adjacent(grid,shapes,nx,nz,sea);
            if(!next.channel() || next.water()!=y-1) continue;
            // Only a bank bordering a real water outlet can feed a seep.
            // Across a seam rely on the immutable channel plan, never load a chunk.
            if(nx>=0 && nx<16 && nz>=0 && nz<16 &&
                    !chunk.getBlockState(new BlockPos(x0+nx,y-1,z0+nz)).is(Blocks.WATER)) continue;
            var p=new BlockPos(a,y,b);
            if(!chunk.getBlockState(p.above()).isAir() || !chunk.getBlockState(p.below()).blocksMotion()
                    || !chunk.getBlockState(p).blocksMotion()) return;
            if(RiverNavigation.waterEdges()) {
                WaterEdges.run(chunk,shapes,p,d.getOpposite());
                return;
            }
            chunk.setBlockState(p,Blocks.WATER.defaultBlockState(),false);
            chunk.markPosForPostprocessing(p);
            return;
        }
    }
}
