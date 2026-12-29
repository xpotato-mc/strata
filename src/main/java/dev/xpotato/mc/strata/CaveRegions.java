package dev.xpotato.mc.strata;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.*;

record CaveRegions(Holder<Biome> limestone,Holder<Biome> crystal,Holder<Biome> lake,
                   Holder<Biome> volcanic,Holder<Biome> fungal) {
    static final Codec<CaveRegions> CODEC=RecordCodecBuilder.create(b->b.group(
            Biome.CODEC.fieldOf("limestone").forGetter(CaveRegions::limestone),
            Biome.CODEC.fieldOf("crystal").forGetter(CaveRegions::crystal),
            Biome.CODEC.fieldOf("lake").forGetter(CaveRegions::lake),
            Biome.CODEC.fieldOf("volcanic").forGetter(CaveRegions::volcanic),
            Biome.CODEC.fieldOf("fungal").forGetter(CaveRegions::fungal)).apply(b,CaveRegions::new));

    Stream<Holder<Biome>> all() { return Stream.of(limestone,crystal,lake,volcanic,fungal); }

    // Quart coordinates. Reuse the surface lattice without reading blocks or loading chunks.
    Holder<Biome> choose(Holder<Biome> base,int x,int y,int z,Climate.Sampler sampler) {
        if(base.is(Biomes.LUSH_CAVES) || base.is(Biomes.DRIPSTONE_CAVES) || base.is(Biomes.DEEP_DARK)
                || base.is(BiomeTags.IS_OCEAN) || base.unwrapKey().isEmpty() || !base.unwrapKey().get().location().getNamespace().equals("minecraft"))
            return null;
        var p=Region.geology(sampler,x,z);
        if(p.coast()<.04) return null;
        var rock=Geology.zone(p);
        int level=y*4-(int)Math.round(6*p.valley()+4*p.erosion());
        // Most of the volcanic core overlaps vanilla Deep Dark at this depth.
        // Include the lower flank on the negative-weirdness side, leaving Deep Dark intact.
        boolean flank=p.coast()>.08 && p.erosion()<-.12 && p.valley()<-.46;
        if(level>=-48 && level<=-24 && (rock==Geology.VOLCANIC || flank)) return volcanic;
        if(level>=-40 && level<=-16 && (rock==Geology.CONTACT || Landform.fault(p)>.48)) return crystal;
        if(level>=-12 && level<=16 && rock==Geology.KARST) return limestone;
        if(level>=-20 && level<=4 && Math.abs(p.valley())<.12) return lake;
        if(level>=8 && level<=30 && p.erosion()>.18 && p.valley()<-.18) return fungal;
        return null;
    }
}
