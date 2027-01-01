package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Independent rock-hosted features. Anchor margins exceed every footprint, so
 * negative coordinates, chunk order and neighbour availability cannot clip a seam. */
final class DeepStrata {
    private DeepStrata() {}
    record Site(int x,int y,int z,boolean east,long key) {}
    private static long mix(long x) {
        x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;
        x=(x^(x>>>27))*0x94d049bb133111ebL;
        return x^(x>>>31);
    }
    private static long field(long seed,int x,int z) {
        return mix(seed+0x632be59bd9b4e019L*x+0x9e3779b97f4a7c15L*z);
    }
    static Site site(long seed,int x,int z,boolean gallery) {
        int size=gallery?512:256;
        int a=Math.floorDiv(x,size),b=Math.floorDiv(z,size);
        long key=field(seed^(gallery?395901:706803),a,b);
        int span=size-112;
        return new Site(a*size+56+Math.floorMod(key,span),
                gallery?-410-Math.floorMod(key>>>33,438):-202-Math.floorMod(key>>>33,164),
                b*size+56+Math.floorMod(key>>>16,span),(key&0x400000000000L)!=0,key);
    }
    private static final Block[] ORES={Blocks.DEEPSLATE_IRON_ORE,Blocks.DEEPSLATE_COPPER_ORE,
            Blocks.DEEPSLATE_IRON_ORE,Blocks.DEEPSLATE_REDSTONE_ORE,
            Blocks.DEEPSLATE_GOLD_ORE,Blocks.DEEPSLATE_LAPIS_ORE};
    static void generate(ChunkAccess chunk,long seed) {
        if(chunk.getMinBuildHeight()!=-1024 || chunk.getMaxBuildHeight()!=1024)return;
        int x=chunk.getPos().getMinBlockX(),z=chunk.getPos().getMinBlockZ();
        var pos=new BlockPos.MutableBlockPos();
        paint(chunk,pos,x,z,site(seed,x,z,false),false);
        paint(chunk,pos,x,z,site(seed,x,z,true),true);
        // Independent lodes follow dipping fractures. Work only at their intersections.
        long key=field(seed^951793,x>>7,z>>7);
        var vein=new Site((x&~127)+41+Math.floorMod(key,46),-225-Math.floorMod(key>>>22,720),
                (z&~127)+41+Math.floorMod(key>>>12,46),key<0,key);
        lode(chunk,pos,x,z,vein,0);
    }
    private static void paint(ChunkAccess chunk,BlockPos.MutableBlockPos p,int x0,int z0,Site s,boolean mine) {
        int u0=s.east?x0-s.x:z0-s.z,v0=s.east?z0-s.z:x0-s.x;
        if(u0>49 || u0< -64 || v0>32 || v0< -47)return;
        int run=mine?34+(int)(s.key&15):26+(int)(s.key&15);
        double phase=(s.key>>>48)*.001;
        for(int u=Math.max(-run,u0);u<=Math.min(run,u0+15);u++) {
            double shift=mine?0:6*Math.sin(u*.12+phase);
            double radius=mine?0:(5+2.4*Math.cos(u*.21+phase))*Math.sqrt(1-u*u/(double)(run*run));
            for(int v=v0;v<v0+16;v++) {
                int x=s.x+(s.east?u:v),z=s.z+(s.east?v:u);
                if(mine) {
                    boolean room=Math.abs(u)<=5 && Math.abs(v)<=5;
                    boolean cross=Math.abs(u)<=1 && Math.abs(v)<=21;
                    if(!room && !cross && Math.abs(v)>1)continue;
                    boolean frame=!room && (Math.abs(v)<=1?u%6==0:v%6==0);
                    int roof=room?5:3;
                    for(int h=-1;h<=roof;h++) {
                        BlockState block=Blocks.CAVE_AIR.defaultBlockState();
                        if(h<0)block=Blocks.SPRUCE_PLANKS.defaultBlockState();
                        else if(h==0 && v==0)block=Blocks.RAIL.defaultBlockState().setValue(
                                RailBlock.SHAPE,s.east?RailShape.EAST_WEST:RailShape.NORTH_SOUTH);
                        else if(room && Math.abs(u)==4 && Math.abs(v)==4)
                            block=Blocks.SPRUCE_LOG.defaultBlockState();
                        else if(room && h==roof && Math.abs(u)==4 || frame && h==roof)
                            block=Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,
                                    (Math.abs(v)<=1 || room)==s.east?Direction.Axis.Z:Direction.Axis.X);
                        else if(frame && Math.min(Math.abs(u),Math.abs(v))==1)
                            block=Blocks.SPRUCE_LOG.defaultBlockState();
                        put(chunk,p.set(x,s.y+h,z),block);
                    }
                } else {
                    // One level for the entire lens. The continuous rock shell
                    // separates it from both galleries and the ocean floor.
                    double margin=radius-Math.abs(v-shift);
                    if(margin<=0)continue;
                    int depth=1+(int)(margin*.6),roof=1+(int)(margin*.74);
                    for(int h=1-depth;h<=roof;h++)put(chunk,p.set(x,s.y+h,z),
                            (h<=0?Blocks.WATER:Blocks.CAVE_AIR).defaultBlockState());
                }
            }
        }
        if(mine)lode(chunk,p,x0,z0,s,2);
    }
    private static void lode(ChunkAccess chunk,BlockPos.MutableBlockPos p,int x0,int z0,Site s,int margin) {
        int u0=s.east?x0-s.x:z0-s.z,v0=s.east?z0-s.z:x0-s.x;
        if(u0>37 || u0< -52 || v0>23 || v0< -38)return;
        int length=20+(int)(s.key&15);
        var ore=ORES[Math.floorMod(s.key>>>38,ORES.length)].defaultBlockState();
        double slope=margin==0?((s.key>>>9&31)-16)*.032:0;
        for(int u=Math.max(-length,u0);u<=Math.min(length,u0+15);u++){
            int center=margin+(int)Math.round(slope*u+2*Math.sin(u*.16));
            int y=s.y+Math.floorDiv(u,5);
            for(int v=Math.max(v0,center-1);v<=Math.min(v0+15,center+1);v++){
                int x=s.x+(s.east?u:v),z=s.z+(s.east?v:u);
                long grade=field(s.key,x,z);
                int h=y+(v-center)+((grade&1)==0?0:1);
                if((grade&14)>=(v==center?12:4))continue;
                put(chunk,p.set(x,h,z),ore);
            }
        }
    }
    private static void put(ChunkAccess chunk,BlockPos p,BlockState b) {
        if(chunk.getBlockState(p).is(Blocks.DEEPSLATE))chunk.setBlockState(p,b,false);
    }
}
