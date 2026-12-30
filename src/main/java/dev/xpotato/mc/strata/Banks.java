package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static dev.xpotato.mc.strata.FieldAnimal.Species.*;

final class Banks {
    private Banks() {}
    static boolean room(FieldAnimal.Species k,Iterable<FieldAnimal> nearby) {
        int total=SpawnSettings.bankLimit.getAsInt();
        int same=SpawnSettings.max(k.id);
        if(k==SALTWATER_CROCODILE) same=Math.min(same,SpawnSettings.crocLimit.getAsInt());
        if(total<1 || same<1) return false;
        for(var a:nearby) {
            if(!a.isAlive() || !a.kind.bank()) continue;
            if(--total<=0 || (a.kind==k && --same<=0)) return false;
        }
        return true;
    }

    static boolean shallow(LevelReader w,BlockPos water) {
        return w.hasChunkAt(water) && w.getBlockState(water).is(Blocks.WATER)
                && w.getFluidState(water).isSource() && w.getBlockState(water.above()).isAir()
                && w.getBlockState(water.below()).isFaceSturdy(w,water.below(),Direction.UP);
    }
    static boolean site(FieldAnimal.Species k,ServerLevelAccessor w,BlockPos p) {
        // Never query live entities through a worldgen region or a worker thread.
        if(!(w instanceof net.minecraft.server.level.ServerLevel server) || !server.getServer().isSameThread()) return false;
        var floor=p.below();
        var soil=w.getBlockState(floor);
        if(!soil.is(BlockTags.DIRT) && !soil.is(BlockTags.SAND) && !soil.is(Blocks.MUD)
                && !soil.is(Blocks.CLAY) && !soil.is(Blocks.GRAVEL) && !soil.is(Strata.PEAT.get())) return false;
        if(SpawnSettings.bankLimit.getAsInt()==0 || (k==SALTWATER_CROCODILE && SpawnSettings.crocLimit.getAsInt()==0)) return false;
        for(var d:Direction.Plane.HORIZONTAL) for(int i=1;i<=4;i++) {
            var q=floor.relative(d,i);
            if(!w.hasChunkAt(q) || !w.getBlockState(q.above()).isAir()) break;
            if(!w.getBlockState(q).is(Blocks.WATER)) continue;
            if(k==GREATER_FLAMINGO && !shallow(w,q)) break;
            int r=SpawnSettings.bankRadius.getAsInt();
            return room(k,server.getEntitiesOfClass(FieldAnimal.class,
                    new AABB(p).inflate(r,SpawnSettings.bankVertical.getAsInt(),r),a->a.kind.bank()));
        }
        return false;
    }
    static boolean wild(Mob a) {
        return a.getSpawnType()==MobSpawnType.NATURAL && a.isAlive() && !a.isLeashed()
                && !a.isPassenger() && !a.isVehicle() && !a.hasCustomName() && !a.isNoAi()
                && !a.isInvulnerable() && !a.isPersistenceRequired();
    }
    static boolean canCatch(FieldAnimal a,MarineAnimal fish) {
        if(!RiverNavigation.REGIONAL_HUNT.get() || !RiverNavigation.BANK_HUNT.get()
                || a.level()!=fish.level() || !wild(a) || !wild(fish) || fish.fromBucket()) return false;
        boolean small=fish.kind==MarineLife.Species.YELLOWFIN_GOBY || fish.kind==MarineLife.Species.AYU || fish.kind==MarineLife.Species.CRUCIAN_CARP
                || fish.kind==MarineLife.Species.WHITE_SPOTTED_CHAR;
        return a.kind==COMMON_KINGFISHER?small:a.kind==SALTWATER_CROCODILE
                && (small || fish.kind==MarineLife.Species.COMMON_CARP || fish.kind==MarineLife.Species.JAPANESE_EEL);
    }

    static MarineAnimal findFish(FieldAnimal a) {
        boolean bird=a.kind==COMMON_KINGFISHER;
        if(!RiverNavigation.REGIONAL_HUNT.get() || !RiverNavigation.BANK_HUNT.get() || !wild(a)
                || (bird && (a.flying() || a.isInWater()))) return null;
        int r=bird?7:4;
        MarineAnimal best=null;
        double nearest=r*r;
        for(var f:a.level().getEntitiesOfClass(MarineAnimal.class,a.getBoundingBox().inflate(r),f->canCatch(a,f))) {
            double d=a.distanceToSqr(f);
            if(d>=nearest || !f.isInWater() || !a.loaded(f.position())) continue;
            if(bird && (f.getY()>=a.getY() || !a.level().getBlockState(f.blockPosition().above()).isAir())) continue;
            if(a.hasLineOfSight(f)) { best=f; nearest=d; }
        }
        return best;
    }
    static Vec3 join(FieldAnimal a) {
        FieldAnimal leader=a;
        for(var b:a.level().getEntitiesOfClass(FieldAnimal.class,a.getBoundingBox().inflate(12,3,12))) {
            if(b.kind==a.kind && wild(b) && b.getId()<leader.getId() && a.loaded(b.position()) && a.hasLineOfSight(b)) leader=b;
        }
        if(leader==a || a.distanceToSqr(leader)<16 || !FieldAnimal.waterEdge(a.level(),leader.blockPosition())) return null;
        return leader.position().add(a.position().subtract(leader.position()).normalize().scale(1.6));
    }

    static boolean forage(FieldAnimal a) {
        var w=a.level();
        var p=a.blockPosition();
        if(a.kind==GREATER_FLAMINGO) return shallow(w,p);
        for(var d:Direction.Plane.HORIZONTAL) {
            var q=p.relative(d);
            if(!w.hasChunkAt(q)) continue;
            var s=w.getBlockState(q);
            if(a.kind==EURASIAN_BEAVER && (s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES)
                    || s.is(Strata.TWIG.get()))) return true;
            if(a.kind==CAPYBARA && (s.is(Blocks.SHORT_GRASS) || s.is(Blocks.FERN)
                    || (s.isAir() && w.getBlockState(q.below()).is(Blocks.GRASS_BLOCK)))) return true;
        }
        return false;
    }
}
