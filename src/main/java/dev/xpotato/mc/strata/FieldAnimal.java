package dev.xpotato.mc.strata;

import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Short, local flights and shoreline excursions. No persistent target or path cache. */
final class FieldAnimal extends PathfinderMob {
    enum Habitat { WOODS, WATER_EDGE }
    enum Species {
        GREAT_SPOTTED_WOODPECKER(Habitat.WOODS,.41f,.58f,0x242430,0xd73b32),
        JAPANESE_TIT(Habitat.WOODS,.32f,.39f,0x849646,0xf2ebc5),
        URAL_OWL(Habitat.WOODS,.58f,.83f,0x77634e,0xe9dfc6),
        MALLARD(Habitat.WATER_EDGE,.52f,.53f,0x205f49,0xeeb84c),
        RED_CROWNED_CRANE(Habitat.WATER_EDGE,.71f,1.55f,0xedede8,0xb12a29),
        BLACK_TAILED_GULL(Habitat.WATER_EDGE,.52f,.60f,0xeeeeea,0xf6bf42),
        BROWN_DIPPER(Habitat.WATER_EDGE,.36f,.43f,0x50392e,0x74523c),
        COMMON_KINGFISHER(Habitat.WATER_EDGE,.36f,.43f,0x0087ac,0xf99030),
        GREY_HERON(Habitat.WATER_EDGE,.61f,1.32f,0x798da4,0xf3bc48),
        EURASIAN_OTTER(Habitat.WATER_EDGE,.63f,.49f,0x674131,0xd8b58a),
        EURASIAN_BEAVER(Habitat.WATER_EDGE,.78f,.68f,0x79503a,0x48332c),
        SALTWATER_CROCODILE(Habitat.WATER_EDGE,1.34f,.56f,0x657342,0xb3ae75),
        GREATER_FLAMINGO(Habitat.WATER_EDGE,.71f,1.56f,0xffadab,0xf76a79),
        CAPYBARA(Habitat.WATER_EDGE,.86f,.87f,0xa77345,0x57362a),
        DRAGONFLY(Habitat.WATER_EDGE,.28f,.18f,0x237989,0xadf2dd),
        FIREFLY(Habitat.WATER_EDGE,.19f,.16f,0x342f29,0xd7fa58);
        final String id=name().toLowerCase(Locale.ROOT);
        final Habitat habitat;
        final float width,height;
        final int shell,spots;
        Supplier<EntityType<FieldAnimal>> type;
        Supplier<Item> egg;
        Species(Habitat habitat,float width,float height,int shell,int spots) {
            this.habitat=habitat; this.width=width; this.height=height; this.shell=shell; this.spots=spots;
        }
        boolean insect() { return this==DRAGONFLY || this==FIREFLY; }
        boolean bank() { return this==EURASIAN_BEAVER || this==SALTWATER_CROCODILE || this==GREATER_FLAMINGO || this==CAPYBARA; }
        boolean flies() { return this!=EURASIAN_OTTER && (!bank() || this==GREATER_FLAMINGO); }
        MobCategory category() { return insect()?SpawnSettings.SMALL:habitat==Habitat.WOODS?SpawnSettings.WOODLAND:SpawnSettings.REGIONAL; }
        boolean enabled() {
            if(bank() && !RiverNavigation.BANK_LIFE.get()) return false;
            if(habitat==Habitat.WOODS && !RiverNavigation.woodlandLife()) return false;
            return insect()?RiverNavigation.INSECTS.get():flies()?RiverNavigation.BIRDS.get():RiverNavigation.freshwater();
        }
        boolean active(long time,boolean rain) {
            int t=Math.floorMod(time,24000);
            if(this==FIREFLY) return !rain && t>=12000 && t<18000;
            if(this==URAL_OWL) return t>=12000 && t<23000;
            if(this==EURASIAN_BEAVER) return t>=11500 || t<1500;
            if(this==SALTWATER_CROCODILE) return true;
            if(this==CAPYBARA) return t<4500 || (t>=9500 && t<14500);
            if(this==EURASIAN_OTTER) return true;
            return t<12500 && (!rain || !insect());
        }
    }

