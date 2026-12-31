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
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(RiverOverworld::generatorSettings),
            com.mojang.serialization.Codec.BOOL.optionalFieldOf("watersheds",false).forGetter(g->g.extended)
    ).apply(b,RiverOverworld::new));
    private final boolean extended;
    private RiverOverworld(BiomeSource source,Holder<NoiseGeneratorSettings> settings,boolean extended) {
        super(source,settings);
        this.extended=extended;
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return FORMAT; }

    static Landform.Shape profile(Mainstem river,int x,int z,int floor) {
        return profile(river.cross(x,z),floor);
    }
    private static Landform.Shape profile(Mainstem.Cross span,int floor) {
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
        var span=Mainstem.window(state.sampler(),x,z,extended).cross(x,z);
        if(span==null) return original;
        boolean water=type.isOpaque().test(Blocks.WATER.defaultBlockState());
        int floor=water && original<=63?super.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,world,state)-1:original-1;
        var shape=profile(span,floor);
        return shape==null?original:1+(water?shape.water():shape.floor());
    }

    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor world,RandomState state) {
        var column=super.getBaseColumn(x,z,world,state);
        var span=Mainstem.window(state.sampler(),x,z,extended).cross(x,z);
        if(span==null) return column;
        int top=world.getMaxBuildHeight()-1;
        while(top>=world.getMinBuildHeight() && column.getBlock(top).isAir()) top--;
        int floor=top;
        while(floor>=world.getMinBuildHeight() && !column.getBlock(floor).blocksMotion()) floor--;
        var shape=profile(span,floor);
        if(shape!=null) Continents.shapeColumn(shape,floor,top,world,column::setBlock);
        return column;
    }

    // Check actual piece footprints before structure references are shared.
    static boolean blocksRoute(net.minecraft.world.level.levelgen.structure.StructureStart start,RandomState state) {
        for(var piece:start.getPieces()) {
            var q=piece.getBoundingBox();
            if(q.maxY()<55) continue;
            for(int a=q.minX()&~15;a<=q.maxX();a+=16) for(int b=q.minZ()&~15;b<=q.maxZ();b+=16) {
                var window=Mainstem.window(state.sampler(),a,b,true);
                if(window.rivers().isEmpty()) continue;
                for(int x=Math.max(a,q.minX());x<=Math.min(a+15,q.maxX());x++)
                    for(int z=Math.max(b,q.minZ());z<=Math.min(b+15,q.maxZ());z++) {
                        var c=window.cross(x,z);
                        if(c!=null && c.offset()<c.radius()+2 && q.maxY()>=c.stage()-c.depth()-5
                                && q.minY()<=c.stage()+4) return true;
                    }
            }
        }
        return false;
    }

    net.minecraft.world.level.levelgen.structure.StructureStart relocate(
            net.minecraft.world.level.levelgen.structure.StructureStart original,
            java.util.function.Function<net.minecraft.world.level.ChunkPos,
                    net.minecraft.world.level.levelgen.structure.StructureStart> generate,RandomState state) {
        if(!original.isValid() || !blocksRoute(original,state)) return original;
        var origin=original.getChunkPos();
        // Rank sites with cheap climate and corridor queries. Jigsaw expansion
        // can require hundreds of noise-column queries, so budget three retries.
        record Site(net.minecraft.world.level.ChunkPos pos,int penalty) {}
        var sites=new java.util.ArrayList<Site>();
        for(int dx=-4;dx<=4;dx++) for(int dz=-4;dz<=4;dz++) {
            int radius=Math.max(Math.abs(dx),Math.abs(dz));
            if(radius<2) continue;
            var pos=new net.minecraft.world.level.ChunkPos(origin.x+dx,origin.z+dz);
            int x=pos.getMinBlockX(),z=pos.getMinBlockZ();
            if(!original.getStructure().biomes().contains(getBiomeSource().getNoiseBiome(x>>2,16,z>>2,state.sampler()))) continue;
            int penalty=radius*6;
            for(int u=-64;u<=64;u+=16) for(int v=-64;v<=64;v+=16) {
                var c=Mainstem.window(state.sampler(),x+u,z+v,true).cross(x+u,z+v);
                if(c==null) continue;
                int distance=Math.max(Math.abs(u),Math.abs(v));
                double margin=c.offset()-c.radius();
                if(margin<12) penalty+=(80-distance)*(margin<=2?3:1);
            }
            sites.add(new Site(pos,penalty));
        }
        sites.sort(java.util.Comparator.comparingInt(Site::penalty));
        for(int i=0;i<Math.min(3,sites.size());i++) {
            var candidate=generate.apply(sites.get(i).pos());
            if(!candidate.isValid()) continue;
            // Keep every piece inside the vanilla eight-chunk reference search.
            var q=candidate.getBoundingBox();
            if((q.minX()>>4)<origin.x-8 || (q.maxX()>>4)>origin.x+8 ||
                    (q.minZ()>>4)<origin.z-8 || (q.maxZ()>>4)>origin.z+8 || blocksRoute(candidate,state)) continue;
            return new net.minecraft.world.level.levelgen.structure.StructureStart(original.getStructure(),
                    origin,original.getReferences(),new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(
                            candidate.getPieces()));
        }
        return original;
    }

    @Override public void createStructures(net.minecraft.core.RegistryAccess registries,
            net.minecraft.world.level.chunk.ChunkGeneratorStructureState state,StructureManager manager,
            ChunkAccess chunk,net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates) {
        super.createStructures(registries,state,manager,chunk,templates);
        if(!extended) return;
        var registry=registries.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        for(var start:java.util.List.copyOf(chunk.getAllStarts().values())) {
            if(!start.isValid()) continue;
            var structure=start.getStructure();
            var key=registry.getKey(structure);
            if(key==null || !key.getNamespace().equals("minecraft") || !key.getPath().startsWith("village_")) continue;
            var safe=relocate(start,pos->structure.generate(registries,this,getBiomeSource(),state.randomState(),
                    templates,state.getLevelSeed(),pos,start.getReferences(),chunk,structure.biomes()::contains),state.randomState());
            if(safe!=start) chunk.setStartForStructure(structure,safe);
        }
    }

    @Override public void buildSurface(ChunkAccess chunk,WorldGenerationContext context,RandomState state,
            StructureManager structures,BiomeManager biomes,Registry<Biome> registry,Blender blender) {
        var pos=chunk.getPos();
        int x0=pos.getMinBlockX(),z0=pos.getMinBlockZ();
        var river=Mainstem.window(state.sampler(),x0,z0,extended);
        if(!river.rivers().isEmpty()) {
            var boxes=new java.util.ArrayList<BoundingBox>();
            for(var start:structures.startsForStructure(pos,s->true))
                for(var piece:start.getPieces()) {
                    var box=piece.getBoundingBox();
                    if(box.intersects(x0-3,z0-3,x0+18,z0+18)) boxes.add(box);
                }
            var cursor=new BlockPos.MutableBlockPos();
            for(int z=z0;z<z0+16;z++) for(int x=x0;x<x0+16;x++) {
                int floor=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z);
                var shape=profile(river.cross(x,z),floor);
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
