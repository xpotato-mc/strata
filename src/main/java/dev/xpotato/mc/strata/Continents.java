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
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Continents extends HeightBands {
    private static final MapCodec<Continents> FORMAT=RecordCodecBuilder.mapCodec(b->b.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(Continents::getBiomeSource),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(g->g.base),
            com.mojang.serialization.Codec.intRange(1,45).optionalFieldOf("layout",1).forGetter(g->g.layout)
    ).apply(b,Continents::new));
    private static final MapCodec<Continents> TALL=RecordCodecBuilder.mapCodec(b->b.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(Continents::getBiomeSource),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(g->g.base)
    ).apply(b,(source,settings)->new Continents(source,settings,46,true)));
    private static final MapCodec<Continents> INTEGRATED=RecordCodecBuilder.mapCodec(b->b.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(Continents::getBiomeSource),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(g->g.base)
    ).apply(b,(source,settings)->new Continents(source,settings,46)));
    static void register(IEventBus bus) {
        var registry=DeferredRegister.create(Registries.CHUNK_GENERATOR,"strata");
        registry.register("continents",()->FORMAT);
        registry.register("river_lab_v17",()->RiverLab.FORMAT);
        registry.register("river_overworld",()->RiverOverworld.FORMAT);
        registry.register("tall_watershed",()->TALL);
        registry.register("watershed_continents",()->INTEGRATED);
        registry.register(bus);
    }
    final Holder<NoiseGeneratorSettings> base;
    final int layout;
    private Continents(BiomeSource source,Holder<NoiseGeneratorSettings> settings,int layout) {
        this(source,settings,layout,false);
    }
    private Continents(BiomeSource source,Holder<NoiseGeneratorSettings> settings,int layout,boolean tall) {
        super(source instanceof TropicalShelf shelf?shelf.forLayout(layout,tall):source,layout>=2?Basins.expand(settings,layout):settings,tall);
        this.base=settings;
        this.layout=layout;
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return tall?TALL:layout==46?INTEGRATED:FORMAT; }

    private volatile IntegratedAtlas integrated;
    private volatile long worldSeed;
    @Override public net.minecraft.world.level.chunk.ChunkGeneratorStructureState createState(
            net.minecraft.core.HolderLookup<net.minecraft.world.level.levelgen.structure.StructureSet> sets,
            RandomState state,long seed) {
        if(layout==46) {
            worldSeed=seed;
            integrated=null;
        }
        return super.createState(sets,state,seed);
    }
    IntegratedAtlas atlas(RandomState state) {
        var cached=integrated;
        if(cached!=null && cached.owner==state)return cached;
        return loadAtlas(state);
    }
    private synchronized IntegratedAtlas loadAtlas(RandomState state) {
        if(integrated==null || integrated.owner!=state)
            integrated=new IntegratedAtlas(state,getSeaLevel()-1,worldSeed,getBiomeSource(),tall);
        return integrated;
    }
    RiverReservation reservation(RandomState state) {
        return layout==46?atlas(state).reservation:null;
    }
    private final ThreadLocal<java.lang.ref.WeakReference<Landform>> grids=new ThreadLocal<>();
    private Landform queryGrid(RandomState state,int x,int z) {
        var ref=grids.get();
        var grid=ref==null?null:ref.get();
        if(grid==null || !grid.matches(state.sampler(),x&~15,z&~15)) {
            grid=new Landform(state.sampler(),x&~15,z&~15,layout);
            grids.set(new java.lang.ref.WeakReference<>(grid));
        }
        return grid;
    }

    private Landform.Shape sampleProfile(RandomState state,int x,int z,int ground) {
        if(layout==46) return atlas(state).merge(x,z,queryGrid(state,x,z).column(x&15,z&15,ground,getSeaLevel()-1));
        var raw=Landform.single(state.sampler(),x,z);
        return profile(state,x,z,ground,layout>=2?Landform.network(raw):raw,raw);
    }
    Landform.Shape profile(RandomState state,int x,int z,int ground,Landform.Point p) {
        return profile(state,x,z,ground,p,null);
    }
    private Landform.Shape profile(RandomState state,int x,int z,int ground,Landform.Point p,Landform.Point raw) {
        int sea=getSeaLevel()-1;
        if(layout==46) return atlas(state).merge(x,z,queryGrid(state,x,z).column(x&15,z&15,ground,getSeaLevel()-1));
        if(layout>=35) return queryGrid(state,x,z).column(x&15,z&15,ground,sea);
        var s=layout>=4?Erosion.shape(p,ground,sea,null,state.sampler(),x,z,layout>=16)
                :Landform.shape(p,ground,sea,layout>=2);
        if(layout>=32) s=TerrainIntegrity.mouth(p,s,ground,sea);
        if(layout>=29 && s.kind()==Landform.Kind.BANK) s=Alluvium.bank(p,s,sea,x,z,raw!=null?raw:Landform.single(state.sampler(),x,z));
        var baseShape=layout>=5?Coasts.profile(p,s,sea,x,z,layout>=6):s;
        if(layout>=26) baseShape=Landform.transition(p,baseShape,ground,sea);
        var result=layout>=7?Region.inlet(p,baseShape,sea):baseShape;
        if(layout>=23) result=Abyss.shape(p,result,sea,x,z);
        var fjord=layout>=21?Fjord.at(state.sampler(),x,z):null;
        if(fjord!=null) result=fjord.apply(x,z,p,result,sea);
        var valley=layout>=22 && fjord!=null?Fjord.valley(state.sampler(),x,z):null;
        if(valley!=null) result=valley.profile(x,z,result,sea,layout,state.sampler());
        var site=layout>=17?Cataract.at(state.sampler(),x,z):null;
        if(site!=null) result=site.apply(x,z,result);
        if(layout>=30) result=Coasts.finish(p,s,baseShape,result,sea,x,z);
        if(layout>=32) {
            result=Cove.merge(state.sampler(),p,baseShape,result,sea,x,z);
            return layout>=34?Landform.grade(state.sampler(),p,result,ground,sea,x,z):result;
        }
        return layout>=31?Cove.shape(state.sampler(),p,result,sea,x,z):result;
    }
    // Repeated pack/placement checks share only immutable terrain, never block or biome state.
    private record Sample(RandomState state,int x,int z,int floor,Landform.Shape shape) {}
    private volatile Sample lastWater;
    Landform.Shape waterProfile(RandomState state,int x,int z,int floor) {
        var previous=lastWater;
        if(previous!=null && previous.state==state && previous.x==x && previous.z==z && previous.floor==floor)
            return previous.shape;
        if(layout==46 && atlas(state).tile(x,z).core(x,z))return atlas(state).shape(x,z);
        var result=sampleProfile(state,x,z,layout==46?super.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,
                LevelHeightAccessor.create(getMinY(),getGenDepth()),state)-1:floor);
        lastWater=new Sample(state,x,z,floor,result);
        return result;
    }
    boolean nearRiver(RandomState state,LevelHeightAccessor world,BlockPos origin) {
        for(int r=16;r<=64;r+=16) for(int dx=-r;dx<=r;dx+=16) for(int dz=-r;dz<=r;dz+=16) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r || dx*dx+dz*dz>4096) continue;
            int x=origin.getX()+dx,z=origin.getZ()+dz;
            int floor=super.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,world,state)-1;
            var s=sampleProfile(state,x,z,floor);
            if(s.kind()==Landform.Kind.RIVER && s.wet() && Math.abs(origin.getY()-s.water())<=8) return true;
        }
        return false;
    }
    private static final class HeightCache {
        java.lang.ref.WeakReference<RandomState> owner=new java.lang.ref.WeakReference<>(null);
        final int[] xs=new int[1024],zs=new int[1024],heights=new int[1024];
        final Heightmap.Types[] types=new Heightmap.Types[1024];
    }
    private final ThreadLocal<HeightCache> heights=ThreadLocal.withInitial(HeightCache::new);
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor world,RandomState state) {
        if(!tall || world.getMinBuildHeight()!=-1024 || world.getMaxBuildHeight()!=1024)
            return uncachedHeight(x,z,type,world,state);
        var cache=heights.get();
        if(cache.owner.get()!=state) {
            java.util.Arrays.fill(cache.types,null);
            cache.owner=new java.lang.ref.WeakReference<>(state);
        }
        int i=((x&31)+32*(z&31)+type.ordinal()*293)&1023;
        if(cache.types[i]==type && cache.xs[i]==x && cache.zs[i]==z)return cache.heights[i];
        int y=uncachedHeight(x,z,type,world,state);
        cache.types[i]=type;cache.xs[i]=x;cache.zs[i]=z;cache.heights[i]=y;
        return y;
    }
    int surveyBed(int x,int z,LevelHeightAccessor bounds,RandomState state,int floor) {
        var tile=atlas(state).tile(x,z);
        if(tile.core(x,z))return tile.blocks().height(x,z,Heightmap.Types.OCEAN_FLOOR_WG)-1;
        var shape=sampleProfile(state,x,z,floor);
        if(checkRoof(shape,floor)) {
            var column=super.getBaseColumn(x,z,bounds,state);
            shape=openRoof(shape,column::getBlock,bounds);
        }
        return shape.kind()==Landform.Kind.BASE?floor:shape.floor();
    }

    private int uncachedHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor world,RandomState state) {
        if(layout==46 && atlas(state).tile(x,z).core(x,z)) return atlas(state).tile(x,z).blocks().height(x,z,type);
        int original=super.getBaseHeight(x,z,type,world,state);
        var raw=layout==46?null:Landform.single(state.sampler(),x,z);
        var point=layout>=35?queryGrid(state,x,z).at(x&15,z&15):layout>=2?Landform.network(raw):raw;
        boolean waterCounts=type.isOpaque().test(Blocks.WATER.defaultBlockState());
        if(layout<39 && waterCounts && original==getSeaLevel() &&
                (point.coast()<=(layout>=2?-.22:-.10) || Math.abs(point.valley())>=.20)) {
            var valley=layout>=22?Fjord.valley(state.sampler(),x,z):null;
            if((valley==null || !valley.contains(x,z,layout))
                    && (layout<31 || !Coasts.inShoreBand(point) || Cove.at(state.sampler(),x,z)==null)) return original;
        }
        int floor=waterCounts && original<=getSeaLevel()
                ?super.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,world,state)-1:original-1;
        var shape=profile(state,x,z,floor,point,raw);
        if(checkRoof(shape,floor)) {
            var column=super.getBaseColumn(x,z,world,state);
            shape=openRoof(shape,column::getBlock,world);
        }
        return shape.kind()==Landform.Kind.BASE?original:1+(waterCounts?shape.water():shape.floor());
    }

    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor world,RandomState state) {
        if(layout==46 && atlas(state).tile(x,z).core(x,z)) return atlas(state).column(x,z,world,extend(super.getBaseColumn(x,z,world,state),world));
        var column=extend(super.getBaseColumn(x,z,world,state),world);
        int top=(tall?320:world.getMaxBuildHeight())-1;
        while(top>=world.getMinBuildHeight() && column.getBlock(top).isAir()) top--;
        int floor=top;
        while(floor>=world.getMinBuildHeight() && !column.getBlock(floor).blocksMotion()) floor--;
        var shape=sampleProfile(state,x,z,floor);
        if(checkRoof(shape,floor)) shape=openRoof(shape,column::getBlock,world);
        if(shape.kind()!=Landform.Kind.BASE)
            shapeColumn(shape,floor,top,world,column::setBlock);
        if(layout>=36 && layout!=46) TerrainIntegrity.rootBar(shape,getSeaLevel()-1,column::getBlock,column::setBlock);
        if(tall && !shape.wet() && shape.floor()<world.getMaxBuildHeight()){
            var cap=TallRelief.cap(x,shape.floor(),z);
            if(cap!=null)column.setBlock(shape.floor(),cap);
        }
        return column;
    }

    // A thin noise overhang can hide sea-level water below its highest solid.
    // Only a cut whose three-block foundation intersects that water needs a scan.
    private boolean checkRoof(Landform.Shape s,int floor) {
        return layout>=32 && s.kind()==Landform.Kind.SHORE && s.floor()<floor
                && s.floor()>=getSeaLevel()-1 && s.floor()<=getSeaLevel()+1;
    }
    private Landform.Shape openRoof(Landform.Shape s,java.util.function.IntFunction<BlockState> read,
                                    LevelHeightAccessor world) {
        int sea=getSeaLevel()-1;
        if(!read.apply(sea).is(Blocks.WATER)) return s;
        int bed=sea-1;
        while(bed>world.getMinBuildHeight()+5 && read.apply(bed).is(Blocks.WATER)) bed--;
        if(!read.apply(bed).blocksMotion()) return s;
        return new Landform.Shape(Landform.Kind.SEA,bed,sea,Erosion.Form.SHELF);
    }

    @FunctionalInterface interface Writer { void set(int y,BlockState state); }
    // All writes precede surface rules, carvers, structures and ore decoration.
    static void shapeColumn(Landform.Shape s,int floor,int top,LevelHeightAccessor world,Writer output) {
        int bottom=Math.max(world.getMinBuildHeight()+5,Math.min(s.floor()-2,floor+1));
        int end=Math.min(world.getMaxBuildHeight()-1,Math.max(top,s.water()));
        for(int y=bottom;y<=end;y++) {
            BlockState block=y<=s.floor()?Blocks.STONE.defaultBlockState()
                    :y<=s.water()?Blocks.WATER.defaultBlockState():Blocks.AIR.defaultBlockState();
            output.set(y,block);
        }
    }

    // Respect terrain-adapted starts already referenced by this chunk. Leave a roof
    // over underground structures and limit uplift to the foundation of surface starts.
    static Landform.Shape protect(Landform.Shape s,int ground,int x,int z,BoundingBox box) {
        if(s.kind()==Landform.Kind.BASE || x<box.minX()-3 || x>box.maxX()+3
                || z<box.minZ()-3 || z>box.maxZ()+3) return s;
        if(s.kind()==Landform.Kind.RIDGE) {
            if(box.maxY()<ground-4 || box.minY()>s.floor()+4) return s;
            int cap=Math.min(s.floor(),box.minY()-1);
            return cap<=ground?new Landform.Shape(Landform.Kind.BASE,ground,ground)
                    :new Landform.Shape(s.kind(),cap,cap);
        }
        if(s.kind()==Landform.Kind.SEA) {
            int bed=Math.max(s.floor(),box.maxY()+5);
            return bed>=ground?new Landform.Shape(Landform.Kind.BASE,ground,ground)
                    :new Landform.Shape(s.kind(),bed,s.water());
        }
        if(box.maxY()+5>=Math.min(ground,s.floor()) && box.minY()-4<=Math.max(ground,s.water()))
            return new Landform.Shape(Landform.Kind.BASE,ground,ground);
        return s;
    }

    @Override public void createStructures(net.minecraft.core.RegistryAccess registries,
            net.minecraft.world.level.chunk.ChunkGeneratorStructureState state,StructureManager manager,
            ChunkAccess chunk,net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates) {
        super.createStructures(registries,state,manager,chunk,templates);
        if(layout>=41) RiverOverworld.protectVillages(this,registries,state,chunk,templates);
        if(layout>=37) {
            var trial=registries.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                    .get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("trial_chambers"));
            var start=trial==null?null:chunk.getStartForStructure(trial);
            if(start!=null && start.isValid()) chunk.setStartForStructure(trial,Seabed.lower(this,state.randomState(),chunk,start));
        }
        if(layout>=36) Seabed.place(this,state.randomState(),chunk);
        if(layout>=10 && RiverNavigation.MARINE_SITES.get())
            MarineSites.filter(this,registries,state.randomState(),chunk);
    }

    boolean groundwater(ChunkAccess chunk,RandomState state,boolean enabled) {
        if(layout<18 || !enabled || !chunk.getAllReferences().isEmpty()) return false;
        var pos=chunk.getPos();
        var site=Cataract.at(state.sampler(),pos.getMinBlockX()+8,pos.getMinBlockZ()+8);
        return site!=null && Grotto.generate(chunk,site);
    }

    Cavern cavern(ChunkAccess chunk,long seed,boolean enabled,boolean water,boolean heat) {
        return layout>=19 && enabled?Cavern.generate(chunk,seed,water,heat):null;
    }

    @Override public void applyCarvers(net.minecraft.server.level.WorldGenRegion world,long seed,RandomState state,
            BiomeManager biomes,StructureManager structures,ChunkAccess chunk,
            net.minecraft.world.level.levelgen.GenerationStep.Carving step) {
        super.applyCarvers(world,seed,state,biomes,structures,chunk,step);
        if(layout!=46 && layout>=38 && step==net.minecraft.world.level.levelgen.GenerationStep.Carving.AIR)
            TerrainIntegrity.inlet(chunk,queryGrid(state,chunk.getPos().getMinBlockX(),chunk.getPos().getMinBlockZ()),getSeaLevel()-1);
        if(layout>=34 && step==net.minecraft.world.level.levelgen.GenerationStep.Carving.AIR)
            MonumentShelf.build(world,chunk,layout<36);
    }

    @Override public void applyBiomeDecoration(net.minecraft.world.level.WorldGenLevel w,ChunkAccess chunk,StructureManager structures) {
        if(layout>=35) LooseRock.clean(w,chunk);
        if(layout!=46 && layout>=36) TerrainIntegrity.anchorShallows(chunk,getSeaLevel()-1);
        // Excavate after carvers but before local ore decoration. Never skip vanilla features.
        // The first participating chunk handles the complete 2x2 footprint.
        boolean enabled=layout>=20 && RiverNavigation.caverns() && RiverNavigation.groundwater();
        boolean gallery=enabled && KarstGallery.generate(w,chunk);
        if(tall && !chunk.getAllReferences().isEmpty())
            VillageGround.ground(chunk,VillageGround.sites(chunk.getPos(),structures));
        super.applyBiomeDecoration(w,chunk,structures);
        if(tall)DeepStrata.supplies(w,chunk,w.getSeed());
        if(layout==46) {
            var origin=chunk.getPos();
            var plan=atlas(w.getLevel().getChunkSource().randomState());
            RiverSeal.restore(chunk,plan.tile(origin.getMinBlockX(),origin.getMinBlockZ()),structures);
        } else if(layout>=41) RiverOverworld.clearLane(w,chunk,structures);
        if(enabled) KarstGallery.skylight(w,chunk,gallery);
        if(gallery) return;
        // A successful cavity owns this structure-free chunk's remaining geology pass.
        // In particular, no later spring or waterfall gallery can breach its checked shell.
        if(layout>=19 && cavern(chunk,w.getSeed(),RiverNavigation.caverns(),RiverNavigation.groundwater(),RiverNavigation.SPRINGS.get())!=null)
            return;
        if(layout>=24 && RiverNavigation.caverns() && getBiomeSource() instanceof TropicalShelf shelf && shelf.caves.isPresent())
            CaveFeatures.decorate(chunk,w.getSeed(),shelf.caves.get());
        if(layout!=46 && layout>=18) groundwater(chunk,w.getLevel().getChunkSource().randomState(),RiverNavigation.groundwater());
        if(layout!=46 && layout>=14 && RiverNavigation.SPRINGS.get() && chunk.getAllReferences().isEmpty())
            Springs.surface(w,chunk.getPos());
        if(layout>=13 && RiverNavigation.outcrops() && chunk.getAllReferences().isEmpty())
            Prospect.expose(w,chunk.getPos());
        // Last local pass, so the room is checked against finished geology and water features.
        if(layout>=25 && getBiomeSource() instanceof TropicalShelf underground && underground.caves.isPresent())
            Workings.generate(chunk,w.getSeed(),underground.caves.get(),RiverNavigation.WORKINGS.get(),RiverNavigation.RUINS.get());
        if(layout<9 || chunk.getAllReferences().isEmpty()) return;
        boolean drifts=layout>=10 && RiverNavigation.PROSPECTS.get();
        if(drifts || RiverNavigation.mineTimbers()) MineTimbers.decorate(w,chunk,structures,drifts,layout>=13,layout>=25);
        if(layout>=42) {
            MineAccess.decorate(w,chunk,structures);
            // Adjacent foliage updates can uproot a crop before skylight is ready.
            var hamlet=w.registryAccess().registryOrThrow(Registries.STRUCTURE)
                    .get(net.minecraft.resources.ResourceLocation.parse("strata:hamlet"));
            var pos=chunk.getPos();
            if(hamlet!=null && !chunk.getReferencesForStructure(hamlet).isEmpty()) {
                var clip=new BoundingBox(pos.getMinBlockX(),chunk.getMinBuildHeight(),pos.getMinBlockZ(),
                        pos.getMaxBlockX(),chunk.getMaxBuildHeight()-1,pos.getMaxBlockZ());
                for(var start:structures.startsForStructure(pos,s->s==hamlet))
                    for(var piece:start.getPieces()) if(piece instanceof Quay q && q.plan==Quay.Plan.FARM)
                        q.new Site(w,clip).plant();
            }
        }
        if(layout>=10) VillageWood.decorate(w,chunk,structures,layout>=11,layout>=36);
        if(tall && !VillageGround.sites(chunk.getPos(),structures).isEmpty())VillageGround.paths(chunk);
    }

    @Override public void buildSurface(ChunkAccess chunk,WorldGenerationContext context,RandomState state,
            StructureManager structures,BiomeManager biomes,Registry<Biome> registry,Blender blender) {
        surface(chunk,()->buildTerrain(chunk,context,state,structures,biomes,registry,blender));
    }

    private void buildTerrain(ChunkAccess chunk,WorldGenerationContext context,RandomState state,
            StructureManager structures,BiomeManager biomes,Registry<Biome> registry,Blender blender) {
        var integration=layout==46?atlas(state):null;
        var origin=chunk.getPos();
        int x0=origin.getMinBlockX(),z0=origin.getMinBlockZ();
        var tile=integration==null?null:integration.tile(x0,z0);
        if(tall)integration.approach(x0,z0);
        Landform grid=new Landform(state.sampler(),x0,z0,layout);
        BlockPos.MutableBlockPos cursor=new BlockPos.MutableBlockPos();
        var starts=structures.startsForStructure(origin,s->s.terrainAdaptation()!=TerrainAdjustment.NONE);
        if(tall)starts=starts.stream().filter(start->!VillageGround.village(start,structures)).toList();
        // The full village box includes empty plazas. Protect individual pieces
        // along the sailing lane, keeping the original terrain rules elsewhere.
        record Guard(BoundingBox box,boolean road) {}
        var guards=new java.util.ArrayList<Guard>();
        if(layout!=46 && (layout>=45 || layout>=41 && !grid.window.rivers().isEmpty()))
            for(var start:structures.startsForStructure(origin,s->true))
                for(var piece:start.getPieces()) {
                    var box=piece.getBoundingBox();
                    if(box.intersects(x0-3,z0-3,x0+18,z0+18))
                        guards.add(new Guard(box,RiverOverworld.road(structures,start,piece)));
                }
        var padded=new java.util.HashSet<BoundingBox>();
        var pieces=new java.util.ArrayList<BoundingBox>();
        if(layout>=32) for(var start:starts) {
            var box=start.getBoundingBox();
            if(!start.getPieces().isEmpty() && start.getPieces().stream().allMatch(piece->{
                var q=piece.getBoundingBox();
                return q.minX()>=box.minX()+12 && q.maxX()<=box.maxX()-12
                        && q.minZ()>=box.minZ()+12 && q.maxZ()<=box.maxZ()-12;
            })) {
                padded.add(box);
                for(var piece:start.getPieces()) {
                    var q=piece.getBoundingBox();
                    if(piece instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pool
                            && pool.getElement().getProjection()==net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection.RIGID
                            && Math.abs(q.minY()-(getSeaLevel()-1))<=2
                            && q.intersects(x0-12,z0-12,x0+27,z0+27)) pieces.add(q);
                }
            }
        }
        var shapes=new Landform.Shape[256];
        boolean finish=false,shore=false;
        for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
            int a=x0+x,b=z0+z;
            int floor=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,a,b);
            if(tile!=null && tile.core(a,b)) {
                shapes[x+16*z]=integration.shape(a,b);
                integration.writeCore(chunk,tile,a,b);
                continue;
            }
            var shape=grid.column(x,z,floor,getSeaLevel()-1);
            if(integration!=null)shape=integration.merge(a,b,shape);
            if(checkRoof(shape,floor))
                shape=openRoof(shape,y->chunk.getBlockState(cursor.set(a,y,b)),chunk);
            var span=layout!=46 && layout>=41?grid.crossing(x,z):null;
            if(layout>=45 && (shape.channel() || shape.kind()==Landform.Kind.BANK)
                    || span!=null && span.offset()<span.radius() && shape.kind()==Landform.Kind.RIVER) {
                for(var guard:guards) shape=RiverOverworld.guard(shape,floor,a,b,guard.box(),guard.road());
            } else if(!starts.isEmpty() && shape.kind()!=Landform.Kind.BASE)
                for(var start:starts) {
                    var box=start.getBoundingBox();
                    if(layout>=37 && shape.kind()==Landform.Kind.SEA && start.getStructure().terrainAdaptation()==TerrainAdjustment.ENCAPSULATE) {
                        int bed=shape.floor();
                        for(var piece:start.getPieces()) {
                            var q=piece.getBoundingBox();
                            int dx=Math.max(0,Math.max(q.minX()-a,a-q.maxX()));
                            int dz=Math.max(0,Math.max(q.minZ()-b,b-q.maxZ()));
                            bed=Math.max(bed,q.maxY()+5-2*Math.max(dx,dz));
                        }
                        if(bed>shape.floor()) shape=new Landform.Shape(shape.kind(),Math.min(floor,bed),shape.water());
                        continue;
                    }
                    var safe=protect(shape,floor,a,b,box);
                    if(layout>=34 && padded.contains(box) && safe!=shape) {
                        double distance=12;
                        for(var piece:start.getPieces()) {
                            var q=piece.getBoundingBox();
                            int dx=Math.max(0,Math.max(q.minX()-a,a-q.maxX()));
                            int dz=Math.max(0,Math.max(q.minZ()-b,b-q.maxZ()));
                            distance=Math.min(distance,Math.sqrt(dx*dx+dz*dz));
                        }
                        shape=TerrainIntegrity.apron(shape,safe,floor,getSeaLevel()-1,distance);
                    } else shape=padded.contains(box)?TerrainIntegrity.blend(shape,safe,floor,getSeaLevel()-1,a,b,box):safe;
                }
            shapes[x+16*z]=shape;
            if(shape.kind()==Landform.Kind.BASE) continue;
            finish|=shape.channel() || shape.kind()==Landform.Kind.BANK;
            shore|=shape.kind()==Landform.Kind.SHORE;
            int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,a,b);
            shapeColumn(shape,floor,top,chunk,(y,block)->{
                cursor.set(a,y,b);
                if(chunk.getBlockState(cursor)!=block) chunk.setBlockState(cursor,block,false);
            });
        }
        if(layout>=36 && layout!=46 && finish) for(int i=0;i<256;i++) {
            int a=x0+(i&15),b=z0+(i>>4);
            TerrainIntegrity.rootBar(shapes[i],getSeaLevel()-1,y->chunk.getBlockState(cursor.set(a,y,b)),
                    (y,block)->chunk.setBlockState(cursor.set(a,y,b),block,false));
        }
        if(tall)VillageGround.grade(chunk,VillageGround.sites(origin,structures),shapes);
        if(!pieces.isEmpty()) TerrainIntegrity.support(chunk,pieces,shapes,getSeaLevel()-1);
        if(tile!=null && getBiomeSource() instanceof TropicalShelf shelf && shelf.inland.isPresent())
            integration.biomes(chunk,tile,shelf,registry,shapes);
        boolean compact=tall && layout==46 && SurfacePass.begin();
        try {
            super.buildSurface(chunk,context,state,structures,biomes,registry,blender);
        } finally {
            if(compact)SurfacePass.end();
        }
        if(tall){
            for(int i=0;i<256;i++){
                var s=shapes[i];
                if(s.wet() || s.floor()<260)continue;
                int x=x0+(i&15),z=z0+(i>>4);
                var cap=TallRelief.cap(x,s.floor(),z);
                if(cap!=null)chunk.setBlockState(cursor.set(x,s.floor(),z),cap,false);
            }
            DeepStrata.generate(chunk,worldSeed);
        }
        if(layout>=2) Belts.apply(chunk,shapes,grid,x0,z0,layout>=11);
        if(layout>=12) Geology.apply(chunk,shapes,grid,x0,z0);
        if(getBiomeSource() instanceof TropicalShelf shelf) shelf.sand(chunk,shapes,x0,z0,getSeaLevel()-1);
        if((finish || shore) && layout>=4) Erosion.surface(chunk,shapes,x0,z0);
        if(finish && layout!=46) Channels.finish(chunk,grid,shapes,x0,z0,getSeaLevel()-1);
        if(grid.valley!=null) grid.valley.finish(chunk,shapes,x0,z0,getSeaLevel()-1);
        if(grid.cataract!=null) grid.cataract.green(chunk,shapes,x0,z0);
        if(layout>=38 && chunk instanceof net.minecraft.world.level.chunk.ProtoChunk coastalChunk) {
            var mask=coastalChunk.getOrCreateCarvingMask(net.minecraft.world.level.levelgen.GenerationStep.Carving.AIR);
            sealSea(mask,shapes,tall);
        }
        if(layout>=34 && finish && chunk instanceof net.minecraft.world.level.chunk.ProtoChunk proto)
            TerrainIntegrity.seal(proto,shapes,getSeaLevel()-1,layout>=45);
        if(layout==46) {
            if(chunk instanceof net.minecraft.world.level.chunk.ProtoChunk proto)RiverSeal.protect(proto,tile);
            return;
        }
        if(layout>=33) SmallIslands.clean(chunk,this,state);
        else if(layout>=32) TerrainIntegrity.clean(chunk,this,state);
    }

    static void sealSea(net.minecraft.world.level.chunk.CarvingMask mask,Landform.Shape[] shapes,boolean tall){
        for(int i=0;i<256;i++){
            var sea=shapes[i];
            // The vanilla aquifer assumes lava below its fixed datum.
            // A trench is already open water, including below that datum.
            if(sea.kind()!=Landform.Kind.SEA || (sea.form()!=Erosion.Form.SHELF
                    && !(tall && sea.floor()<0)))continue;
            for(int y=sea.floor()-2;y<=sea.water();y++)mask.set(i&15,y,i>>4);
        }
    }
}