    private static final EntityDataAccessor<Boolean> FLYING=SynchedEntityData.defineId(FieldAnimal.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FEEDING=SynchedEntityData.defineId(FieldAnimal.class,EntityDataSerializers.BOOLEAN);
    boolean feeding() { return entityData.get(FEEDING); }
    private int mealUntil,nextMeal;
    private MarineAnimal prey;
    @Override public int getMaxSpawnClusterSize() { return kind.bank()?SpawnSettings.max(kind.id):SpawnSettings.cluster(kind.id,super.getMaxSpawnClusterSize()); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FLYING,false);
        builder.define(FEEDING,false);
    }
    boolean flying() { return entityData.get(FLYING); }
    @Override protected double getDefaultGravity() {
        return flying() && !isNoAi()?0:super.getDefaultGravity();
    }

    final Species kind;
    // Like passive livestock, retain birds and otters between visits. Ambient
    // insects follow the vanilla distance rules and can repopulate at runtime.
    @Override public boolean removeWhenFarAway(double distanceSquared) { return kind.insect(); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if(youngTicks>0) tag.putInt("StrataJuvenile",youngTicks);
        if(flying()) tag.putBoolean("StrataFlying",true);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if(kind.habitat==Habitat.WOODS) juvenile(tag.getInt("StrataJuvenile"));
        entityData.set(FLYING,kind.flies() && tag.getBoolean("StrataFlying"));
    }

    private static final net.minecraft.resources.ResourceLocation YOUNG=net.minecraft.resources.ResourceLocation.parse("strata:fledgling");
    int youngTicks;
    private void juvenile(int time) {
        youngTicks=Math.clamp(time,0,24000);
        var scale=getAttribute(Attributes.SCALE);
        if(youngTicks==0) scale.removeModifier(YOUNG);
        else scale.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                YOUNG,-.36,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        refreshDimensions();
    }
    void fledge(int time) {
        juvenile(time);
        entityData.set(FLYING,true);
    }
    private Vec3 target;
    private int remaining,rest,misses,perchCooldown;
    FieldAnimal(EntityType<? extends FieldAnimal> type,Level world,Species kind) {
        super(type,world);
        this.kind=kind;
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
    }

