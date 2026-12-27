package dev.xpotato.mc.strata;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Continents extends NoiseBasedChunkGenerator {
    private static final MapCodec<Continents> FORMAT=RecordCodecBuilder.mapCodec(b->b.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(Continents::getBiomeSource),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(Continents::generatorSettings)
    ).apply(b,Continents::new));
    static void register(IEventBus bus) {
        var registry=DeferredRegister.create(Registries.CHUNK_GENERATOR,"strata");
        registry.register("continents",()->FORMAT);
        registry.register(bus);
    }
    private Continents(BiomeSource source,Holder<NoiseGeneratorSettings> settings) {
        super(source,settings);
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return FORMAT; }
}
