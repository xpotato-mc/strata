package dev.xpotato.mc.strata;

import net.minecraft.network.syncher.*;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;

final class GrasslandAnimal extends LandAnimal {
    static final MobCategory CATEGORY=MobCategory.valueOf("STRATA_GRASSLAND");
    enum Species {
        BISON(1.6f,1.8f,38,.23,0x654331,0x382723),
        EUROPEAN_HARE(.5f,.7f,5,.34,0xa87e59,0xeee0cd),
        RED_FOX(.65f,.75f,10,.31,0xc45226,0xffe9ce),
        ZEBRA(1.25f,1.8f,22,.31,0xeae5da,0x272426),
        THOMSONS_GAZELLE(.8f,1.22f,12,.36,0xc99559,0x342721),
        GIRAFFE(1.45f,4.2f,34,.27,0xeac17b,0x985227),
        AFRICAN_ELEPHANT(2.45f,3.15f,60,.19,0x928a80,0xe7debe),
        LION(1.2f,1.32f,26,.31,0xc38a45,0x704127),
        SPOTTED_HYENA(.96f,1.1f,18,.32,0x9c7951,0x503b2c),
        CHEETAH(.95f,1.12f,16,.4,0xd9a355,0x2b241e);

        final String id=name().toLowerCase(Locale.ROOT);
        final float width,height;
        final int health,primary,secondary;
        final double speed;
        Supplier<EntityType<GrasslandAnimal>> type;
        Supplier<? extends Item> egg;
        Species(float w,float h,int hp,double speed,int a,int b) {
            width=w; height=h; health=hp; this.speed=speed; primary=a; secondary=b;
        }
        boolean predator() { return this==RED_FOX || this==LION || this==SPOTTED_HYENA || this==CHEETAH; }
        boolean hunts(Species other) {
            return this==RED_FOX?other==EUROPEAN_HARE:predator() &&
                    (other==THOMSONS_GAZELLE || other==ZEBRA && this!=CHEETAH);
        }
    }

