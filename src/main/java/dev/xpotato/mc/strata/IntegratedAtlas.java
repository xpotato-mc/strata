package dev.xpotato.mc.strata;

import net.minecraft.core.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import java.util.*;

final class IntegratedAtlas {
    record Tile(RegionalAtlas.Window w,AtlasBlocks blocks,WaterFootprint footprint) {
        boolean core(int x,int z){return footprint.nativeWeight(x,z)==0;}
    }
    final RiverReservation reservation;
    final RandomState owner;
    private final int sea;
    private final long seed;
    private final RegionalAtlas atlas;
    private final BiomeSource biomes;
    private final TallRelief relief;
    IntegratedAtlas(RandomState state,int sea,long seed) {
        this(state,sea,seed,null);
    }
    IntegratedAtlas(RandomState state,int sea,long seed,BiomeSource biomes) {
        this(state,sea,seed,biomes,false);
    }
    IntegratedAtlas(RandomState state,int sea,long seed,BiomeSource biomes,boolean tall) {
        relief=tall?new TallRelief(seed,sea,state.sampler()):null;
        this.biomes=biomes;
        this.sea=sea;
        this.seed=seed;
        owner=state;
        atlas=new RegionalAtlas(AtlasClimate.cached(state.sampler(),sea,relief),sea,true,true,true,true);
        reservation=new RiverReservation((x,z)->tile(x,z).w.column(x,z));
    }
    private final Map<Long,Tile> cache=new LinkedHashMap<>(16,.75f,true) {
        protected boolean removeEldestEntry(Map.Entry<Long,Tile> e){return size()>8;}
    };
    // Hits bypass a concurrent cold regional survey. Weak keys in the
    // per-thread shortcut must not extend the lifetime of an evicted tile.
    private record Hit(long key,java.lang.ref.WeakReference<Tile> ref) {}
    private final ThreadLocal<Hit> recent=new ThreadLocal<>();
    // One key convention for repeated queries, prefetch checks and the LRU.
    private static long tileKey(int x,int z) {
        return ChunkPos.asLong(Math.floorDiv(x+512,1024),Math.floorDiv(z+512,1024));
    }
    Tile tile(int x,int z) {
        long key=tileKey(x,z);
        var hit=recent.get();
        if(hit!=null && hit.key==key){
            var t=hit.ref.get();
            if(t!=null)return t;
        }
        var result=load(x,z);
        recent.set(new Hit(key,new java.lang.ref.WeakReference<>(result)));
        return result;
    }
    // Only real surface generation can signal an approach. Structure
    // searches and height probes must never recursively schedule a survey.
    private final Object survey=new Object();
    private final java.util.concurrent.atomic.AtomicBoolean warming=new java.util.concurrent.atomic.AtomicBoolean();
    private static final boolean LOOKAHEAD=!Boolean.getBoolean("strata.noLookahead")
            && Runtime.getRuntime().availableProcessors()>=4;
    boolean cached(int x,int z){
        synchronized(cache){return cache.containsKey(tileKey(x,z));}
    }
    void approach(int x,int z){
        if(!LOOKAHEAD || warming.get())return;
        int dx=Math.floorMod(x+512,1024)/16,dz=Math.floorMod(z+512,1024)/16;
        if(dx>=10 && dx<=13)x-=1024;
        else if(dx>=50 && dx<=53)x+=1024;
        else if(dz>=10 && dz<=13)z-=1024;
        else if(dz>=50 && dz<=53)z+=1024;
        else return;
        int a=x,b=z;
        if(cached(a,b))return;
        if(!warming.compareAndSet(false,true))return;
        Thread.ofPlatform().name("Strata approaching watershed").daemon().priority(Thread.MIN_PRIORITY).start(()->{
            try {load(a,b);}
            catch(RuntimeException ex){
                // Discard failed speculation. Demand generation will retry
                // synchronously and surface any persistent error.
                System.getLogger("Strata").log(System.Logger.Level.WARNING,"Watershed prefetch failed",ex);
            }
            finally {warming.set(false);}
        });
    }
    private Tile load(int x,int z) {
        int cx=Math.floorDiv(x+512,1024)*1024,cz=Math.floorDiv(z+512,1024)*1024;
        long key=tileKey(x,z);
        // Permit active tiles to be used during a cold survey. Publish a
        // fully constructed tile once, with the original eight-entry bound.
        synchronized(cache){var hit=cache.get(key);if(hit!=null)return hit;}
        synchronized(survey){
            synchronized(cache){var hit=cache.get(key);if(hit!=null)return hit;}
            var t=atlas.window(new RegionalAtlas.Box(cx,cz,WaterFootprint.RADIUS));
            t.terrain().estuaries();
            t.terrain().headwaters((a,y,b)->biomes==null?SpringBowls.Style.MEADOW:
                    SpringBowls.climate(biomes.getNoiseBiome(a>>2,y>>2,b>>2,owner.sampler())
                            .unwrapKey().map(k->k.location().getPath()).orElse("plains")));
            new RiverSection(t.terrain(),relief!=null);
            t.terrain().axis.clear();
            var blocks=new AtlasBlocks(t.terrain(),seed);
            var tile=new Tile(t,blocks,new WaterFootprint(t,blocks,relief!=null));
            synchronized(cache){cache.put(key,tile);}
            return tile;
        }
    }
    Landform.Shape merge(int x,int z,Landform.Shape original) {
        var t=tile(x,z);
        double weight=t.footprint.nativeWeight(x,z);
        if(weight==1)return relief==null?original:relief.apply(x,z,original,weight,original.floor());
        var planned=shape(x,z);
        if(weight==0)return planned;
        double floor=planned.floor()+(original.floor()-planned.floor())*weight;
        int bed=(int)Math.round(floor);
        var blended=bed<sea?new Landform.Shape(Landform.Kind.SEA,bed,sea,original.form())
                :new Landform.Shape(original.kind()==Landform.Kind.SHORE?Landform.Kind.SHORE:Landform.Kind.RIDGE,
                        bed,bed,original.form());
        return relief==null?blended:relief.apply(x,z,blended,weight,floor);
    }
    Landform.Shape shape(int x,int z) {
        var t=tile(x,z);
        var c=t.w.column(x,z);
        var k=c.river()?Landform.Kind.RIVER:c.bed()==c.top()?Landform.Kind.BASE:waterKind(t,x,z);
        return new Landform.Shape(k,c.bed(),c.top());
    }
    private Landform.Kind waterKind(Tile t,int x,int z) {
        var b=t.w.body(x,z);
        return b!=null && b.kind()==LakeDistricts.Kind.OCEAN?Landform.Kind.SEA:Landform.Kind.LAKE;
    }
    private int join(int bed,int low,java.util.function.IntFunction<net.minecraft.world.level.block.state.BlockState> read) {
        // The extended underground belongs to the deep generator.
        if(relief!=null)low=Math.max(low,-96);
        int y=Math.max(low+5,bed-11);
        while(y>low+5 && !read.apply(y-1).blocksMotion()) y--;
        return y;
    }
    NoiseColumn column(int x,int z,LevelHeightAccessor bounds,NoiseColumn base) {
        var t=tile(x,z);
        int low=bounds.getMinBuildHeight(),bed=t.w.column(x,z).bed();
        var blocks=t.blocks.column(x,z,bounds);
        int start=join(bed,low,base::getBlock);
        for(int y=low;y<start;y++)blocks[y-low]=base.getBlock(y);
        return new NoiseColumn(low,blocks);
    }
    void writeCore(ChunkAccess chunk,Tile t,int x,int z) {
        var p=new BlockPos.MutableBlockPos();
        int low=chunk.getMinBuildHeight();
        var c=t.w.column(x,z);
        int start=join(c.bed(),low,y->chunk.getBlockState(p.set(x,y,z)));
        var blocks=relief==null?t.blocks.column(x,z,chunk):t.blocks.slice(x,z,chunk,c,start);
        // Let the biome surface rules process the generic lab cap.
        // Keep sediment, gorge faces and channel beds intact.
        if(!c.river() && c.top()==c.bed()) {
            var biome=chunk.getNoiseBiome(x>>2,c.bed()>>2,z>>2);
            boolean sand=biome.is(Biomes.DESERT);
            boolean highDesert=sand && blocks[c.bed()-low].is(Blocks.STONE)
                    && !t.w.terrain().protectedBed(new OutletSurvey.Pos(x,z));
            if(highDesert || blocks[c.bed()-low].is(Blocks.GRASS_BLOCK))for(int depth=0;depth<4;depth++) {
                int k=c.bed()-low-depth;
                if(depth>0 && !blocks[k].is(Blocks.DIRT) && !(highDesert && blocks[k].is(Blocks.STONE)))break;
                blocks[k]=(sand?(depth<3?Blocks.SAND:Blocks.SANDSTONE):Blocks.STONE).defaultBlockState();
            }
        }
        var bowls=t.w.terrain().oases;
        var pos=new OutletSurvey.Pos(x,z);
        var style=c.river()?bowls.basins.get(pos):bowls.rims.get(pos);
        if(style!=null && (c.river() || c.bed()==c.top())) {
            boolean patch=RiverNoise.sample(x,z,3,3923)>.06;
            var material=switch(style) {
                case SNOW -> c.river()?Blocks.ANDESITE:patch?Blocks.SNOW_BLOCK:Blocks.STONE;
                case ROCK -> patch?Blocks.STONE:Blocks.ANDESITE;
                case MESA -> c.river()?Blocks.RED_SANDSTONE:patch?Blocks.TERRACOTTA:Blocks.ORANGE_TERRACOTTA;
                case WOODS -> c.river()?Blocks.CLAY:patch?Blocks.MOSS_BLOCK:Blocks.COARSE_DIRT;
                case JUNGLE -> c.river()?Blocks.MOSSY_COBBLESTONE:patch?Blocks.MOSS_BLOCK:Blocks.MUD;
                case MEADOW -> c.river()?Blocks.CLAY:patch?Blocks.GRASS_BLOCK:Blocks.ROOTED_DIRT;
                case FEN -> patch?Blocks.MUD:Blocks.CLAY;
                case OASIS -> Blocks.SAND;
            };
            blocks[c.bed()-low]=material.defaultBlockState();
        } else if(c.river() && bowls.tidalSand.contains(pos)) {
            blocks[c.bed()-low]=Blocks.SAND.defaultBlockState();
        } else if(bowls.sand.contains(pos)) {
            blocks[c.bed()-low]=Blocks.SAND.defaultBlockState();
            blocks[c.bed()-low-1]=Blocks.SANDSTONE.defaultBlockState();
        } else if(bowls.green.contains(pos)) {
            blocks[c.bed()-low]=Blocks.GRASS_BLOCK.defaultBlockState();
            blocks[c.bed()-low-1]=Blocks.DIRT.defaultBlockState();
            if(RiverNoise.sample(x,z,2,3682)>.32)
                blocks[c.bed()-low+1]=Blocks.SHORT_GRASS.defaultBlockState();
        }

        int top=Math.max(chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x&15,z&15),
                t.blocks.height(x,z,Heightmap.Types.WORLD_SURFACE_WG)-1);
        if(bowls.green.contains(pos))top=Math.max(top,c.bed()+1);
        for(int y=start;y<=top;y++) {
            var b=blocks[y-low];
            if(chunk.getBlockState(p.set(x,y,z))!=b)chunk.setBlockState(p,b,false);
        }
        if(c.river() || c.top()>c.bed()) {
            var mask=((ProtoChunk)chunk).getOrCreateCarvingMask(GenerationStep.Carving.AIR);
            int bottom=relief==null?c.bed()-5:Math.max(-96,c.bed()-5);
            for(int y=bottom;y<=c.top();y++)mask.set(x&15,y,z&15);
        }
    }
    void biomes(ChunkAccess chunk,Tile t,TropicalShelf shelf,Registry<Biome> registry,Landform.Shape[] shapes) {
        var inland=shelf.inland.orElseThrow();
        var river=registry.getHolderOrThrow(Biomes.RIVER);
        var frozen=registry.getHolderOrThrow(Biomes.FROZEN_RIVER);
        var ocean=registry.getHolderOrThrow(Biomes.OCEAN);
        var deep=registry.getHolderOrThrow(Biomes.DEEP_OCEAN);

        record Patch(int bottom,int top,Holder<Biome> biome) {}
        var patches=new Patch[16];
        for(int i=0;i<16;i++) {
            int x=chunk.getPos().getMinBlockX()+4*(i&3),z=chunk.getPos().getMinBlockZ()+4*(i>>2);
            // A biome cell spans 4x4 columns. A narrow channel may pass
            // through it without ever touching the north-west corner.
            int index=(x&15)+16*(z&15),best=-1,distance=100,count=0;
            for(int v=0;v<4;v++)for(int u=0;u<4;u++) {
                var test=shapes[index+u+16*v];
                if(test.kind()!=Landform.Kind.RIVER || !test.wet())continue;
                count++;
                int r=(2*u-3)*(2*u-3)+(2*v-3)*(2*v-3);
                if(r<distance){distance=r;best=u+16*v;}
            }
            if(count>=4 || distance==2) {
                x+=best&15;z+=best>>4;index+=best;
            }
            var shape=shapes[index];
            var c=new AtlasTerrain.Column(shape.floor(),shape.water(),shape.kind()==Landform.Kind.RIVER);
            var original=chunk.getNoiseBiome(x>>2,c.top()>>2,z>>2);
            Holder<Biome> target=null;
            if(c.river()) {
                var cell=t.w.terrain().cell(new OutletSurvey.Pos(x,z));
                target=original.value().getBaseTemperature()<.15f?frozen:
                        c.top()==sea?inland.delta():
                        cell!=null && cell.kind()==RiverScale.Kind.STREAM?inland.stream():river;
            } else if(c.top()>c.bed()) {
                if(shape.kind()==Landform.Kind.LAKE)target=inland.lake();
                else if(!original.is(net.minecraft.tags.BiomeTags.IS_OCEAN))target=c.bed()<sea-24?deep:ocean;
            } else if(TropicalShelf.aquatic(original) || original.equals(shelf.lagoon) || original.equals(shelf.reef))
                target=shelf.bank(x>>2,z>>2,owner.sampler());
            if(target!=null)patches[i]=new Patch(c.bed()-4,relief==null?chunk.getMaxBuildHeight():c.top()+16,target);
        }
        net.minecraft.world.level.biome.BiomeResolver resolver=(x,y,z,s)->{
            var patch=patches[(x&3)+4*(z&3)];
            return patch!=null && y*4>=patch.bottom && y*4<=patch.top?patch.biome:chunk.getNoiseBiome(x,y,z);
        };
        if(relief==null) {
            chunk.fillBiomesFromNoise(resolver,owner.sampler());
            return;
        }
        // Do not materialize the shared upper and lower bands for a surface correction.
        int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
        for(var patch:patches)if(patch!=null) {
            min=Math.min(min,patch.bottom);
            max=Math.max(max,patch.top);
        }
        if(min>max)return;
        var pos=chunk.getPos();
        for(int i=Math.max(0,chunk.getSectionIndex(min));i<=Math.min(chunk.getSectionsCount()-1,chunk.getSectionIndex(max));i++)
            chunk.getSection(i).fillBiomesFromNoise(resolver,owner.sampler(),pos.x*4,chunk.getSectionYFromSectionIndex(i)*4,pos.z*4);
    }
}
