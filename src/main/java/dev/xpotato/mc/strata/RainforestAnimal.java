package dev.xpotato.mc.strata;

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
import net.minecraft.core.Direction;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import net.minecraft.tags.FluidTags;

final class RainforestAnimal extends PathfinderMob {
    enum Species {
        TOUCAN(.56f,.69f,8,.2,0x22202b,0xffb52b),
        SLOTH(.68f,.82f,12,.09,0x867362,0xd3bc94),
        TAPIR(1.14f,1.22f,24,.23,0x343039,0xbdb7aa),
        POISON_DART_FROG(.31f,.23f,3,.18,0x1c5ed6,0x151b28),
        BLUE_MORPHO(.38f,.26f,2,.13,0x2282dd,0x212039);

        final String id=name().toLowerCase(Locale.ROOT);
        final float width,height;
        final int health,primary,secondary;
        final double speed;
        Supplier<EntityType<RainforestAnimal>> type;
        Supplier<? extends Item> egg;
        Species(float w,float h,int hp,double speed,int a,int b) {
            width=w; height=h; health=hp; this.speed=speed; primary=a; secondary=b;
        }
        MobCategory category() {
            return this==POISON_DART_FROG || this==BLUE_MORPHO?SpawnSettings.SMALL:SpawnSettings.WOODLAND;
        }
        boolean enabled() {
            return RiverNavigation.RAINFOREST.get() && RiverNavigation.woodlandLife()
                    && (this!=TOUCAN || RiverNavigation.BIRDS.get())
                    && (this!=BLUE_MORPHO || RiverNavigation.INSECTS.get());
        }
    }
    final Species kind;
    private static final EntityDataAccessor<Boolean> SUSPENDED=SynchedEntityData.defineId(RainforestAnimal.class,EntityDataSerializers.BOOLEAN);
    private BlockPos destination;
    private int remaining,restUntil,searchRow;

