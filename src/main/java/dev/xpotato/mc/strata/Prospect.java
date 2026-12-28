package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

final class Prospect {
    // Bounded jittered samples. Decoration runs after ore placement, never queries other chunks.
    static void expose(WorldGenLevel w,ChunkPos chunk) {
        long seed=w.getSeed();
        if(!OreBelt.rich(seed,chunk.x,chunk.z)) return;
        long phase=seed+chunk.x*341873128712L+chunk.z*132897987541L;
        for(int i=0;i<16;i++) {
            phase=phase*6364136223846793005L+1442695040888963407L;
            int x=chunk.getMinBlockX()+4*(i&3)+1+(int)((phase>>>32)&1);
            int z=chunk.getMinBlockZ()+4*(i>>2)+1+(int)((phase>>>36)&1);
            int y=w.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z)-1;
            if(y>=68 && y<=192 && patch(w,new BlockPos(x,y,z))) return;
        }
    }
    private static boolean bare(WorldGenLevel w,BlockPos p) {
        var b=w.getBlockState(p);
        return (b.is(Blocks.STONE)||b.is(Blocks.GRASS_BLOCK)||b.is(Blocks.DIRT))
                && w.getBlockState(p.above()).isAir() && w.ensureCanWrite(p);
    }
    static boolean patch(WorldGenLevel w,BlockPos p) {
        if(!ForestFloor.sameChunk(p,p.south().east())) return false;
        var host=w.getBlockState(p.below(5));
        if(!Geology.rock(host) || !bare(w,p)) return false;
        for(int d=6;d<=16;d++) {
            var q=p.below(d);
            BlockState ore=w.getBlockState(q);
            if(!ore.is(MineTimbers.ORES)) continue;
            for(int side=0;side<2;side++) {
                var neighbour=side==0?p.east():p.south();
                if(!w.getBlockState(neighbour.below(d)).is(ore.getBlock())
                        || !w.getBlockState(neighbour.below(5)).is(host.getBlock())
                        || !bare(w,neighbour)) continue;
                w.setBlock(p,host,2);
                w.setBlock(neighbour,host,2);
                return true;
            }
        }
        return false;
    }
}
