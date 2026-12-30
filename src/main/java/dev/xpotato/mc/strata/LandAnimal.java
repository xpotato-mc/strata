package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// Short-lived server decisions. Only a change in posture crosses the network.
abstract class LandAnimal extends PathfinderMob {
    enum Activity { ACTIVE, WATCH, FLEE, REST, SLEEP, FEED, WARN, STRIKE }
    private static final Activity[] STATES=Activity.values();
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(LandAnimal.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<java.util.Optional<BlockPos>> REMAINS=SynchedEntityData.defineId(LandAnimal.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private int clearRemains;
    final BlockPos remains() { return entityData.get(REMAINS).orElse(null); }
    private int nextRoute,nextRest,until;
    private float tuck,tilt,oldTuck,oldTilt;

    LandAnimal(EntityType<? extends LandAnimal> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE,(byte)0);
        builder.define(REMAINS,java.util.Optional.empty());
    }
    final Activity activity() { return STATES[entityData.get(STATE)]; }
    final void posture(Activity value) {
        if(activity()!=value) entityData.set(STATE,(byte)value.ordinal());
    }
    final float tuck(float partial) { return oldTuck+(tuck-oldTuck)*Math.clamp(partial,0f,1f); }
    final float tilt(float partial) { return oldTilt+(tilt-oldTilt)*Math.clamp(partial,0f,1f); }
    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide) {
            if(clearRemains!=0 && tickCount>=clearRemains) {
                entityData.set(REMAINS,java.util.Optional.empty());
                clearRemains=0;
            }
            return;
        }
        oldTuck=tuck; oldTilt=tilt;
        float folded=switch(activity()) {case SLEEP -> 1; case REST -> .48f; default -> 0;};
        float angle=switch(activity()) {case WARN -> -.48f; case STRIKE -> .52f; case WATCH -> -.18f; case SLEEP -> .43f; case REST -> .21f; case FEED -> .75f; default -> 0;};
        tuck+=Math.clamp(folded-tuck,-.13f,.06f);
        tilt+=Math.clamp(angle-tilt,-.11f,.09f);
    }

    static boolean sleepWindow(long time,boolean nocturnal) {
        int t=Math.floorMod(time,24000);
        return nocturnal?t>=2500 && t<10000:t>=13500 && t<22500;
    }
    static Activity reaction(double squared,boolean crouch,boolean sprint,boolean bold) {
        double scale=(crouch?.4:sprint?1.35:1)*(bold?.65:1);
        double watch=SpawnSettings.watchRadius.getAsInt()*scale;
        double flee=Math.min(watch,SpawnSettings.flightRadius.getAsInt()*scale);
        return squared>watch*watch?Activity.ACTIVE:squared<=flee*flee?Activity.FLEE:Activity.WATCH;
    }

    abstract boolean holdsGround();

    // No attack goal or path to the player. A new visitor must get their own warning.
    static final class Guard {
        int visitor,ready,cooldown;
        boolean engaged;
        double nearest;
        boolean spent;
        Activity step(int now,int id,double distance,int delay,int recovery,boolean contact) {
            if(!engaged || visitor!=id) {
                engaged=true;
                visitor=id;
                ready=now+delay;
                nearest=distance;
                spent=false;
            }
            if(distance>nearest+.25) spent=true;
            nearest=Math.min(nearest,distance);
            if(now<cooldown || now>=ready+delay) spent=true;
            if(spent) return Activity.WATCH;
            if(now>=ready && contact && distance<=nearest+.01) {
                spent=true;
                cooldown=now+recovery;
                return Activity.STRIKE;
            }
            return Activity.WARN;
        }
        void clear() { engaged=false; }
    }
    private final Guard guard=new Guard();
    private Player visitor;
    private Vec3 anchor;
    private void release() {
        if(visitor==null) return;
        visitor=null;
        anchor=null;
        guard.clear();
        navigation.stop();
        posture(Activity.ACTIVE);
    }
    private boolean eligible(Player p) {
        return p.isAlive() && !p.isRemoved() && p.level()==level() && !p.isSpectator()
                && !p.isCreative() && !p.isInvisible() && !p.isInvulnerable() && !isAlliedTo(p);
    }
    private boolean guardStep() {
        var p=visitor;
        int range=SpawnSettings.guardRadius.getAsInt();
        if(!eligible(p) || distanceToSqr(p)>range*range
                || !loadedBetween(p.blockPosition()) || !hasLineOfSight(p)) {
            release();
            return false;
        }
        navigation.stop();
        getLookControl().setLookAt(p,30,25);
        double distance=distanceTo(p);
        // Displacement can cancel a strike, never start a new encounter.
        if(position().distanceToSqr(anchor)>1) guard.spent=true;
        boolean contact=distance<=getBbWidth()*.5+p.getBbWidth()*.5+.7 && Math.abs(getY()-p.getY())<1.25;
        var action=guard.step(tickCount,p.getId(),distance,SpawnSettings.warningTicks.getAsInt(),
                SpawnSettings.guardCooldown.getAsInt(),contact);
        if(action==Activity.WARN && activity()!=Activity.WARN)
            playSound(net.minecraft.sounds.SoundEvents.POLAR_BEAR_WARNING,.65f,.85f);
        int damage=SpawnSettings.guardDamage.getAsInt();
        if(action==Activity.STRIKE && damage>0 && level().getDifficulty()!=net.minecraft.world.Difficulty.PEACEFUL)
            p.hurt(damageSources().mobAttack(this),damage);
        posture(action);
        return true;
    }

    // Never relay a player's presence between animals. A hidden player must not mask a visible one.
    private Activity observe(boolean bold) {
        Activity strongest=Activity.ACTIVE;
        Player seen=null;
        double nearest=Double.MAX_VALUE;
        boolean defend=holdsGround() && SpawnSettings.defence.get();
        int radius=SpawnSettings.guardRadius.getAsInt();
        for(Player player:level().players()) {
            if(!eligible(player)) continue;
            double distance=distanceToSqr(player);
            Activity response=reaction(distance,player.isShiftKeyDown(),player.isSprinting(),bold);
            if(defend) {
                if(distance<=radius*radius) response=Activity.WARN;
                else if(response==Activity.FLEE) response=Activity.WATCH;
            }
            if(response==Activity.ACTIVE || (strongest==Activity.WARN && response!=strongest) || (strongest==Activity.FLEE && response!=strongest)
                    || (response==strongest && distance>=nearest)) continue;
            if(!loadedBetween(player.blockPosition()) || !hasLineOfSight(player)) continue;
            strongest=response;
            seen=player;
            nearest=distance;
        }
        if(seen!=null) {
            if(strongest==Activity.WARN) {
                visitor=seen;
                anchor=position();
                guardStep();
                return activity();
            }
            if(strongest==Activity.FLEE) retreat(seen);
            else {
                navigation.stop();
                getLookControl().setLookAt(seen,30,25);
            }
        }
        return strongest;
    }
    final boolean loadedBetween(BlockPos other) {
        var p=blockPosition();
        return level().hasChunksAt(new BlockPos(Math.min(p.getX(),other.getX()),p.getY(),Math.min(p.getZ(),other.getZ())),
                new BlockPos(Math.max(p.getX(),other.getX()),p.getY(),Math.max(p.getZ(),other.getZ())));
    }
    final boolean clearFooting(BlockPos p) {
        if(!level().hasChunkAt(p)) return false;
        var ground=level().getBlockState(p.below());
        var feet=level().getBlockState(p);
        if(!ground.isFaceSturdy(level(),p.below(),Direction.UP) || !feet.getFluidState().isEmpty()) return false;
        return feet.isAir() || feet.is(net.minecraft.world.level.block.Blocks.SNOW)
                || ((feet.canBeReplaced() || feet.is(net.minecraft.tags.BlockTags.FLOWERS)) && feet.getCollisionShape(level(),p).isEmpty()
                    && !feet.is(net.minecraft.tags.BlockTags.FIRE));
    }
    final void retreat(LivingEntity source) {
        if(tickCount<nextRoute) return;
        nextRoute=tickCount+SpawnSettings.repathTicks.getAsInt();
        var here=blockPosition();
        if(!level().hasChunksAt(here.offset(-26,0,-26),here.offset(26,0,26))) return;
        Vec3 away=position().subtract(source.position()).multiply(1,0,1);
        if(away.lengthSqr()<.001) away=new Vec3(1,0,0);
        away=away.normalize();
        for(int i=0;i<2;i++) {
            var end=BlockPos.containing(position().add(away.scale(i==0?10:5)));
            for(int j=0;j<=8;j++) {
                var p=end.above((j%2==0?-1:1)*((j+1)/2));
                if(!clearFooting(p)) continue;
                if(navigation.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,1.45)) return;
                break;
            }
        }
    }

    // A predator owns at most one hunt. The prey reference and route never survive a reload.
    private Mob quarry;
    private Vec3 start;
    private int deadline,checkAt,routeAt,strikeAt,restEnd;
    private int hungryAt=-1;
    private net.minecraft.world.level.pathfinder.Path chasePath;
    abstract boolean preyAllowed(Mob prey);
    final boolean hungry() {
        if(hungryAt<0) {
            int delay=SpawnSettings.firstMeal.getAsInt();
            hungryAt=tickCount+delay+Math.floorMod(getUUID().hashCode(),delay+1);
        }
        return tickCount>=hungryAt && getHealth()>=getMaxHealth()*SpawnSettings.huntHealth.getAsInt()/100f;
    }
    final double preyCost(Mob prey) {
        if(!preyAllowed(prey) || prey instanceof GrasslandAnimal a && a.sheltered() || prey.isInvulnerable() || isAlliedTo(prey)) return Double.POSITIVE_INFINITY;
        double risk=prey.getBbWidth()*prey.getBbHeight()/Math.max(.01,getBbWidth()*getBbHeight());
        double health=prey.getHealth()/Math.max(1,getHealth());
        if(health>1.5 && risk>1) return Double.POSITIVE_INFINITY;
        return distanceToSqr(prey)+12*risk*health;
    }
    final boolean pursuing() { return quarry!=null; }
    final boolean beginHunt(Mob prey) {
        if(pursuing() || !hungry() || !Double.isFinite(preyCost(prey)) || !visiblePrey(prey)) return false;
        start=position();
        quarry=prey;
        deadline=tickCount+SpawnSettings.pursuitTicks.getAsInt();
        checkAt=routeAt=strikeAt=tickCount;
        navigation.stop();
        return pursue();
    }
    private boolean visiblePrey(Mob prey) {
        return level()==prey.level() && loadedBetween(prey.blockPosition()) && hasLineOfSight(prey);
    }
    private void stopChasePath() {
        if(chasePath!=null && navigation.getPath()==chasePath) navigation.stop();
        chasePath=null;
    }
    private void finishHunt(boolean success) {
        if(quarry==null) return;
        stopChasePath();
        if(success) {
            entityData.set(REMAINS,java.util.Optional.of(quarry.getOnPos()));
            clearRemains=tickCount+20;
        }
        quarry=null;
        start=null;
        int recovery=success?SpawnSettings.mealTicks.getAsInt():SpawnSettings.retryTicks.getAsInt();
        hungryAt=tickCount+recovery;
        if(success) restEnd=tickCount+Math.min(recovery,SpawnSettings.digestTicks.getAsInt());
    }
    private boolean pursue() {
        int range=SpawnSettings.pursuitRange.getAsInt();
        Mob prey=quarry;
        if(tickCount>=deadline || !prey.isAlive() || prey.level()!=level() || !preyAllowed(prey)
                || prey.isInvulnerable() || !hungry() || distanceToSqr(prey)>range*range
                || start.distanceToSqr(position())>=range*range || start.distanceToSqr(prey.position())>range*range) {
            finishHunt(false);
            return true;
        }
        if(tickCount<checkAt) return true;
        checkAt=tickCount+5;
        if(!visiblePrey(prey) || !Double.isFinite(preyCost(prey))) {
            finishHunt(false);
            return true;
        }
        getLookControl().setLookAt(prey,25,20);
        if(distanceToSqr(prey)<4) {
            stopChasePath();
            if(tickCount>=strikeAt) {
                strikeAt=tickCount+40;
                if(prey.hurt(damageSources().mobAttack(this),4) && !prey.isAlive()) finishHunt(true);
            }
        } else if(tickCount>=routeAt) {
            routeAt=tickCount+SpawnSettings.huntRoute.getAsInt();
            var at=blockPosition();
            if(!level().hasChunksAt(at.offset(-32,0,-32),at.offset(32,0,32))
                    || !navigation.moveTo(prey.getX(),prey.getY(),prey.getZ(),this instanceof LargeAnimal && distanceToSqr(prey)>36?.72:1.24)) {
                finishHunt(false);
            } else chasePath=navigation.getPath();
        }
        return true;
    }
    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if(hungryAt>=0) tag.putInt("StrataMealDelay",pursuing()?SpawnSettings.retryTicks.getAsInt():Math.max(0,hungryAt-tickCount));
        if(restEnd>tickCount) tag.putInt("StrataDigest",restEnd-tickCount);
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if(tag.contains("StrataMealDelay")) hungryAt=tickCount+Math.clamp(tag.getInt("StrataMealDelay"),0,96000);
        restEnd=tickCount+Math.clamp(tag.getInt("StrataDigest"),0,2400);
    }

    // Existing panic/float goals always win. Predator alarms bypass the player scan interval.
    final boolean routine(boolean wild,boolean bold,boolean nocturnal,LivingEntity predator) {
        if(!wild || isInWater() || isOnFire() || getLastHurtByMob()!=null || hurtTime>0) {
            finishHunt(false);
            release();
            posture(Activity.ACTIVE);
            return false;
        }
        if(visitor!=null) {
            if(predator==null && SpawnSettings.vigilance.get() && SpawnSettings.defence.get()) {
                if(guardStep()) return true;
            } else release();
        }
        if(predator!=null) {
            finishHunt(false);
            posture(Activity.FLEE);
            until=tickCount+10;
            retreat(predator);
            return true;
        }
        int every=SpawnSettings.scanTicks.getAsInt();
        if(SpawnSettings.vigilance.get() && (tickCount+getId())%every==0) {
            var response=observe(bold);
            if(response!=Activity.ACTIVE) {
                finishHunt(false);
                posture(response);
                until=tickCount+every+5;
                return true;
            }
        }
        var mode=activity();
        if(mode==Activity.WATCH || mode==Activity.FLEE) {
            if(tickCount<until && SpawnSettings.vigilance.get()) return true;
            posture(Activity.ACTIVE);
        }
        if(pursuing()) return pursue();
        if(tickCount<restEnd && SpawnSettings.restCycles.get() && onGround()) {
            navigation.stop();
            posture(Activity.REST);
            until=restEnd;
            return true;
        }
        boolean nightRest=sleepWindow(level().getDayTime(),nocturnal);
        boolean resting=mode==Activity.SLEEP || mode==Activity.REST;
        if(resting) {
            if(SpawnSettings.restCycles.get() && onGround() && tickCount<until && nightRest==(mode==Activity.SLEEP)) return true;
            posture(Activity.ACTIVE);
            return false;
        }
        if(mode==Activity.FEED || !SpawnSettings.restCycles.get() || tickCount<nextRest
                || (tickCount+getId())%40!=0 || !onGround() || !navigation.isDone()) return false;
        nextRest=tickCount+80;
        if(random.nextInt(nightRest?2:10)!=0) return false;
        posture(nightRest?Activity.SLEEP:Activity.REST);
        until=tickCount+(nightRest?360+random.nextInt(241):60+random.nextInt(61));
        nextRest=until+(nightRest?100:480);
        return true;
    }
}
