package dev.xpotato.mc.strata;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Preserve the nested biome source, including its underground biome choices. */
final class TropicalShelf extends BiomeSource {
    record Inland(Holder<Biome> stream,Holder<Biome> lake,Holder<Biome> delta) {
        static final com.mojang.serialization.Codec<Inland> CODEC=RecordCodecBuilder.create(b->b.group(
                Biome.CODEC.fieldOf("stream").forGetter(Inland::stream),
                Biome.CODEC.fieldOf("lake").forGetter(Inland::lake),
                Biome.CODEC.fieldOf("delta").forGetter(Inland::delta)
        ).apply(b,Inland::new));
    }
    private static final MapCodec<TropicalShelf> FORMAT=RecordCodecBuilder.mapCodec(b->b.group(
            BiomeSource.CODEC.fieldOf("base").forGetter(s->s.base),
            Biome.CODEC.fieldOf("lagoon").forGetter(s->s.lagoon),
            Biome.CODEC.fieldOf("reef").forGetter(s->s.reef),
            Inland.CODEC.optionalFieldOf("inland").forGetter(s->s.inland),
            Region.CODEC.optionalFieldOf("regions").forGetter(s->s.regions),
            CaveRegions.CODEC.optionalFieldOf("caves").forGetter(s->s.caves)
    ).apply(b,TropicalShelf::new));
    static void register(IEventBus bus) {
        var types=DeferredRegister.create(Registries.BIOME_SOURCE,"strata");
        types.register("tropical_shelf",()->FORMAT);
        types.register(bus);
    }
    final BiomeSource base;
    final Holder<Biome> lagoon,reef;
    final Optional<Region> regions;
    final Optional<CaveRegions> caves;
    final Optional<Inland> inland;
    private TropicalShelf(BiomeSource base,Holder<Biome> lagoon,Holder<Biome> reef,Optional<Inland> inland,Optional<Region> regions,Optional<CaveRegions> caves) {
        this(base,lagoon,reef,inland,regions,caves,false,false,0);
    }
    private final boolean relief,cataracts;
    private final int layout;
    private boolean tall;
    TropicalShelf forLayout(int layout) {return forLayout(layout,false);}
    TropicalShelf forLayout(int layout,boolean tall) {
        var result=new TropicalShelf(base,lagoon,reef,inland,regions,layout>=24?caves:Optional.empty(),layout>=16,layout>=17,layout);
        result.tall=tall;
        return result;
    }
    private TropicalShelf(BiomeSource base,Holder<Biome> lagoon,Holder<Biome> reef,Optional<Inland> inland,Optional<Region> regions,Optional<CaveRegions> caves,boolean relief,boolean falls,int layout) {
        this.layout=layout;
        this.caves=caves;
        this.cataracts=falls;
        this.relief=relief;
        this.regions=regions;
        this.inland=inland;
        this.base=base;
        this.lagoon=lagoon;
        this.reef=reef;
    }
    @Override protected MapCodec<? extends BiomeSource> codec() { return FORMAT; }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.concat(Stream.concat(base.possibleBiomes().stream(),Stream.of(lagoon,reef)),
                Stream.concat(inland.stream().flatMap(i->Stream.of(i.lake,i.stream,i.delta)),
                        Stream.concat(regions.stream().flatMap(Region::all),caves.stream().flatMap(CaveRegions::all))));
    }
    // A buried vanilla river must not survive in the vertical biome palette.
    // Reuse the nearest terrestrial climate instead of turning every former
    // channel into plains. Query the nested source to avoid recursion.
    private record Bank(int x,int z,Holder<Biome> biome) {}
    private static final class Banks {
        java.lang.ref.WeakReference<Climate.Sampler> owner=new java.lang.ref.WeakReference<>(null);
        final Bank[] cache=new Bank[16];
    }
    private final ThreadLocal<Banks> banks=ThreadLocal.withInitial(Banks::new);
    private static boolean riverBiome(Holder<Biome> b) {
        return b.is(Biomes.RIVER) || b.is(Biomes.FROZEN_RIVER) || b.is(net.minecraft.tags.BiomeTags.IS_RIVER);
    }
    static boolean aquatic(Holder<Biome> b) {
        return riverBiome(b) || b.is(net.minecraft.tags.BiomeTags.IS_OCEAN)
                || b.is(Region.DELTA) || b.is(Region.KELP) || b.is(Region.VENT);
    }
    Holder<Biome> bank(int x,int z,Climate.Sampler sampler) {
        var b=banks.get();
        if(b.owner.get()!=sampler) {
            b.owner=new java.lang.ref.WeakReference<>(sampler);
            java.util.Arrays.fill(b.cache,null);
        }
        int slot=(x&3)+4*(z&3);
        var previous=b.cache[slot];
        if(previous!=null && previous.x==x && previous.z==z)return previous.biome;
        Holder<Biome> chosen=null;
        search: for(int r=1;r<=64;r*=2)for(int i=0;i<8;i++) {
            int dx=switch(i){case 0,4,5->r;case 1,6,7->-r;default->0;};
            int dz=switch(i){case 2,4,6->r;case 3,5,7->-r;default->0;};
            var other=base.getNoiseBiome(x+dx,16,z+dz,sampler);
            if(aquatic(other) || other.is(Biomes.LUSH_CAVES) || other.is(Biomes.DRIPSTONE_CAVES)
                    || other.is(Biomes.DEEP_DARK))continue;
            chosen=other;
            break search;
        }
        if(chosen==null)chosen=base.possibleBiomes().stream().filter(v->v.is(Biomes.PLAINS)).findFirst().orElseThrow();
        b.cache[slot]=new Bank(x,z,chosen);
        return chosen;
    }
  // Quart coordinates. Keep two extra samples on either side for boundary blending.
  private static class Cache {
   java.lang.ref.WeakReference<Climate.Sampler> ref=new java.lang.ref.WeakReference<>(null);
   final int[] xs=new int[1024], zs=new int[1024], ys=new int[1024];
   @SuppressWarnings("unchecked") final Holder<Biome>[] values=(Holder<Biome>[])new Holder<?>[1024];
  }
  private final ThreadLocal<Cache> local=ThreadLocal.withInitial(Cache::new);
  @Override public Holder<Biome> getNoiseBiome(int x,int y,int z,Climate.Sampler sampler){
   if(!tall)return sampleHeight(x,y,z,sampler);
   y=Math.clamp(y,-26,81);
   var c=local.get();
   if(c.ref.get()!=sampler){
    java.util.Arrays.fill(c.values,null);
    c.ref=new java.lang.ref.WeakReference<>(sampler);
   }
   int slot=(x&7)+8*(z&7)+64*(y&15);
   if(c.values[slot]==null||c.xs[slot]!=x||c.ys[slot]!=y||c.zs[slot]!=z){
    var value=sampleHeight(x,y,z,sampler);
    c.ys[slot]=y;
    c.xs[slot]=x;c.zs[slot]=z;c.values[slot]=value;
   }
   return c.values[slot];
  }

    private Holder<Biome> sampleHeight(int x,int y,int z,Climate.Sampler sampler) {
        var original=base.getNoiseBiome(x,y,z,sampler);
        if(layout==46 && riverBiome(original))
            original=bank(x,z,sampler);
        if(caves.isPresent() && y>=-12 && y<=8) {
            var cave=caves.get().choose(original,x,y,z,sampler);
            if(cave!=null) return cave;
        }
        if(regions.isPresent()) {
            if(layout!=46 && cataracts && y>=14 && y<=43 && regions.get().gorge().isPresent()
                    && !original.is(Biomes.LUSH_CAVES) && !original.is(Biomes.DRIPSTONE_CAVES) && !original.is(Biomes.DEEP_DARK)) {
                var site=Cataract.at(sampler,x*4,z*4);
                if(site!=null && site.spray(x*4,y*4,z*4)) return regions.get().gorge().get();
            }
            var override=regions.get().choose(original,x,y,z,sampler);
            if(override!=null) return override;
        }
        if(y<10) return original;
        if(!original.is(Biomes.WARM_OCEAN)) {
            if(layout==46 || inland.isEmpty() || y<13 || y>26 || original.value().getBaseTemperature()<.15f
                    || original.is(Biomes.LUSH_CAVES) || original.is(Biomes.DRIPSTONE_CAVES) || original.is(Biomes.DEEP_DARK))
                return original;
            var ctx=new DensityFunction.SinglePointContext(x*4,64,z*4);
            double valley=sampler.weirdness().compute(ctx);
            if(Math.abs(valley)>.30) return original;
            var raw=new Landform.Point(sampler.continentalness().compute(ctx),
                    sampler.erosion().compute(ctx),valley);
            var pt=layout>=36?Watershed.route(raw,x*4,z*4):layout>=35?Landform.distributary(raw,x*4,z*4):Landform.network(raw);
            var shape=Landform.shape(pt,62,62,true,relief);
            if(!shape.channel() || y*4<shape.floor()-4 || y*4>shape.water()+4) return original;
            var i=inland.get();
            if(shape.kind()==Landform.Kind.LAKE) return i.lake;
            if(pt.coast()<=-.10) return i.delta;
            return shape.kind()==Landform.Kind.GORGE?i.stream:original;
        }
        // Same four-block lattice and coastal coordinate as Landform.Point.
        double offshore=-sampler.continentalness().compute(new DensityFunction.SinglePointContext(x*4,64,z*4));
        if(offshore<=.22 || offshore>.30) return original;
        return offshore<.255?lagoon:reef;
    }
    void sand(ChunkAccess chunk,Landform.Shape[] shapes,int x0,int z0,int sea) {
        var pos=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++) {
            var s=shapes[i];
            if(s.kind()!=Landform.Kind.SEA || s.floor()<sea-18 || s.floor()>sea-3) continue;
            int x=x0+(i&15),z=z0+(i>>4);
            var biome=chunk.getNoiseBiome(x>>2,sea>>2,z>>2);
            if(!biome.equals(lagoon) && !biome.equals(reef)) continue;
            if(!chunk.getBlockState(pos.set(x,s.floor()+1,z)).is(Blocks.WATER)) continue;
            if(!chunk.getBlockState(pos.set(x,s.floor()-1,z)).isSolid()) continue;
            var bed=chunk.getBlockState(pos.set(x,s.floor(),z));
            if(bed.is(Blocks.SAND) || bed.is(Blocks.GRAVEL) || bed.is(Blocks.STONE))
                chunk.setBlockState(pos,Strata.CORAL_SAND.get().defaultBlockState(),false);
        }
    }
}
