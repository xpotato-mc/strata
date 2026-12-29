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

final class AlpineAnimal extends PathfinderMob {
    enum Species {
        GOLDEN_EAGLE(.82f,.85f,12,.23,0x533928,0xc38a45),
        ALPINE_IBEX(.96f,1.48f,20,.28,0x98836e,0x554638),
        PIKA(.38f,.34f,4,.31,0xa88767,0xe3cbab),
        REINDEER(1.18f,1.97f,24,.26,0x75614f,0xe4daca);

        final String id=name().toLowerCase(Locale.ROOT);
        final float width,height;
        final int health,primary,secondary;
        final double speed;
        Supplier<EntityType<AlpineAnimal>> type;
        Supplier<? extends Item> egg;
        Species(float w,float h,int hp,double speed,int a,int b) {
            width=w; height=h; health=hp; this.speed=speed; primary=a; secondary=b;
        }
    }
    final Species kind;
    private static final EntityDataAccessor<Boolean> GLIDING=SynchedEntityData.defineId(AlpineAnimal.class,EntityDataSerializers.BOOLEAN);
    private Vec3 heading,perch;
    private static final int CIRCUIT=64;
    private int remaining,restUntil;

    AlpineAnimal(EntityType<AlpineAnimal> type,Level w,Species kind) {
        super(type,w);
        this.kind=kind;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(GLIDING,false);
    }
    boolean gliding() { return entityData.get(GLIDING); }
    @Override public int getMaxSpawnClusterSize() { return SpawnSettings.max(kind.id); }
    @Override public boolean removeWhenFarAway(double distance) {
        return getSpawnType()==MobSpawnType.NATURAL && distance>128*128;
    }
    private static boolean rock(BlockState b) {
        return b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(Blocks.GRAVEL) || b.is(Blocks.CALCITE)
                || b.is(Blocks.COBBLESTONE) || b.is(Blocks.DIORITE) || b.is(Blocks.GRANITE);
    }
    private static boolean forage(BlockState b) {
        return b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.PODZOL) || b.is(Blocks.MOSS_BLOCK);
    }
    private static boolean open(LevelReader w,BlockPos p) {
        return w.hasChunkAt(p) && w.getBlockState(p).isAir();
    }
    static Direction ledge(LevelReader w,BlockPos feet) {
        for(var d:Direction.Plane.HORIZONTAL) {
            var edge=feet.relative(d);
            if(open(w,edge) && open(w,edge.below()) && open(w,edge.below(2))
                    && open(w,edge.relative(d)) && open(w,edge.relative(d).below())) return d;
        }
        return null;
    }
    static boolean shelter(LevelReader w,BlockPos feet) {
        for(var d:Direction.Plane.HORIZONTAL) {
            var q=feet.relative(d);
            if(w.hasChunkAt(q) && rock(w.getBlockState(q))) return true;
        }
        return false;
    }
    static boolean habitat(Species k,ServerLevelAccessor w,BlockPos p) {
        if(!RiverNavigation.REGIONAL_LIFE.get() || !RiverNavigation.ALPINE.get() || !w.hasChunkAt(p)
                || w.getRawBrightness(p,0)<8 || !w.canSeeSky(p)) return false;
        var feet=w.getBlockState(p);
        if(!feet.isAir() && !feet.is(Blocks.SNOW) && !feet.is(Blocks.SHORT_GRASS)) return false;
        var bed=w.getBlockState(p.below());
        return switch(k) {
            case GOLDEN_EAGLE -> RiverNavigation.BIRDS.get() && rock(bed) && ledge(w,p)!=null;
            case ALPINE_IBEX -> rock(bed) || bed.is(Blocks.GRASS_BLOCK);
            case PIKA -> (rock(bed) || forage(bed)) && shelter(w,p);
            case REINDEER -> forage(bed) || bed.is(Blocks.SNOW_BLOCK);
        };
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.4));
    }
    private boolean safe(BlockPos p) {
        if(!level().hasChunkAt(p)) return false;
        var b=level().getBlockState(p.below());
        if(!b.isFaceSturdy(level(),p.below(),Direction.UP) || b.is(Blocks.POWDER_SNOW)) return false;
        var feet=level().getBlockState(p);
        return (feet.isAir() || feet.is(Blocks.SNOW) || feet.is(Blocks.SHORT_GRASS))
                && (kind==Species.PIKA || open(level(),p.above()));
    }
    int preference(BlockPos p) {
        if(!safe(p)) return -1;
        var ground=level().getBlockState(p.below());
        return switch(kind) {
            case GOLDEN_EAGLE -> ledge(level(),p)!=null?4:1;
            case ALPINE_IBEX -> (rock(ground)?3:1)+(p.getY()>getBlockY()?1:0);
            case PIKA -> shelter(level(),p)?4:1;
            case REINDEER -> forage(ground)?4:1;
        };
    }
    // Never request a route across the edge of the loaded area.
    private boolean route(BlockPos p,double speed) {
        return level().hasChunksAt(blockPosition().offset(-24,0,-24),blockPosition().offset(24,0,24))
                && navigation.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,speed);
    }
    AlpineAnimal leader(Iterable<AlpineAnimal> peers) {
        var first=this;
        for(var a:peers) if(a.kind==Species.REINDEER && a.isAlive() && !a.isLeashed() && !a.isNoAi()
                && !a.isPassenger() && a.getId()<first.getId() && a.hasCustomName()==hasCustomName()
                && a.getSpawnType()==getSpawnType()) first=a;
        return first;
    }
    void launch(Direction d) {
        navigation.stop();
        heading=Vec3.atLowerCornerOf(d.getNormal());
        perch=position();
        remaining=CIRCUIT;
        entityData.set(GLIDING,true);
        setDeltaMovement(heading.scale(.34).add(0,.18,0));
    }
    private void land() {
        entityData.set(GLIDING,false);
        remaining=0;
        restUntil=tickCount+200;
    }
    void glideStep() {
        // Descend out of the cliff, bank, recover height and approach the same ledge.
        // Track the curve with bounded velocity so a collision cannot teleport the eagle.
        double t=(CIRCUIT-remaining+1)*Math.PI/CIRCUIT;
        Vec3 side=new Vec3(-heading.z,0,heading.x);
        Vec3 aim=perch.add(heading.scale(7*Math.sin(t))).add(side.scale(2.2*Math.sin(2*t)))
                .add(0,.37-.95*Math.sin(2*t),0);
        Vec3 delta=aim.subtract(position());
        Vec3 forward=delta.multiply(1,0,1).normalize();
        var next=BlockPos.containing(position().add(forward.scale(1.25)));
        if(--remaining<0 || onGround() || horizontalCollision || !open(level(),next)
                || !open(level(),next.above()) || !level().hasChunkAt(BlockPos.containing(position().add(forward.scale(3))))) {
            land();
            setDeltaMovement(0,Math.min(0,getDeltaMovement().y),0);
            return;
        }
        float yaw=(float)Math.toDegrees(Math.atan2(-forward.x,forward.z));
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        setDeltaMovement(delta.lengthSqr()>.45*.45?delta.normalize().scale(.45):delta);
        fallDistance=0;
    }
    @Override public boolean causeFallDamage(float distance,float multiplier,net.minecraft.world.damagesource.DamageSource source) {
        return kind!=Species.GOLDEN_EAGLE && super.causeFallDamage(distance,multiplier,source);
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if(isInWater() || isOnFire() || isPassenger() || isLeashed() || getLastHurtByMob()!=null) {
            if(gliding()) land();
            return;
        }
        if(gliding()) { glideStep(); return; }
        if((tickCount+getId())%60!=0 || !onGround() || !navigation.isDone()) return;
        if(kind==Species.GOLDEN_EAGLE && level().isDay() && tickCount>=restUntil) {
            var d=ledge(level(),blockPosition());
            if(d!=null) { launch(d); return; }
        }
        if(kind==Species.REINDEER) {
            var first=leader(level().getEntitiesOfClass(AlpineAnimal.class,getBoundingBox().inflate(14,5,14)));
            if(first!=this && distanceToSqr(first)>16) { route(first.blockPosition(),1.08); return; }
        }
        int range=kind==Species.PIKA?3:6;
        BlockPos best=null;
        int score=0;
        for(int i=0;i<6;i++) {
            var base=blockPosition().offset(random.nextInt(2*range+1)-range,0,random.nextInt(2*range+1)-range);
            for(int dy=2;dy>=-2;dy--) {
                var pos=base.above(dy);
                int value=preference(pos);
                if(value<0) continue;
                if(value>score) { best=pos; score=value; }
                break;
            }
        }
        if(best!=null) route(best,kind==Species.PIKA?1.1:.8);
    }
    static void register(IEventBus bus,DeferredRegister.Items items) {
        var types=DeferredRegister.create(Registries.ENTITY_TYPE,"strata");
        for(var k:Species.values()) {
            k.type=types.register(k.id,()->EntityType.Builder.<AlpineAnimal>of(
                    (type,w)->new AlpineAnimal(type,w,k),SpawnSettings.ALPINE)
                    .sized(k.width,k.height).clientTrackingRange(5).build("strata:"+k.id));
            k.egg=items.register(k.id+"_spawn_egg",()->new DeferredSpawnEggItem(k.type,k.primary,k.secondary,new Item.Properties()));
        }
        types.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->{
            for(var k:Species.values()) e.put(k.type.get(),Mob.createMobAttributes()
                    .add(Attributes.STEP_HEIGHT,k==Species.ALPINE_IBEX?2.1:1.0).add(Attributes.MAX_HEALTH,k.health).add(Attributes.MOVEMENT_SPEED,k.speed).build());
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
