package dev.xpotato.mc.strata;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Preserve the nested biome source, including its underground biome choices. */
final class TropicalShelf extends BiomeSource {
    private static final MapCodec<TropicalShelf> FORMAT=RecordCodecBuilder.mapCodec(b->b.group(
            BiomeSource.CODEC.fieldOf("base").forGetter(s->s.base),
            Biome.CODEC.fieldOf("lagoon").forGetter(s->s.lagoon),
            Biome.CODEC.fieldOf("reef").forGetter(s->s.reef)
    ).apply(b,TropicalShelf::new));
    static void register(IEventBus bus) {
        var types=DeferredRegister.create(Registries.BIOME_SOURCE,"strata");
        types.register("tropical_shelf",()->FORMAT);
        types.register(bus);
    }
    final BiomeSource base;
    final Holder<Biome> lagoon,reef;
    private TropicalShelf(BiomeSource base,Holder<Biome> lagoon,Holder<Biome> reef) {
        this.base=base;
        this.lagoon=lagoon;
        this.reef=reef;
    }
    @Override protected MapCodec<? extends BiomeSource> codec() { return FORMAT; }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.concat(base.possibleBiomes().stream(),Stream.of(lagoon,reef));
    }
    @Override public Holder<Biome> getNoiseBiome(int x,int y,int z,Climate.Sampler sampler) {
        var original=base.getNoiseBiome(x,y,z,sampler);
        if(y<10 || !original.is(Biomes.WARM_OCEAN)) return original;
        // Same four-block lattice and coastal coordinate as Landform.Point.
        double offshore=-sampler.continentalness().compute(new DensityFunction.SinglePointContext(x*4,64,z*4));
        if(offshore<=.22 || offshore>.30) return original;
        return offshore<.255?lagoon:reef;
    }
    void sand(ChunkAccess chunk,Landform.Shape[] shapes,int x0,int z0,int sea) {
        var pos=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++) {
            var s=shapes[i];
            if(s.kind()!=Landform.Kind.SEA || s.floor()<sea-18 || s.floor()>sea-3) continue;
            int x=x0+(i&15),z=z0+(i>>4);
            var biome=chunk.getNoiseBiome(x>>2,sea>>2,z>>2);
            if(!biome.equals(lagoon) && !biome.equals(reef)) continue;
            if(!chunk.getBlockState(pos.set(x,s.floor()+1,z)).is(Blocks.WATER)) continue;
            if(!chunk.getBlockState(pos.set(x,s.floor()-1,z)).isSolid()) continue;
            var bed=chunk.getBlockState(pos.set(x,s.floor(),z));
            if(bed.is(Blocks.SAND) || bed.is(Blocks.GRAVEL) || bed.is(Blocks.STONE))
                chunk.setBlockState(pos,Strata.CORAL_SAND.get().defaultBlockState(),false);
        }
    }
}
