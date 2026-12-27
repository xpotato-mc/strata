package dev.xpotato.mc.strata;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

final class TerrainProbe {
    // Generate real noise and surface passes in memory without requesting world chunks.
    static void run(GameTestHelper h,Continents generator,RandomState state,int x,int z,Landform.Kind kind) {
        var level=h.getLevel();
        var reg=level.registryAccess().registryOrThrow(Registries.BIOME);
        var chunk=new ProtoChunk(new ChunkPos(x>>4,z>>4),UpgradeData.EMPTY,level,reg,null);
        var structures=new StructureManager(level,level.getServer().getWorldData().worldGenOptions(),null) {
            @Override public List<StructureStart> startsForStructure(ChunkPos pos,Predicate<Structure> filter) {
                return List.of();
            }
        };
        var blender=Blender.empty();
        generator.createBiomes(state,blender,structures,chunk).join();
        chunk.setPersistedStatus(ChunkStatus.BIOMES);
        generator.fillFromNoise(blender,state,structures,chunk).join();
        chunk.setPersistedStatus(ChunkStatus.NOISE);
        var biomes=new BiomeManager((a,b,c)->generator.getBiomeSource().getNoiseBiome(a,b,c,state.sampler()),42);
        long start=System.nanoTime();
        generator.buildSurface(chunk,new WorldGenerationContext(generator,level),state,structures,biomes,reg,blender);
        long micros=(System.nanoTime()-start)/1000;
        int floor=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z);
        int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_TERRAIN {} x={} z={} floor={} top={} surfaceMicros={}",kind,x,z,floor,top,micros);
        h.assertTrue(floor<=top && floor>level.getMinBuildHeight() && top<level.getMaxBuildHeight(),"surface range");
        if(kind==Landform.Kind.RIVER || kind==Landform.Kind.LAKE || kind==Landform.Kind.GORGE) {
            var expected=Landform.shape(Landform.single(state.sampler(),x,z),70,62);
            h.assertTrue(top==expected.water() && floor==expected.floor(),"water profile "+kind+" "+floor+" "+top+" "+expected+" block "+chunk.getBlockState(new BlockPos(x,expected.floor(),z)));
            h.assertTrue(!chunk.getBlockState(new BlockPos(x,top,z)).getFluidState().isEmpty(),"missing water");
        }
    }
}
