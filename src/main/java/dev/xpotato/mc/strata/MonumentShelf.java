package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;

/** Read only the starts guaranteed in the carver region. Never write across a chunk edge. */
final class MonumentShelf {
    static int bed(BoundingBox box,int x,int z) {
        int dx=Math.max(0,Math.max(box.minX()-x,x-box.maxX()));
        int dz=Math.max(0,Math.max(box.minZ()-z,z-box.maxZ()));
        double distance=Math.hypot(dx,dz);
        double fall=distance*(1.45+.16*Math.sin(x*.085+z*.053)+.10*Math.sin(z*.14-x*.048));
        return box.minY()-1-(int)Math.floor(fall);
    }

    static void build(WorldGenRegion world,ChunkAccess chunk,boolean legacy) {
        var cp=chunk.getPos();
        var cursor=new BlockPos.MutableBlockPos();
        // Vanilla carvers consult the original aquifer, which can now be above
        // the new seabed. Repair only open water columns, before structures.
        for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++) for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++) {
            int floor=chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG,x,z);
            if(floor>=62 || !chunk.getBlockState(cursor.set(x,62,z)).is(Blocks.WATER)) continue;
            for(int y=floor+1;y<62;y++) {
                var state=chunk.getBlockState(cursor.set(x,y,z));
                if(state.isAir()) chunk.setBlockState(cursor,Blocks.WATER.defaultBlockState(),false);
            }
        }
        if(!legacy) return;
        for(int i=-8;i<=8;i++) for(int j=-8;j<=8;j++) {
            var neighbour=world.getChunk(cp.x+i,cp.z+j,ChunkStatus.STRUCTURE_STARTS,false);
            if(neighbour==null) continue;
            for(var start:neighbour.getAllStarts().values()) {
                if(!start.isValid() || !(start.getStructure() instanceof OceanMonumentStructure)) continue;
                var box=start.getBoundingBox();
                for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++) for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++) {
                    int top=bed(box,x,z);
                    for(int y=top;y>chunk.getMinBuildHeight()+4;y--) {
                        var old=chunk.getBlockState(cursor.set(x,y,z));
                        if(!old.is(Blocks.WATER)) break;
                        chunk.setBlockState(cursor,(y==top?Blocks.ANDESITE:Blocks.STONE).defaultBlockState(),false);
                    }
                }
            }
        }
    }
}
