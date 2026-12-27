package dev.xpotato.mc.strata;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.ChunkGenerator;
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
        com.mojang.logging.LogUtils.getLogger().info("STRATA_TERRAIN_OK");
        h.succeed();
    }
}
