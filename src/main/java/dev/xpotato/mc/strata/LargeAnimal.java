package dev.xpotato.mc.strata;

import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.registries.DeferredRegister;

final class LargeAnimal extends PathfinderMob {
    enum Species {
        BROWN_BEAR(1.55f,1.56f,34,.24,0x73503b,0xb58b60),
        MOOSE(1.52f,2.62f,32,.28,0x624438,0xe3bf83),
        EUROPEAN_BISON(1.66f,1.94f,38,.23,0x80583b,0x493028),
        LEOPARD(.92f,.94f,18,.33,0xd79138,0x291f1b);
        final String id=name().toLowerCase(Locale.ROOT);
        final float width,height;
        final int health,primary,secondary;
        final double speed;
        Supplier<EntityType<LargeAnimal>> type;
        Supplier<? extends Item> egg;
        Species(float w,float h,int hp,double speed,int a,int b) {
            width=w; height=h; health=hp; this.speed=speed; primary=a; secondary=b;
        }
    }

    private static final EntityDataAccessor<Byte> FEEDING=SynchedEntityData.defineId(LargeAnimal.class,EntityDataSerializers.BYTE);
    final Species kind;
    private int restUntil,nextMeal;
    private BlockPos meal;
    private float bend;

    LargeAnimal(EntityType<LargeAnimal> type,Level w,Species k) {
        super(type,w);
        kind=k;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(FEEDING,(byte)0);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.5));
    }
    @Override public int getMaxSpawnClusterSize() { return SpawnSettings.max(kind.id); }
    @Override public boolean isMaxGroupSizeReached(int size) { return size>=SpawnSettings.max(kind.id); }
    @Override public boolean removeWhenFarAway(double d) { return d>128*128 && getSpawnType()==MobSpawnType.NATURAL; }

    static boolean room(Species k,Iterable<LargeAnimal> nearby) {
        int limit=SpawnSettings.largeLimit.getAsInt(),same=SpawnSettings.max(k.id);
        if(k==Species.LEOPARD) same=Math.min(same,SpawnSettings.largePredators.getAsInt());
        if(limit<=0 || same<=0) return false;
        for(var a:nearby) {
            if(!a.isAlive()) continue;
            if(--limit<=0 || a.kind==k && --same<=0) return false;
        }
        return true;
    }
    static boolean habitat(Species k,ServerLevelAccessor w,BlockPos p) {
        if(SpawnSettings.largeLimit.getAsInt()==0 || k==Species.LEOPARD && SpawnSettings.largePredators.getAsInt()==0
                || !RiverNavigation.LARGE.get() || !RiverNavigation.woodlandLife() || !w.hasChunkAt(p)) return false;
        var ground=w.getBlockState(p.below());
        if(!(ground.is(BlockTags.DIRT) || ground.is(Blocks.MOSS_BLOCK))
                || w.getBrightness(LightLayer.SKY,p)==0 || !w.getFluidState(p).isEmpty()) return false;
        int r=SpawnSettings.largeRadius.getAsInt();
        return room(k,w.getLevel().getEntitiesOfClass(LargeAnimal.class,
                new AABB(p).inflate(r,SpawnSettings.largeVertical.getAsInt(),r)));
    }

    static boolean food(Species k,BlockState s) {
        return switch(k) {
            case BROWN_BEAR -> s.is(Blocks.SWEET_BERRY_BUSH) && s.getValue(SweetBerryBushBlock.AGE)>=2;
            case MOOSE -> s.is(BlockTags.LEAVES) || s.is(Blocks.FERN);
            case EUROPEAN_BISON -> s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.GRASS_BLOCK);
            case LEOPARD -> false;
        };
    }
    private static boolean free(Mob a) {
        return a.isAlive() && !a.isLeashed() && !a.isPassenger() && !a.isVehicle() && !a.isNoAi();
    }
    private static boolean wild(Mob a) {
        return free(a) && a.getSpawnType()==MobSpawnType.NATURAL && !a.hasCustomName()
                && !a.isPersistenceRequired() && !a.isInvulnerable();
    }
    boolean canHunt(Wildlife a) {
        return kind==Species.LEOPARD && RiverNavigation.FORAGE.get() && RiverNavigation.LEOPARD_HUNT.get()
                && RiverNavigation.REGIONAL_HUNT.get() && a.kind==Wildlife.Species.SIKA_DEER
                && wild(this) && wild(a) && level()==a.level();
    }
    private boolean hunt() {
        if(!wild(this) || !RiverNavigation.LEOPARD_HUNT.get() || !RiverNavigation.REGIONAL_HUNT.get()) return false;
        Wildlife target=null;
        double nearest=144;
        for(var a:level().getEntitiesOfClass(Wildlife.class,getBoundingBox().inflate(12,4,12),this::canHunt)) {
            double d=distanceToSqr(a);
            if(d<nearest && hasLineOfSight(a)) { target=a; nearest=d; }
        }
        if(target==null) return false;
        getLookControl().setLookAt(target,25,20);
        if(nearest<4) {
            navigation.stop();
            if(target.hurt(damageSources().mobAttack(this),4) && !target.isAlive()) nextMeal=tickCount+2400;
        } else navigation.moveTo(target,nearest>36?.72:1.24);
        return true;
    }

    // A local nibble never harvests a crop, breaks foliage or consumes a player's berries.
    boolean nibble() {
        var p=blockPosition();
        for(var d:Direction.Plane.HORIZONTAL) {
            var q=p.relative(d);
            if(!level().hasChunkAt(q)) continue;
            int low=kind==Species.EUROPEAN_BISON?-1:0;
            for(int y=kind==Species.MOOSE?2:0;y>=low;y--) {
                var at=q.above(y);
                if(!food(kind,level().getBlockState(at))) continue;
                if(y!=0 && !level().getBlockState(q).getCollisionShape(level(),q).isEmpty()) continue;
                meal=at;
                restUntil=tickCount+48;
                nextMeal=tickCount+320;
                navigation.stop();
                entityData.set(FEEDING,(byte)(y==2?-1:2));
                return true;
            }
        }
        return false;
    }
    float feedingPose() { return bend; }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide) {
            float goal=entityData.get(FEEDING)*.5f;
            bend+=Math.clamp(goal-bend,-.12f,.12f);
        }
    }
    private boolean approachBank() {
        int attempts=0;
        var p=blockPosition();
        for(int n=2;n<=5;n++) for(var d:Direction.Plane.HORIZONTAL) {
            var q=p.relative(d,n);
            var bank=q.relative(d.getOpposite());
            if(level().getFluidState(q.below()).is(FluidTags.WATER)
                    && level().getBlockState(bank.below()).isFaceSturdy(level(),bank.below(),Direction.UP)
                    && level().getBlockState(bank).getCollisionShape(level(),bank).isEmpty()) {
                if(navigation.moveTo(bank.getX()+.5,bank.getY(),bank.getZ()+.5,.85)) return true;
                if(++attempts>=2) return false;
            }
        }
        return false;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        boolean calm=free(this) && !isInWater() && !isOnFire() && getLastHurtByMob()==null;
        if(meal!=null) {
            if(calm && RiverNavigation.FORAGE.get() && tickCount<restUntil && level().hasChunkAt(meal)
                    && blockPosition().closerThan(meal,3) && food(kind,level().getBlockState(meal))) {
                getLookControl().setLookAt(meal.getX()+.5,meal.getY()+.5,meal.getZ()+.5);
                return;
            }
            meal=null;
            entityData.set(FEEDING,(byte)0);
        }
        if(!calm || (tickCount+getId())%40!=0) return;
        var p=blockPosition();
        if(!level().hasChunksAt(p.offset(-26,0,-26),p.offset(26,0,26))) return;
        if(RiverNavigation.FORAGE.get() && tickCount>=nextMeal && (kind==Species.LEOPARD?hunt():nibble())) return;
        if(!navigation.isDone()) return;
        if(kind==Species.MOOSE && random.nextInt(3)==0 && approachBank()) return;
        if(kind==Species.EUROPEAN_BISON) {
            LargeAnimal lead=this;
            for(var a:level().getEntitiesOfClass(LargeAnimal.class,getBoundingBox().inflate(12,4,12)))
                if(a.kind==kind && free(a) && wild(a)==wild(this) && a.getId()<lead.getId()) lead=a;
            if(lead!=this) {
                if(distanceToSqr(lead)>20) navigation.moveTo(lead,.95);
                return;
            }
        }
        if(random.nextBoolean()) navigation.moveTo(getX()+random.nextInt(13)-6,getY(),getZ()+random.nextInt(13)-6,.8);
    }
    static void register(IEventBus bus,DeferredRegister.Items items) {
        var types=DeferredRegister.create(Registries.ENTITY_TYPE,"strata");
        for(var k:Species.values()) {
            k.type=types.register(k.id,()->EntityType.Builder.<LargeAnimal>of(
                    (type,w)->new LargeAnimal(type,w,k),SpawnSettings.WOODLAND)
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
