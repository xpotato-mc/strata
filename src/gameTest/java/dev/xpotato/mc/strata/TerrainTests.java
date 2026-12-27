package dev.xpotato.mc.strata;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class TerrainTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void continents(GameTestHelper h) {
        var reg=h.getLevel().registryAccess();
        var presets=reg.registryOrThrow(Registries.WORLD_PRESET);
        var preset=presets.get(ResourceLocation.parse("strata:continents"));
        var generator=preset.overworld().orElseThrow().generator();
        h.assertTrue(generator instanceof Continents && ((Continents)generator).generatorSettings().is(NoiseGeneratorSettings.LARGE_BIOMES),"continents");
        h.assertTrue(!(presets.get(WorldPresets.NORMAL).overworld().orElseThrow().generator() instanceof Continents),"normal isolation");
        var ops=reg.createSerializationContext(JsonOps.INSTANCE);
        JsonElement json=ChunkGenerator.CODEC.encodeStart(ops,generator).getOrThrow();
        h.assertTrue(ChunkGenerator.CODEC.parse(ops,json).getOrThrow() instanceof Continents,"reload");
        var state=RandomState.create(reg.asGetterLookup(),NoiseGeneratorSettings.LARGE_BIOMES,42);
        var sampler=state.sampler();
        var kinds=java.util.EnumSet.noneOf(Landform.Kind.class);
        var random=new java.util.Random(42);
        for(int k=0;k<8192;k++) {
            int x=random.nextInt(-65536,65536),z=random.nextInt(-65536,65536);
            var point=Landform.single(sampler,x,z);
            var shape=Landform.shape(point,75,62);
            if(point.coast()<-.22) shape=Landform.shape(point,44,62);
            if(kinds.add(shape.kind())) {
                var col=generator.getBaseColumn(x,z,h.getLevel(),state);
                for(var type:new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG}) {
                    int height=generator.getBaseHeight(x,z,type,h.getLevel(),state);
                    h.assertTrue(type.isOpaque().test(col.getBlock(height-1)) && !type.isOpaque().test(col.getBlock(height)),"height "+shape.kind());
                }
            }
        }
        h.assertTrue(kinds.size()==Landform.Kind.values().length,"missing shapes "+kinds);
        var west=new Landform(sampler,-16,-16);
        var east=new Landform(sampler,0,-16);
        for(int z=0;z<=16;z++) h.assertTrue(west.at(16,z).equals(east.at(0,z)),"seam");
        var sea=Landform.shape(new Landform.Point(-.85,.7,.4),38,62);
        var ridge=Landform.shape(new Landform.Point(.6,-.8,.67),140,62);
        var lip=Landform.shape(new Landform.Point(.38,-.7,0),110,62);
        var pool=Landform.shape(new Landform.Point(.37999,-.7,0),110,62);
        h.assertTrue(sea.floor()<0 && ridge.floor()>180 && lip.water()-pool.water()>=4,"relief");
        var probe=h.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse("strata:probe")));
        if(probe!=null) {
            h.assertTrue(probe.getChunkSource().getGenerator() instanceof Continents,"test dimension");
            var chunk=probe.getChunk(0,0);
            h.assertTrue(chunk.getHeight(Heightmap.Types.WORLD_SURFACE,8,8)>-60,"generated");
            com.mojang.logging.LogUtils.getLogger().info("STRATA_TERRAIN_PROBE generated");
        }
        com.mojang.logging.LogUtils.getLogger().info("STRATA_TERRAIN_OK");
        h.succeed();
    }
}
