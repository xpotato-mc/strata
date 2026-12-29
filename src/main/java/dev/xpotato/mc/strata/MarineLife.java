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
        BLIND_CAVEFISH(false,.46f,.26f,0xf0cec4,0xcc8783),
        OLM(true,.78f,.19f,0xf6dbce,0xe15d74),
        CLOWNFISH(false,.44f,.34f,0xf37926,0xfff3e2),
        BLUE_TANG(false,.54f,.46f,0x2860c9,0xf4db3b),
        BIGFIN_REEF_SQUID(false,.68f,.54f,0x9c6650,0xf8d89e),
        COMMON_OCTOPUS(true,.78f,.60f,0x953e32,0xf6ba8b),
        BLUE_DORIS(true,.34f,.20f,0x2458b4,0xffda40),
        SHORE_CRAB(true,.50f,.28f,0x714734,0xec8046),
        CLEANER_SHRIMP(true,.38f,.29f,0xd53824,0xfff9df),
        BLUE_SHARK(false,.88f,.56f,0x456688,0x597c98,Waters.OFFSHORE),
        RED_STINGRAY(true,.84f,.24f,0x9c694b,0xb98056,Waters.INSHORE),
        MOON_JELLY(false,.49f,.53f,0xb2d7e6,0xc6b6ed,Waters.INSHORE,Waters.OFFSHORE),
        HAWKSBILL(false,.72f,.40f,0x9e6634,0x847243,Waters.INSHORE),
        AYU(false,.51f,.28f,0x97a678,0xffd74d,Waters.RIVER),
        JAPANESE_EEL(true,.77f,.19f,0x4c5144,0x967d54,Waters.RIVER,Waters.ESTUARY),
        FLATHEAD_MULLET(false,.68f,.33f,0x99adaf,0x849fa1,Waters.ESTUARY,Waters.INSHORE),
        YELLOWFIN_GOBY(true,.44f,.22f,0xa78e66,0xe4ac46,Waters.ESTUARY,Waters.INSHORE),
        BRACKISH_CLAM(true,.24f,.14f,0x534639,0x766550,Waters.ESTUARY),
        JAPANESE_SARDINE(false,.46f,.25f,0x718f9f,0x63849d,Waters.OFFSHORE,Waters.INSHORE),
        WHITE_SPOTTED_CHAR(false,.55f,.30f,0x596857,0xf8d387,Waters.STREAM),
        MASU_SALMON(false,.56f,.31f,0x859a9a,0x493e49,Waters.STREAM),
        STREAM_CRAB(true,.40f,.24f,0x882f21,0xea8443,Waters.STREAM),
        COMMON_CARP(false,.76f,.48f,0x85623e,0xdcac58,Waters.LAKE),
        CRUCIAN_CARP(false,.53f,.42f,0x747961,0xd7ccb0,Waters.LAKE),
        POND_SMELT(false,.38f,.22f,0x84b6be,0xe6f6ed,Waters.LAKE),
        PACIFIC_HERRING(false,.55f,.31f,0x25415c,0xbad8df,Waters.COLD),
        LANTERNFISH(false,.36f,.23f,0x435169,0x84efdf,Waters.DEEP),
        PACIFIC_VIPERFISH(false,.62f,.26f,0x344059,0xd6f9dd,Waters.DEEP),
        GRENADIER(true,.72f,.33f,0x6e7078,0x938f8c,Waters.DEEP),
        FOOTBALLFISH(false,.63f,.55f,0x372d45,0xb5f8d0,Waters.DEEP),
        GIANT_ISOPOD(true,.58f,.27f,0x887988,0xd4bcb6,Waters.DEEP);
        final String id=name().toLowerCase(Locale.ROOT);
        final Waters waters;
        final Waters[] adjacent;
        boolean cave() { return this==BLIND_CAVEFISH || this==OLM; }
        boolean inhabits(Waters habitat) {
            if(habitat==null) return false;
            if(habitat==waters) return true;
            for(var other:adjacent) if(other==habitat) return true;
            return false;
        }
        final boolean bottom;
        final float width,height;
        final int main,accent;
        Supplier<EntityType<MarineAnimal>> type;
        Supplier<? extends Item> egg,bucket;
        Species(boolean bottom,float width,float height,int main,int accent) {
            this(bottom,width,height,main,accent,null);
        }
        Species(boolean bottom,float width,float height,int main,int accent,Waters waters,Waters... adjacent) {
            this.adjacent=adjacent;
            this.waters=waters;
            this.bottom=bottom; this.width=width; this.height=height;
            this.main=main; this.accent=accent;
        }
    }
    static boolean caveWater(Species k,net.minecraft.world.level.ServerLevelAccessor w,BlockPos p) {
        if(!RiverNavigation.CAVE_LIFE.get() || !RiverNavigation.freshwater() || !RegionalFauna.dark(w,p)
                || !w.getBlockState(p).is(Blocks.WATER) || !w.getFluidState(p).isSource()) return false;
        var bed=w.getBlockState(p.below());
        if(k==Species.OLM) return bed.is(Blocks.CALCITE) || bed.is(Blocks.DRIPSTONE_BLOCK)
                || bed.is(Geology.KARST.block.get());
        return k==Species.BLIND_CAVEFISH && bed.is(Blocks.WATER) && w.getFluidState(p.below()).isSource();
    }
    static boolean suitable(Species kind,LevelAccessor w,BlockPos pos,int sea) {
        if(kind.cave()) return false;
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
                    (type,w)->new MarineAnimal(type,w,k),SpawnSettings.AQUATIC)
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
        features.register("strand",Strand::new);
        features.register("reef_garden",ReefGarden::new);
        features.register(bus);
    }
    private static void attributes(EntityAttributeCreationEvent e) {
        Waters.prepare();
        for(var k:Species.values()) e.put(k.type.get(),Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,k==Species.BLUE_SHARK?20:k.width>.6f?8:3)
                .add(Attributes.MOVEMENT_SPEED,k==Species.MOON_JELLY?.075:k.bottom?.14:.42).build());
    }
    private static void placements(RegisterSpawnPlacementsEvent e) {
        for(var k:Species.values()) e.register(k.type.get(),SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type,w,reason,p,rng)->k.cave()?caveWater(k,w,p):k.waters==null
                        ?RiverNavigation.marineLife() && suitable(k,w,p,w.getSeaLevel())
                        :Waters.accepts(k,w.getLevel(),p),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
}
