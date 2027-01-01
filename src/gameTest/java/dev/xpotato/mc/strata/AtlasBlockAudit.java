package dev.xpotato.mc.strata;

import net.minecraft.core.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import java.util.*;

final class AtlasBlockAudit {
    static long generate(AtlasBlocks writer,AtlasTerrain terrain,ChunkPos at,LevelHeightAccessor bounds,Registry<Biome> biomes) {
        var chunk=new ProtoChunk(at,UpgradeData.EMPTY,bounds,biomes,null);
        writer.fill(chunk);
        long hash=1;
        var pos=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++) {
            int x=at.getMinBlockX()+(i&15),z=at.getMinBlockZ()+(i>>4);
            var c=terrain.column(x,z);
            if(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z)!=c.bed() ||
               chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z)!=c.top()) throw new AssertionError("height "+at);
            for(int y=bounds.getMinBuildHeight();y<=c.top()+1;y++) {
                var state=chunk.getBlockState(pos.set(x,y,z));
                if(y>c.bed() && y<=c.top() && !state.getFluidState().is(Fluids.WATER))
                    throw new AssertionError("water "+pos);
                if(y<=c.bed() && y>c.bed()-12 && !state.blocksMotion()) throw new AssertionError("roof "+pos);
                hash=31*hash+net.minecraft.world.level.block.Block.getId(state);
            }
        }
        return hash;
    }
    static void run(long seed,WaterAtlas.Plan plan,LevelHeightAccessor bounds,Registry<Biome> biomes) {
        var terrain=new AtlasTerrain(plan);
        var writer=new AtlasBlocks(terrain,seed);
        var chunks=new LinkedHashSet<ChunkPos>();
        int rivers=0;
        for(var p:terrain.positions()) {
            if(Math.max(Math.abs(p.x()),Math.abs(p.z()))>4096) continue;
            if(chunks.add(new ChunkPos(p.x()>>4,p.z()>>4)) && ++rivers>=3) break;
        }
        for(int x=-24;x<=-23;x++) for(int z=54;z<=55;z++) chunks.add(new ChunkPos(x,z));
        for(var kind:List.of(WaterAtlas.Basin.OCEAN,WaterAtlas.Basin.LAKE)) {
            for(int i=0;i<plan.basins().length;i++) if(plan.basins()[i]==kind) {
                int x=i%plan.width()-plan.width()/2,z=i/plan.width()-plan.width()/2;
                if(Math.max(Math.abs(x),Math.abs(z))>=plan.width()/2) continue;
                chunks.add(new ChunkPos(x*4,z*4));break;
            }
        }
        var seen=new HashMap<ChunkPos,Long>();
        for(var at:chunks) seen.put(at,generate(writer,terrain,at,bounds,biomes));
        for(var at:chunks.reversed()) if(seen.get(at)!=generate(writer,terrain,at,bounds,biomes))
            throw new AssertionError("generation order "+at);
        var c=terrain.column(-372,884);
        System.out.printf("BLOCK14,%d,%d,%d,%d,%d,%d,%d%n",seed,chunks.size(),rivers,c.bed(),c.top(),
                terrain.stats.admitted(),terrain.stats.wet());
    }
}
