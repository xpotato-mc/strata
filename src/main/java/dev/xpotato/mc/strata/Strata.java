package dev.xpotato.mc.strata;

import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("strata")
public final class Strata {
    private static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks("strata");
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems("strata");
    static final Supplier<Block> THERMAL=BLOCKS.register("thermal_vent",()->new SmokerVent(false));
    static final Supplier<Block> SMOKER=BLOCKS.register("black_smoker",()->new SmokerVent(true));
    static final Supplier<Block> SINTER=BLOCKS.register("spring_sinter",Springs.Sinter::new);
    static final ResourceKey<ConfiguredFeature<?,?>> TREE=ResourceKey.create(
            Registries.CONFIGURED_FEATURE, ResourceLocation.parse("strata:ubame_oak"));
    private static final TreeGrower GROWER=new TreeGrower("strata:ubame_oak",Optional.empty(),
            Optional.of(TREE),Optional.empty());
    static final Supplier<Block> CORAL_SAND=BLOCKS.register("coral_sand",
            ()->new ColoredFallingBlock(new net.minecraft.util.ColorRGBA(0xfff5ecd2),BlockBehaviour.Properties.ofFullCopy(Blocks.SAND)) {});
    static final Supplier<Block> BED=BLOCKS.register("riverbed",Riverbed::new);
    static final Supplier<Block> LOG=BLOCKS.register("ubame_oak_log",
            ()->new RotatedPillarBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LOG)));
    static final Supplier<Block> PLANKS=BLOCKS.register("ubame_oak_planks",
            ()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
    static final Supplier<Block> LEAVES=BLOCKS.register("ubame_oak_leaves",
            ()->new LeavesBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES)));
    static final Supplier<Block> SAPLING=BLOCKS.register("ubame_oak_sapling",
            ()->new SaplingBlock(GROWER,BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_SAPLING)));

    private static Supplier<Block> litter(String name) {
        Supplier<Block> block=BLOCKS.register(name,()->new CarpetBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.MOSS_CARPET).noCollission().instabreak()) {});
        ITEMS.registerSimpleBlockItem(name,block);
        return block;
    }
    static final Supplier<Block> PEAT=BLOCKS.register("peat",()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.DIRT)));
    static final Supplier<Block> MAT=BLOCKS.register("floating_mat",()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.MOSS_BLOCK)));
    static final Supplier<Block> SHELLS=litter("shells"), BURROW=BLOCKS.register("crab_burrow",CrabBurrow::new), DRIFTWOOD=litter("driftwood");
    static final Supplier<Block> TUBEWORMS=BLOCKS.register("tubeworm_colony",()->new SeagrassBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SEAGRASS)) {
        @Override public boolean isValidBonemealTarget(net.minecraft.world.level.LevelReader w,net.minecraft.core.BlockPos p,
                net.minecraft.world.level.block.state.BlockState s) { return false; }
    });
    static final Supplier<Block> EELGRASS=BLOCKS.register("eelgrass",()->new SeagrassBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SEAGRASS)) {
        @Override public boolean isValidBonemealTarget(net.minecraft.world.level.LevelReader w,net.minecraft.core.BlockPos p,
                net.minecraft.world.level.block.state.BlockState s) { return false; }
    });
    static final Supplier<Block> LITTER=litter("leaf_litter"), MAPLE=litter("maple_litter"), GINKGO=litter("ginkgo_litter");
    static final Supplier<Block> TWIG=BLOCKS.register("thin_branch",()->new TreeDetail(TreeDetail.Kind.TWIG));
    static final Supplier<Block> DEAD=BLOCKS.register("dead_branch",()->new TreeDetail(TreeDetail.Kind.DEAD));
    static final Supplier<Block> HOLLOW=BLOCKS.register("tree_hollow",Hollow::new);
    static final Supplier<Block> NEST=BLOCKS.register("twig_nest",TwigNest::new);
    static final Supplier<Block> PEBBLES=BLOCKS.register("river_pebbles",RiverPebbles::new);
    static final Supplier<Item> ACORN=ITEMS.registerSimpleItem("acorn");
    public Strata(IEventBus bus,ModContainer mod) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(FlowSurvey::commands);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW,WatershedSpawn::create);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(FlowSurvey::tick);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(FlowSurvey::stop);
        ITEMS.registerSimpleBlockItem("peat",PEAT);
        ITEMS.registerSimpleBlockItem("river_pebbles",PEBBLES);
        ITEMS.registerSimpleBlockItem("floating_mat",MAT);
        ITEMS.registerSimpleBlockItem("thin_branch",TWIG);
        ITEMS.registerSimpleBlockItem("dead_branch",DEAD);
        ITEMS.registerSimpleBlockItem("eelgrass",EELGRASS);
        ITEMS.registerSimpleBlockItem("tubeworm_colony",TUBEWORMS);
        ITEMS.registerSimpleBlockItem("thermal_vent",THERMAL);
        ITEMS.registerSimpleBlockItem("black_smoker",SMOKER);
        MarineLife.register(bus,ITEMS);
        Wildlife.register(bus,ITEMS);
        GrasslandAnimal.register(bus,ITEMS);
        LargeAnimal.register(bus,ITEMS);
        AlpineAnimal.register(bus,ITEMS);
        RainforestAnimal.register(bus,ITEMS);
        CaveBat.register(bus,ITEMS);
        FieldAnimal.register(bus,ITEMS);
        ITEMS.registerSimpleBlockItem("spring_sinter",SINTER);
        Geology.register(BLOCKS,ITEMS);
        Masonry.register(BLOCKS,ITEMS);
        Fittings.register(BLOCKS,ITEMS);
        MillHub.register(BLOCKS,bus);
        RegionalTrees.register(bus,BLOCKS,ITEMS);
        Joinery.register(BLOCKS,ITEMS);
        Carpentry.register(BLOCKS,ITEMS);
        bus.addListener(Carpentry::signs);
        bus.addListener(Carpentry::setup);
        bus.addListener(Joinery::setup);
        WildPlants.register(bus,BLOCKS,ITEMS);
        OakDrops.register(bus,mod);
        RiverFeature.register(bus);
        Continents.register(bus);
        Harbour.register(bus);
        TropicalShelf.register(bus);
        ITEMS.registerSimpleBlockItem("coral_sand",CORAL_SAND);
        RiverNavigation.register(mod);
        SpawnSettings.register(mod);
        TraceMarks.register(mod);
        ITEMS.registerSimpleBlockItem("ubame_oak_log",LOG);
        ITEMS.registerSimpleBlockItem("ubame_oak_planks",PLANKS);
        ITEMS.registerSimpleBlockItem("ubame_oak_leaves",LEAVES);
        ITEMS.registerSimpleBlockItem("ubame_oak_sapling",SAPLING);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.NATURAL_BLOCKS) {
                e.accept(ACORN.get());
                e.accept(TWIG.get()); e.accept(DEAD.get());
                e.accept(TUBEWORMS.get()); e.accept(THERMAL.get()); e.accept(SMOKER.get());
                e.accept(CORAL_SAND.get());
                e.accept(PEAT.get()); e.accept(MAT.get());
                e.accept(SHELLS.get()); e.accept(DRIFTWOOD.get()); e.accept(EELGRASS.get());
                e.accept(LITTER.get()); e.accept(MAPLE.get()); e.accept(GINKGO.get());
                e.accept(PEBBLES.get());
                for(var plant:WildPlants.PLANTS.values()) e.accept(plant.get());
                for(var wood:RegionalTrees.WOODS.values()) {
                    e.accept(wood.log().get()); e.accept(wood.leaves().get()); e.accept(wood.sapling().get());
                }
                e.accept(LOG.get()); e.accept(LEAVES.get()); e.accept(SAPLING.get());
            } else if(e.getTabKey()==CreativeModeTabs.BUILDING_BLOCKS) {
                e.accept(PLANKS.get());
                for(var f:Carpentry.families.values()) {
                    e.accept(f.sign().get()); e.accept(f.hanging().get());
                    for(var part:f.solids()) e.accept(part.get());
                }
                e.accept(SINTER.get());
                for(var g:Geology.values()) e.accept(g.block.get());
                for(var b:Masonry.parts.values()) e.accept(b.get());
                for(var set:Joinery.sets.values()) for(var part:set.values()) e.accept(part.get());
                for(var fitting:Fittings.values()) e.accept(fitting.block.get());
                for(var wood:RegionalTrees.WOODS.values()) e.accept(wood.planks().get());
            }
        });
    }
}
