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

    static void finish(ChunkAccess chunk,Landform grid,Landform.Shape[] shapes,int x0,int z0,int sea) {
        var pos=new BlockPos.MutableBlockPos();
        boolean beds=RiverNavigation.generate();
        for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
            var s=shapes[x+16*z];
            if(s.kind()==Landform.Kind.BANK && s.floor()>sea+2)
                spring(chunk,grid,shapes,x,z,x0,z0,s.floor(),sea);
            if(!s.channel()) continue;
            int a=x0+x,b=z0+z;
            // Surface rules can flood a bank or remove the top substrate. Seal
            // only channel floors, before carvers and ore features run.
            pos.set(a,s.floor(),b);
            if(!chunk.getBlockState(pos).blocksMotion())
                chunk.setBlockState(pos,Blocks.STONE.defaultBlockState(),false);
            boolean falls=false;
            for(Direction d:CARDINAL) {
                int nx=x+d.getStepX(),nz=z+d.getStepZ();
                var next=nx>=0 && nx<16 && nz>=0 && nz<16 ? shapes[nx+16*nz]
                        :grid.neighbour(x0+nx,z0+nz,sea);
                if(next.channel() && Math.abs(s.water()-next.water())>=3) {
                    falls=true;
                    if(s.water()>next.water())
                        chunk.markPosForPostprocessing(pos.set(a,s.water(),b).immutable());
                }
            }
            if(!beds || s.kind()==Landform.Kind.LAKE) continue;
            Direction downstream=direction(grid,x,z);
            if(downstream==null && !falls) continue;
            if(!chunk.getBlockState(pos.set(a,s.floor()+1,b)).is(Blocks.WATER)) continue;
            var old=chunk.getBlockState(pos.set(a,s.floor(),b));
            if(!old.is(Blocks.GRAVEL) && !old.is(Blocks.STONE) && !old.is(Blocks.DIRT)) continue;
            int flow=falls?4:s.kind()==Landform.Kind.GORGE?2:1;
            chunk.setBlockState(pos,Strata.BED.get().defaultBlockState()
                    .setValue(Riverbed.DOWNSTREAM,downstream==null?Direction.NORTH:downstream)
                    .setValue(Riverbed.FLOW,flow).setValue(Riverbed.NATURAL,true),false);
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
            var next=nx>=0 && nx<16 && nz>=0 && nz<16 ? shapes[nx+16*nz]
                    :grid.neighbour(x0+nx,z0+nz,sea);
            if(!next.channel() || next.water()!=y-1) continue;
            var p=new BlockPos(a,y,b);
            if(!chunk.getBlockState(p.above()).isAir() || !chunk.getBlockState(p.below()).blocksMotion()
                    || !chunk.getBlockState(p).blocksMotion()) return;
            chunk.setBlockState(p,Blocks.WATER.defaultBlockState(),false);
            chunk.markPosForPostprocessing(p);
            return;
        }
    }
}
