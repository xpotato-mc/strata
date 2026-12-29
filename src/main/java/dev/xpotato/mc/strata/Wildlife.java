package dev.xpotato.mc.strata;

import java.util.Locale;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.PathType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Wildlife extends PathfinderMob {
    enum Range { MEADOW, MARSH, ALPINE, TUNDRA, DUNES, CAVERN }
    enum Species {
        HEDGEHOG(0.45f,0.38f,0x64503e,0x998468,Range.MEADOW,false),
        FIELD_GRASSHOPPER(0.24f,0.18f,0x768939,0x9eb548,Range.MEADOW,true),
        TREE_FROG(0.3f,0.25f,0x629949,0x97cf53,Range.MARSH,false),
        MARSH_CRICKET(0.23f,0.17f,0x514734,0x897143,Range.MARSH,true),
        ROCK_PTARMIGAN(0.45f,0.55f,0xc2b7a5,0x77624b,Range.ALPINE,false),
        ALPINE_GRASSHOPPER(0.22f,0.16f,0x756747,0xa29666,Range.ALPINE,true),
        STOAT(0.32f,0.32f,0xeeeae0,0xccbda9,Range.TUNDRA,false),
        LEMMING(0.29f,0.24f,0x937144,0xdb9c54,Range.TUNDRA,true),
        FENNEC(0.47f,0.58f,0xd6a263,0xeec389,Range.DUNES,false),
        DESERT_LOCUST(0.27f,0.19f,0xb98b32,0xdcbc54,Range.DUNES,true),
        CAVE_SALAMANDER(0.36f,0.19f,0x84534c,0xb77a62,Range.CAVERN,false),
        CAVE_CRICKET(0.28f,0.22f,0x846045,0xb1855e,Range.CAVERN,true),
        CAVE_GROUND_BEETLE(.31f,.14f,0xbb7445,0xffdaa1,Range.CAVERN,true),
        FIDDLER_CRAB(.45f,.28f,0xc35a31,0xffe094), MUDSKIPPER(.42f,.22f,0x68583a,0x64d1d3),
        RED_SQUIRREL(.38f,.46f,0x98461c,0xf2dfbb), SEA_URCHIN(.32f,.28f,0x30223b,0x986794),
        SIKA_DEER(.85f,1.42f,0x955029,0xffedd4), JAPANESE_SEROW(.85f,1.22f,0x514c46,0xb6aca0),
        WILD_BOAR(.92f,1.02f,0x543728,0xe8d6ac), RACCOON_DOG(.58f,.69f,0x89674d,0x292427),
        LARGE_JAPANESE_FIELD_MOUSE(.28f,.23f,0xa47348,0xf6cbac),
        RHINOCEROS_BEETLE(.25f,.16f,0x4b221a,0xb57546), SAWTOOTH_STAG_BEETLE(.26f,.14f,0x351c19,0x885135),
        VENT_CRAB(.52f,.28f,0xdedace,0xaf6759);
        final String id;
        final float width,height;
        final int primary,secondary;
        Supplier<EntityType<Wildlife>> type;
        Supplier<Item> egg;
        final Range range;
        final boolean prey;
        Species(float width,float height,int primary,int secondary) {
            this(width,height,primary,secondary,null,false);
        }
        Species(float width,float height,int primary,int secondary,Range range,boolean prey) {
            this.range=range; this.prey=prey;
            id=name().toLowerCase(Locale.ROOT);
            this.width=width; this.height=height; this.primary=primary; this.secondary=secondary;
        }
        boolean woodland() { return range==null && !marine() && !shore(); }
        boolean terrestrial() { return range!=null || woodland(); }
        boolean insect() { return beetle() || prey && this!=LEMMING; }
        boolean ambient() { return beetle() || prey || range==Range.CAVERN; }
        boolean beetle() { return this==RHINOCEROS_BEETLE || this==SAWTOOTH_STAG_BEETLE; }
        MobCategory category() {
            if(marine()) return SpawnSettings.AQUATIC;
            if(ambient()) return SpawnSettings.SMALL;
            if(this==JAPANESE_SEROW || range==Range.ALPINE || range==Range.TUNDRA) return SpawnSettings.ALPINE;
            return woodland()?SpawnSettings.WOODLAND:SpawnSettings.REGIONAL;
        }
        boolean marine() { return this==SEA_URCHIN || this==VENT_CRAB; }
        boolean shore() { return this==FIDDLER_CRAB || this==MUDSKIPPER; }
    }
    final Species kind;
    private static final EntityDataAccessor<Boolean> FED=SynchedEntityData.defineId(Wildlife.class,EntityDataSerializers.BOOLEAN);
    @Override public int getMaxSpawnClusterSize() { return kind==Species.CAVE_GROUND_BEETLE?SpawnSettings.max(kind.id):SpawnSettings.cluster(kind.id,super.getMaxSpawnClusterSize()); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FED,false);
    }
    int fedTicks;
    boolean fed() { return entityData.get(FED); }
    void eat() {
        fedTicks=kind.insect()?600:1200;
        entityData.set(FED,true);
        heal(1);
        playSound(net.minecraft.sounds.SoundEvents.GENERIC_EAT,.3f,kind.insect()?1.7f:1.1f);
    }
    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag data) {
        super.addAdditionalSaveData(data);
        if(fedTicks>0) data.putInt("StrataFed",fedTicks);
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag data) {
        super.readAdditionalSaveData(data);
        fedTicks=Math.clamp(data.getInt("StrataFed"),0,1200);
        entityData.set(FED,fedTicks>0);
    }
    @Override protected net.minecraft.world.InteractionResult mobInteract(net.minecraft.world.entity.player.Player player,net.minecraft.world.InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if(!fed() && RiverNavigation.FORAGE.get() && ForestForage.acorns(kind) && stack.is(Strata.ACORN.get())) {
            if(!level().isClientSide) {
                stack.consume(1,player);
                eat();
            }
            return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player,hand);
    }
    @Override public boolean removeWhenFarAway(double distance) {
        return kind.terrestrial()?kind.ambient() && getSpawnType()==MobSpawnType.NATURAL:super.removeWhenFarAway(distance);
    }
    Wildlife(EntityType<? extends Wildlife> type,Level level,Species species) {
        super(type,level);
        kind=species;
        if(!kind.terrestrial()) {
            navigation=new AmphibiousPathNavigation(this,level);
            setPathfindingMalus(PathType.WATER,0);
        }
        if(kind!=Species.SEA_URCHIN) {
            goalSelector.addGoal(3,new RandomStrollGoal(this,1,kind.shore()?60:100));
            goalSelector.addGoal(4,new RandomLookAroundGoal(this));
        }
        if(kind.terrestrial()) {
            goalSelector.addGoal(0,new FloatGoal(this));
            goalSelector.addGoal(1,new PanicGoal(this,1.6));
            goalSelector.addGoal(2,new ForestForage(this));
        }
    }
    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide && fedTicks>0 && --fedTicks==0) entityData.set(FED,false);
        if(level().isClientSide || isNoAi() || !kind.shore() || (tickCount+getId())%40!=0) return;
        var at=blockPosition();
        var d=net.minecraft.core.Direction.from2DDataValue(random.nextInt(4));
        for(int i=1;i<=3;i++) {
            var p=at.relative(d,i);
            if(!level().hasChunkAt(p)) break;
            var state=level().getBlockState(p);
            if(isInWater() && state.blocksMotion() && level().getBlockState(p.above()).isAir()) {
                navigation.moveTo(p.getX()+.5,p.getY()+1,p.getZ()+.5,1);
                if(i==1) setDeltaMovement(d.getStepX()*.16,.43,d.getStepZ()*.16);
                break;
            }
            if(!isInWater() && state.isAir() && level().getBlockState(p.below()).is(Blocks.WATER)) {
                navigation.moveTo(p.getX()+.5,p.getY()-1,p.getZ()+.5,1);
                break;
            }
            if(state.blocksMotion()) break;
        }
    }
    static boolean habitat(Species k,ServerLevelAccessor w,BlockPos p,int sea) {
        if(k.range!=null) return RegionalFauna.habitat(k,w,p,sea);
        var below=w.getBlockState(p.below());
        if(k.marine()) {
            int depth=sea-p.getY();
            return RiverNavigation.marineLife() && w.getBlockState(p).is(Blocks.WATER)
                    && (k==Species.SEA_URCHIN?depth>=3 && depth<=22:depth>=40)
                    && (below.is(Blocks.STONE)||below.is(Blocks.GRAVEL)||below.is(Blocks.TUFF)
                    ||below.is(Blocks.DEEPSLATE)||below.is(Blocks.BASALT)||below.is(Blocks.ANDESITE))
                    && w.getHeight(Heightmap.Types.OCEAN_FLOOR,p.getX(),p.getZ())==p.getY();
        }
        if(k.beetle()) return RiverNavigation.woodlandLife() && RiverNavigation.INSECTS.get()
                && w.getBlockState(p).isAir() && w.getBrightness(LightLayer.SKY,p)>0
                && (below.is(BlockTags.DIRT) || below.is(BlockTags.LOGS) || ForestForage.litter(below));
        if(!w.getBlockState(p).isAir() || w.getRawBrightness(p,0)<8) return false;
        if(k.shore()) return RiverNavigation.marineLife() && Math.abs(p.getY()-sea)<=2
                && (below.is(Blocks.MUD)||below.is(Blocks.CLAY)||below.is(Blocks.GRASS_BLOCK))
                && WildPlants.waterside(w,p.below());
        return RiverNavigation.woodlandLife() && below.is(BlockTags.DIRT);
    }
    static void register(IEventBus bus,DeferredRegister.Items items) {
        var types=DeferredRegister.create(Registries.ENTITY_TYPE,"strata");
        for(var k:Species.values()) {
            k.type=types.register(k.id,()->EntityType.Builder.<Wildlife>of(
                    (type,w)->new Wildlife(type,w,k),k.category())
                    .sized(k.width,k.height).clientTrackingRange(5).build("strata:"+k.id));
            k.egg=items.register(k.id+"_spawn_egg",()->new DeferredSpawnEggItem(k.type,k.primary,k.secondary,new Item.Properties()));
        }
        types.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->{
            for(var k:Species.values()) e.put(k.type.get(),Mob.createMobAttributes()
                    .add(Attributes.MAX_HEALTH,k==Species.WILD_BOAR?18:k==Species.SIKA_DEER || k==Species.JAPANESE_SEROW?14:k.insect()?2:k==Species.RACCOON_DOG?8:4).add(Attributes.MOVEMENT_SPEED,k.insect()?.14:k.range!=null?.23:k.woodland()?.3:.16).build());
        });
        bus.addListener((RegisterSpawnPlacementsEvent e)->{
            for(var k:Species.values()) e.register(k.type.get(),k.marine()?SpawnPlacementTypes.IN_WATER:k.range!=null?SpawnPlacementTypes.NO_RESTRICTIONS:SpawnPlacementTypes.ON_GROUND,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,(type,w,reason,p,r)->habitat(k,w,p,w.getSeaLevel()),
                    RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
        bus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.SPAWN_EGGS) for(var k:Species.values()) e.accept(k.egg.get());
        });
    }
}
