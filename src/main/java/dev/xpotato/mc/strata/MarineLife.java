package dev.xpotato.mc.strata;

import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

final class MarineLife {
    enum Species {
        CLOWNFISH(false,.44f,.34f,0xf37926,0xfff3e2),
        BLUE_TANG(false,.54f,.46f,0x2860c9,0xf4db3b),
        BIGFIN_REEF_SQUID(false,.68f,.54f,0x9c6650,0xf8d89e),
        COMMON_OCTOPUS(true,.78f,.60f,0x953e32,0xf6ba8b),
        BLUE_DORIS(true,.34f,.20f,0x2458b4,0xffda40),
        SHORE_CRAB(true,.50f,.28f,0x714734,0xec8046),
        CLEANER_SHRIMP(true,.38f,.29f,0xd53824,0xfff9df);
        final String id=name().toLowerCase(Locale.ROOT);
        final boolean bottom;
        final float width,height;
        final int main,accent;
        Supplier<EntityType<MarineAnimal>> type;
        Supplier<? extends Item> egg,bucket;
        Species(boolean bottom,float width,float height,int main,int accent) {
            this.bottom=bottom; this.width=width; this.height=height;
            this.main=main; this.accent=accent;
        }
    }
    static boolean suitable(Species kind,LevelAccessor w,BlockPos pos,int sea) {
        int depth=sea-pos.getY();
        if(depth<1 || depth>24 || !w.getBlockState(pos).is(Blocks.WATER)) return false;
        var bed=w.getBlockState(pos.below());
        if(!kind.bottom) return depth>=2 && depth<=14 && bed.is(Blocks.WATER)
                && w.getBlockState(pos.above()).is(Blocks.WATER);
        return bed.is(BlockTags.SAND) || bed.is(Blocks.GRAVEL) || bed.is(Blocks.STONE)
                || bed.is(Blocks.ANDESITE) || bed.is(BlockTags.CORAL_BLOCKS);
    }
    static void register(IEventBus bus,DeferredRegister.Items items) {
        var types=DeferredRegister.create(Registries.ENTITY_TYPE,"strata");
        for(var k:Species.values()) {
            k.type=types.register(k.id,()->EntityType.Builder.<MarineAnimal>of(
                    (type,w)->new MarineAnimal(type,w,k),MobCategory.WATER_AMBIENT)
                    .sized(k.width,k.height).clientTrackingRange(5).build("strata:"+k.id));
            k.egg=items.register(k.id+"_spawn_egg",()->new DeferredSpawnEggItem(k.type,k.main,k.accent,new Item.Properties()));
            k.bucket=items.register(k.id+"_bucket",()->new MobBucketItem(k.type.get(),Fluids.WATER,
                    SoundEvents.BUCKET_EMPTY_FISH,new Item.Properties().stacksTo(1)));
        }
        types.register(bus);
        bus.addListener(MarineLife::attributes);
        bus.addListener(MarineLife::placements);
        bus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e)->{
            for(var k:Species.values()) {
                if(e.getTabKey()==CreativeModeTabs.SPAWN_EGGS) e.accept(k.egg.get());
                if(e.getTabKey()==CreativeModeTabs.TOOLS_AND_UTILITIES) e.accept(k.bucket.get());
            }
        });
        var features=DeferredRegister.create(Registries.FEATURE,"strata");
        features.register("reef_garden",ReefGarden::new);
        features.register(bus);
    }
    private static void attributes(EntityAttributeCreationEvent e) {
        for(var k:Species.values()) e.put(k.type.get(),Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,k.width>.6f?8:3)
                .add(Attributes.MOVEMENT_SPEED,k.bottom?.14:.42).build());
    }
    private static void placements(RegisterSpawnPlacementsEvent e) {
        for(var k:Species.values()) e.register(k.type.get(),SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type,w,reason,p,rng)->RiverNavigation.marineLife() && suitable(k,w,p,w.getSeaLevel()),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
}