    static boolean waterEdge(LevelReader w,BlockPos p) {
        for(Direction d:Direction.Plane.HORIZONTAL) for(int i=1;i<=4;i++) {
            var q=p.relative(d,i);
            if(!w.hasChunkAt(q)) break;
            if(w.getFluidState(q).is(FluidTags.WATER) || w.getFluidState(q.below()).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    // Short sightlines from a bank. Never search through a wall or under a solid shelf.
    static boolean dipperBank(LevelReader w,BlockPos floor) {
        var soil=w.getBlockState(floor);
        if(!soil.is(BlockTags.DIRT) && !soil.is(BlockTags.BASE_STONE_OVERWORLD)
                && !soil.is(net.minecraft.world.level.block.Blocks.GRAVEL)) return false;
        for(Direction d:Direction.Plane.HORIZONTAL) for(int i=1;i<=4;i++) {
            var q=floor.relative(d,i);
            if(!w.hasChunkAt(q) || !w.getBlockState(q.above()).isAir()) break;
            for(int drop=0;drop<=3;drop++) {
                var state=w.getBlockState(q.below(drop));
                if(state.getFluidState().is(FluidTags.WATER) && state.is(net.minecraft.world.level.block.Blocks.WATER)) return true;
                if(!state.isAir()) break;
            }
        }
        return false;
    }

    static boolean habitat(Species k,ServerLevelAccessor w,BlockPos p) {
        if(!w.hasChunkAt(p) || !w.getBlockState(p).isAir() || !w.getBlockState(p.above()).isAir()
                || w.getBrightness(LightLayer.SKY,p)<6) return false;
        if(k.insect()) {
            for(int i=0;i<2 && w.getBlockState(p.below()).isAir();i++) p=p.below();
            if(w.getBiome(p).value().getBaseTemperature()<.3f) return false;
            if(w.getFluidState(p.below()).is(FluidTags.WATER)) return true;
        }
        var soil=w.getBlockState(p.below());
        if(!soil.isFaceSturdy(w,p.below(),Direction.UP) && !soil.is(BlockTags.LEAVES)) return false;
        if(k.bank()) return Banks.site(k,w,p);
        if((k==Species.MALLARD || k==Species.RED_CROWNED_CRANE) && (soil.is(Strata.PEAT.get()) || soil.is(Strata.MAT.get())))
            return waterEdge(w,p.below());
        if(k==Species.BROWN_DIPPER) return dipperBank(w,p.below());
        if(k.habitat==Habitat.WOODS)
            return soil.is(BlockTags.LOGS) || soil.is(BlockTags.LEAVES) || soil.is(BlockTags.DIRT);
        return (soil.is(BlockTags.DIRT) || soil.is(BlockTags.SAND) || soil.is(net.minecraft.world.level.block.Blocks.GRAVEL)
                || soil.is(net.minecraft.world.level.block.Blocks.CLAY) || soil.is(net.minecraft.world.level.block.Blocks.MUD))
                && waterEdge(w,p.below());
    }

    @Override protected void checkFallDamage(double dy,boolean landed,BlockState state,BlockPos p) {
        if(!kind.flies()) super.checkFallDamage(dy,landed,state,p);
    }

    // A straight flight may cross a chunk corner. Include the animal's width.
    boolean loaded(Vec3 end) {
        var box=getBoundingBox().expandTowards(end.subtract(position()));
        return level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ));
    }

    // At most once per 80 ticks, at most 25 columns. Never request a chunk for a perch.
    Vec3 perch() {
        if(!kind.flies() || (kind.habitat!=Habitat.WOODS && kind!=Species.COMMON_KINGFISHER)) return null;
        Vec3 best=null;
        double score=Double.POSITIVE_INFINITY;
        var origin=blockPosition();
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
            var p=origin.offset(x,2,z);
            if(!loaded(Vec3.atBottomCenterOf(p))) continue;
            for(int y=0;y<5;y++,p=p.below()) {
                var support=level().getBlockState(p);
                boolean hollow=support.is(Strata.HOLLOW.get());
                boolean twig=support.is(Strata.TWIG.get());
                Vec3 end;
                int cost;
                if(hollow || twig) {
                    if(hollow && kind.habitat!=Habitat.WOODS) continue;
                    if(hollow) {
                        int n=support.getValue(Hollow.BROOD);
                        if(n!=0 && (Hollow.resident(n)!=kind || youngTicks>0)) continue;
                    }
                    if(!level().isEmptyBlock(p.above())) continue;
                    end=Vec3.atBottomCenterOf(p).add(0,hollow?.25:11.0/16,0);
                    cost=hollow?0:64;
                } else {
                    var axis=net.minecraft.world.level.block.RotatedPillarBlock.AXIS;
                    if(!support.is(BlockTags.LOGS) || !support.hasProperty(axis)
                            || support.getValue(axis)==Direction.Axis.Y) continue;
                    var surface=level().getBlockState(p.above());
                    boolean nest=surface.is(Strata.NEST.get());
                    if(!(surface.isAir() || nest) || !level().isEmptyBlock(p.above(2))) continue;
                    end=Vec3.atBottomCenterOf(p.above()).add(0,nest?.25:0,0);
                    cost=nest?32:64;
                }
                double distance=end.distanceToSqr(position());
                if(distance<.09 || distance+cost>=score) continue;
                if(kind==Species.COMMON_KINGFISHER && !waterEdge(level(),p)) continue;
                if(level().clip(new net.minecraft.world.level.ClipContext(getEyePosition(),end.add(0,.2,0),
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this))
                        .getType()!=net.minecraft.world.phys.HitResult.Type.MISS) continue;
                best=end;
                score=distance+cost;
            }
        }
        return best;
    }

