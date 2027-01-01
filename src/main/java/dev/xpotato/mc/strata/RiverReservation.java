package dev.xpotato.mc.strata;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** Use the delivered channel, including off-axis bends, to place settlements.
 * Pure reads of the generator plan only. No dependency on chunk loading order. */
final class RiverReservation {
    private final BiFunction<Integer,Integer,AtlasTerrain.Column> columns;

    RiverReservation(BiFunction<Integer,Integer,AtlasTerrain.Column> columns) {
        this.columns=columns;
    }

    boolean inLane(BlockPos p) {
        var c=columns.apply(p.getX(),p.getZ());
        return c.river() && p.getY()>=c.bed()-1 && p.getY()<=c.top()+3;
    }

    boolean overlaps(int minX,int minZ,int maxX,int maxZ) {
        for(int z=minZ;z<=maxZ;z++) for(int x=minX;x<=maxX;x++)
            if(columns.apply(x,z).river()) return true;
        return false;
    }

    // Include the full terrain apron. Roads may project down from the start's
    // original Y, so testing their bounding height alone can miss a crossing.
    boolean overlaps(BoundingBox box) {
        return overlaps(box.minX()-3,box.minZ()-3,box.maxX()+3,box.maxZ()+3);
    }

    boolean blocksRoute(StructureStart start) {
        for(var piece:start.getPieces()) if(overlaps(piece.getBoundingBox())) return true;
        return false;
    }

    // The regional atlas does not contain all coastal inlets. Check the
    // final generator profile at actual building foundations; roads can bridge.
    static boolean submerged(ChunkGenerator generator,ChunkGeneratorStructureState state,StructureStart start) {
        if(!(generator instanceof Continents g) || g.layout!=46)return false;
        for(var piece:start.getPieces())if(unsafe(g,state,piece))return true;
        return false;
    }

    private static boolean unsafe(Continents g,ChunkGeneratorStructureState state,StructurePiece piece) {
            if(piece instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pool
                    && pool.getElement().getProjection()==net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection.TERRAIN_MATCHING)
                return false;
            var b=piece.getBoundingBox();
            if(b.getXSpan()<4 || b.getZSpan()<4 || b.getYSpan()<3)return false;
            int x=b.getCenter().getX(),z=b.getCenter().getZ();
            var center=g.waterProfile(state.randomState(),x,z,0);
            if(center.wet())return true;
            int floor=piece instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece p
                    ?b.minY()+p.getGroundLevelDelta()-1:center.floor();
            if(g.tall && (floor-center.floor()>16 || floor-center.floor()< -5))return true;
            var bounds=net.minecraft.world.level.LevelHeightAccessor.create(-1024,2048);
            if(g.tall && !supported(g.getBaseColumn(x,z,bounds,state.randomState()),center.floor()))return true;
            for(int u:new int[]{b.minX()+1,b.maxX()-1})for(int v:new int[]{b.minZ()+1,b.maxZ()-1}) {
                var s=g.waterProfile(state.randomState(),u,v,0);
                if(s.water()-s.floor()>=2)return true;
                if(g.tall && (floor-s.floor()>16 || floor-s.floor()< -5 || Math.abs(s.floor()-center.floor())>4 ||
                        !supported(g.getBaseColumn(u,v,bounds,state.randomState()),s.floor())))return true;
            }
        return false;
    }

    // Check real, pre-placement solid columns. A high dirt shelf may have
    // dry corners yet no load-bearing rock below it. Never request world chunks.
    static boolean supported(net.minecraft.world.level.NoiseColumn column,int y) {
        for(int d=0;d<4;d++)if(!column.getBlock(y-d).blocksMotion())return false;
        return true;
    }

    static boolean reachable(ChunkPos origin,BoundingBox box) {
        return (box.minX()>>4)>=origin.x-8 && (box.maxX()>>4)<=origin.x+8
                && (box.minZ()>>4)>=origin.z-8 && (box.maxZ()>>4)<=origin.z+8;
    }