    final Species kind;
    private GrasslandAnimal leader;
    private int waterAfter;
    private GrasslandAnimal threat;
    private int alertUntil;
    // Reuse the hunter's scan, including prey outside their leader's detection radius.
    void warnPrey(Iterable<GrasslandAnimal> nearby) {
        if(!wild() || !kind.predator()) return;
        for(var a:nearby) if(a.wild() && kind.hunts(a.kind) && distanceToSqr(a)<225) {
            if(!a.alerted() || a.distanceToSqr(this)<=a.distanceToSqr(a.threat)) {
                a.threat=this;
                a.alertUntil=a.tickCount+50;
            }
        }
    }
    boolean alerted() {
        return tickCount<alertUntil && threat!=null && threat.wild() && threat.level()==level() && wild()
                && distanceToSqr(threat)<400;
    }
    private int grazeUntil,nextGraze;
    private BlockPos food;
    static boolean browse(Species k,net.minecraft.world.level.block.state.BlockState state) {
        if(k.predator()) return false;
        if(k==Species.GIRAFFE) return state.is(net.minecraft.tags.BlockTags.LEAVES);
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN);
    }
    boolean graze() {
        if(kind.predator() || !SpawnSettings.grazing.get() || !RiverNavigation.REGIONAL_FEED.get()) return false;
        if(food!=null && tickCount<grazeUntil && blockPosition().closerThan(food,5)
                && level().hasChunkAt(food) && browse(kind,level().getBlockState(food))
                && (!level().getBlockState(food).is(Blocks.GRASS_BLOCK) || food.getY()==getBlockY()-1)) return true;
        food=null;
        if(tickCount<nextGraze || (tickCount+getId())%40!=0 || !navigation.isDone() || !onGround()) return false;
        for(var d:Direction.Plane.HORIZONTAL) {
            var side=blockPosition().relative(d);
            if(!level().hasChunkAt(side)) continue;
            int top=kind==Species.GIRAFFE?4:0;
            for(int dy=top;dy>=top-1;dy--) {
                var at=side.above(dy);
                var state=level().getBlockState(at);
                if(!browse(kind,state) || (state.is(Blocks.GRASS_BLOCK) && dy!=-1)) continue;
                if(dy<0 && !level().getBlockState(side).getCollisionShape(level(),side).isEmpty()) continue;
                food=at;
                grazeUntil=tickCount+48;
                nextGraze=tickCount+320;
                getLookControl().setLookAt(at.getX()+.5,at.getY()+.5,at.getZ()+.5);
                return true;
            }
        }
        return false;
    }
    boolean nocturnal() {
        return kind==Species.RED_FOX || kind==Species.LION || kind==Species.SPOTTED_HYENA || kind==Species.EUROPEAN_HARE;
    }
    GrasslandAnimal(EntityType<GrasslandAnimal> type,Level w,Species kind) {
        super(type,w);
        this.kind=kind;
    }
    @Override public int getMaxSpawnClusterSize() { return SpawnSettings.max(kind.id); }
    @Override public boolean isMaxGroupSizeReached(int size) { return size>=SpawnSettings.max(kind.id); }
    @Override public boolean removeWhenFarAway(double distance) { return distance>128*128 && getSpawnType()==MobSpawnType.NATURAL; }

    static boolean room(Species k,Iterable<GrasslandAnimal> animals) {
        if(SpawnSettings.local.getAsInt()==0 || k.predator() && SpawnSettings.predators.getAsInt()==0) return false;
        int total=0,same=0,hunters=0;
        for(var a:animals) {
            if(!a.isAlive()) continue;
            if(++total>=SpawnSettings.local.getAsInt()) return false;
            if(a.kind==k && ++same>=SpawnSettings.max(k.id)) return false;
            if(k.predator() && a.kind.predator() && ++hunters>=SpawnSettings.predators.getAsInt()) return false;
        }
        return true;
    }
    static boolean habitat(Species k,ServerLevelAccessor w,BlockPos p) {
        return RiverNavigation.REGIONAL_LIFE.get() && RiverNavigation.GRASSLAND.get()
                && w.hasChunkAt(p) && w.getBlockState(p.below()).is(Blocks.GRASS_BLOCK)
                && w.canSeeSky(p) && w.getRawBrightness(p,0)>=9
                && room(k,w.getLevel().getEntitiesOfClass(GrasslandAnimal.class,new AABB(p).inflate(SpawnSettings.radius.getAsInt(),SpawnSettings.vertical.getAsInt(),SpawnSettings.radius.getAsInt())));
    }
    // Assign a juvenile only to a follower, never spawn a second entity.
    private static final EntityDataAccessor<Boolean> YOUNG=SynchedEntityData.defineId(GrasslandAnimal.class,EntityDataSerializers.BOOLEAN);
    private int youngTicks;
    private boolean ageAssigned;
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(YOUNG,false);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(key==YOUNG) refreshDimensions();
    }
    void setYoungTicks(int ticks) {
        youngTicks=ticks;
        ageAssigned=true;
        entityData.set(YOUNG,ticks>0);
    }
    @Override public boolean isBaby() { return entityData.get(YOUNG); }
    @Override public float getAgeScale() { return isBaby()?.68f:1f; }
    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if(ageAssigned) tag.putInt("StrataJuvenileTicks",youngTicks);
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if(tag.contains("StrataJuvenileTicks")) {
            setYoungTicks(Math.clamp(tag.getInt("StrataJuvenileTicks"),0,96000));
        }
    }
    private void assignAge(GrasslandAnimal chosen) {
        if(ageAssigned || !wild() || kind!=Species.ZEBRA && kind!=Species.THOMSONS_GAZELLE) return;
        ageAssigned=true;
        if(chosen!=this && !chosen.isBaby() && Math.floorMod(getUUID().hashCode(),100)<SpawnSettings.youngPercent.getAsInt())
            setYoungTicks(SpawnSettings.youngDuration.getAsInt());
    }
    private int guardianCheck=-1;
    private GrasslandAnimal guardian;
    private boolean protects(GrasslandAnimal a,int radius) {
        return a.kind==kind && !a.isBaby() && a.level()==level() && a.wild()
                && distanceToSqr(a)<=radius*radius && loadedBetween(a.blockPosition()) && hasLineOfSight(a);
    }
    boolean sheltered() {
        if(!isBaby()) return false;
        int radius=SpawnSettings.protectRadius.getAsInt();
        if(radius==0) return false;
        if(guardian!=null && protects(guardian,radius)) return true;
        if(guardianCheck==tickCount) return false;
        guardianCheck=tickCount;
        guardian=null;
        for(var a:level().getEntitiesOfClass(GrasslandAnimal.class,getBoundingBox().inflate(radius))) {
            if(protects(a,radius)) { guardian=a; return true; }
        }
        return false;
    }
    @Override boolean preyAllowed(Mob prey) {
        return prey instanceof GrasslandAnimal a && kind.hunts(a.kind) && wild() && a.wild() && level()==a.level()
                && RiverNavigation.REGIONAL_HUNT.get() && RiverNavigation.REGIONAL_FEED.get();
    }

    private boolean mobile() {
        return isAlive() && !isNoAi() && !isLeashed() && !isPassenger() && !isVehicle();
    }
    boolean wild() {
        return getSpawnType()==MobSpawnType.NATURAL && mobile() && !hasCustomName()
                && !isPersistenceRequired();
    }
    GrasslandAnimal elect(Iterable<GrasslandAnimal> nearby) {
        var best=this;
        for(var a:nearby) if(a.kind==kind && a.getId()<best.getId() && a.mobile() && a.wild()==wild() && distanceToSqr(a)<256) best=a;
        return best;
    }
    private boolean follows() {
        return leader!=null && leader.mobile() && leader.wild()==wild() && leader.level()==level() && distanceToSqr(leader)<400;
    }
    private boolean footing(BlockPos p) {
        return clearFooting(p);
    }
    // Sample only the bank at our feet's elevation, at most 16 probes per visit.
    BlockPos bank() {
        for(int i=0;i<16;i++) {
            var d=Direction.from2DDataValue(i%4);
            var p=blockPosition().relative(d,2+i/4);
            if(level().hasChunkAt(p) && level().getFluidState(p.below()).is(FluidTags.WATER)
                    && footing(p.relative(d.getOpposite()))) return p.relative(d.getOpposite());
        }
        return null;
    }
    BlockPos landing(BlockPos p) {
        if(!level().hasChunkAt(p)) return null;
        if(footing(p)) return p;
        for(int step=1;step<=4;step++) {
            if(footing(p.above(step))) return p.above(step);
            if(footing(p.below(step))) return p.below(step);
        }
        return null;
    }
    private boolean travel(BlockPos target,double speed) {
        var p=landing(target);
        return p!=null && level().hasChunksAt(blockPosition().offset(-24,0,-24),blockPosition().offset(24,0,24))
                && navigation.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,speed);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.4));
    }
    @Override boolean holdsGround() {
        return kind==Species.AFRICAN_ELEPHANT || kind==Species.BISON;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if(guardian!=null && guardianCheck+20<tickCount) guardian=null;
        if(youngTicks>0 && --youngTicks==0) setYoungTicks(0);
        boolean natural=wild();
        if(routine(natural,kind.predator() || kind==Species.AFRICAN_ELEPHANT || kind==Species.BISON,
                nocturnal(),alerted()?threat:null)) {
            leader=null;
            food=null;
            return;
        }
        if(!mobile() || hurtTime>0 || isInWater() || isOnFire() || getLastHurtByMob()!=null) {
            leader=null;
            return;
        }
        boolean scan=(tickCount+getId())%40==0;
        threat=null;
        if(natural && (!follows() || distanceToSqr(leader)<16) && graze()) {
            posture(Activity.FEED);
            return;
        }
        food=null;
        posture(Activity.ACTIVE);
        if(follows() && !(kind.predator() && scan)) {
            // Steer locally. Only leaders request routes and search for prey and water.
            double gap=1.8+kind.width;
            if(distanceToSqr(leader)>gap*gap) {
                var step=leader.position().subtract(position()).normalize();
                var next=BlockPos.containing(position().add(step.x,0,step.z));
                if(footing(next) || footing(next.above()) || footing(next.below()))
                    moveControl.setWantedPosition(leader.getX(),leader.getY(),leader.getZ(),leader.alerted()?1.5:1.18);
            }
            return;
        }
        leader=null;
        if(!scan) return;
        var nearby=level().getEntitiesOfClass(GrasslandAnimal.class,getBoundingBox().inflate(16,6,16),GrasslandAnimal::mobile);
        if(kind.predator() && hungry()) warnPrey(nearby);
        var chosen=elect(nearby);
        assignAge(chosen);
        if(chosen!=this) {
            leader=chosen;
            navigation.stop();
            return;
        }
        GrasslandAnimal target=null;
        double best=Double.POSITIVE_INFINITY;
        boolean hunt=kind.predator();
        if(wild() && (!hunt || hungry() && RiverNavigation.REGIONAL_HUNT.get() && RiverNavigation.REGIONAL_FEED.get())) {
            for(var a:nearby) {
                if(!a.wild() || !(hunt?kind.hunts(a.kind):a.kind.hunts(kind))) continue;
                if(distanceToSqr(a)>=225 || !hunt && !a.hungry()) continue;
                double dist=hunt?preyCost(a):distanceToSqr(a);
                if(dist<best && loadedBetween(a.blockPosition()) && hasLineOfSight(a)) { target=a; best=dist; }
            }
        }
        if(target!=null) {
            if(hunt) {
                beginHunt(target);
            } else {
                threat=target;
                alertUntil=tickCount+50;
                posture(Activity.FLEE);
                retreat(target);
            }
            return;
        }
        if(!navigation.isDone()) return;
        if(tickCount>=waterAfter) {
            waterAfter=tickCount+400;
            var shore=bank();
            if(shore!=null) { travel(shore,.85); return; }
        }
        if(random.nextBoolean()) travel(blockPosition().offset(random.nextInt(13)-6,0,random.nextInt(13)-6),.8);
    }
    static void register(IEventBus bus,DeferredRegister.Items items) {
        var types=DeferredRegister.create(Registries.ENTITY_TYPE,"strata");
        for(var k:Species.values()) {
            k.type=types.register(k.id,()->EntityType.Builder.<GrasslandAnimal>of(
                    (type,w)->new GrasslandAnimal(type,w,k),CATEGORY)
                    .sized(k.width,k.height).clientTrackingRange(5).build("strata:"+k.id));
            k.egg=items.register(k.id+"_spawn_egg",()->new DeferredSpawnEggItem(k.type,k.primary,k.secondary,new Item.Properties()));
        }
        types.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->{
            for(var k:Species.values()) e.put(k.type.get(),Mob.createMobAttributes()
                    .add(Attributes.MAX_HEALTH,k.health).add(Attributes.MOVEMENT_SPEED,k.speed).build());
        });
        bus.addListener((RegisterSpawnPlacementsEvent e)->{
            for(var k:Species.values()) e.register(k.type.get(),SpawnPlacementTypes.ON_GROUND,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,(type,w,reason,p,r)->habitat(k,w,p),
                    RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
        bus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.SPAWN_EGGS) for(var k:Species.values()) e.accept(k.egg.get());
        });
    }
}
