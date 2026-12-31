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
    static StructureStart lower(Continents g,RandomState state,net.minecraft.world.level.LevelHeightAccessor world,StructureStart start) {
        int shift=0,min=320;
        var beds=new java.util.HashMap<Long,Integer>();
        for(var piece:start.getPieces()) {
            var q=piece.getBoundingBox();
            min=Math.min(min,q.minY());
            for(int x:new int[]{q.minX(),q.getCenter().getX(),q.maxX()})
                for(int z:new int[]{q.minZ(),q.getCenter().getZ(),q.maxZ()}) {
                    int bed=beds.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(x,z),
                            k->g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,world,state)-1);
                    if(bed<g.getSeaLevel()-1) shift=Math.max(shift,q.maxY()+5-bed);
                }
        }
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
        if(y<bottom+12 || y-1-bed[0]>6 || bed[bed.length-1]-y+1>4) return Integer.MIN_VALUE;
        // Seat the slab near the lower decile, without cutting deeply into the high side.
        return Math.max(Math.max(bottom+12,bed[bed.length-1]-3),Math.min(y,bed[bed.length/10]+1));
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
