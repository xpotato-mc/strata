package dev.xpotato.mc.strata;

import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.level.block.Blocks;

final class CaveBat extends Bat {
    enum Species {
        GREATER_HORSESHOE_BAT(.54f,.78f,0x705243,0xdbab88),
        LITTLE_BROWN_BAT(.41f,.56f,0x483637,0xc7917a);

        final String id=name().toLowerCase(Locale.ROOT);
        final float width,height;
        final int primary,secondary;
        Supplier<EntityType<CaveBat>> type;
        Supplier<? extends Item> egg;
        Species(float w,float h,int primary,int secondary) {
            width=w; height=h; this.primary=primary; this.secondary=secondary;
        }
    }
    final Species kind;
    CaveBat(EntityType<CaveBat> type,Level w,Species k) {
        super(type,w);
        kind=k;
    }
    @Override public int getMaxSpawnClusterSize() { return SpawnSettings.max(kind.id); }
    static boolean habitat(ServerLevelAccessor w,BlockPos p) {
        if(!RiverNavigation.CAVE_LIFE.get() || !RiverNavigation.REGIONAL_LIFE.get()
                || !w.hasChunkAt(p) || !w.isEmptyBlock(p) || !w.isEmptyBlock(p.below()) || !RegionalFauna.dark(w,p)) return false;
        var roof=w.getBlockState(p.above());
        return (RegionalFauna.stone(roof) || roof.is(Blocks.MOSS_BLOCK) || roof.is(Geology.KARST.block.get()))
                && roof.isRedstoneConductor(w,p.above());
    }
    static void register(IEventBus bus,DeferredRegister.Items items) {
        var types=DeferredRegister.create(Registries.ENTITY_TYPE,"strata");
        for(var k:Species.values()) {
            k.type=types.register(k.id,()->EntityType.Builder.<CaveBat>of(
                    (type,w)->new CaveBat(type,w,k),SpawnSettings.SMALL)
                    .sized(k.width,k.height).clientTrackingRange(5).build("strata:"+k.id));
            k.egg=items.register(k.id+"_spawn_egg",()->new DeferredSpawnEggItem(k.type,k.primary,k.secondary,new Item.Properties()));
        }
        types.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->{
            for(var k:Species.values()) e.put(k.type.get(),Bat.createAttributes().build());
        });
        bus.addListener((RegisterSpawnPlacementsEvent e)->{
            for(var k:Species.values()) e.register(k.type.get(),SpawnPlacementTypes.NO_RESTRICTIONS,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,(type,w,reason,p,r)->habitat(w,p),
                    RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
        bus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.SPAWN_EGGS) for(var k:Species.values()) e.accept(k.egg.get());
        });
    }
}
