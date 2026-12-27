package dev.xpotato.mc.strata;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class OakDrops extends LootModifier {
    enum Mode { AUTO, VANILLA, ACORNS }
    private static final ModConfigSpec.Builder CONFIG=new ModConfigSpec.Builder();
    private static final ModConfigSpec.EnumValue<Mode> MODE=CONFIG.comment(
            "AUTO replaces apple rolls only with an orchard source. VANILLA keeps apples. ACORNS always replaces.")
            .defineEnum("oakDrops",Mode.AUTO);
    private static final TagKey<Block> SOURCES=TagKey.create(Registries.BLOCK,
            ResourceLocation.parse("principia_cultivation:orchard_sources"));
    private static final MapCodec<OakDrops> CODEC=RecordCodecBuilder.mapCodec(
            builder->codecStart(builder).apply(builder,OakDrops::new));

    static void register(IEventBus bus,ModContainer mod) {
        var types=DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS,"strata");
        types.register("oak_drops",()->CODEC);
        types.register(bus);
        mod.registerConfig(ModConfig.Type.COMMON,CONFIG.build(),"strata-common.toml");
    }
    private OakDrops(LootItemCondition[] conditions) { super(conditions); }
    @Override public MapCodec<? extends IGlobalLootModifier> codec() { return CODEC; }

    static boolean replace(Mode mode,boolean orchard) {
        return mode==Mode.ACORNS || (mode==Mode.AUTO && orchard);
    }
    @Override protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot,LootContext context) {
        if (replace(MODE.get(),BuiltInRegistries.BLOCK.getTagOrEmpty(SOURCES).iterator().hasNext())) {
            for (int i=0;i<loot.size();i++) {
                var stack=loot.get(i);
                if (stack.is(Items.APPLE) && stack.getComponentsPatch().isEmpty())
                    loot.set(i,new ItemStack(Strata.ACORN.get(),stack.getCount()));
            }
        }
        return loot;
    }
}