    RainforestAnimal(EntityType<RainforestAnimal> type,Level w,Species kind) {
        super(type,w);
        this.kind=kind;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SUSPENDED,false);
    }
    boolean suspended() { return entityData.get(SUSPENDED); }
    @Override protected double getDefaultGravity() { return suspended() && !isNoAi()?0:super.getDefaultGravity(); }
    @Override public int getMaxSpawnClusterSize() { return SpawnSettings.max(kind.id); }
    @Override public boolean removeWhenFarAway(double distance) {
        return getSpawnType()==MobSpawnType.NATURAL && (kind.category()==SpawnSettings.SMALL || distance>128*128);
    }
    @Override public boolean causeFallDamage(float distance,float multiplier,net.minecraft.world.damagesource.DamageSource source) {
        return kind!=Species.TOUCAN && kind!=Species.BLUE_MORPHO && super.causeFallDamage(distance,multiplier,source);
    }
    @Override protected void registerGoals() { goalSelector.addGoal(0,new FloatGoal(this)); }

    private static boolean canopy(BlockState state) {
        return state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES);
    }
    private static boolean floor(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(Blocks.MUD) || state.is(Blocks.MOSS_BLOCK);
    }
    static Direction trunk(LevelReader w,BlockPos p) {
        for(var d:Direction.Plane.HORIZONTAL) {
            var q=p.relative(d);
            if(w.hasChunkAt(q) && w.getBlockState(q).is(BlockTags.LOGS)
                    && (w.getBlockState(q.above()).is(BlockTags.LOGS) || w.getBlockState(q.below()).is(BlockTags.LOGS))) return d;
        }
        return null;
    }
    static boolean bank(LevelReader w,BlockPos p) {
        for(var d:Direction.Plane.HORIZONTAL) {
            var q=p.below().relative(d);
            if(w.hasChunkAt(q) && w.getFluidState(q).is(FluidTags.WATER)) return true;
        }
        return false;
    }
    // The same layer rules govern natural spawning and voluntary movement.
    static boolean layer(Species k,LevelReader w,BlockPos p) {
        if(!w.hasChunkAt(p) || w.isOutsideBuildHeight(p)) return false;
        var feet=w.getBlockState(p);
        if(!feet.isAir() && !feet.is(Blocks.SHORT_GRASS) && !feet.is(Blocks.FERN)) return false;
        var below=w.getBlockState(p.below());
        return switch(k) {
            case TOUCAN -> canopy(below) && w.getBlockState(p.above()).isAir();
            case SLOTH -> feet.isAir() && trunk(w,p)!=null && w.getBlockState(p.below()).isAir();
            case TAPIR -> floor(below) && w.getBlockState(p.above()).isAir();
            case POISON_DART_FROG -> floor(below) && (bank(w,p) || !w.canSeeSky(p));
            case BLUE_MORPHO -> feet.isAir() && (canopy(below) || below.is(BlockTags.FLOWERS)
                    || floor(below) || w.getBlockState(p.below(2)).is(BlockTags.LEAVES));
        };
    }
    static boolean habitat(Species k,ServerLevelAccessor w,BlockPos p) {
        return k.enabled() && layer(k,w,p) && w.getBrightness(LightLayer.SKY,p)>0;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if(isPassenger() || isLeashed() || isInWater() || isOnFire()) {
            stopMotion();
            return;
        }
        if(kind==Species.SLOTH) { climb(); return; }
        if(destination!=null) { fly(); return; }
        if(tickCount<restUntil || (tickCount+getId())%20!=0 || !navigation.isDone()) return;
        restUntil=tickCount+40+random.nextInt(41);
        if(kind==Species.TOUCAN || kind==Species.BLUE_MORPHO) {
            if(onGround() && (!level().isDay() || level().isRaining())
                    && (kind!=Species.TOUCAN || layer(kind,level(),blockPosition()))) return;
            var spot=choose();
            if(spot!=null) startFlight(spot);
        } else if(onGround()) {
            var spot=choose();
            if(spot==null) return;
            if(kind==Species.TAPIR) {
                if(level().hasChunksAt(blockPosition().offset(-25,0,-25),blockPosition().offset(25,0,25)))
                    navigation.moveTo(spot.getX()+.5,spot.getY(),spot.getZ()+.5,.9);
            } else {
                var v=Vec3.atBottomCenterOf(spot).subtract(position()).multiply(1,0,1);
                if(v.lengthSqr()>.1) {
                    face(v);
                    setDeltaMovement(v.normalize().scale(.19).add(0,.32,0));
                }
            }
        }
    }

    private void face(Vec3 v) {
        float angle=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
        setYRot(angle); setYBodyRot(angle); setYHeadRot(angle);
    }
    private void stopMotion() {
        if(suspended()) entityData.set(SUSPENDED,false);
        destination=null;
    }
    void climb() {
        var p=blockPosition();
        var d=trunk(level(),p);
        if(d==null) {
            stopMotion();
            if(onGround() && navigation.isDone() && (tickCount+getId())%20==0) {
                var q=nextTrunk();
                if(q!=null && level().hasChunksAt(p.offset(-25,0,-25),p.offset(25,0,25)))
                    navigation.moveTo(q.getX()+.5,q.getY(),q.getZ()+.5,1);
            }
            return;
        }
        if(!suspended()) {
            navigation.stop();
            remaining=0;
            entityData.set(SUSPENDED,true);
        }
        var toward=Vec3.atLowerCornerOf(d.getNormal());
        face(toward);
        if(remaining--<=0) {
            destination=null;
            remaining=40+random.nextInt(61);
            int sign=random.nextBoolean()?1:-1;
            for(int i=0;i<2;i++,sign=-sign) {
                var q=p.above(sign);
                if(layer(kind,level(),q) && trunk(level(),q)==d) { destination=q; break; }
            }
        }
        var grip=Vec3.atBottomCenterOf(p).add(toward.scale(.14));
        double dy=destination==null?0:Math.clamp(destination.getY()-getY(),-.026,.026);
        if(destination!=null && (!level().getBlockState(destination).isAir() || trunk(level(),destination)!=d)) {
            destination=null;
            dy=0;
        }
        setDeltaMovement(Math.clamp(grip.x-getX(),-.04,.04),dy,Math.clamp(grip.z-getZ(),-.04,.04));
        fallDistance=0;
    }
    // Check one row per second, rather than a full area every tick.
    BlockPos nextTrunk() {
        int dz=searchRow-5;
        searchRow=(searchRow+1)%11;
        for(int dx=-5;dx<=5;dx++) {
            var base=blockPosition().offset(dx,0,dz);
            if(!level().hasChunkAt(base)) continue;
            for(int dy=-1;dy<=1;dy++) {
                var q=base.above(dy);
                if(level().getBlockState(q).isAir() && floor(level().getBlockState(q.below()))
                        && trunk(level(),q)!=null) return q;
            }
        }
        return null;
    }
    BlockPos treetop(BlockPos base) {
        if(!level().hasChunkAt(base)) return null;
        var top=level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,base);
        int rise=top.getY()-getBlockY();
        return rise>2 && rise<=32 && layer(Species.TOUCAN,level(),top)?top:null;
    }
    // At most 8 columns per decision. No block or path access in unloaded chunks.
    BlockPos choose() {
        int range=switch(kind) { case TOUCAN -> 7; case TAPIR -> 5; case BLUE_MORPHO -> 3; default -> 2; };
        BlockPos fallback=null;
        for(int i=0;i<8;i++) {
            var base=blockPosition().offset(random.nextInt(2*range+1)-range,0,random.nextInt(2*range+1)-range);
            if(base.equals(blockPosition()) || !level().hasChunkAt(base)) continue;
            if(kind==Species.TOUCAN) {
                var top=treetop(base);
                if(top!=null) return top;
            }
            for(int dy=kind==Species.POISON_DART_FROG?0:2;dy>=-2;dy--) {
                var p=base.above(dy);
                if(!layer(kind,level(),p)) continue;
                if(kind!=Species.TAPIR || bank(level(),p)) return p;
                fallback=p;
                break;
            }
        }
        return fallback;
    }
    void startFlight(BlockPos p) {
        restUntil=tickCount+100;
        destination=p.immutable();
        remaining=kind==Species.TOUCAN?180:80;
        entityData.set(SUSPENDED,true);
    }
    void fly() {
        if(--remaining<=0 || !layer(kind,level(),destination) || horizontalCollision) {
            stopMotion(); return;
        }
        var delta=Vec3.atBottomCenterOf(destination).subtract(position());
        double reach=delta.horizontalDistance();
        if(delta.lengthSqr()<.025) { setDeltaMovement(Vec3.ZERO); stopMotion(); return; }
        double speed=kind==Species.TOUCAN?.24:.12;
        if(kind==Species.TOUCAN && delta.y>1) {
            delta=new Vec3(0,delta.y,0);
        } else if(reach>.6) {
            double lift=kind==Species.BLUE_MORPHO?.35+.22*Math.sin(tickCount*.45):.6;
            delta=new Vec3(delta.x,Math.max(0,delta.y+lift),delta.z);
        }
        var step=delta.normalize().scale(Math.min(speed,delta.length()));
        var box=getBoundingBox().expandTowards(step);
        if(!level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                || !level().noCollision(this,box)) { stopMotion(); return; }
        if(step.horizontalDistance()>.001) face(step);
        setDeltaMovement(step);
        fallDistance=0;
    }
    static void register(IEventBus bus,DeferredRegister.Items items) {
        var types=DeferredRegister.create(Registries.ENTITY_TYPE,"strata");
        for(var k:Species.values()) {
            k.type=types.register(k.id,()->EntityType.Builder.<RainforestAnimal>of(
                    (type,w)->new RainforestAnimal(type,w,k),k.category())
                    .sized(k.width,k.height).clientTrackingRange(5).build("strata:"+k.id));
            k.egg=items.register(k.id+"_spawn_egg",()->new DeferredSpawnEggItem(k.type,k.primary,k.secondary,new Item.Properties()));
        }
        types.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->{
            for(var k:Species.values()) e.put(k.type.get(),Mob.createMobAttributes()
                    .add(Attributes.MAX_HEALTH,k.health).add(Attributes.MOVEMENT_SPEED,k.speed).build());
        });
        bus.addListener((RegisterSpawnPlacementsEvent e)->{
            for(var k:Species.values()) e.register(k.type.get(),SpawnPlacementTypes.NO_RESTRICTIONS,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,(type,w,reason,p,r)->habitat(k,w,p),
                    RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
        bus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.SPAWN_EGGS) for(var k:Species.values()) e.accept(k.egg.get());
        });
    }
}
