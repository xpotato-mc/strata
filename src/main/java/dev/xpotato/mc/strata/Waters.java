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
    RIVER("river_waters",true), ESTUARY("estuary_waters",true),
    INSHORE("inshore_waters",false), OFFSHORE("pelagic_waters",false),
    COLD("cold_waters",false), DEEP("abyssal_waters",false);

    final TagKey<Biome> tag;
    final boolean fresh;
    private List<SpawnerData> spawners=List.of();
    private static List<List<SpawnerData>> deepBands=List.of();
    List<SpawnerData> candidates(int depth) {
        if(this!=DEEP) return spawners;
        if(depth<32 || deepBands.isEmpty()) return List.of();
        return deepBands.get(depth<48?0:depth<56?1:depth<=68?2:3);
    }
    Waters(String id,boolean fresh) {
        tag=TagKey.create(Registries.BIOME,ResourceLocation.parse("strata:"+id));
        this.fresh=fresh;
    }
    boolean enabled() { return fresh?RiverNavigation.freshwater():RiverNavigation.marineLife(); }
    List<SpawnerData> candidates() { return spawners; }
    static void prepare() {
        for(var water:values()) {
            var list=new ArrayList<SpawnerData>();
            for(var k:MarineLife.Species.values()) if(k.inhabits(water))
                list.add(new SpawnerData(k.type.get(),k.weight,k.min,k.max));
            water.spawners=List.copyOf(list);
        }
        var bands=new ArrayList<List<SpawnerData>>();
        for(int depth:new int[]{32,48,56,69}) {
            var band=new ArrayList<SpawnerData>();
            for(var k:MarineLife.Species.values()) if(k.inhabits(DEEP) && depthAllowed(k,depth))
                band.add(new SpawnerData(k.type.get(),k.weight,k.min,k.max));
            bands.add(List.copyOf(band));
        }
        deepBands=List.copyOf(bands);
    }

    // Resolve only on spawn attempts. No per-tick scan and no reads in other columns.
    static void spawns(LevelEvent.PotentialSpawns e) {
        if(e.getMobCategory()!=MobCategory.WATER_AMBIENT || !(e.getLevel() instanceof ServerLevel w)) return;
        var p=e.getPos();
        var water=resolve(w,p);
        if(water==null || !water.enabled()) return;
        int depth=w.getSeaLevel()-p.getY();
        for(var entry:water.candidates(depth)) e.addSpawnerData(entry);
    }

    static Waters resolve(ServerLevel w,BlockPos p) {
        if(!w.hasChunkAt(p) || !w.getBlockState(p).is(Blocks.WATER)) return null;
        int sea=w.getSeaLevel(),depth=sea-p.getY();

        var biome=w.getBiome(p);
        // Tidal channels are also Kind.RIVER. Keep them out of the upstream pool.
        if(biome.is(ESTUARY.tag)) return tagged(biome,depth);
        if(w.getChunkSource().getGenerator() instanceof Continents gen && depth>=-40 && depth<=9) {
            int x=p.getX(),z=p.getZ();
            int floor=w.getHeight(Heightmap.Types.OCEAN_FLOOR,x,z)-1;
            var shape=gen.waterProfile(w.getChunkSource().randomState(),x,z,floor);
            return classify(biome,depth,shape,sea);
        }
        return tagged(biome,depth);
    }
    static Waters classify(net.minecraft.core.Holder<Biome> biome,int depth,Landform.Shape shape,int sea) {
        if(biome.is(ESTUARY.tag)) return tagged(biome,depth);
        var channel=channel(shape,sea-depth);
        if(channel==STREAM && shape.kind()==Landform.Kind.RIVER
                && shape.water()<sea+8 && !biome.is(STREAM.tag)) return RIVER;
        return channel!=null?channel:tagged(biome,depth);
    }
    static Waters tagged(net.minecraft.core.Holder<Biome> biome,int depth) {
        if(biome.is(ESTUARY.tag)) return depth>=1 && depth<=9?ESTUARY:null;
        if(biome.is(RIVER.tag)) return depth<=-8?STREAM:RIVER;
        if(biome.is(STREAM.tag)) return STREAM;
        if(biome.is(LAKE.tag)) return LAKE;
        if(depth>=32 && biome.is(DEEP.tag)) return DEEP;
        if(depth>=1 && depth<=12 && biome.is(INSHORE.tag)) return INSHORE;
        if(depth>=2 && depth<=24 && biome.is(OFFSHORE.tag)) return OFFSHORE;
        if(depth>=2 && depth<=24 && biome.is(COLD.tag)) return COLD;
        return null;
    }
    static Waters channel(Landform.Shape s,int y) {
        if(!s.channel() || y<=s.floor() || y>s.water()) return null;
        return s.kind()==Landform.Kind.LAKE?LAKE:STREAM;
    }
    static boolean bed(MarineLife.Species kind,BlockState state) {
        boolean sediment=state.is(BlockTags.SAND) || state.is(Blocks.MUD) || state.is(Blocks.CLAY);
        if(kind==MarineLife.Species.RED_STINGRAY) return sediment || state.is(Strata.CORAL_SAND.get());
        if(kind==MarineLife.Species.BRACKISH_CLAM) return sediment;
        if(kind==MarineLife.Species.YELLOWFIN_GOBY || kind==MarineLife.Species.JAPANESE_EEL)
            return sediment || state.is(Blocks.GRAVEL) || state.is(Strata.BED.get()) && state.getValue(Riverbed.NATURAL);
        if(kind==MarineLife.Species.STREAM_CRAB)
            return state.is(Blocks.GRAVEL) || state.is(Blocks.STONE) || state.is(Blocks.ANDESITE)
                    || state.is(Strata.BED.get()) && state.getValue(Riverbed.NATURAL);
        return state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL) || state.is(Blocks.STONE)
                || state.is(Blocks.CLAY) || state.is(Blocks.DEEPSLATE) || state.is(Blocks.TUFF);
    }
    static boolean accepts(MarineLife.Species k,ServerLevel w,BlockPos p) {
        var habitat=resolve(w,p);
        return habitat!=null && habitat.enabled() && k.inhabits(habitat) && habitat.column(k,w,p,w.getSeaLevel());
    }
    static boolean depthAllowed(MarineLife.Species k,int depth) {
        return switch(k) {
            case LANTERNFISH -> depth>=32 && depth<=68;
            case PACIFIC_VIPERFISH -> depth>=56;
            case GRENADIER -> depth>=48;
            default -> true;
        };
    }
    boolean column(MarineLife.Species k,ServerLevel w,BlockPos p,int sea) {
        if(!depthAllowed(k,sea-p.getY())) return false;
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
                    && (k.bottom || n>=2 || this==STREAM || this==RIVER || this==ESTUARY) && p.getY()+n>=sea-1;
        }
        return false;
    }
}