    private Vec3 choose(boolean alarm,Vec3 away,boolean resting) {
        var origin=blockPosition();
        if(!alarm && perchCooldown==0 && (resting || random.nextBoolean())) {
            perchCooldown=80;
            var branch=perch();
            if(branch!=null) return branch;
        }
        int radius=kind.insect()?3:kind.flies()?7:4;
        Vec3 fallback=null;
        for(int i=0;i<6;i++) {
            int dx=random.nextInt(radius*2+1)-radius,dz=random.nextInt(radius*2+1)-radius;
            if(dx*dx+dz*dz<2 || alarm && dx*away.x+dz*away.z<0) continue;
            var p=origin.offset(dx,kind.flies()?(kind.insect()?2:4):1,dz);
            if(!loaded(Vec3.atBottomCenterOf(p))) continue;
            for(int j=0;j<(kind.flies()?9:4);j++,p=p.below()) {
                if(level().isOutsideBuildHeight(p) || !level().getBlockState(p).isAir()
                        || !level().getBlockState(p.above()).isAir()) continue;
                var base=level().getBlockState(p.below());
                boolean water=base.getFluidState().is(FluidTags.WATER);
                boolean branch=base.is(BlockTags.LEAVES) || base.is(BlockTags.LOGS);
                if(!water && !branch && !base.isFaceSturdy(level(),p.below(),Direction.UP)) continue;
                var pos=Vec3.atBottomCenterOf(p);
                if(alarm && kind.flies()) return pos.add(0,2,0);
                if(water && kind.habitat==Habitat.WATER_EDGE) {
                    if(kind==Species.GREATER_FLAMINGO) {
                        if(Banks.shallow(level(),p.below())) return pos.add(0,-1,0);
                        continue;
                    }
                    if(kind.bank() && !base.is(net.minecraft.world.level.block.Blocks.WATER)) continue;
                    if(!kind.flies()) return pos.add(0,kind==Species.CAPYBARA?-.48:-.32,0);
                    if(kind==Species.MALLARD && base.is(net.minecraft.world.level.block.Blocks.WATER)
                            && base.getFluidState().isSource()) return pos.add(0,-.22,0);
                    if(kind==Species.GREY_HERON || kind==Species.RED_CROWNED_CRANE || resting) continue;
                    return pos.add(0,(kind==Species.COMMON_KINGFISHER || kind==Species.BROWN_DIPPER)?.12:.6+random.nextDouble(),0);
                }
                if(water) continue;
                if(branch && kind.habitat==Habitat.WOODS) return pos;
                if(misses<2 && kind.habitat==Habitat.WATER_EDGE && !(kind==Species.BROWN_DIPPER
                        ?dipperBank(level(),p.below()):waterEdge(level(),p.below()))) continue;
                fallback=pos;
                break;
            }
        }
        return fallback;
    }

