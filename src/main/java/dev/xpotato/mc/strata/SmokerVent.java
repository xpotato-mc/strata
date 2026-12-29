package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

// A visual clue only. Underlying ore amounts and placements belong to Core.
final class SmokerVent extends Block {
    static final TagKey<Block> SULFIDES=TagKey.create(Registries.BLOCK,ResourceLocation.parse("strata:vent_sulfides"));
    private final boolean rich;
    SmokerVent(boolean rich) {
        super(Properties.ofFullCopy(Blocks.BLACKSTONE));
        this.rich=rich;
    }
    @Override public void animateTick(BlockState s,Level w,BlockPos p,RandomSource r) {
        if(!w.getBlockState(p.above()).is(Blocks.WATER)) return;
        double x=p.getX()+.5,z=p.getZ()+.5,y=p.getY()+1.08;
        w.addParticle(ParticleTypes.BUBBLE,x,y,z,0,.06,0);
        if(!rich && r.nextBoolean()) return;
        for(int i=0;i<(rich?3:1);i++)
            w.addParticle(rich?ParticleTypes.LARGE_SMOKE:ParticleTypes.CLOUD,
                    x+(r.nextDouble()-.5)*.24,y,z+(r.nextDouble()-.5)*.24,0,.06+r.nextDouble()*.06,0);
    }

    enum Activity { DORMANT, THERMAL, SULFIDE }
    static Activity sample(WorldGenLevel w,BlockPos bed) {
        return sample(w,bed,SULFIDES);
    }
    static Activity sample(WorldGenLevel w,BlockPos bed,TagKey<Block> sulfides) {
        if(bed.getY()< -47 || bed.getY()>23 || w.isOutsideBuildHeight(bed.below(7))
                || !w.getBlockState(bed.below(3)).is(Blocks.TUFF)
                || !w.getBlockState(bed.below(4)).is(Blocks.ANDESITE)) return Activity.DORMANT;
        if(w.getBlockState(bed.below(6)).is(sulfides) || w.getBlockState(bed.below(7)).is(sulfides))
            return Activity.SULFIDE;
        return Activity.THERMAL;
    }

    static boolean clear(WorldGenLevel w,BlockPos p) {
        var floor=w.getBlockState(p.below());
        if(!Underground.host(floor) && !floor.is(Blocks.GRAVEL)) return false;
        for(int i=0;i<5;i++) {
            var state=w.getBlockState(p.above(i));
            if(!state.is(Blocks.WATER) || !state.getFluidState().isSource()) return false;
        }
        return w.ensureCanWrite(p) && w.ensureCanWrite(p.above(3));
    }

    static boolean colony(WorldGenLevel w,BlockPos p) {
        if(!w.ensureCanWrite(p) || !Underground.host(w.getBlockState(p.below()))) return false;
        var s=w.getBlockState(p);
        if(!s.is(Blocks.WATER) || !s.getFluidState().isSource() || !w.getBlockState(p.above()).is(Blocks.WATER)) return false;
        var worms=Strata.TUBEWORMS.get().defaultBlockState();
        return worms.canSurvive(w,p) && w.setBlock(p,worms,2);
    }

    static void colonize(WorldGenLevel w,BlockPos bed) {
        var cap=w.getBlockState(bed.above(3));
        if(!cap.is(Strata.SMOKER.get()) && !cap.is(Strata.THERMAL.get())) return;
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            if(dx==0 && dz==0) continue;
            var q=bed.offset(dx,0,dz);
            if(!ForestFloor.sameChunk(bed,q)) continue;
            if(!cap.is(Strata.SMOKER.get()) && dx*dz!=0) continue;
            // Inspect the local ledge even beneath a rock overhang.
            if(!colony(w,q) && !colony(w,q.above())) colony(w,q.below());
        }
    }

    // Only called on selected vent-field chunks. Centre +/-4 and two-block satellites stay in this chunk.
    static BlockPos select(WorldGenLevel w,BlockPos center) {
        var best=center;
        var rank=Activity.DORMANT;
        for(int i=0;i<81;i++) {
            int cell=(40+i*31)%81;
            int x=center.getX()+cell%9-4,z=center.getZ()+cell/9-4;
            int floor=w.getHeight(Heightmap.Types.OCEAN_FLOOR,x,z);
            if(floor< -47 || floor>23) continue;
            var p=new BlockPos(x,floor,z);
            var activity=sample(w,p);
            if(activity.ordinal()<=rank.ordinal() || !w.getBiome(p).is(Region.VENT) || !clear(w,p)) continue;
            if(activity==Activity.SULFIDE) return p;
            rank=activity;
            best=p;
        }
        return best;
    }
}
