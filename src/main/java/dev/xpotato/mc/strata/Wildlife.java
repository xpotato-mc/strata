package dev.xpotato.mc.strata;

import java.util.Locale;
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
    enum Species {
        FIDDLER_CRAB(.45f,.28f,0xc35a31,0xffe094), MUDSKIPPER(.42f,.22f,0x68583a,0x64d1d3),
        RED_SQUIRREL(.38f,.46f,0x98461c,0xf2dfbb), SEA_URCHIN(.32f,.28f,0x30223b,0x986794),
        SIKA_DEER(.85f,1.42f,0x955029,0xffedd4), JAPANESE_SEROW(.85f,1.22f,0x514c46,0xb6aca0),
        VENT_CRAB(.52f,.28f,0xdedace,0xaf6759);
        final String id;
        final float width,height;
        final int primary,secondary;
        Supplier<EntityType<Wildlife>> type;
        Supplier<Item> egg;
        Species(float width,float height,int primary,int secondary) {
            id=name().toLowerCase(Locale.ROOT);
            this.width=width; this.height=height; this.primary=primary; this.secondary=secondary;
        }
        boolean woodland() { return !marine() && !shore(); }
        boolean marine() { return this==SEA_URCHIN || this==VENT_CRAB; }
        boolean shore() { return this==FIDDLER_CRAB || this==MUDSKIPPER; }
    }
    final Species kind;
    Wildlife(EntityType<? extends Wildlife> type,Level level,Species species) {
        super(type,level);
        kind=species;
        if(!kind.woodland()) {
            navigation=new AmphibiousPathNavigation(this,level);
            setPathfindingMalus(PathType.WATER,0);
        }
        if(kind!=Species.SEA_URCHIN) {
            goalSelector.addGoal(2,new RandomStrollGoal(this,1,kind.shore()?60:100));
            goalSelector.addGoal(3,new RandomLookAroundGoal(this));
        }
        if(kind.woodland()) {
            goalSelector.addGoal(0,new FloatGoal(this));
            goalSelector.addGoal(1,new PanicGoal(this,1.6));
        }
    }
    @Override public void aiStep() {
        super.aiStep();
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
        var below=w.getBlockState(p.below());
        if(k.marine()) {
            int depth=sea-p.getY();
            return RiverNavigation.marineLife() && w.getBlockState(p).is(Blocks.WATER)
                    && (k==Species.SEA_URCHIN?depth>=3 && depth<=22:depth>=40)
                    && (below.is(Blocks.STONE)||below.is(Blocks.GRAVEL)||below.is(Blocks.TUFF)
                    ||below.is(Blocks.DEEPSLATE)||below.is(Blocks.BASALT)||below.is(Blocks.ANDESITE))
                    && w.getHeight(Heightmap.Types.OCEAN_FLOOR,p.getX(),p.getZ())==p.getY();
        }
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
                    (type,w)->new Wildlife(type,w,k),k.marine()?MobCategory.WATER_AMBIENT:MobCategory.CREATURE)
                    .sized(k.width,k.height).clientTrackingRange(5).build("strata:"+k.id));
            k.egg=items.register(k.id+"_spawn_egg",()->new DeferredSpawnEggItem(k.type,k.primary,k.secondary,new Item.Properties()));
        }
        types.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->{
            for(var k:Species.values()) e.put(k.type.get(),Mob.createMobAttributes()
                    .add(Attributes.MAX_HEALTH,k==Species.SIKA_DEER || k==Species.JAPANESE_SEROW?14:4).add(Attributes.MOVEMENT_SPEED,k.woodland()?.3:.16).build());
        });
        bus.addListener((RegisterSpawnPlacementsEvent e)->{
            for(var k:Species.values()) e.register(k.type.get(),k.marine()?SpawnPlacementTypes.IN_WATER:SpawnPlacementTypes.ON_GROUND,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,(type,w,reason,p,r)->habitat(k,w,p,w.getSeaLevel()),
                    RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
        bus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.SPAWN_EGGS) for(var k:Species.values()) e.accept(k.egg.get());
        });
    }
}
