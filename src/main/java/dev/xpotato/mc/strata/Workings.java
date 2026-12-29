package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Small structures opening onto a natural cave. No block entities, loot, or running machinery. */
final class Workings {
    enum Kind { TRIAL, COLLAPSE, CAMP, RUIN }
    private Workings() {}

    static Kind generate(ChunkAccess c,long seed,CaveRegions caves,boolean mines,boolean ruins) {
        if(!mines && !ruins || !c.getAllReferences().isEmpty() || !c.getAllStarts().isEmpty()) return null;
        var pos=c.getPos();
        long hash=Cavern.sample(seed^0x6472696674L,pos.x,pos.z);
        if((hash&7)!=0) return null;
        boolean rich=OreBelt.rich(seed,pos.x,pos.z);
        if(!rich && (hash&31)!=0) return null;
        int low=Math.max(-44,c.getMinBuildHeight()+2),high=Math.min(31,c.getMaxBuildHeight()-4);
        int attempts=0;
        var scan=new BlockPos.MutableBlockPos();
        for(int i=0;i<8;i++) {
            var dir=Direction.from2DDataValue(((int)(hash>>>9)+i) & 3);
            var start=pos.getMiddleBlockPosition(0).relative(dir.getOpposite(),4).relative(dir.getClockWise(),i<4?-3:2);
            for(int y=low;y<=high;y++) {
                scan.set(start.getX(),y,start.getZ());
                if(!c.getBlockState(scan).isAir() || !rock(c.getBlockState(scan.below()))
                        || !rock(c.getBlockState(scan.relative(dir)))) continue;
                var b=c.getNoiseBiome(scan.getX()>>2,y>>2,scan.getZ()>>2);
                if(!CaveFeatures.member(caves,b)) continue;
                var p=scan.immutable();
                boolean ancient=ruins && (b.equals(caves.limestone()) || b.equals(caves.crystal()))
                        && (!mines || (hash>>>12&3)==0);
                if(!ancient && !mines) continue;
                Kind kind=ancient?Kind.RUIN:rich && (hash&32)==0?Kind.CAMP:
                        (hash&64)==0?Kind.TRIAL:Kind.COLLAPSE;
                if(place(c,p,dir,kind,b.equals(caves.volcanic()) || b.equals(caves.crystal()))) return kind;
                if(++attempts>=6) return null;
            }
        }
        return null;
    }

    private static boolean rock(BlockState s) {
        return Underground.host(s) && !s.is(MineTimbers.ORES) && !s.is(Blocks.CALCITE);
    }
    private static BlockPos at(BlockPos p,Direction dir,int v,int u) {
        return p.relative(dir,v).relative(dir.getClockWise(),u);
    }
    private static int span(boolean room,int v) { return room && v>=3?2:0; }

    // Validate all excavation, solid rim, roof and bed before changing the first block.
    // Ore is accepted only in the untouched back wall. Never tunnel through an ore body.
    static boolean place(ChunkAccess c,BlockPos door,Direction dir,Kind kind,boolean dark) {
        boolean room=kind==Kind.CAMP || kind==Kind.RUIN;
        int length=room?6:4;
        if(!dir.getAxis().isHorizontal() || !c.getPos().equals(new net.minecraft.world.level.ChunkPos(door))
                || door.getY()-2<c.getMinBuildHeight() || door.getY()+3>=c.getMaxBuildHeight()
                || !c.getBlockState(door).isAir() || !c.getBlockState(door.above()).isAir()
                || !rock(c.getBlockState(door.below()))) return false;
        var origin=c.getNoiseBiome(door.getX()>>2,door.getY()>>2,door.getZ()>>2);
        if(origin.is(Biomes.DEEP_DARK)) return false;
        Block ore=null;
        for(int v=1;v<=length+1;v++) {
            int radius=span(room,v+1)+1;
            for(int u=-radius;u<=radius;u++) {
                var col=at(door,dir,v,u);
                if(!ForestFloor.sameChunk(door,col)) return false;
                for(int h=-2;h<=3;h++) {
                    var a=col.above(h);
                    var s=c.getBlockState(a);
                    if(s.is(MineTimbers.ORES) && v==length+1 && h>=0 && h<=1
                            && Math.abs(u)<=span(room,v) && s.isSolidRender(c,a) && s.getFluidState().isEmpty()) {
                        ore=s.getBlock();
                    } else if(!rock(s)) return false;
                    if((h==-2 || (a.getY()&3)==0) && !c.getNoiseBiome(a.getX()>>2,a.getY()>>2,a.getZ()>>2).equals(origin)) return false;
                }
            }
        }
        var log=dark?Blocks.DARK_OAK_LOG:Blocks.SPRUCE_LOG;
        for(int v=1;v<=length;v++) {
            int radius=span(room,v);
            for(int u=-radius;u<=radius;u++) {
                var a=at(door,dir,v,u);
                for(int h=0;h<(radius==0?2:3);h++) put(c,a.above(h),Blocks.CAVE_AIR);
                if(kind==Kind.RUIN) {
                    put(c,a.below(),u==0?Blocks.POLISHED_ANDESITE:dark?Blocks.DEEPSLATE_TILES:Blocks.STONE_BRICKS);
                    if(Math.abs(u)==2 && (v==3 || v==6)) {
                        int height=u==2 && v==3?1:3;
                        for(int h=0;h<height;h++) put(c,a.above(h),h==0?Blocks.CHISELED_STONE_BRICKS:
                                dark?Blocks.CRACKED_DEEPSLATE_BRICKS:Blocks.MOSSY_STONE_BRICKS);
                    }
                } else if(kind==Kind.CAMP) {
                    if(u==0) c.setBlockState(a,Underground.rail(dir),false);
                    if(Math.abs(u)==2 && (v==3 || v==6)) {
                        put(c,a,log);
                        put(c,a.above(),log);
                    }
                    if(v==3 || v==6) beam(c,a.above(2),log,dir.getClockWise());
                    if(u==-2 && (v==4 || v==5)) beam(c,a,log,dir);
                    if(u==-1 && v==5) put(c,a,Blocks.CRAFTING_TABLE);
                    if(u==1) put(c,a.below(),v==6?Blocks.CAULDRON:Blocks.STONE_BRICK_SLAB);
                }
            }
        }
        if(kind==Kind.COLLAPSE) {
            put(c,at(door,dir,3,0),Blocks.GRAVEL);
            put(c,at(door,dir,4,0),dark?Blocks.COBBLED_DEEPSLATE:Blocks.COBBLESTONE);
            put(c,at(door,dir,4,0).above(),Blocks.GRAVEL);
        }
        if(kind==Kind.RUIN) put(c,at(door,dir,6,0),dark?Blocks.CHISELED_DEEPSLATE:Blocks.CHISELED_STONE_BRICKS);
        else if(kind==Kind.TRIAL || kind==Kind.CAMP) {
            var cap=ore!=null && RiverNavigation.mineTimbers()?MineTimbers.marker(ore,false):log;
            beam(c,at(door,dir,1,0).above(2),cap,dir.getClockWise());
        }
        return true;
    }

    private static void put(ChunkAccess c,BlockPos a,Block b) { c.setBlockState(a,b.defaultBlockState(),false); }
    private static void beam(ChunkAccess c,BlockPos a,Block b,Direction dir) {
        c.setBlockState(a,b.defaultBlockState().setValue(RotatedPillarBlock.AXIS,dir.getAxis()),false);
    }
}
