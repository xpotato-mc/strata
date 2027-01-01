package dev.xpotato.mc.strata;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.*;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Dedicated experimental preset. No continent repair passes, decorators or structures. */
final class RiverLab extends NoiseBasedChunkGenerator {
    static final MapCodec<RiverLab> FORMAT=RecordCodecBuilder.mapCodec(b->b.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(RiverLab::getBiomeSource),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(g->g.base)
    ).apply(b,RiverLab::new));
    private final Holder<NoiseGeneratorSettings> base;
    private final Map<Long,AtlasBlocks> cache=new LinkedHashMap<>(16,.75f,true) {
        protected boolean removeEldestEntry(Map.Entry<Long,AtlasBlocks> e){return size()>8;}
    };
    private RegionalAtlas atlas;
    private RandomState owner;
    private long seed;
    private RiverLab(BiomeSource source,Holder<NoiseGeneratorSettings> settings) {
        super(source,Basins.expand(settings,45));
        base=settings;
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec(){return FORMAT;}
    @Override public synchronized ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets,RandomState state,long seed) {
        this.seed=seed;
        owner=null;
        return super.createState(sets,state,seed);
    }
    private synchronized AtlasBlocks tile(RandomState state,int x,int z) {
        if(owner!=state) {
            cache.clear();
            atlas=new RegionalAtlas(AtlasClimate.cached(state.sampler()),getSeaLevel()-1,true,true);
            owner=state;
        }
        int cx=Math.floorDiv(x+512,1024)*1024,cz=Math.floorDiv(z+512,1024)*1024;
        return cache.computeIfAbsent(ChunkPos.asLong(cx,cz),key->{
            var t=atlas.window(new RegionalAtlas.Box(cx,cz,512)).terrain();
            t.axis.clear();
            return new AtlasBlocks(t,seed);
        });
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor bounds,RandomState state) {
        return tile(state,x,z).height(x,z,type);
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor bounds,RandomState state) {
        return new NoiseColumn(bounds.getMinBuildHeight(),tile(state,x,z).column(x,z,bounds));
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender,RandomState state,StructureManager structures,ChunkAccess chunk) {
        var pos=chunk.getPos();
        tile(state,pos.getMinBlockX(),pos.getMinBlockZ()).fill((ProtoChunk)chunk);
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public void buildSurface(WorldGenRegion w,StructureManager s,RandomState r,ChunkAccess c) {}
    @Override public void applyCarvers(WorldGenRegion w,long seed,RandomState state,BiomeManager biomes,StructureManager s,ChunkAccess c,GenerationStep.Carving step) {}
    @Override public void applyBiomeDecoration(WorldGenLevel w,ChunkAccess c,StructureManager s) {}
    @Override public void createStructures(RegistryAccess r,ChunkGeneratorStructureState state,StructureManager s,ChunkAccess c,StructureTemplateManager t) {}
}
