package dev.xpotato.mc.strata;

import net.minecraft.core.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import java.util.*;

final class IntegratedAtlas {
    record Tile(RegionalAtlas.Window w,AtlasBlocks blocks) {}
    final RiverReservation reservation;
    final RandomState owner;
    private final int sea;
    private final long seed;
    private final RegionalAtlas atlas;
    IntegratedAtlas(RandomState state,int sea,long seed) {
        this.sea=sea;
        this.seed=seed;
        owner=state;
        atlas=new RegionalAtlas(AtlasClimate.cached(state.sampler()),sea,true,true,true);
        reservation=new RiverReservation((x,z)->tile(x,z).w.column(x,z));
    }
    private final Map<Long,Tile> cache=new LinkedHashMap<>(16,.75f,true) {
        protected boolean removeEldestEntry(Map.Entry<Long,Tile> e){return size()>8;}
    };
    synchronized Tile tile(int x,int z) {
        int cx=Math.floorDiv(x+512,1024)*1024,cz=Math.floorDiv(z+512,1024)*1024;
        return cache.computeIfAbsent(ChunkPos.asLong(cx,cz),key->{
            var t=atlas.window(new RegionalAtlas.Box(cx,cz,512));
            t.terrain().axis.clear();
            return new Tile(t,new AtlasBlocks(t.terrain(),seed));
        });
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
    private static int join(int bed,int low,java.util.function.IntFunction<net.minecraft.world.level.block.state.BlockState> read) {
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
    void surface(ChunkAccess chunk,BiomeSource source,Registry<Biome> registry) {
        int x0=chunk.getPos().getMinBlockX(),z0=chunk.getPos().getMinBlockZ();
        var t=tile(x0,z0);
        if(source instanceof TropicalShelf shelf && shelf.inland.isPresent())
            biomes(chunk,t,shelf,registry);
        var mask=((ProtoChunk)chunk).getOrCreateCarvingMask(GenerationStep.Carving.AIR);
        int low=chunk.getMinBuildHeight();
        var p=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++) {
            int x=x0+(i&15),z=z0+(i>>4);
            var c=t.w.column(x,z);
            var blocks=t.blocks.column(x,z,chunk);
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
            int start=join(c.bed(),low,y->chunk.getBlockState(p.set(x,y,z)));
            int top=Math.max(chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x&15,z&15),
                    t.blocks.height(x,z,Heightmap.Types.WORLD_SURFACE_WG)-1);
            for(int y=start;y<=top;y++) {
                var b=blocks[y-low];
                if(chunk.getBlockState(p.set(x,y,z))!=b)chunk.setBlockState(p,b,false);
            }
            if(c.river() || c.top()>c.bed())
                for(int y=c.bed()-5;y<=c.top();y++)mask.set(x&15,y,z&15);
        }
    }
    private void biomes(ChunkAccess chunk,Tile t,TropicalShelf shelf,Registry<Biome> registry) {
        var inland=shelf.inland.orElseThrow();
        var river=registry.getHolderOrThrow(Biomes.RIVER);
        var frozen=registry.getHolderOrThrow(Biomes.FROZEN_RIVER);
        var ocean=registry.getHolderOrThrow(Biomes.OCEAN);
        var deep=registry.getHolderOrThrow(Biomes.DEEP_OCEAN);

        record Patch(int bottom,int top,Holder<Biome> biome) {}
        var patches=new Patch[16];
        for(int i=0;i<16;i++) {
            int x=chunk.getPos().getMinBlockX()+4*(i&3),z=chunk.getPos().getMinBlockZ()+4*(i>>2);
            var c=t.w.column(x,z);
            var original=chunk.getNoiseBiome(x>>2,c.top()>>2,z>>2);
            Holder<Biome> target=null;
            if(c.river()) {
                var cell=t.w.terrain().cell(new OutletSurvey.Pos(x,z));
                target=original.value().getBaseTemperature()<.15f?frozen:
                        cell!=null && cell.kind()==RiverScale.Kind.STREAM?inland.stream():
                        c.top()==sea?inland.delta():river;
            } else if(c.top()>c.bed()) {
                if(waterKind(t,x,z)==Landform.Kind.LAKE)target=inland.lake();
                else if(!original.is(net.minecraft.tags.BiomeTags.IS_OCEAN))target=c.bed()<sea-24?deep:ocean;
            } else if(TropicalShelf.aquatic(original) || original.equals(shelf.lagoon) || original.equals(shelf.reef))
                target=shelf.bank(x>>2,z>>2,owner.sampler());
            if(target!=null)patches[i]=new Patch(c.bed()-4,chunk.getMaxBuildHeight(),target);
        }
        chunk.fillBiomesFromNoise((x,y,z,s)->{
            var patch=patches[(x&3)+4*(z&3)];
            return patch!=null && y*4>=patch.bottom && y*4<=patch.top?patch.biome:chunk.getNoiseBiome(x,y,z);
        },owner.sampler());
    }
}
