package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** One pass per eligible chunk, no waiting for Atlas, no fluid changes. */
final class RiverFeature extends Feature<RiverMap> {
    static final TagKey<Biome> RIVERS=TagKey.create(Registries.BIOME,ResourceLocation.parse("strata:rivers"));
    static void register(IEventBus bus) {
        var features=DeferredRegister.create(Registries.FEATURE,"strata");
        features.register("riverbed",RiverFeature::new);
        features.register(bus);
    }
    private RiverFeature() { super(RiverMap.CODEC); }

    private static double sample(DensityFunction field,int x,int y,int z) {
        return field.compute(new DensityFunction.SinglePointContext(x,y,z));
    }
    // The vanilla valley axis follows a contour of weirdness. Lower continentalness
    // suggests a seaward direction, but cannot prove connectivity to the ocean.
    static Direction heading(double wx,double wz,double cx,double cz,int hint) {
        double tx=-wz,tz=wx;
        double norm=Math.hypot(tx,tz);
        if(!(norm>1e-8)) return null;
        tx/=norm; tz/=norm;
        double coast=-(tx*cx+tz*cz);
        double confidence=Math.max(1e-8,.15*Math.hypot(cx,cz));
        if(hint>=0) {
            double angle=hint*Math.PI/4;
            double match=tx*Math.cos(angle)+tz*Math.sin(angle);
            if(Math.abs(match)>=.85 && Math.abs(coast)<confidence) coast=match;
        }
        if(Math.abs(coast)<confidence) return null;
        if(Math.abs(tx)>=Math.abs(tz)) return tx*coast>0?Direction.EAST:Direction.WEST;
        return tz*coast>0?Direction.SOUTH:Direction.NORTH;
    }

    @Override public boolean place(FeaturePlaceContext<RiverMap> ctx) {
        var level=ctx.level();
        if(!RiverNavigation.generate() || !level.getLevel().dimension().equals(Level.OVERWORLD)) return false;
        int x0=ctx.origin().getX() & ~15,z0=ctx.origin().getZ() & ~15;
        int x=x0+8,z=z0+8,y=ctx.chunkGenerator().getSeaLevel()-1;
        var sampler=level.getLevel().getChunkSource().randomState().sampler();
        long seed=level.getSeed();
        Direction dir=null;
        var pos=new BlockPos.MutableBlockPos();
        boolean changed=false;
        for(int a=x0;a<x0+16;a++) for(int b=z0;b<z0+16;b++) {
            if(!level.getBlockState(pos.set(a,y,b)).is(Blocks.WATER)) continue;
            if(!level.getBiome(pos).is(RIVERS)) continue;
            if(dir==null) {
                dir=checkedHeading(sampler,ctx.config(),seed,x,y,z);
                if(dir==null) return false;
            }
            changed|=mark(level,pos,dir);
        }
        return changed;
    }

    static Direction checkedHeading(Climate.Sampler sampler,RiverMap map,long seed,int x,int y,int z) {
        Direction dir=resolve(sampler,map,seed,x,y,z);
        if(dir==null) return null;
        // Reject head-on boundaries using the same coordinate calculation, even
        // when the neighbouring chunk does not exist yet.
        for(int step=-16;step<=16;step+=32) {
            Direction other=resolve(sampler,map,seed,x+step*dir.getStepX(),y,z+step*dir.getStepZ());
            if(other==dir.getOpposite()) return null;
        }
        return dir;
    }

    static Direction resolve(Climate.Sampler sampler,RiverMap map,long seed,int x,int y,int z) {
        var w=sampler.weirdness();
        var c=sampler.continentalness();
        return heading(sample(w,x+16,y,z)-sample(w,x-16,y,z),
                sample(w,x,y,z+16)-sample(w,x,y,z-16),
                sample(c,x+64,y,z)-sample(c,x-64,y,z),
                sample(c,x,y,z+64)-sample(c,x,y,z-64),map.hint(seed,x,z));
    }

    static boolean mark(WorldGenLevel level,BlockPos top,Direction dir) {
        if(!level.getBlockState(top.above()).isAir()) return false;
        var p=top.mutable();
        for(int depth=1;depth<=4;depth++) {
            var water=level.getBlockState(p);
            if(!water.is(Blocks.WATER) || !water.getFluidState().isSource()) return false;
            p.move(Direction.DOWN);
            var state=level.getBlockState(p);
            if(!state.is(Blocks.GRAVEL)) continue;
            if(!level.ensureCanWrite(p) || !level.getBlockState(p.below()).isFaceSturdy(level,p.below(),Direction.UP))
                return false;
            return level.setBlock(p,Strata.BED.get().defaultBlockState()
                    .setValue(Riverbed.DOWNSTREAM,dir).setValue(Riverbed.FLOW,1)
                    .setValue(Riverbed.NATURAL,true),2);
        }
        return false;
    }
}