    // Recheck ownership and visibility before contact; do not keep a pursuit across unloads.
    private boolean fishing() {
        boolean bird=kind==Species.COMMON_KINGFISHER;
        if(prey==null && target==null && tickCount>=nextMeal && (getId()+tickCount)%40==0) {
            prey=Banks.findFish(this);
            if(prey!=null) remaining=bird?24:15;
        }
        if(prey==null) return false;
        if(--remaining<=0 || !Banks.canCatch(this,prey) || !prey.isInWater() || distanceToSqr(prey)>64
                || !loaded(prey.position()) || !hasLineOfSight(prey) || getAirSupply()<100) {
            prey=null;
            nextMeal=tickCount+80;
            return false;
        }
        Vec3 delta=prey.position().subtract(position());
        if(delta.lengthSqr()<(bird?.64:1.44)) {
            prey.hurt(damageSources().mobAttack(this),bird?3:6);
            nextMeal=tickCount+1200;
            prey=null;
            rest=0;
            if(bird) {
                entityData.set(FLYING,true);
                setDeltaMovement(0,.32,0);
                perchCooldown=0;
            }
            return true;
        }
        if(bird) entityData.set(FLYING,true);
        setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        setYBodyRot(getYRot());
        Vec3 move=delta.normalize().scale(bird?.42:.33);
        setDeltaMovement(!bird && !isInWater()?new Vec3(move.x,getDeltaMovement().y,move.z):move);
        return true;
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if(youngTicks>0 && --youngTicks==0) juvenile(0);
        if(isLeashed() || isPassenger()) {
            target=null; prey=null; entityData.set(FLYING,false); entityData.set(FEEDING,false); return;
        }
        if((kind==Species.COMMON_KINGFISHER || kind==Species.SALTWATER_CROCODILE) && fishing()) return;
        if(feeding() && (tickCount>=mealUntil || !RiverNavigation.BANK_FOOD.get()
                || getLastHurtByMob()!=null || (kind==Species.GREATER_FLAMINGO && !isInWater()))) entityData.set(FEEDING,false);
        boolean wading=kind==Species.GREATER_FLAMINGO && isInWater() && !isUnderWater()
                && (onGround() || Banks.shallow(level(),blockPosition()));
        boolean afloat=kind==Species.MALLARD && isInWater() && !isUnderWater();
        if(isInWater() && !afloat && !wading && (kind.flies() || getAirSupply()<100)) {
            target=null;
            entityData.set(FLYING,kind.flies());
            setDeltaMovement(getDeltaMovement().x,.18,getDeltaMovement().z);
            return;
        }
        if(kind.habitat==Habitat.WOODS && youngTicks==0 && level() instanceof net.minecraft.server.level.ServerLevel server) {
            var at=blockPosition();
            var s=server.getBlockState(at);
            if(s.is(Strata.HOLLOW.get()) && Hollow.attending(this,at)) {
                boolean holding=Hollow.resident(s.getValue(Hollow.BROOD))==kind && Hollow.enabled(server,kind);
                if((tickCount+getId())%20==0) {
                    if(s.getValue(Hollow.BROOD)!=0) Hollow.ensureTick(server,at,s);
                    else holding=Hollow.settle(server,this,at,s);
                }
                if(holding && getLastHurtByMob()==null) {
                    target=null;
                    entityData.set(FLYING,false);
                    setDeltaMovement(Vec3.ZERO);
                    setYRot(s.getValue(TreeDetail.FACE).toYRot());
                    setYBodyRot(getYRot());
                    return;
                }
            }
        }
        if(rest>0) rest--;
        if(perchCooldown>0) perchCooldown--;
        if(target==null && (tickCount+getId())%10==0) {
            var player=level().getNearestPlayer(getX(),getY(),getZ(),kind.insect()?1.5:4,true);
            boolean scared=player!=null && !player.isShiftKeyDown();
            boolean active=kind.active(level().getDayTime(),level().isRainingAt(blockPosition()));
            if(scared) entityData.set(FEEDING,false);
            if(kind.bank() && !scared && active && tickCount>=nextMeal && RiverNavigation.BANK_FOOD.get()
                    && kind!=Species.SALTWATER_CROCODILE && getLastHurtByMob()==null && (tickCount+getId())%40==0
                    && (onGround() || wading) && Banks.forage(this)) {
                entityData.set(FEEDING,true);
                mealUntil=tickCount+(kind==Species.EURASIAN_BEAVER?180:55);
                nextMeal=tickCount+300;
                // Carry a branch while moving. Grazers stay still until the animation ends.
                if(kind!=Species.EURASIAN_BEAVER) rest=55;
                else rest=0;
            }
            if(scared || rest==0 && (active || flying())) {
                if(!scared && (kind==Species.CAPYBARA || kind==Species.GREATER_FLAMINGO) && Banks.wild(this))
                    target=Banks.join(this);
                if(target==null) target=choose(scared,scared?position().subtract(player.position()):Vec3.ZERO,!active);
                if(target==null && flying()) {
                    misses=Math.min(3,misses+1);
                    // Descend toward a visible landing surface in the current column.
                    // Stay clear of water, including when no bank is in reach.
                    if(misses>=2) for(int i=1;i<=12;i++) {
                        var p=blockPosition().below(i);
                        var state=level().getBlockState(p);
                        if(state.isAir()) continue;
                        if(state.isFaceSturdy(level(),p,Direction.UP) || state.is(BlockTags.LEAVES))
                            target=Vec3.atBottomCenterOf(p.above());
                        break;
                    }
                } else misses=0;
                remaining=60;
                rest=kind==Species.SALTWATER_CROCODILE?180:kind==Species.GREY_HERON?140:kind.insect()?12:40+random.nextInt(70);
            }
        }
        if(wading && target==null) entityData.set(FLYING,false);
        if(kind.bank() && !kind.flies() && isInWater() && target==null) {
            var drift=getDeltaMovement().scale(.65);
            double depth=kind==Species.CAPYBARA?.48:kind==Species.SALTWATER_CROCODILE?.39:.3;
            setDeltaMovement(drift.x,Math.clamp((getFluidHeight(FluidTags.WATER)-depth)*.35+.02,-.05,.1),drift.z);
            return;
        }
        if(afloat && target==null) {
            entityData.set(FLYING,false);
            var drift=getDeltaMovement().scale(.65);
            setDeltaMovement(drift.x,Math.clamp((getFluidHeight(FluidTags.WATER)-.18)*.35+.02,-.04,.10),drift.z);
            return;
        }
        if(target==null) {
            if(flying()) {
                if(onGround()) entityData.set(FLYING,false);
                else setDeltaMovement(getDeltaMovement().scale(.5));
            }
            return;
        }
        Vec3 diff=target.subtract(position());
        if(--remaining<=0 || diff.lengthSqr()<.09 || !loaded(target)) {
            target=null;
            if(kind.flies()) {
                var below=blockPosition().below();
                var feet=level().getBlockState(blockPosition());
                boolean land=feet.is(Strata.TWIG.get()) || feet.is(Strata.HOLLOW.get())
                        || level().hasChunkAt(below) && (level().getBlockState(below).is(BlockTags.LEAVES)
                        || level().getBlockState(below).isFaceSturdy(level(),below,Direction.UP));
                entityData.set(FLYING,!land && !afloat && !wading);
                setDeltaMovement(Vec3.ZERO);
            }
            return;
        }
        boolean paddle=afloat && Math.abs(diff.y)<.36 && !horizontalCollision;
        boolean stride=(kind==Species.RED_CROWNED_CRANE || kind==Species.GREATER_FLAMINGO) && onGround() && !horizontalCollision
                && Math.abs(diff.y)<.35 && diff.lengthSqr()<16;
        double speed=paddle?.09:stride?.10:kind.insect()?.12:kind.flies()?.24:.16;
        Vec3 move=diff.normalize().scale(speed);
        if(paddle || stride) {
            entityData.set(FLYING,false);
            move=new Vec3(move.x,paddle?Math.clamp(diff.y*.3+.02,-.04,.1):getDeltaMovement().y,move.z);
        } else if(kind.flies()) {
            entityData.set(FLYING,true);
            if(onGround() || horizontalCollision) move=new Vec3(move.x,.28,move.z);
        } else if(!isInWater()) {
            move=new Vec3(move.x,horizontalCollision && onGround()?.38:getDeltaMovement().y,move.z);
        }
        setYRot((float)Math.toDegrees(Math.atan2(-move.x,move.z)));
        setYBodyRot(getYRot());
        setDeltaMovement(move);
    }
    static void register(IEventBus bus,DeferredRegister.Items items) {
        var types=DeferredRegister.create(Registries.ENTITY_TYPE,"strata");
        for(var k:Species.values()) {
            k.type=types.register(k.id,()->EntityType.Builder.<FieldAnimal>of((type,w)->new FieldAnimal(type,w,k),
                    k.category()).sized(k.width,k.height).clientTrackingRange(5).build("strata:"+k.id));
            k.egg=items.register(k.id+"_spawn_egg",()->new DeferredSpawnEggItem(k.type,k.shell,k.spots,new Item.Properties()));
        }
        types.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->{
            for(var k:Species.values()) e.put(k.type.get(),Mob.createMobAttributes()
                    .add(Attributes.MAX_HEALTH,k==Species.SALTWATER_CROCODILE?30:k.insect()?2:k.flies()?6:k.bank()?14:10).add(Attributes.MOVEMENT_SPEED,.2).build());
        });
        bus.addListener((RegisterSpawnPlacementsEvent e)->{
            for(var k:Species.values()) e.register(k.type.get(),SpawnPlacementTypes.NO_RESTRICTIONS,
                    Heightmap.Types.MOTION_BLOCKING,(type,w,reason,p,r)->k.enabled() && habitat(k,w,p),
                    RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
        bus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.SPAWN_EGGS) for(var k:Species.values()) e.accept(k.egg.get());
        });
    }
}
