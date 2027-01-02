package dev.xpotato.mc.strata;

import java.util.List;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

/** Survey the unmodified sea floor before creating structure references. */
public final class Seabed {
    private static final int FLOOR_CLEARANCE=12;
    // Reload has no dimension argument. Accept the complete range that
    // level() can emit in any supported Strata overworld.
    public static final int LOWEST_BASE=-1024+FLOOR_CLEARANCE;
    private static final java.util.concurrent.ExecutorService SURVEYS=
            new java.util.concurrent.ThreadPoolExecutor(0,2,15,java.util.concurrent.TimeUnit.SECONDS,
                    new java.util.concurrent.SynchronousQueue<>(),
                    Thread.ofPlatform().daemon().name("Strata seabed ",0).factory(),
                    new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());

    static StructureStart lower(Continents g,RandomState state,net.minecraft.world.level.LevelHeightAccessor world,StructureStart start) {
        int min=world.getMaxBuildHeight();
        // One highest ceiling per distinct coordinate is sufficient for
        // the maximum shift. Keep every original survey point.
        var ceilings=new java.util.LinkedHashMap<Long,Integer>();
        for(var piece:start.getPieces()) {
            var q=piece.getBoundingBox();
            min=Math.min(min,q.minY());
            for(int x:new int[]{q.minX(),q.getCenter().getX(),q.maxX()})
                for(int z:new int[]{q.minZ(),q.getCenter().getZ(),q.maxZ()})
                    ceilings.merge(net.minecraft.world.level.ChunkPos.asLong(x,z),q.maxY(),Math::max);
        }
        var ns=g.generatorSettings().value().noiseSettings();
        boolean share=g.tall && ceilings.size()>=96 && world.getMinBuildHeight()==-1024
                && world.getMaxBuildHeight()==1024 && ns.minY()==-96 && ns.height()==416
                && ns.getCellWidth()==4 && ns.getCellHeight()==8
                && !Boolean.getBoolean("strata.survey.noSharing");
        var groups=new java.util.LinkedHashMap<Long,java.util.ArrayList<Long>>();
        for(long pos:ceilings.keySet()) {
            long key=share?pos & 0xfffffffcfffffffcL:pos;
            groups.computeIfAbsent(key,k->new java.util.ArrayList<>()).add(pos);
        }
        var points=java.util.List.copyOf(groups.values());
        int helpers=g.tall && ceilings.size()>=96?AtlasClimate.HELPERS:0;
        var bounds=net.minecraft.world.level.LevelHeightAccessor.create(world.getMinBuildHeight(),world.getHeight());
        var jobs=new java.util.ArrayList<java.util.concurrent.CompletableFuture<Integer>>();
        // Never send a live chunk to workers, or queue work on a pool whose
        // threads can be waiting for an atlas or climate page.
        // Survey cells have different costs. Let the caller drain any unclaimed
        // groups while helpers are busy, retaining the same maximum reduction.
        var next=helpers>0 && !Boolean.getBoolean("strata.fixedSurveyLanes")
                ?new java.util.concurrent.atomic.AtomicInteger():null;
        java.util.function.IntUnaryOperator batch=lane->{
            int result=0;
            for(int i=next==null?lane:next.getAndIncrement();i<points.size();
                    i=next==null?i+helpers+1:next.getAndIncrement()){
                var group=points.get(i);
                long origin=group.getFirst();
                var cell=group.size()<2?null:new SurveyCell(g,state,(int)origin & ~3,(int)(origin>>32) & ~3);
                try {
                    int[] floors=cell==null?null:cell.floors(group,bounds.getMinBuildHeight()-1);
                    for(int j=0;j<group.size();j++) {
                        long packed=group.get(j);
                        int x=(int)packed,z=(int)(packed>>32);
                        int bed=floors==null?g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,bounds,state)-1
                                :g.surveyBed(x,z,bounds,state,floors[j]);
                        if(bed<g.getSeaLevel()-1)result=Math.max(result,ceilings.get(packed)+5-bed);
                    }
                } finally {
                    if(cell!=null)cell.stopInterpolation();
                }
            }
            return result;
        };
        for(int i=1;i<=helpers;i++){
            int lane=i;
            jobs.add(java.util.concurrent.CompletableFuture.supplyAsync(()->batch.applyAsInt(lane),SURVEYS));
        }
        int shift=batch.applyAsInt(0);
        for(var job:jobs)shift=Math.max(shift,job.join());
        final int dy=-Math.min(shift,min-world.getMinBuildHeight()-10);
        if(dy>=0) return start;
        for(var piece:start.getPieces()) {
            piece.move(0,dy,0);
            if(piece instanceof PoolElementStructurePiece pool) pool.getJunctions().replaceAll(j->
                    new net.minecraft.world.level.levelgen.structure.pools.JigsawJunction(j.getSourceX(),
                        j.getSourceGroundY()+dy,j.getSourceZ(),j.getDeltaY(),j.getDestProjection()));
        }
        return new StructureStart(start.getStructure(),start.getChunkPos(),start.getReferences(),new PiecesContainer(start.getPieces()));
    }
    public interface Rooms { List<? extends StructurePiece> strata$rooms(); }
    public static void align(StructurePiece piece,int y) {
        int dy=y-piece.getBoundingBox().minY();
        if(dy==0) return;
        if(!(piece instanceof Rooms building)) throw new IllegalStateException("Missing monument rooms");
        piece.move(0,dy,0);
        for(var room:building.strata$rooms()) room.move(0,dy,0);
    }
    static int level(int[] bed,int sea,int bottom) {
        java.util.Arrays.sort(bed);
        int y=Math.min(sea-23,bed[bed.length/2]+1);
        // Leave at most six blocks of exposed footing and four of excavation.
        if(y<bottom+FLOOR_CLEARANCE || y-1-bed[0]>6 || bed[bed.length-1]-y+1>4) return Integer.MIN_VALUE;
        // Seat the slab near the lower decile, without cutting deeply into the high side.
        return Math.max(Math.max(bottom+FLOOR_CLEARANCE,bed[bed.length-1]-3),Math.min(y,bed[bed.length/10]+1));
    }
    static int survey(Continents g,RandomState state,net.minecraft.world.level.LevelHeightAccessor world,BoundingBox q) {
        int[] bed=new int[121];
        for(int i=0;i<121;i++) {
            int x=q.minX()+(q.maxX()-q.minX())*(i%11)/10;
            int z=q.minZ()+(q.maxZ()-q.minZ())*(i/11)/10;
            bed[i]=g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,world,state)-1;
        }
        return level(bed,g.getSeaLevel()-1,world.getMinBuildHeight());
    }
    static void place(Continents g,RandomState state,ChunkAccess chunk) {
        for(var start:List.copyOf(chunk.getAllStarts().values())) {
            if(!start.isValid() || !(start.getStructure() instanceof OceanMonumentStructure)) continue;
            var piece=start.getPieces().getFirst();
            if(!(piece instanceof Rooms)) continue;
            int y=survey(g,state,chunk,piece.getBoundingBox());
            if(y==Integer.MIN_VALUE) {
                chunk.setStartForStructure(start.getStructure(),StructureStart.INVALID_START);
                continue;
            }
            align(piece,y);
            chunk.setStartForStructure(start.getStructure(),new StructureStart(start.getStructure(),
                    start.getChunkPos(),start.getReferences(),new PiecesContainer(start.getPieces())));
        }
    }
}
