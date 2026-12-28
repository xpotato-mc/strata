package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import static net.minecraft.world.level.block.Blocks.*;

final class Quay extends StructurePiece {
    final BlockPos origin;
    final Direction out;
    Quay(BlockPos p,Direction d) {
        super(Harbour.PIECE.get(),0,BoundingBox.fromCorners(
                p.relative(d,-20).relative(d.getClockWise(),-12).below(18),
                p.relative(d,14).relative(d.getClockWise(),12).above(9)));
        origin=p; out=d;
    }
    Quay(StructurePieceSerializationContext ctx,CompoundTag n) {
        super(Harbour.PIECE.get(),n);
        origin=BlockPos.of(n.getLong("QuayOrigin"));
        out=Direction.from2DDataValue(n.getInt("Seaward"));
    }
    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext ctx,CompoundTag n) {
        n.putLong("QuayOrigin",origin.asLong());
        n.putInt("Seaward",out.get2DDataValue());
    }
    BlockPos at(int u,int y,int v) { return origin.relative(out,v).relative(out.getClockWise(),u).above(y); }

    @Override public void postProcess(WorldGenLevel w,StructureManager manager,ChunkGenerator gen,RandomSource random,
            BoundingBox clip,ChunkPos chunk,BlockPos ref) {
        var site=new Site(w,clip);
        site.build();
    }
    // A piece is shared by parallel decorating chunks. All mutable work is local to this call.
    final class Site {
        final WorldGenLevel w;
        final BoundingBox clip;
        Site(WorldGenLevel w,BoundingBox clip) { this.w=w; this.clip=clip; }
        void put(int u,int y,int v,BlockState state) {
            var p=at(u,y,v);
            if(clip.isInside(p)) w.setBlock(p,state,2);
        }
        void put(int u,int y,int v,Block b) { put(u,y,v,b.defaultBlockState()); }
        void footing(int u,int v,Block material) {
            if(!clip.isInside(at(u,0,v))) return;
            for(int y=-1;y>=-18;y--) {
                var p=at(u,y,v);
                if(w.getBlockState(p).blocksMotion()) break;
                put(u,y,v,material);
            }
        }
        void deck(int u,int v,Block b) {
            put(u,0,v,b);
            for(int y=1;y<=3;y++) put(u,y,v,AIR);
        }
        void house(int x,int z,boolean store) {
            Block timber=store?DARK_OAK_PLANKS:SPRUCE_PLANKS;
            for(int u=-3;u<=3;u++) for(int v=-3;v<=3;v++) {
                int a=x+u,b=z+v;
                footing(a,b,COBBLESTONE);
                deck(a,b,OAK_PLANKS);
                boolean edge=Math.abs(u)==3 || Math.abs(v)==3;
                for(int y=1;y<=4;y++) {
                    Block wall=Math.abs(u)==3 && Math.abs(v)==3?STRIPPED_SPRUCE_LOG:
                         y==2 && (Math.abs(u)==1 || Math.abs(v)==1)?GLASS:
                         y==1?COBBLESTONE:y==4?timber:WHITE_TERRACOTTA;
                    put(a,y,b,edge?wall:AIR);
                }
                put(a,5,b,timber);
            }
            for(int v=-4;v<=4;v++) for(int u=-4;u<=4;u++) {
                int h=8-Math.abs(u);
                if(Math.abs(v)==3) for(int y=6;y<h;y++) put(x+u,y,z+v,timber);
                if(u==0) put(x+u,h,z+v,timber);
                else put(x+u,h,z+v,(store?Blocks.DEEPSLATE_TILE_STAIRS:Blocks.SPRUCE_STAIRS)
                        .defaultBlockState().setValue(StairBlock.FACING,u<0?out.getClockWise():out.getCounterClockWise()));
            }
            var door=SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,out);
            put(x,1,z+3,door);
            put(x,2,z+3,door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
            put(x,4,z,LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            put(x+2,1,z-2,BARREL);
            if(store) {
                put(x+2,2,z-2,BARREL);
                put(x-2,1,z-2,HAY_BLOCK);
                put(x-2,1,z,CRAFTING_TABLE);
                return;
            }
            var bed=BLUE_BED.defaultBlockState().setValue(BedBlock.FACING,out.getCounterClockWise());
            put(x,1,z-2,bed);
            put(x-1,1,z-2,bed.setValue(BedBlock.PART,BedPart.HEAD));
            var p=at(x,1,z);
            if(clip.isInside(p)) {
                var villager=EntityType.VILLAGER.create(w.getLevel());
                if(villager!=null) {
                    villager.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,0,0);
                    villager.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.STRUCTURE,null);
                    villager.setPersistenceRequired();
                    w.addFreshEntityWithPassengers(villager);
                }
            }
        }
        void build() {
            for(int v=-17;v<=0;v++) for(int u=-11;u<=11;u++) {
                if(Math.abs(u)>1 && !(v>=-3 || v>=-12 && v<=-11)) continue;
                footing(u,v,COBBLESTONE);
                deck(u,v,STONE_BRICKS);
            }
            for(int v=1;v<=14;v++) {
                int width=v>=12?5:1;
                for(int u=-width;u<=width;u++) {
                    deck(u,v,SPRUCE_PLANKS);
                    if(Math.abs(u)==width && (v%4==0 || v==14)) {
                        footing(u,v,SPRUCE_LOG);
                        put(u,0,v,SPRUCE_LOG);
                        put(u,1,v,SPRUCE_FENCE);
                        if(v==14 || v==8) put(u,2,v,LANTERN);
                    }
                }
            }
            house(-6,-16,false);
            house(6,-16,false);
            house(-6,-7,false);
            house(6,-7,true);
            put(-3,1,-1,BELL);
            put(3,1,-1,BARREL);
        }
    }
}
