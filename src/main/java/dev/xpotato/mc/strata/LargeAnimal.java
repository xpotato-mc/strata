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

final class LargeAnimal extends LandAnimal {
    enum Species {
        BROWN_BEAR(1.55f,1.56f,34,.24,0x73503b,0xb58b60),
        MOOSE(1.52f,2.62f,32,.28,0x624438,0xe3bf83),
        EUROPEAN_BISON(1.66f,1.94f,38,.23,0x80583b,0x493028),
        LEOPARD(.92f,.94f,18,.33,0xd79138,0x291f1b),
        MUSK_OX(1.48f,1.58f,34,.22,0x554336,0xe0c597),
        ARCTIC_FOX(.63f,.69f,10,.34,0xe7ebed,0x25303c),
        CHAMOIS(.91f,1.50f,18,.3,0xa67b4f,0xebdcb5),
        SNOW_LEOPARD(.94f,1f,21,.34,0xbcb8ae,0x403c3c);
        boolean cold() {
            return this==MUSK_OX || this==ARCTIC_FOX || this==CHAMOIS || this==SNOW_LEOPARD;
        }
        boolean predator() { return this==LEOPARD || this==ARCTIC_FOX || this==SNOW_LEOPARD; }
        MobCategory category() { return cold()?SpawnSettings.ALPINE:SpawnSettings.WOODLAND; }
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
        int predators=SpawnSettings.largePredators.getAsInt();
        if(limit<=0 || same<=0 || (k.predator() && predators<=0)) return false;
        for(var a:nearby) {
            if(!a.isAlive() || k.cold()!=a.kind.cold()) continue;
            if(--limit<=0 || (a.kind==k && --same<=0)) return false;
            if(k.predator() && a.kind.predator() && --predators<=0) return false;
        }
        return true;
    }
    static boolean substrate(Species k,BlockState ground) {
        if(ground.is(BlockTags.DIRT) || ground.is(Blocks.MOSS_BLOCK)) return true;
        if(!k.cold()) return false;
        if(ground.is(Blocks.SNOW_BLOCK)) return true;
        return (k==Species.CHAMOIS || k==Species.SNOW_LEOPARD || k==Species.ARCTIC_FOX)
                && (ground.is(BlockTags.BASE_STONE_OVERWORLD) || ground.is(Blocks.GRAVEL) || ground.is(Blocks.CALCITE));
    }
    static boolean habitat(Species k,ServerLevelAccessor w,BlockPos p) {
        if(SpawnSettings.largeLimit.getAsInt()==0 || k.predator() && SpawnSettings.largePredators.getAsInt()==0
                || !w.hasChunkAt(p)) return false;
        if(k.cold()) {
            if(!RiverNavigation.REGIONAL_LIFE.get() || !RiverNavigation.ALPINE.get() || !RiverNavigation.COLD.get()
                    || w.getRawBrightness(p,0)<8 || !w.canSeeSky(p)) return false;
        } else if(!RiverNavigation.LARGE.get() || !RiverNavigation.woodlandLife()) return false;
        if(!substrate(k,w.getBlockState(p.below())) || w.getBrightness(LightLayer.SKY,p)==0
                || !w.getFluidState(p).isEmpty() || w.getBlockState(p).is(Blocks.POWDER_SNOW)) return false;
        int r=SpawnSettings.largeRadius.getAsInt();
        return room(k,w.getLevel().getEntitiesOfClass(LargeAnimal.class,
                new AABB(p).inflate(r,SpawnSettings.largeVertical.getAsInt(),r)));
    }

