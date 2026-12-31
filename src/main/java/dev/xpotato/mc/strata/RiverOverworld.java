package dev.xpotato.mc.strata;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.core.Registry;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/** Vanilla noise and biomes outside the connected river corridors. */
final class RiverOverworld extends NoiseBasedChunkGenerator {
    static final MapCodec<RiverOverworld> FORMAT=RecordCodecBuilder.mapCodec(b->b.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(RiverOverworld::getBiomeSource),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(RiverOverworld::generatorSettings)
    ).apply(b,RiverOverworld::new));
    private RiverOverworld(BiomeSource source,Holder<NoiseGeneratorSettings> settings) {
        super(source,settings);
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return FORMAT; }

    static Landform.Shape profile(Mainstem river,int x,int z,int floor) {
        var span=river.cross(x,z);
        var base=floor<62?new Landform.Shape(Landform.Kind.SEA,floor,62)
                :new Landform.Shape(Landform.Kind.BASE,floor,floor);
        if(span==null || span.offset()-span.radius()>=32) return null;
        var cut=span.cut(base);
        // Vanilla can expose dry depressions below sea level. The synthetic
        // sea profile is not evidence that water blocks already exist.
        if(cut==base && span.offset()<span.radius())
            return new Landform.Shape(Landform.Kind.RIVER,floor,span.stage());
        return cut==base?null:cut;
    }

    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor world,RandomState state) {
        int original=super.getBaseHeight(x,z,type,world,state);
        var river=Mainstem.network(state.sampler(),x,z);
        if(river.cross(x,z)==null) return original;
        boolean water=type.isOpaque().test(Blocks.WATER.defaultBlockState());
        int floor=water && original<=63?super.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,world,state)-1:original-1;
        var shape=profile(river,x,z,floor);
        return shape==null?original:1+(water?shape.water():shape.floor());
    }

    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor world,RandomState state) {
        var column=super.getBaseColumn(x,z,world,state);
        var river=Mainstem.network(state.sampler(),x,z);
        if(river.cross(x,z)==null) return column;
        int top=world.getMaxBuildHeight()-1;
        while(top>=world.getMinBuildHeight() && column.getBlock(top).isAir()) top--;
        int floor=top;
        while(floor>=world.getMinBuildHeight() && !column.getBlock(floor).blocksMotion()) floor--;
        var shape=profile(river,x,z,floor);
        if(shape!=null) Continents.shapeColumn(shape,floor,top,world,column::setBlock);
        return column;
    }

    @Override public void buildSurface(ChunkAccess chunk,WorldGenerationContext context,RandomState state,
            StructureManager structures,BiomeManager biomes,Registry<Biome> registry,Blender blender) {
        var pos=chunk.getPos();
        int x0=pos.getMinBlockX(),z0=pos.getMinBlockZ();
        var river=Mainstem.network(state.sampler(),x0,z0);
        if(river.indexed(x0,z0)) {
            var boxes=new java.util.ArrayList<BoundingBox>();
            for(var start:structures.startsForStructure(pos,s->true))
                for(var piece:start.getPieces()) {
                    var box=piece.getBoundingBox();
                    if(box.intersects(x0-3,z0-3,x0+18,z0+18)) boxes.add(box);
                }
            var cursor=new BlockPos.MutableBlockPos();
            for(int z=z0;z<z0+16;z++) for(int x=x0;x<x0+16;x++) {
                int floor=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z);
                var shape=profile(river,x,z,floor);
                if(shape==null) continue;
                for(var box:boxes) shape=Continents.protect(shape,floor,x,z,box);
                if(shape.kind()==Landform.Kind.BASE) continue;
                int a=x,b=z;
                Continents.shapeColumn(shape,floor,chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z),chunk,
                        (y,block)->chunk.setBlockState(cursor.set(a,y,b),block,false));
                if(chunk instanceof net.minecraft.world.level.chunk.ProtoChunk proto) {
                    var mask=proto.getOrCreateCarvingMask(net.minecraft.world.level.levelgen.GenerationStep.Carving.AIR);
                    for(int y=Math.max(chunk.getMinBuildHeight(),shape.floor()-3);y<=shape.water();y++)
                        mask.set(x&15,y,z&15);
                }
            }
        }
        super.buildSurface(chunk,context,state,structures,biomes,registry,blender);
    }
}
