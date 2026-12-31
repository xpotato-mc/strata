package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.RandomState;

/** Layout 33. Bounded six-connected search. The current chunk owns every write. */
final class SmallIslands {
    static final int LIMIT=16;
    private static final int[] STEPS={-1,1,-16,16,-256,256};

    static void clean(ChunkAccess chunk,Continents gen,RandomState state) {
        var origin=chunk.getPos();
        int a=origin.getMinBlockX(),b=origin.getMinBlockZ();
        var p=new BlockPos.MutableBlockPos();
        int[] queue=new int[LIMIT];
        for(int sy=32;sy<96;sy+=16) {
            var section=chunk.getSection(chunk.getSectionIndex(sy));
            if(section.hasOnlyAir() || !section.maybeHas(s->!s.blocksMotion())) continue;
            for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
                boolean below=chunk.getBlockState(p.set(a+x,sy-1,b+z)).blocksMotion();
                for(int k=0;k<16;k++) {
                    var s=section.getBlockState(x,k,z);
                    boolean root=!below && TerrainIntegrity.rock(s);
                    below=s.blocksMotion();
                    if(!root || sy+k<=32 || sy+k>=95) continue;
                    queue[0]=((sy+k)<<8)|(z<<4)|x;
                    if(remove(chunk,gen,state,queue,p,a,b)) below=false;
                }
            }
        }
    }

    private static boolean remove(ChunkAccess chunk,Continents gen,RandomState state,int[] q,
                                  BlockPos.MutableBlockPos p,int a,int b) {
        int size=1;
        boolean border=false;
        for(int i=0;i<size;i++) {
            int cell=q[i],x=cell&15,z=(cell>>4)&15,y=cell>>8;
            if(y<=32 || y>=95) return false;
            for(int step:STEPS) {
                if((step==-1 && x==0)||(step==1 && x==15)||(step==-16 && z==0)||(step==16 && z==15)) {
                    border=true;
                    continue;
                }
                int next=cell+step;
                var s=chunk.getBlockState(p.set(a+(next&15),next>>8,b+((next>>4)&15)));
                if(!s.blocksMotion()) continue;
                // Only the lowest indexed member may start a removal.
                if(next<q[0] || !TerrainIntegrity.rock(s)) return false;
                int j=0;
                while(j<size && q[j]!=next) j++;
                if(j<size) continue;
                if(size==LIMIT) return false;
                q[size++]=next;
            }
        }
        if(border) for(int i=0;i<size;i++) {
            int cell=q[i],x=cell&15,z=(cell>>4)&15,y=cell>>8;
            if((x==0 || x==15) && gen.getBaseColumn(a+(x==0?-1:16),b+z,chunk,state).getBlock(y).blocksMotion()) return false;
            if((z==0 || z==15) && gen.getBaseColumn(a+x,b+(z==0?-1:16),chunk,state).getBlock(y).blocksMotion()) return false;
        }
        for(int i=0;i<size;i++) {
            int cell=q[i],x=a+(cell&15),z=b+((cell>>4)&15),y=cell>>8;
            int above=y+1;
            while(above<=95 && chunk.getBlockState(p.set(x,above,z)).blocksMotion()) above++;
            boolean wet=chunk.getBlockState(p.set(x,above,z)).is(Blocks.WATER);
            chunk.setBlockState(p.set(x,y,z),(wet?Blocks.WATER:Blocks.AIR).defaultBlockState(),false);
        }
        return true;
    }
}
