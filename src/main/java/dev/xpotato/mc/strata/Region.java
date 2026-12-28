package dev.xpotato.mc.strata;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.levelgen.DensityFunction;
import static dev.xpotato.mc.strata.Landform.*;

record Region(Holder<Biome> woods,Holder<Biome> marsh,Holder<Biome> kelp,Holder<Biome> vent) {
    static final Codec<Region> CODEC=RecordCodecBuilder.create(b->b.group(
            Biome.CODEC.fieldOf("woods").forGetter(Region::woods),
            Biome.CODEC.fieldOf("marsh").forGetter(Region::marsh),
            Biome.CODEC.fieldOf("kelp").forGetter(Region::kelp),
            Biome.CODEC.fieldOf("vent").forGetter(Region::vent)).apply(b,Region::new));
    static ResourceKey<Biome> key(String id) {
        return ResourceKey.create(Registries.BIOME,ResourceLocation.parse("strata:"+id));
    }
    static final ResourceKey<Biome> WOODS=key("autumn_woods"), MARSH=key("salt_marsh"),
            DELTA=key("river_delta"), VENT=key("vent_field"), KELP=key("kelp_forest");
    Stream<Holder<Biome>> all() { return Stream.of(woods,marsh,kelp,vent); }

    Holder<Biome> choose(Holder<Biome> base,int x,int y,int z,Climate.Sampler sampler) {
        if(y>36 || y< -12) return null;
        var ctx=new DensityFunction.SinglePointContext(x*4,64,z*4);
        if(y<=5) {
            if(!base.is(Biomes.DEEP_OCEAN) && !base.is(Biomes.DEEP_COLD_OCEAN)
                    && !base.is(Biomes.DEEP_LUKEWARM_OCEAN)) return null;
            var pt=Point.sample(sampler,x*4,z*4);
            return pt.coast()<-.56 && oceanRidge(pt)>.38?vent:null;
        }
        if(y<10 || base.is(Biomes.WARM_OCEAN)) return null;
        if(base.is(Biomes.COLD_OCEAN) && y<=16) {
            double c=sampler.continentalness().compute(ctx);
            return c<-.225 && c>-.36?kelp:null;
        }
        boolean forest=base.is(Biomes.FOREST) || base.is(Biomes.BIRCH_FOREST);
        if(!forest && !(y>=14 && y<=16 && (base.is(Biomes.BEACH) || base.is(Biomes.PLAINS)
                || base.is(Biomes.RIVER) || base.is(Biomes.SWAMP) || base.is(Biomes.OCEAN)))) return null;
        var p=network(Point.sample(sampler,x*4,z*4));
        if(shape(p,62,62,true).channel()) return null;
        if(y>=14 && y<=16 && p.coast()<-.105 && p.coast()>-.23 && p.erosion()>.28) return marsh;
        return forest && y>=15 && p.coast()>.04 && p.erosion()<.25?woods:null;
    }

    // Layout 7. Cut the submerged ends of valleys and preserve the river routing surface.
    static Shape inlet(Point p,Shape s,int sea) {
        if(p.coast()<-.49 || p.coast()>=-.085) return s;
        // An independent contour keeps the flooded fingers away from the routed river axis.
        if((s.kind()==Kind.BASE || s.kind()==Kind.SHORE || s.kind()==Kind.SEA)
                && s.form()!=Erosion.Form.FLAT && p.coast()>-.36 && p.erosion()<.25) {
            double distance=Math.abs(Math.abs(p.valley())-.49);
            double fork=.145*ramp(-.26,-.11,p.coast());
            double sides=Math.max(ramp(.067,.015,distance),ramp(.048,.012,Math.abs(distance-fork)));
            double glacier=ramp(.22,.54,-p.erosion());
            double reach=ramp(-.36,-.265,p.coast())*ramp(-.085,-.155,p.coast());
            double blend=reach*((1-glacier)*sides+glacier*ramp(.072,.043,distance));
            int target=sea-8-(int)Math.round(21*glacier);
            int bed=s.floor()-(int)Math.round(Math.max(0,s.floor()-target)*blend);
            if(bed<s.floor()) {
                if(bed<sea) return new Shape(Kind.SEA,bed,sea,Erosion.Form.SHELF);
                return new Shape(Kind.SHORE,bed,bed,Erosion.Form.CLIFF);
            }
        }
        if(s.kind()!=Kind.SEA || p.coast()>=-.22) return s;
        double offshore=-p.coast(), weight=ramp(.22,.26,offshore)*ramp(.49,.39,offshore);
        double ice=ramp(.24,.58,-p.erosion());
        double arm=Math.abs(p.valley());
        double fork=Math.abs(arm-.16*ramp(.42,.22,offshore));
        double ria=Math.max(ramp(.08,.01,arm),ramp(.047,.003,fork));
        double fjord=ramp(.078,.04,arm);
        int cut=(int)Math.round(weight*((1-ice)*ria*10+ice*fjord*29));
        return cut==0?s:new Shape(Kind.SEA,Math.max(-48,s.floor()-cut),sea,s.form());
    }
}
