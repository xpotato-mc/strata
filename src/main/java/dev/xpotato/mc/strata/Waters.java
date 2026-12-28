package dev.xpotato.mc.strata;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.level.LevelEvent;

enum Waters {
    STREAM("stream_waters",true), LAKE("still_waters",true),
    COLD("cold_waters",false), DEEP("abyssal_waters",false);

    final TagKey<Biome> tag;
    final boolean fresh;
    private List<SpawnerData> spawners=List.of();
    Waters(String id,boolean fresh) {
        tag=TagKey.create(Registries.BIOME,ResourceLocation.parse("strata:"+id));
        this.fresh=fresh;
    }
    boolean enabled() { return fresh?RiverNavigation.freshwater():RiverNavigation.marineLife(); }
    List<SpawnerData> candidates() { return spawners; }
    static void prepare() {
        for(var water:values()) {
            var list=new ArrayList<SpawnerData>();
            for(var k:MarineLife.Species.values()) if(k.waters==water)
                list.add(new SpawnerData(k.type.get(),k.weight,k.min,k.max));
            water.spawners=List.copyOf(list);
        }
    }

    // Resolve only on spawn attempts. No per-tick scan and no reads in other columns.
    static void spawns(LevelEvent.PotentialSpawns e) {
        if(e.getMobCategory()!=MobCategory.WATER_AMBIENT || !(e.getLevel() instanceof ServerLevel w)) return;
        var p=e.getPos();
        var water=resolve(w,p);
        if(water!=null && water.enabled()) for(var entry:water.spawners) e.addSpawnerData(entry);
    }

    static Waters resolve(ServerLevel w,BlockPos p) {
        if(!w.hasChunkAt(p) || !w.getBlockState(p).is(Blocks.WATER)) return null;
        int sea=w.getSeaLevel(),depth=sea-p.getY();

        if(w.getChunkSource().getGenerator() instanceof Continents gen && depth>=-40 && depth<=9) {
            var sampler=w.getChunkSource().randomState().sampler();
            var pt=Landform.single(sampler,p.getX(),p.getZ());
            var shape=Landform.shape(gen.layout>=2?Landform.network(pt):pt,sea-1,sea-1,gen.layout>=2);
            var channel=channel(shape,p.getY());
            if(channel!=null) return channel;
        }
        return tagged(w.getBiome(p),depth);
    }
    static Waters tagged(net.minecraft.core.Holder<Biome> biome,int depth) {
        if(biome.is(STREAM.tag)) return STREAM;
        if(biome.is(LAKE.tag)) return LAKE;
        if(depth>=32 && biome.is(DEEP.tag)) return DEEP;
        if(depth>=2 && depth<=24 && biome.is(COLD.tag)) return COLD;
        return null;
    }
    static Waters channel(Landform.Shape s,int y) {
        if(!s.channel() || y<=s.floor() || y>s.water()) return null;
        return s.kind()==Landform.Kind.LAKE?LAKE:STREAM;
    }
    static boolean bed(MarineLife.Species kind,BlockState state) {
        if(kind==MarineLife.Species.STREAM_CRAB)
            return state.is(Blocks.GRAVEL) || state.is(Blocks.STONE) || state.is(Blocks.ANDESITE)
                    || state.is(Strata.BED.get()) && state.getValue(Riverbed.NATURAL);
        return state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL) || state.is(Blocks.STONE)
                || state.is(Blocks.CLAY) || state.is(Blocks.DEEPSLATE) || state.is(Blocks.TUFF);
    }
    boolean accepts(MarineLife.Species k,ServerLevel w,BlockPos p) {
        return k.waters==this && resolve(w,p)==this && column(k,w,p,w.getSeaLevel());
    }
    boolean column(MarineLife.Species k,ServerLevel w,BlockPos p,int sea) {
        if(!w.getBlockState(p).is(Blocks.WATER)) return false;
        var below=w.getBlockState(p.below());
        if(k.bottom?!bed(k,below):!below.is(Blocks.WATER)) return false;
        if(!fresh) {
            if(w.getHeight(Heightmap.Types.OCEAN_FLOOR,p.getX(),p.getZ())>p.getY()) return false;
            return k.bottom || w.getBlockState(p.above()).is(Blocks.WATER);
        }
        // Use the local surface for lakes and stepped rivers above sea level.
        var cursor=p.mutable();
        for(int n=1;n<=9;n++) {
            cursor.move(net.minecraft.core.Direction.UP);
            var s=w.getBlockState(cursor);
            if(s.is(Blocks.WATER)) continue;
            return (s.isAir() || s.is(Blocks.ICE) || s.is(Blocks.LILY_PAD))
                    && (k.bottom || n>=2 || this==STREAM) && p.getY()+n>=sea-1;
        }
        return false;
    }
}
