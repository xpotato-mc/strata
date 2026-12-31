package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/** After carvers the 3x3 footprint is available. Only edit our own undecorated chunk. */
final class LooseRock {
    private static final int[] STEPS={-1,1,-64,64,-4096,4096};
    private static final int LIMIT=64;
    private static boolean natural(BlockState s) {
        return TerrainIntegrity.rock(s) || Geology.rock(s) || s.is(Blocks.TUFF)
                || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM)
                || s.is(Blocks.CLAY) || s.is(Blocks.CALCITE) || s.is(Blocks.RED_SAND)
                || s.is(Blocks.RED_SANDSTONE);
    }

    static void clean(BlockGetter world,ChunkAccess chunk) {
        var pos=chunk.getPos();
        int x0=pos.getMinBlockX(),z0=pos.getMinBlockZ();
        var p=new BlockPos.MutableBlockPos();
        int[] queue=new int[LIMIT];
        for(int y0=64;y0<chunk.getMaxBuildHeight();y0+=16) {
            var section=chunk.getSection(chunk.getSectionIndex(y0));
            if(section.hasOnlyAir() || !section.maybeHas(s->!s.blocksMotion())) continue;
            for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
                boolean below=chunk.getBlockState(p.set(x0+x,y0-1,z0+z)).blocksMotion();
                for(int y=0;y<16;y++) {
                    var state=section.getBlockState(x,y,z);
                    boolean root=!below && natural(state);
                    below=state.blocksMotion();
                    if(!root) continue;
                    queue[0]=((y+y0)<<12)|((z+16)<<6)|(x+16);
                    if(prune(world,chunk,p,queue,x0-16,z0-16)) below=false;
                }
            }
        }
    }

    private static boolean local(int x,int z) { return x>=16 && x<32 && z>=16 && z<32; }
    private static boolean prune(BlockGetter world,ChunkAccess chunk,BlockPos.MutableBlockPos p,int[] q,int a,int b) {
        int size=1;
        for(int i=0;i<size;i++) for(int step:STEPS) {
            int cell=q[i]+step,x=cell&63,z=(cell>>6)&63,y=cell>>12;
            if(x>=48 || z>=48 || y>=chunk.getMaxBuildHeight()) return false;
            p.set(a+x,y,b+z);
            boolean own=local(x,z);
            var s=own?chunk.getBlockState(p):world.getBlockState(p);
            if(!s.blocksMotion()) continue;
            if(y<64 || (own && cell<q[0]) || !natural(s)) return false;
            int j=0;
            while(j<size && q[j]!=cell) j++;
            if(j<size) continue;
            if(size==LIMIT) return false;
            q[size++]=cell;
        }
        for(int i=0;i<size;i++) {
            int cell=q[i],x=cell&63,z=(cell>>6)&63,y=cell>>12;
            if(!local(x,z)) continue;
            p.set(a+x,y,b+z);
            int top=y+1;
            while(top<chunk.getMaxBuildHeight() && chunk.getBlockState(p.setY(top)).blocksMotion()) top++;
            boolean wet=chunk.getBlockState(p.setY(top)).is(Blocks.WATER);
            chunk.setBlockState(p.setY(y),(wet?Blocks.WATER:Blocks.AIR).defaultBlockState(),false);
        }
        return true;
    }
}