    static boolean food(Species k,BlockState s) {
        return switch(k) {
            case BROWN_BEAR -> s.is(Blocks.SWEET_BERRY_BUSH) && s.getValue(SweetBerryBushBlock.AGE)>=2;
            case MOOSE -> s.is(BlockTags.LEAVES) || s.is(Blocks.FERN);
            case MUSK_OX, CHAMOIS -> s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.SHORT_GRASS) || s.is(Blocks.FERN);
            case EUROPEAN_BISON -> s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.GRASS_BLOCK);
            case LEOPARD, ARCTIC_FOX, SNOW_LEOPARD -> false;
        };
    }
    private static boolean free(Mob a) {
        return a.isAlive() && !a.isLeashed() && !a.isPassenger() && !a.isVehicle() && !a.isNoAi();
    }
    private static boolean wild(Mob a) {
        return free(a) && a.getSpawnType()==MobSpawnType.NATURAL && !a.hasCustomName()
                && !a.isPersistenceRequired() && !a.isInvulnerable();
    }
    private boolean foraging() {
        return kind.cold()?RiverNavigation.COLD_FOOD.get():RiverNavigation.FORAGE.get();
    }
    private boolean hunting() {
        return kind.predator() && foraging() && RiverNavigation.REGIONAL_HUNT.get()
                && (kind.cold()?RiverNavigation.COLD_HUNT.get():RiverNavigation.LEOPARD_HUNT.get());
    }
    boolean canHunt(Mob a) {
        if(!hunting() || level()!=a.level() || !wild(this) || !wild(a)) return false;
        if(kind==Species.LEOPARD) return a instanceof Wildlife w && w.kind==Wildlife.Species.SIKA_DEER;
        return a instanceof AlpineAnimal alpine && alpine.kind==(kind==Species.ARCTIC_FOX
                ?AlpineAnimal.Species.PIKA:AlpineAnimal.Species.ALPINE_IBEX);
    }
    private boolean hunt() {
        if(!wild(this) || !hunting()) return false;
        Mob target=null;
        double nearest=144;
        Class<? extends Mob> prey=kind.cold()?AlpineAnimal.class:Wildlife.class;
        for(var a:level().getEntitiesOfClass(prey,getBoundingBox().inflate(12,4,12),this::canHunt)) {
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
            int low=kind==Species.EUROPEAN_BISON || kind==Species.MUSK_OX || kind==Species.CHAMOIS?-1:0;
            for(int y=kind==Species.MOOSE?2:0;y>=low;y--) {
                var at=q.above(y);
                if(!food(kind,level().getBlockState(at))) continue;
                if(y!=0 && !level().getBlockState(q).getCollisionShape(level(),q).isEmpty()) continue;
                meal=at;
                posture(Activity.FEED);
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
    @Override boolean holdsGround() {
        return kind==Species.BROWN_BEAR || kind==Species.MOOSE || kind==Species.EUROPEAN_BISON || kind==Species.MUSK_OX;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        boolean nightActive=kind==Species.LEOPARD || kind==Species.SNOW_LEOPARD;
        if(routine(wild(this),kind!=Species.CHAMOIS && kind!=Species.ARCTIC_FOX,nightActive,null)) {
            if(meal!=null) {
                meal=null;
                entityData.set(FEEDING,(byte)0);
            }
            return;
        }
        boolean calm=hurtTime==0 && free(this) && !isInWater() && !isOnFire() && getLastHurtByMob()==null;
        if(meal!=null) {
            if(calm && foraging() && tickCount<restUntil && level().hasChunkAt(meal)
                    && blockPosition().closerThan(meal,3) && food(kind,level().getBlockState(meal))) {
                getLookControl().setLookAt(meal.getX()+.5,meal.getY()+.5,meal.getZ()+.5);
                return;
            }
            meal=null;
            posture(Activity.ACTIVE);
            entityData.set(FEEDING,(byte)0);
        }
        if(!calm || (tickCount+getId())%40!=0) return;
        var p=blockPosition();
        if(!level().hasChunksAt(p.offset(-26,0,-26),p.offset(26,0,26))) return;
        if(foraging() && tickCount>=nextMeal && (kind.predator()?hunt():nibble())) return;
        if(!navigation.isDone()) return;
        if(kind==Species.MOOSE && random.nextInt(3)==0 && approachBank()) return;
        if(kind==Species.EUROPEAN_BISON || kind==Species.MUSK_OX) {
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
                    (type,w)->new LargeAnimal(type,w,k),k.category())
                    .sized(k.width,k.height).clientTrackingRange(5).build("strata:"+k.id));
            k.egg=items.register(k.id+"_spawn_egg",()->new DeferredSpawnEggItem(k.type,k.primary,k.secondary,new Item.Properties()));
        }
        types.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->{
            for(var k:Species.values()) {
                var attributes=Mob.createMobAttributes().add(Attributes.MAX_HEALTH,k.health)
                        .add(Attributes.MOVEMENT_SPEED,k.speed);
                // WalkNodeEvaluator floors maxUpStep when exploring uphill routes.
                if(k==Species.CHAMOIS || k==Species.SNOW_LEOPARD) attributes.add(Attributes.STEP_HEIGHT,2.1);
                e.put(k.type.get(),attributes.build());
            }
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
