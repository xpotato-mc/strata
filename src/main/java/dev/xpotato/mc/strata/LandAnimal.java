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
    enum Activity { ACTIVE, WATCH, FLEE, REST, SLEEP, FEED }
    private static final Activity[] STATES=Activity.values();
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(LandAnimal.class,EntityDataSerializers.BYTE);
    private int nextRoute,nextRest,until;
    private float tuck,tilt,oldTuck,oldTilt;

    LandAnimal(EntityType<? extends LandAnimal> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE,(byte)0);
    }
    final Activity activity() { return STATES[entityData.get(STATE)]; }
    final void posture(Activity value) {
        if(activity()!=value) entityData.set(STATE,(byte)value.ordinal());
    }
    final float tuck(float partial) { return oldTuck+(tuck-oldTuck)*Math.clamp(partial,0f,1f); }
    final float tilt(float partial) { return oldTilt+(tilt-oldTilt)*Math.clamp(partial,0f,1f); }
    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide) return;
        oldTuck=tuck; oldTilt=tilt;
        float folded=switch(activity()) {case SLEEP -> 1; case REST -> .48f; default -> 0;};
        float angle=switch(activity()) {case WATCH -> -.18f; case SLEEP -> .43f; case REST -> .21f; case FEED -> .75f; default -> 0;};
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

    // Never relay a player's presence between animals. A hidden player must not mask a visible one.
    private Activity observe(boolean bold) {
        Activity strongest=Activity.ACTIVE;
        Player seen=null;
        double nearest=Double.MAX_VALUE;
        for(Player player:level().players()) {
            if(!player.isAlive() || player.isSpectator() || player.isCreative() || player.isInvisible()) continue;
            double distance=distanceToSqr(player);
            Activity response=reaction(distance,player.isShiftKeyDown(),player.isSprinting(),bold);
            if(response==Activity.ACTIVE || (strongest==Activity.FLEE && response!=strongest)
                    || (response==strongest && distance>=nearest)) continue;
            if(!loadedBetween(player.blockPosition()) || !hasLineOfSight(player)) continue;
            strongest=response;
            seen=player;
            nearest=distance;
        }
        if(seen!=null) {
            if(strongest==Activity.FLEE) retreat(seen);
            else {
                navigation.stop();
                getLookControl().setLookAt(seen,30,25);
            }
        }
        return strongest;
    }
    private boolean loadedBetween(BlockPos other) {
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

    // Existing panic/float goals always win. Predator alarms bypass the player scan interval.
    final boolean routine(boolean wild,boolean bold,boolean nocturnal,LivingEntity predator) {
        if(!wild || isInWater() || isOnFire() || getLastHurtByMob()!=null || hurtTime>0) {
            posture(Activity.ACTIVE);
            return false;
        }
        if(predator!=null) {
            posture(Activity.FLEE);
            until=tickCount+10;
            retreat(predator);
            return true;
        }
        int every=SpawnSettings.scanTicks.getAsInt();
        if(SpawnSettings.vigilance.get() && (tickCount+getId())%every==0) {
            var response=observe(bold);
            if(response!=Activity.ACTIVE) {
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