    // Join in score order. The result must not depend on which worker finishes first.
    // Only fork inside the existing generation pool, never from an arbitrary executor.
    static <T> T firstFit(int count,java.util.function.IntFunction<T> check,boolean parallel) {
        var pool=java.util.concurrent.ForkJoinTask.getPool();
        if(!parallel || pool==null || pool.getParallelism()<3 || count<2){
            for(int i=0;i<count;i++){
                T hit=check.apply(i);
                if(hit!=null)return hit;
            }
            return null;
        }
        int width=Math.min(6,pool.getParallelism()-1);
        for(int offset=0;offset<count;offset+=width){
            List<java.util.concurrent.ForkJoinTask<T>> batch=new ArrayList<>();
            for(int i=offset;i<Math.min(offset+width,count);i++){
                int index=i;
                batch.add(java.util.concurrent.ForkJoinTask.adapt(()->check.apply(index)));
            }
            java.util.concurrent.ForkJoinTask.invokeAll(batch);
            for(var task:batch){
                T hit=task.join();
                if(hit!=null)return hit;
            }
        }
        return null;
    }

    private record Site(ChunkPos pos,int score) {}

    void protectVillages(ChunkGenerator generator,RegistryAccess registries,ChunkGeneratorStructureState state,
                         ChunkAccess chunk,StructureTemplateManager templates) {
        var registry=registries.registryOrThrow(Registries.STRUCTURE);
        for(var start:List.copyOf(chunk.getAllStarts().values())) {
            if(!start.isValid()) continue;
            var structure=start.getStructure();
            var key=registry.getKey(structure);
            if(!(structure instanceof Hamlet) && (key==null || !key.getNamespace().equals("minecraft")
                    || !key.getPath().startsWith("village_"))) continue;
            if(!blocksRoute(start) && !submerged(generator,state,start)) continue;

            var origin=start.getChunkPos();
            var sites=new ArrayList<Site>();
            // Rank cheaply, then check every column for every actual piece.
            for(int dz=-4;dz<=4;dz++) for(int dx=-4;dx<=4;dx++) {
                if(dx==0 && dz==0) continue;
                var pos=new ChunkPos(origin.x+dx,origin.z+dz);
                int x=pos.getMiddleBlockX(),z=pos.getMiddleBlockZ();
                var center=columns.apply(x,z);
                if(center.river() || center.bed()<center.top()) continue;
                int score=dx*dx+dz*dz;
                for(int u=-32;u<=32;u+=16) for(int v=-32;v<=32;v+=16) {
                    var c=columns.apply(x+u,z+v);
                    if(c.river()) score+=40-Math.max(Math.abs(u),Math.abs(v));
                }
                sites.add(new Site(pos,score));
            }
            sites.sort(Comparator.comparingInt(Site::score));
            var safe=StructureStart.INVALID_START;
            retry: for(int pass=0;pass<2;pass++) {
                var variant=pass==0?structure:RiverOverworld.compactVillage(registries,structure);
                if(variant==null) break;
                int refs=start.getReferences();
                var bounds=net.minecraft.world.level.LevelHeightAccessor.create(chunk.getMinBuildHeight(),chunk.getHeight());
                boolean parallel=generator instanceof Continents g && g.tall
                        && variant.getClass()==net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.class
                        && !Boolean.getBoolean("strata.serialVillages");
                boolean trim=generator instanceof Continents c && c.tall && c.layout==46
                        && variant.getClass()==net.minecraft.world.level.levelgen.structure.structures.JigsawStructure.class
                        && key!=null && key.getNamespace().equals("minecraft") && key.getPath().startsWith("village_")
                        && !Boolean.getBoolean("strata.fullVillageSearch");
                StructureStart chosen=firstFit(Math.min(6,sites.size()),i->{
                    java.util.function.Supplier<StructureStart> generate=()->variant.generate(registries,generator,generator.getBiomeSource(),state.randomState(),
                            templates,state.getLevelSeed(),sites.get(i).pos(),refs,bounds,structure.biomes()::contains);
                    var candidate=trim ? VillageTrial.generate(piece->!reachable(origin,piece.getBoundingBox())
                            || overlaps(piece.getBoundingBox()) || unsafe((Continents)generator,state,piece),generate)
                            : generate.get();
                    if(!candidate.isValid() || !reachable(origin,candidate.getBoundingBox()) || blocksRoute(candidate)
                            || submerged(generator,state,candidate)) return null;
                    return candidate;
                },parallel);
                if(chosen!=null){
                    safe=new StructureStart(structure,origin,refs,new PiecesContainer(chosen.getPieces()));
                    break retry;
                }
            }
            chunk.setStartForStructure(structure,safe);
        }
    }
}
