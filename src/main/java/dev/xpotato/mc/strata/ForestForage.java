package dev.xpotato.mc.strata;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import static dev.xpotato.mc.strata.Wildlife.Species.*;

/** Short, visible targets only. No item pickup, terrain edits or path searches. */
final class ForestForage extends Goal {
    private final Wildlife mob;
    private int next,remaining;
    private Wildlife prey;
    private BlockPos source;

    ForestForage(Wildlife mob) {
        this.mob=mob;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    static boolean acorns(Wildlife.Species k) {
        return k==RED_SQUIRREL || k==WILD_BOAR || k==LARGE_JAPANESE_FIELD_MOUSE || k==SIKA_DEER;
    }
    static boolean litter(BlockState s) {
        return s.is(Strata.LITTER.get()) || s.is(Strata.MAPLE.get()) || s.is(Strata.GINKGO.get());
    }
    static boolean food(Wildlife.Species k,BlockState s) {
        if(k.range!=null) return RegionalFauna.food(k,s);
        if(k.beetle()) return s.is(BlockTags.LOGS);
        if(k==SIKA_DEER || k==JAPANESE_SEROW) return s.is(Blocks.SHORT_GRASS) || s.is(Blocks.FERN);
        return (acorns(k) || k==RACCOON_DOG) && litter(s);
    }
    static boolean hunter(Wildlife.Species k) {
        if(k.range!=null) return !k.prey && RiverNavigation.REGIONAL_HUNT.get();
        return (k==RACCOON_DOG || k==WILD_BOAR) && RiverNavigation.PREDATION.get();
    }
    static boolean hunts(Wildlife.Species hunter,Wildlife.Species prey) {
        return hunter(hunter) && (hunter.range==null?prey.beetle():prey.prey && prey.range==hunter.range);
    }
    static boolean edible(Wildlife hunter,Wildlife bug) {
        return hunts(hunter.kind,bug.kind)
                && bug.getSpawnType()==MobSpawnType.NATURAL && bug.isAlive() && !bug.hasCustomName()
                && !bug.isPersistenceRequired() && !bug.isLeashed() && !bug.isPassenger() && !bug.isVehicle()
                && !bug.isNoAi() && !bug.isInvulnerable();
    }
    private boolean visible(Vec3 end,BlockPos allowed) {
        var w=mob.level();
        var from=mob.getEyePosition();
        if(!w.hasChunksAt(BlockPos.containing(Math.min(from.x,end.x),from.y,Math.min(from.z,end.z)),
                BlockPos.containing(Math.max(from.x,end.x),end.y,Math.max(from.z,end.z)))) return false;
        var hit=w.clip(new ClipContext(from,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mob));
        return hit.getType()==HitResult.Type.MISS || hit.getBlockPos().equals(allowed);
    }
    // Conservative flat-ground corridor. Check the full bounding rectangle once
    // for a new destination, then only the next step while moving.
    private BlockPos checked;
    static boolean safeRoute(Wildlife animal,Vec3 end) {
        var w=animal.level();
        var to=BlockPos.containing(end.x,animal.getY(),end.z);
        var bounds=animal.getBoundingBox().expandTowards(end.x-animal.getX(),0,end.z-animal.getZ());
        var from=BlockPos.containing(bounds.minX,animal.getY(),bounds.minZ);
        var last=BlockPos.containing(Math.nextDown(bounds.maxX),animal.getY(),Math.nextDown(bounds.maxZ));
        if(last.getX()-from.getX()>6 || last.getZ()-from.getZ()>6) return false;
        for(var p:BlockPos.betweenClosed(from,last)) {
            if(!w.hasChunkAt(p)) return false;
            var floor=p.below();
            var ground=w.getBlockState(floor);
            if(!(ground.is(BlockTags.DIRT) || ground.is(BlockTags.LOGS) || ground.is(Blocks.STONE)
                    || ground.is(Blocks.GRAVEL) || animal.kind.range!=null && RegionalFauna.substrate(animal.kind.range,ground)) || !ground.getFluidState().isEmpty()
                    || !(ground.is(Blocks.MUD) || ground.isFaceSturdy(w,floor,net.minecraft.core.Direction.UP))) return false;
            var s=w.getBlockState(p);
            if(!(s.isAir() || litter(s) || s.is(Blocks.SHORT_GRASS) || s.is(Blocks.FERN)
                    || animal.kind.range!=null && (RegionalFauna.thinSnow(s) || s.is(Blocks.MOSS_CARPET) || RegionalFauna.food(animal.kind,s))
                    || animal.kind.beetle() && p.equals(to) && s.is(BlockTags.LOGS))) return false;
            if(bounds.maxY>p.getY()+1 && !w.isEmptyBlock(p.above())) return false;
        }
        return true;
    }
    private boolean ready() {
        return mob.fedTicks==0 && !mob.isLeashed() && !mob.isPassenger() && !mob.isInWater()
                && (mob.kind.range==null?RiverNavigation.FORAGE.get():RiverNavigation.REGIONAL_FEED.get());
    }
    @Override public boolean canUse() {
        if(mob.tickCount<next || !ready()) return false;
        next=mob.tickCount+100+mob.getRandom().nextInt(80);
        var w=mob.level();
        if(!RegionalFauna.active(mob.kind,w.isDay())) return false;
        if((mob.kind==RACCOON_DOG || mob.kind==LARGE_JAPANESE_FIELD_MOUSE || mob.kind.beetle()) && w.isDay()) return false;
        prey=null;
        source=null;
        if(hunter(mob.kind)) {
            double best=16;
            for(var bug:w.getEntitiesOfClass(Wildlife.class,mob.getBoundingBox().inflate(4,1,4),a->edible(mob,a))) {
                double dist=mob.distanceToSqr(bug);
                if(dist<best && visible(bug.getEyePosition(),null)) { best=dist; prey=bug; }
            }
            if(prey!=null) return true;
        }
        if(mob.kind.range!=null && !mob.kind.prey && mob.kind!=ROCK_PTARMIGAN) return false;
        var at=mob.blockPosition();
        for(int i=0;i<13;i++) {
            var p=i==0?at:at.offset(mob.getRandom().nextInt(7)-3,0,mob.getRandom().nextInt(7)-3);
            if(!w.hasChunkAt(p)) continue;
            if(food(mob.kind,w.getBlockState(p)) && visible(Vec3.atCenterOf(p),p)) {
                source=p.immutable();
                return true;
            }
        }
        return false;
    }
    @Override public void start() {
        mob.getNavigation().stop();
        remaining=adjustedTickDelay(60);
    }
    @Override public boolean canContinueToUse() {
        return remaining>0 && ready() && (prey!=null?prey.level()==mob.level() && edible(mob,prey)
                && mob.distanceToSqr(prey)<25:source!=null && mob.level().hasChunkAt(source)
                && food(mob.kind,mob.level().getBlockState(source)));
    }
    @Override public void tick() {
        remaining--;
        var end=prey==null?Vec3.atCenterOf(source):prey.getEyePosition();
        mob.getLookControl().setLookAt(end.x,end.y,end.z);
        if(mob.position().distanceToSqr(end)>1.35) {
            var dest=BlockPos.containing(end);
            var ahead=mob.position().add(end.subtract(mob.position()).normalize());
            if(!safeRoute(mob,dest.equals(checked)?ahead:end)) { remaining=0; return; }
            checked=dest;
            mob.getMoveControl().setWantedPosition(end.x,mob.getY(),end.z,1.05);
            return;
        }
        remaining=0;
        if(!visible(end,source)) return;
        if(prey==null || (edible(mob,prey) && prey.hurt(mob.damageSources().mobAttack(mob),prey.kind==LEMMING?4:3) && !prey.isAlive())) mob.eat();
    }
    @Override public void stop() { checked=null; prey=null; source=null; }
}
