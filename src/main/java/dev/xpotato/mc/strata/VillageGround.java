package dev.xpotato.mc.strata;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

public final class VillageGround {
    static boolean village(StructureStart start,StructureManager manager) {
        if(start.getStructure() instanceof Hamlet)return true;
        var id=manager.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(start.getStructure());
        return id!=null && id.getNamespace().equals("minecraft") && id.getPath().startsWith("village_");
    }
    public static List<StructureStart> filter(List<StructureStart> starts,StructureManager manager,LevelAccessor source) {
        ServerLevel level=source instanceof WorldGenRegion r?r.getLevel():source instanceof ServerLevel s?s:null;
        if(level==null || !HeightBands.enabled(level.getChunkSource().getGenerator()))return starts;
        return starts.stream().filter(s->!village(s,manager)).toList();
    }

    record Foot(BoundingBox box,int ground) {}
    static List<Foot> sites(ChunkPos origin,StructureManager manager) {
        var out=new ArrayList<Foot>();
        for(var start:manager.startsForStructure(origin,s->true))if(village(start,manager))
            for(var piece:start.getPieces()){
                var b=piece.getBoundingBox();
                if(!b.intersects(origin.getMinBlockX()-5,origin.getMinBlockZ()-5,
                                 origin.getMaxBlockX()+5,origin.getMaxBlockZ()+5))continue;
                if(piece instanceof PoolElementStructurePiece p) {
                    boolean road=p.getElement().getProjection()==StructureTemplatePool.Projection.TERRAIN_MATCHING;
                    out.add(new Foot(b,road?Integer.MIN_VALUE:b.minY()+p.getGroundLevelDelta()-1));
                } else out.add(new Foot(b,Integer.MIN_VALUE));
            }
        return out;
    }

    static void grade(ChunkAccess c,List<Foot> feet,Landform.Shape[] shapes) {
        if(feet.isEmpty() || !(c instanceof ProtoChunk proto))return;
        var mask=proto.getOrCreateCarvingMask(GenerationStep.Carving.AIR);
        var pos=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++){
            var s=shapes[i];
            if(s.wet() || s.channel())continue;
            int x=c.getPos().getMinBlockX()+(i&15),z=c.getPos().getMinBlockZ()+(i>>4);
            int y=s.floor(),target=y;
            double best=6;
            for(var f:feet){
                var b=f.box;
                double d=Math.hypot(Math.max(0,Math.max(b.minX()-x,x-b.maxX())),Math.max(0,Math.max(b.minZ()-z,z-b.maxZ())));
                if(d>best || (d==best && f.ground==Integer.MIN_VALUE) || Math.abs((long)b.minY()-y)>16)continue;
                best=d;
                if(f.ground!=Integer.MIN_VALUE && f.ground-y<=16 && f.ground-y>=-5)
                    target=y+(int)Math.round((f.ground-y)*(1-d/6));
                else target=y;
            }
            if(best>=6)continue;
            if(target<y)for(int k=y;k>target;k--)c.setBlockState(pos.set(x,k,z),Blocks.AIR.defaultBlockState(),false);
            int depth=0;
            for(int k=Math.max(y,target);k>=Math.max(c.getMinBuildHeight(),target-28);k--){
                if(k>target)continue;
                var old=c.getBlockState(pos.set(x,k,z));
                if(!old.blocksMotion()){
                    if(!old.getFluidState().isEmpty())break;
                    c.setBlockState(pos,Blocks.STONE.defaultBlockState(),false);
                    depth=0;
                }else depth++;
                mask.set(x&15,k,z&15);
                if(depth>=14)break;
            }
            if(target!=y)shapes[i]=new Landform.Shape(Landform.Kind.RIDGE,target,target);
        }
    }
}
