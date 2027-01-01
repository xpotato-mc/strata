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
public final class RiverOverworld extends NoiseBasedChunkGenerator {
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

    private static int layout(ChunkGenerator g) { return g instanceof Continents c?c.layout:0; }
    // Both initial decoration and weather ticks use the same freeze decision.
    // Detect an exposed lip even if the water below it has already frozen.
    public static boolean rapid(net.minecraft.world.level.LevelReader world,BlockPos p) {
        var level=world instanceof net.minecraft.server.level.WorldGenRegion r?r.getLevel()
                :world instanceof net.minecraft.server.level.ServerLevel l?l:null;
        if(level==null || layout(level.getChunkSource().getGenerator())<44 || p.getY()<62) return false;
        for(int i=1;i<=8;i++) {
            var bed=world.getBlockState(p.below(i));
            if(!bed.getFluidState().isEmpty()) continue;
            if(!bed.is(Strata.BED.get()) || !bed.getValue(Riverbed.NATURAL)) return false;
            for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var q=p.relative(d);
                if(!world.hasChunkAt(q)) continue;
                var beside=world.getBlockState(q);
                var below=world.getBlockState(q.below());
                var above=world.getBlockState(q.above());
                if(beside.is(Blocks.WATER) && !beside.getFluidState().isSource()
                        || beside.isAir() && (below.is(Blocks.WATER) || below.is(Blocks.ICE))
                        || above.is(Blocks.WATER) || above.is(Blocks.ICE)) return true;
            }
            return false;
        }
        return false;
    }
    public static boolean inLane(net.minecraft.server.level.WorldGenRegion region,BlockPos pos) {
        var source=region.getLevel().getChunkSource();
        if(source.getGenerator() instanceof Continents g) {
            var reservation=g.reservation(source.randomState());
            if(reservation!=null) return reservation.inLane(pos);
        }
        if(pos.getY()<57 || pos.getY()>116) return false;
        if(!(source.getGenerator() instanceof RiverOverworld river && river.extended)
                && !(source.getGenerator() instanceof Continents continents && continents.layout>=41)) return false;
        int x=pos.getX(),z=pos.getZ();
        var c=Mainstem.window(source.randomState().sampler(),x,z,true,layout(source.getGenerator())).cross(x,z,source.getGenerator() instanceof Continents g && g.layout>=43);
        return c!=null && c.offset()<=Math.min(4,c.radius()-1)
                && pos.getY()>=c.stage()-c.depth()-1 && pos.getY()<=c.stage()+3;
    }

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
        return blocksRoute(start,state,0);
    }
    static boolean blocksRoute(net.minecraft.world.level.levelgen.structure.StructureStart start,RandomState state,int layout) {
        for(var piece:start.getPieces()) {
            var q=piece.getBoundingBox();
            if(q.maxY()<55) continue;
            if(layout>=45) {
                // Terrain-matching roads can project down from well above the river.
                for(int x=q.minX()-2;x<=q.maxX()+2;x+=3)
                    for(int z=q.minZ()-2;z<=q.maxZ()+2;z+=3)
                        if(Landform.valleySite(Landform.single(state.sampler(),x,z),x,z)) return true;
            }
            for(int a=q.minX()&~15;a<=q.maxX();a+=16) for(int b=q.minZ()&~15;b<=q.maxZ();b+=16) {
                var window=Mainstem.window(state.sampler(),a,b,true,layout);
                if(window.rivers().isEmpty()) continue;
                for(int x=Math.max(a,q.minX());x<=Math.min(a+15,q.maxX());x++)
                    for(int z=Math.max(b,q.minZ());z<=Math.min(b+15,q.maxZ());z++) {
                        var c=window.cross(x,z,layout>=43);
                        if(c!=null && c.offset()<c.radius()+2 && q.maxY()>=c.stage()-c.depth()-5
                                && q.minY()<=c.stage()+4) return true;
                    }
            }
        }
        return false;
    }

    static net.minecraft.world.level.levelgen.structure.StructureStart relocate(ChunkGenerator generator,
            net.minecraft.world.level.levelgen.structure.StructureStart original,
            java.util.function.Function<net.minecraft.world.level.ChunkPos,
                    net.minecraft.world.level.levelgen.structure.StructureStart> generate,RandomState state) {
        int layout=layout(generator);
        if(!original.isValid() || !blocksRoute(original,state,layout)) return original;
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
            if(!original.getStructure().biomes().contains(generator.getBiomeSource().getNoiseBiome(x>>2,16,z>>2,state.sampler()))) continue;
            int penalty=radius*6;
            for(int u=-64;u<=64;u+=16) for(int v=-64;v<=64;v+=16) {
                var c=Mainstem.window(state.sampler(),x+u,z+v,true,layout).cross(x+u,z+v,layout>=43);
                int distance=Math.max(Math.abs(u),Math.abs(v));
                if(layout>=45 && Landform.valleySite(Landform.Point.sample(state.sampler(),x+u,z+v),x+u,z+v))
                    penalty+=(80-distance)*(distance<=32?3:1);
                if(c==null) continue;
                double margin=c.offset()-c.radius();
                if(margin<12) penalty+=(80-distance)*(margin<=2?3:1);
            }
            sites.add(new Site(pos,penalty));
        }
        sites.sort(java.util.Comparator.comparingInt(Site::penalty));
        for(int i=0;i<Math.min(layout>=45?6:3,sites.size());i++) {
            var candidate=generate.apply(sites.get(i).pos());
            if(!candidate.isValid()) continue;
            // Keep every piece inside the vanilla eight-chunk reference search.
            var q=candidate.getBoundingBox();
            if((q.minX()>>4)<origin.x-8 || (q.maxX()>>4)>origin.x+8 ||
                    (q.minZ()>>4)<origin.z-8 || (q.maxZ()>>4)>origin.z+8 || blocksRoute(candidate,state,layout)) continue;
            return new net.minecraft.world.level.levelgen.structure.StructureStart(original.getStructure(),
                    origin,original.getReferences(),new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(
                            candidate.getPieces()));
        }
        return original;
    }

    // If a candidate avoids the channel but would exceed vanilla's reference
    // window, retry the ranked sites with a smaller footprint. Never truncate pieces.
    static net.minecraft.world.level.levelgen.structure.Structure compactVillage(
            net.minecraft.core.RegistryAccess registries,net.minecraft.world.level.levelgen.structure.Structure village) {
        var codec=net.minecraft.world.level.levelgen.structure.Structure.DIRECT_CODEC;
        var ops=registries.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        return codec.encodeStart(ops,village).result().filter(com.google.gson.JsonElement::isJsonObject)
                .flatMap(data->{
                    var json=data.getAsJsonObject();
                    if(!json.has("max_distance_from_center") || json.get("max_distance_from_center").getAsInt()<=44)
                        return java.util.Optional.<net.minecraft.world.level.levelgen.structure.Structure>empty();
                    json.addProperty("max_distance_from_center",44);
                    return codec.parse(ops,json).result();
                }).orElse(null);
    }

    @Override public void createStructures(net.minecraft.core.RegistryAccess registries,
            net.minecraft.world.level.chunk.ChunkGeneratorStructureState state,StructureManager manager,
            ChunkAccess chunk,net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates) {
        super.createStructures(registries,state,manager,chunk,templates);
        if(extended) protectVillages(this,registries,state,chunk,templates);
    }

    static void protectVillages(ChunkGenerator generator,net.minecraft.core.RegistryAccess registries,
            net.minecraft.world.level.chunk.ChunkGeneratorStructureState state,ChunkAccess chunk,
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates) {
        if(generator instanceof Continents g) {
            var reservation=g.reservation(state.randomState());
            if(reservation!=null) {
                reservation.protectVillages(generator,registries,state,chunk,templates);
                return;
            }
        }
        var registry=registries.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        for(var start:java.util.List.copyOf(chunk.getAllStarts().values())) {
            if(!start.isValid()) continue;
            var structure=start.getStructure();
            var key=registry.getKey(structure);
            if(key==null || !key.getNamespace().equals("minecraft") || !key.getPath().startsWith("village_")) continue;
            var safe=relocate(generator,start,pos->structure.generate(registries,generator,generator.getBiomeSource(),state.randomState(),
                    templates,state.getLevelSeed(),pos,start.getReferences(),chunk,structure.biomes()::contains),state.randomState());
            if(safe==start && blocksRoute(start,state.randomState(),layout(generator))) {
                var compact=compactVillage(registries,structure);
                if(compact!=null) safe=relocate(generator,start,pos->compact.generate(registries,generator,generator.getBiomeSource(),
                        state.randomState(),templates,state.getLevelSeed(),pos,start.getReferences(),chunk,
                        structure.biomes()::contains),state.randomState());
            }
            if(layout(generator)>=45 && safe==start && blocksRoute(start,state.randomState(),45))
                safe=net.minecraft.world.level.levelgen.structure.StructureStart.INVALID_START;
            if(safe!=start) chunk.setStartForStructure(structure,safe);
        }
    }

    // Terrain-matching village roads follow the terrain. Retain the road
    // footprint and a one-block shoulder. The generic three-block apron can
    // otherwise dam a lower stream even when the road is well above it.
    static Landform.Shape guard(Landform.Shape shape,int floor,int x,int z,BoundingBox box,boolean road) {
        if(road && shape.kind()==Landform.Kind.RIVER && box.minY()>shape.water()+4
                && !box.intersects(x-1,z-1,x+1,z+1)) return shape;
        return Continents.protect(shape,floor,x,z,box);
    }

    @Override public void applyBiomeDecoration(net.minecraft.world.level.WorldGenLevel world,ChunkAccess chunk,
            StructureManager structures) {
        super.applyBiomeDecoration(world,chunk,structures);
        if(extended) clearLane(world,chunk,structures);
    }

    static void clearLane(net.minecraft.world.level.WorldGenLevel world,ChunkAccess chunk,StructureManager structures) {
        if(world.getLevel().getChunkSource().getGenerator() instanceof Continents g && g.layout==46) return;
        var origin=chunk.getPos();
        int x0=origin.getMinBlockX(),z0=origin.getMinBlockZ();
        var window=Mainstem.window(world.getLevel().getChunkSource().randomState().sampler(),x0,z0,true,layout(world.getLevel().getChunkSource().getGenerator()));
        if(window.rivers().isEmpty()) return;
        var boxes=new java.util.ArrayList<BoundingBox>();
        for(var start:structures.startsForStructure(origin,s->true))
            for(var piece:start.getPieces()) boxes.add(piece.getBoundingBox());
        var pos=new BlockPos.MutableBlockPos();
        for(int x=x0;x<x0+16;x++) for(int z=z0;z<z0+16;z++) {
            var c=window.cross(x,z,world.getLevel().getChunkSource().getGenerator() instanceof Continents g && g.layout>=43);
            if(c==null || c.offset()>Math.min(4,c.radius()-1)) continue;
            int y=c.stage();
            var surface=chunk.getBlockState(pos.set(x,y,z));
            boolean leaves=surface.is(net.minecraft.tags.BlockTags.LEAVES) || surface.is(Blocks.WATER) && (chunk.getBlockState(pos.set(x,y+1,z)).is(net.minecraft.tags.BlockTags.LEAVES)
                    || chunk.getBlockState(pos.set(x,y+2,z)).is(net.minecraft.tags.BlockTags.LEAVES));
            if(!leaves && !surface.is(Blocks.POINTED_DRIPSTONE) && !surface.isAir()
                    && !chunk.getBlockState(pos.set(x,y+1,z)).is(Blocks.POINTED_DRIPSTONE)) continue;
            boolean protectedColumn=false;
            for(var box:boxes) if(box.intersects(x-1,z-1,x+1,z+1) && box.maxY()>=y-c.depth()-4 && box.minY()<=y+4) {
                protectedColumn=true;
                break;
            }
            if(protectedColumn) continue;
            // Require adjacent water inside the current chunk, never read a neighbor during decoration.
            int water=0;
            for(var direction:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                int a=x+direction.getStepX(),b=z+direction.getStepZ();
                if(a>=x0 && a<x0+16 && b>=z0 && b<z0+16
                        && chunk.getFluidState(pos.set(a,y,b)).is(net.minecraft.tags.FluidTags.WATER)) water++;
            }
            if(water<(surface.isAir()?2:1)) continue;
            if(leaves) {
                if(surface.is(net.minecraft.tags.BlockTags.LEAVES))
                    chunk.setBlockState(pos.set(x,y,z),Blocks.WATER.defaultBlockState(),false);
                for(int k=y+1;k<=y+2;k++) if(chunk.getBlockState(pos.set(x,k,z)).is(net.minecraft.tags.BlockTags.LEAVES))
                    chunk.setBlockState(pos,Blocks.AIR.defaultBlockState(),false);
                continue;
            }
            int top=y+1;
            while(top<y+12 && chunk.getBlockState(pos.set(x,top,z)).is(Blocks.POINTED_DRIPSTONE)) top++;
            if(top==y+12) continue;
            for(int k=top-1;k>y;k--) chunk.setBlockState(pos.set(x,k,z),Blocks.AIR.defaultBlockState(),false);
            for(int k=y;k>y-c.depth();k--) {
                var block=chunk.getBlockState(pos.set(x,k,z));
                if(block.is(Blocks.POINTED_DRIPSTONE) || block.isAir())
                    chunk.setBlockState(pos,Blocks.WATER.defaultBlockState(),false);
                else if(!block.is(Blocks.WATER)) break;
            }
        }
    }

    static boolean road(StructureManager structures,net.minecraft.world.level.levelgen.structure.StructureStart start,
            net.minecraft.world.level.levelgen.structure.StructurePiece piece) {
        return piece instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pool
                                && pool.getElement().getProjection()==net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection.TERRAIN_MATCHING
                                && structures.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                                        .getResourceKey(start.getStructure()).map(key->key.location().getNamespace().equals("minecraft")
                                                && key.location().getPath().startsWith("village_")).orElse(false);
    }

    @Override public void buildSurface(ChunkAccess chunk,WorldGenerationContext context,RandomState state,
            StructureManager structures,BiomeManager biomes,Registry<Biome> registry,Blender blender) {
        var pos=chunk.getPos();
        int x0=pos.getMinBlockX(),z0=pos.getMinBlockZ();
        var river=Mainstem.window(state.sampler(),x0,z0,extended);
        if(!river.rivers().isEmpty()) {
            record Guard(BoundingBox box,boolean road) {}
            var boxes=new java.util.ArrayList<Guard>();
            for(var start:structures.startsForStructure(pos,s->true))
                for(var piece:start.getPieces()) {
                    var box=piece.getBoundingBox();
                    if(box.intersects(x0-3,z0-3,x0+18,z0+18)) {
                        boolean road=extended && road(structures,start,piece);
                        boxes.add(new Guard(box,road));
                    }
                }
            var cursor=new BlockPos.MutableBlockPos();
            for(int z=z0;z<z0+16;z++) for(int x=x0;x<x0+16;x++) {
                int floor=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z);
                var shape=profile(river.cross(x,z),floor);
                if(shape==null) continue;
                for(var guard:boxes) shape=guard(shape,floor,x,z,guard.box(),guard.road());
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
