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
            // Grade only to the existing surface. Connectivity is resolved
            // after carving, when air pockets and cave entrances are known.
            for(int k=target;k>=Math.min(y,target);k--){
                var old=c.getBlockState(pos.set(x,k,z));
                if(!old.getFluidState().isEmpty())break;
                if(!old.blocksMotion())c.setBlockState(pos,Blocks.STONE.defaultBlockState(),false);
                mask.set(x&15,k,z&15);
            }
            if(target!=y)shapes[i]=new Landform.Shape(Landform.Kind.RIDGE,target,target);
        }
    }

    // The first continuous deep stratum below the noise band. A connected
    // overhang is legitimate rock, even with a cave directly underneath.
    static final int ROOT=-97;
    static void ground(ChunkAccess c,List<Foot> feet) {
        if(feet.isEmpty() || c.getMinBuildHeight()!=-1024)return;
        int x0=c.getPos().getMinBlockX(),z0=c.getPos().getMinBlockZ();
        int[] top=new int[256];
        Arrays.fill(top,ROOT);
        int high=ROOT;
        for(var f:feet){
            var b=f.box;
            for(int x=Math.max(x0,b.minX());x<=Math.min(x0+15,b.maxX());x++)
                for(int z=Math.max(z0,b.minZ());z<=Math.min(z0+15,b.maxZ());z++){
                    int y=c.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG,x,z);
                    if(f.ground!=Integer.MIN_VALUE)y=Math.min(f.ground,y);
                    int i=(x&15)+16*(z&15);
                    top[i]=Math.max(top[i],y);
                    high=Math.max(high,y);
                }
        }
        if(high<=ROOT)return;
        var pos=new BlockPos.MutableBlockPos();
        int size=(high-ROOT+1)*256;
        byte[] rock=new byte[size];
        int[] queue=new int[size];
        int n=0;
        for(int j=0;j<size;j++){
            var state=c.getBlockState(pos.set(x0+(j&15),ROOT+(j>>8),z0+((j>>4)&15)));
            if(state.blocksMotion() && state.getFluidState().isEmpty()){
                rock[j]=1;
                if(j<256){rock[j]=2;queue[n++]=j;}
            }
        }
        for(int h=0;h<n;h++){
            int a=queue[h];
            for(int step:STEPS){
                int b=a+step;
                if(b<0 || b>=size || rock[b]!=1)continue;
                if(Math.abs(step)==1 && (a>>4)!=(b>>4) || Math.abs(step)==16 && (a>>8)!=(b>>8))continue;
                rock[b]=2;queue[n++]=b;
            }
        }
        // Join only disconnected footprint columns to actual anchored
        // ground. Do not pierce water or write into neighbouring chunks.
        for(int i=0;i<256;i++){
            int j=(top[i]-ROOT)*256+i;
            if(rock[j]!=1)continue;
            int x=x0+(i&15),z=z0+(i>>4);
            int k=j;
            while(k>=0 && rock[k]!=2){
                if(rock[k]==0 && !c.getBlockState(pos.set(x,ROOT+(k>>8),z)).isAir())break;
                k-=256;
            }
            if(k<0 || rock[k]!=2)continue;
            for(k+=256;k<j;k+=256)if(rock[k]==0)
                c.setBlockState(pos.set(x,ROOT+(k>>8),z),Blocks.STONE.defaultBlockState(),false);
        }
    }
    // Jigsaw paths are projected during decoration and can land above an
    // earlier cut. Reconcile their actual floor with the graded terrain.
    static void paths(ChunkAccess c) {
        var pos=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++){
            int x=c.getPos().getMinBlockX()+(i&15),z=c.getPos().getMinBlockZ()+(i>>4);
            int y=c.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,x,z);
            if(!c.getBlockState(pos.set(x,y,z)).is(Blocks.DIRT_PATH))continue;
            int floor=y-1;
            while(floor>ROOT && c.getBlockState(pos.set(x,floor,z)).isAir())floor--;
            if(floor==y-1 || floor<=ROOT || !c.getBlockState(pos).blocksMotion())continue;
            for(int k=floor+1;k<y;k++)c.setBlockState(pos.set(x,k,z),
                    (k>=y-2?Blocks.DIRT:Blocks.STONE).defaultBlockState(),false);
        }
    }

    private static final int[] STEPS={1,-1,16,-16,256,-256};
}
