package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import java.util.ArrayList;

/** The atlas owns the channel and its immediate banks, not the caves below.
 * Read the survey halo, never a neighbouring chunk, even along tile borders. */
final class RiverSeal {
    private RiverSeal() {}

    static void protect(ProtoChunk chunk,IntegratedAtlas.Tile tile) {
        int x0=chunk.getPos().getMinBlockX(),z0=chunk.getPos().getMinBlockZ();
        var terrain=tile.w().terrain();
        var mask=chunk.getOrCreateCarvingMask(GenerationStep.Carving.AIR);
        for(int z=-2;z<18;z++)for(int x=-2;x<18;x++) {
            if(terrain.cell(new OutletSurvey.Pos(x0+x,z0+z))==null)continue;
            var c=tile.w().column(x0+x,z0+z);
            if(!c.river())continue;
            // writeCore masks the wet column. Carry its seal across the
            // contact face and taper it one more block into the dry bank.
            for(int j=Math.max(0,z-2);j<=Math.min(15,z+2);j++)
                for(int i=Math.max(0,x-2);i<=Math.min(15,x+2);i++) {
                    int distance=Math.abs(i-x)+Math.abs(j-z);
                    if(distance==0 || distance>2 || terrain.cell(new OutletSurvey.Pos(i+x0,j+z0))!=null)continue;
                    int bottom=Math.max(chunk.getMinBuildHeight(),c.bed()-(distance==1?4:2));
                    int top=Math.min(chunk.getMaxBuildHeight()-1,c.top()+3-distance);
                    for(int y=bottom;y<=top;y++)mask.set(i,y,j);
                }
        }
    }

    static void restore(ChunkAccess chunk,IntegratedAtlas.Tile tile,StructureManager structures) {
        var origin=chunk.getPos();
        int x0=origin.getMinBlockX(),z0=origin.getMinBlockZ();
        var cursor=new BlockPos.MutableBlockPos();
        ArrayList<BoundingBox> guards=null;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            if(tile.w().terrain().cell(new OutletSurvey.Pos(x,z))==null)continue;
            var c=tile.w().column(x,z);
            if(!c.river() || !chunk.getBlockState(cursor.set(x,c.bed(),z)).blocksMotion())continue;
            // Restrict repairs to the planned still-water column. Never
            // replace flowing water, ice, waterlogged plants or bridge decks.
            for(int y=c.bed()+1;y<=c.top();y++) {
                if(!chunk.getBlockState(cursor.set(x,y,z)).isAir())continue;
                if(guards==null) {
                    guards=new ArrayList<>();
                    for(var start:structures.startsForStructure(origin,s->true))
                        for(var piece:start.getPieces())guards.add(piece.getBoundingBox());
                }
                boolean reserved=false;
                for(var box:guards)if(box.intersects(x-1,z-1,x+1,z+1)
                        && box.minY()<=c.top()+3 && box.maxY()>=c.bed()-2) {
                    reserved=true;
                    break;
                }
                if(reserved)break;
                chunk.setBlockState(cursor,Blocks.WATER.defaultBlockState(),false);
            }
        }
    }
}
