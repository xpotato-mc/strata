package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/** Shallow cavities with one surface opening. Offsets from the centre stay inside the owning chunk. */
record Cavern(Geology rock, BlockPos top, Direction axis, boolean wet) {
    static long sample(long seed,int x,int z) {
        long k=seed+341873128712L*x+132897987541L*z;
        k=(k^(k>>>30))*0xbf58476d1ce4e5b9L;
        k=(k^(k>>>27))*0x94d049bb133111ebL;
        return k^(k>>>31);
    }

    static boolean selected(long seed,int x,int z) {
        return (sample(seed,x,z)&(OreBelt.rich(seed,x,z)?7:15))==0;
    }

    static Cavern generate(ChunkAccess chunk,long seed,boolean groundwater,boolean thermal) {
        var pos=chunk.getPos();
        if(!selected(seed,pos.x,pos.z)) return null;
        var center=pos.getMiddleBlockPosition(0);
        int y=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,center.getX(),center.getZ());
        if(y<68 || y>192) return null;
        var top=center.atY(y);
        // Depth 5 distinguishes skarn from its interleaved limestone layers.
        var host=chunk.getBlockState(top.below(5));
        for(var rock:Geology.values()) {
            if(!host.is(rock.block.get())) continue;
            if(rock!=Geology.CONTACT && (sample(seed,pos.x,pos.z)&15)!=0) return null;
            var dir=Direction.from2DDataValue((int)(sample(seed,pos.x,pos.z)>>>8)&3);
            // On steep slopes try the other orientations before abandoning a skylight.
            for(int i=0;i<4;i++,dir=dir.getClockWise()) {
                var plan=new Cavern(rock,top,dir,groundwater && (rock==Geology.KARST || rock==Geology.VOLCANIC && thermal));
                if(plan.carve(chunk)) {
                    if(RiverNavigation.CAVE_GROWTH.get()) plan.decorate(chunk);
                    return plan;
                }
            }
            return null;
        }
        return null;
    }

    BlockPos at(int x,int y,int z) {
        return top.relative(axis,x).relative(axis.getClockWise(),z).above(y);
    }

    // Positive values identify columns open to the sky. Other columns keep their roof.
    private int ceiling(int x,int z) {
        int a=Math.abs(x),b=Math.abs(z);
        if(rock==Geology.KARST) {
            int r=(x+2)*(x+2)+z*z;
            if(r<=18 && x<=0) return 4;
            int d=(x-1)*(x-1)+z*z;
            return d<=26?-4-d/7:-20;
        }
        if(rock==Geology.VOLCANIC) {
            if((x+4)*(x+4)+z*z<=4) return 4;
            int offset=Math.abs(z-(x>=2?1:0));
            return offset<=2?-6-offset:-20;
        }
        int offset=Math.abs(z-Math.floorDiv(x+2,4));
        if(a<=2 && offset<=1) return 4;
        return offset<=1?-5-offset:-20;
    }

    private int floor(int x,int z) {
        if(rock==Geology.KARST) {
            int r=(x+2)*(x+2)+z*z;
            if(x<=0 && r>12 && r<=18) return -2;
            if(x<=0 && r>8 && r<=12) return -5;
            if(r<=4) return -13;
            if(z==0 && x>=1 && x<=5) return -11;
            return -10;
        }
        if(rock==Geology.VOLCANIC) return -11;
        return -16+Math.abs(x)/2+Math.abs(z-Math.floorDiv(x+2,4));
    }

    private Block material(int x,int y,int z,int base,int roof) {
        if(rock==Geology.KARST) {
            if(wet && y<=-10 && ((x+2)*(x+2)+z*z<=4 || (z==0 && x>=0 && x<=5))) return Blocks.WATER;
            if(x>=2 && z!=0 && (x+z*3)%5==0 && roof-base>=5) {
                if(y==base+1 || y==roof) return Blocks.DRIPSTONE_BLOCK;
                if(y==base+2 || y==roof-1) return Blocks.POINTED_DRIPSTONE;
            }
        } else if(rock==Geology.VOLCANIC && y==base+1) {
            if(wet && (x+4)*(x+4)+z*z<=2) return Blocks.WATER;
            if(z==0 && x>=2 && x<=5) return Blocks.MAGMA_BLOCK;
            return z==1?Blocks.BASALT:Blocks.SMOOTH_BASALT;
        } else if(rock==Geology.CONTACT && y==base+1 && x%2==0) return Blocks.TUFF;
        return Blocks.CAVE_AIR;
    }

    // Only inspect the banks of the spring after both carving passes succeeded.
    void decorate(ChunkAccess chunk) {
        if(!wet || rock!=Geology.KARST) return;
        for(int x=1;x<=5;x++) for(int z=-1;z<=1;z+=2) {
            var p=at(x,-9,z);
            if(ceiling(x,z)>=0 || ceiling(x,z)<-9 || !chunk.getBlockState(p).isAir()
                    || !chunk.getBlockState(at(x,-10,0)).is(Blocks.WATER)
                    || !chunk.getBlockState(p.below()).blocksMotion()) continue;
            // The skylight ends at x=0. Keep fungi at least four steps into shade.
            var plant=x>=4 && (x+z)%3==0?Blocks.BROWN_MUSHROOM:Blocks.MOSS_CARPET;
            chunk.setBlockState(p,plant.defaultBlockState(),false);
        }
    }

    boolean carve(ChunkAccess chunk) {
        if(!chunk.getAllReferences().isEmpty() || !chunk.getAllStarts().isEmpty()
                || !chunk.getPos().getMiddleBlockPosition(top.getY()).equals(top)
                || top.getY()-17<chunk.getMinBuildHeight() || top.getY()+5>=chunk.getMaxBuildHeight()) return false;
        return pass(chunk,false) && pass(chunk,true);
    }

    private boolean pass(ChunkAccess chunk,boolean write) {
        for(int x=-6;x<=6;x++) for(int z=-5;z<=5;z++) {
            int roof=ceiling(x,z),base=floor(x,z);
            if(roof<=base) continue;
            var p=at(x,0,z);
            if(!write && roof>0) {
                int surface=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,p.getX(),p.getZ());
                if(Math.abs(surface-top.getY())>3) return false;
            }
            for(int y=base;y<=roof;y++) {
                var q=p.above(y);
                if(!write) {
                    var b=chunk.getBlockState(q);
                    if(y>base) {
                        if(b.is(Blocks.GRANITE) && chunk.getBlockState(q.below()).is(Blocks.ANDESITE)
                                || b.is(Blocks.ANDESITE) && chunk.getBlockState(q.above()).is(Blocks.GRANITE)) return false;
                        for(Direction d:Direction.Plane.HORIZONTAL)
                            if(!chunk.getBlockState(q.relative(d)).getFluidState().isEmpty()) return false;
                        if(wet && material(x,y,z,base,roof)==Blocks.WATER)
                            for(Direction d:Direction.Plane.HORIZONTAL)
                                if(!chunk.getBlockState(q.relative(d)).blocksMotion()) return false;
                        if(y==roof) {
                            var cap=chunk.getBlockState(q.above());
                            if(!cap.getFluidState().isEmpty() || cap.getBlock() instanceof net.minecraft.world.level.block.FallingBlock
                                    || roof<0 && !cap.blocksMotion()) return false;
                        }
                    }
                    if(roof>0 && y>=-3 && (b.isAir() || b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.DIRT)
                            || b.is(Blocks.SHORT_GRASS) || b.is(Blocks.FERN) || b.is(Blocks.SNOW) || b.is(Blocks.SNOW_BLOCK))) continue;
                    if(!Underground.host(b)) return false;
                } else if(y==base && wet && rock==Geology.VOLCANIC && x==-4 && z==0) {
                    chunk.setBlockState(q,Strata.SINTER.get().defaultBlockState(),false);
                } else if(y>base) {
                    Block block=material(x,y,z,base,roof);
                    BlockState next=block.defaultBlockState();
                    if(block==Blocks.POINTED_DRIPSTONE)
                        next=next.setValue(PointedDripstoneBlock.TIP_DIRECTION,y==base+2?Direction.UP:Direction.DOWN);
                    if(!chunk.getBlockState(q).isAir()) chunk.setBlockState(q,next,false);
                }
            }
        }
        return true;
    }
}
