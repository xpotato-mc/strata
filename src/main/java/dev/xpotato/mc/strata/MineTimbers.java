package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

final class MineTimbers {
    static final TagKey<Block> ORES=TagKey.create(Registries.BLOCK,ResourceLocation.parse("c:ores"));
    private static final ResourceLocation MINE=ResourceLocation.parse("minecraft:mineshaft");

    private static final ResourceLocation MESA=ResourceLocation.parse("minecraft:mineshaft_mesa");

    static void decorate(WorldGenLevel w,ChunkAccess chunk,StructureManager manager,boolean drifts,boolean extended,boolean regional) {
        if(chunk.getAllReferences().isEmpty()) return;
        var registry=w.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var normal=registry.get(MINE);
        var mesa=regional?registry.get(MESA):null;
        var pos=chunk.getPos();
        // First success wins. Hash iteration must not choose which corridor gets the cut.
        for(int i=0;i<(regional?2:1);i++) {
            var mine=i==0?normal:mesa;
            if(mine==null || chunk.getReferencesForStructure(mine).isEmpty()) continue;
            var starts=manager.startsForStructure(pos,s->s==mine);
            if(regional && starts.size()>1) {
                starts=new java.util.ArrayList<>(starts);
                starts.sort(java.util.Comparator.comparingLong(s->s.getChunkPos().toLong()));
            }
            for(var start:starts) for(var piece:start.getPieces()) {
                var box=piece.getBoundingBox();
                if(box.getYSpan()!=3 || Math.min(box.getXSpan(),box.getZSpan())!=3) continue;
                if(inspect(w,box,pos.getMinBlockX(),pos.getMinBlockZ(),drifts,RiverNavigation.mineTimbers(),
                        extended,regional,mine==mesa)) return;
            }
        }
    }

    static Block marker(Block ore,boolean mesa) {
        var state=ore.defaultBlockState();
        if(state.is(net.minecraft.tags.BlockTags.GOLD_ORES)) return Blocks.STRIPPED_BIRCH_LOG;
        if(state.is(net.minecraft.tags.BlockTags.COPPER_ORES)) return Blocks.STRIPPED_ACACIA_LOG;
        if(state.is(net.minecraft.tags.BlockTags.IRON_ORES)) return Blocks.STRIPPED_SPRUCE_LOG;
        return mesa?Blocks.STRIPPED_OAK_LOG:Blocks.STRIPPED_DARK_OAK_LOG;
    }

    // Only mark an intact three-plank crossbeam. The search and write stay inside this chunk.
    // Leave the ore face intact. A dry two-block throat leads to a pair of tagged ores.
    static boolean drift(WorldGenLevel w,BlockPos door,Direction dir) {
        return drift(w,door,dir,3);
    }
    static boolean drift(WorldGenLevel w,BlockPos door,Direction dir,int range) {
        return expose(w,door,dir,range)!=null;
    }
    private static Block expose(WorldGenLevel w,BlockPos door,Direction dir,int range) {
        for(int distance=3;distance<=range;distance++) {
            var face=door.relative(dir,distance);
            if(!ForestFloor.sameChunk(door,face)) break;
            var ore=w.getBlockState(face);
            if(!ore.is(ORES)) continue;
            return cut(w,door,dir,distance)?ore.getBlock():null;
        }
        return null;
    }
    private static boolean cut(WorldGenLevel w,BlockPos door,Direction dir,int distance) {
        var face=door.relative(dir,distance);
        if(!ForestFloor.sameChunk(door,face.relative(dir.getClockWise()))
                || !ForestFloor.sameChunk(door,face.relative(dir.getCounterClockWise()))) return false;
        if(!w.getBlockState(door).isAir() || !w.getBlockState(door.above()).isAir()
                || !w.getBlockState(face).is(ORES) || !w.getBlockState(face.above()).is(ORES)) return false;
        for(int step=1;step<distance;step++) {
            var p=door.relative(dir,step);
            for(int y=-1;y<=2;y++) if(!Underground.host(w.getBlockState(p.above(y)))) return false;
            for(int side:new int[]{-1,1}) for(int y=0;y<=1;y++)
                if(!Underground.host(w.getBlockState(p.relative(dir.getClockWise(),side).above(y)))) return false;
        }
        for(int step=1;step<distance;step++) for(int y=0;y<=1;y++)
            w.setBlock(door.relative(dir,step).above(y),Blocks.CAVE_AIR.defaultBlockState(),2);
        return true;
    }
    static boolean mark(WorldGenLevel w,BoundingBox box,int x0,int z0) {
        return inspect(w,box,x0,z0,false,true,false,false,false);
    }
    static boolean inspect(WorldGenLevel w,BoundingBox box,int x0,int z0,boolean drifts,boolean markers,boolean extended,
                           boolean regional,boolean mesa) {
        Block planks=mesa?Blocks.DARK_OAK_PLANKS:Blocks.OAK_PLANKS;
        Block fence=mesa?Blocks.DARK_OAK_FENCE:Blocks.OAK_FENCE;
        boolean alongZ=box.getXSpan()==3;
        Direction across=alongZ?Direction.EAST:Direction.SOUTH;
        int mid=alongZ?box.minX()+1:box.minZ()+1;
        int offset=mid-(alongZ?x0:z0);
        if(offset<3 || offset>12) return false;
        int base=alongZ?z0:x0;
        int first=Math.max(base,alongZ?box.minZ():box.minX());
        int last=Math.min(base+15,alongZ?box.maxZ():box.maxX());
        for(int i=first;i<=last;i++) {
            var beam=new BlockPos(alongZ?mid:i,box.maxY(),alongZ?i:mid);
            if(!w.getBlockState(beam).is(planks)) continue;
            var left=beam.relative(across,-1);
            var right=beam.relative(across);
            if(!w.getBlockState(left).is(planks) || !w.getBlockState(right).is(planks)
                    || !w.getBlockState(left.below()).is(fence)
                    || !w.getBlockState(right.below()).is(fence)) continue;
            if(drifts && i>first && i<last) {
                for(int side:new int[]{-1,1}) {
                    var direction=side<0?across.getOpposite():across;
                    var doorway=beam.below(2).relative(direction,1).relative(across.getClockWise());
                    var ore=expose(w,doorway,direction,extended?6:3);
                    if(ore!=null) {
                        if(markers) {
                            var cap=regional?marker(ore,mesa):Blocks.STRIPPED_DARK_OAK_LOG;
                            w.setBlock(beam,cap.defaultBlockState().setValue(RotatedPillarBlock.AXIS,across.getAxis()),2);
                        }
                        return true;
                    }
                }
            }
            if(!markers) continue;
            for(int side=-1;side<=1;side+=2) for(int r=2;r<=3;r++) for(int h=0;h<=2;h++) {
                var face=w.getBlockState(beam.relative(across,side*r).below(h));
                if(!face.is(ORES)) continue;
                var cap=regional?marker(face.getBlock(),mesa):Blocks.STRIPPED_DARK_OAK_LOG;
                return w.setBlock(beam,cap.defaultBlockState()
                        .setValue(RotatedPillarBlock.AXIS,across.getAxis()),2);
            }
        }
        return false;
    }
}
