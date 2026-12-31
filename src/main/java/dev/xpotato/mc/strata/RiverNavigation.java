package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class RiverNavigation {
    private static final ModConfigSpec.Builder CONFIG=new ModConfigSpec.Builder();
    private static final ModConfigSpec.BooleanValue ENABLED=CONFIG.comment(
            "Apply river currents, one-step assistance and flotation for vanilla boats in rivers.")
            .define("riverNavigation",true);

    private static final ModConfigSpec.BooleanValue GENERATE=CONFIG.comment(
            "Mark supported gravel in newly generated overworld river biomes. Does not retrofit chunks.")
            .define("generateRiverbeds",true);
    static boolean generate() { return GENERATE.get(); }
    private static final ModConfigSpec.BooleanValue FLORA=CONFIG.comment("Add regional wild plants in newly generated overworld chunks.")
            .define("generateWildPlants",true);
    static boolean wildPlants() { return FLORA.get(); }
    private static final ModConfigSpec.BooleanValue TREES=CONFIG.comment("Generate additional regional trees in new overworld chunks.")
            .define("generateRegionalTrees",true);
    static boolean regionalTrees() { return TREES.get(); }
    private static final ModConfigSpec.BooleanValue FALLEN=CONFIG.comment("Allow fallen logs on clear, level ground during regional tree generation.").define("generateFallenLogs",true);
    private static final ModConfigSpec.BooleanValue FLOOR=CONFIG.comment("Add local ground cover during regional tree generation.").define("generateUnderstory",true);
    static boolean fallenLogs() { return FALLEN.get(); }
    static boolean understory() { return FLOOR.get(); }
    private static final ModConfigSpec.BooleanValue LITTER=CONFIG.comment("Mix leaf litter into regional ground cover.").define("generateLeafLitter",true);
    static boolean litter() { return LITTER.get(); }
    private static final ModConfigSpec.BooleanValue ROCKS=CONFIG.comment("Place small surface rocks on exposed natural slopes and shores.").define("generateSurfaceRocks",true);
    static boolean rocks() { return ROCKS.get(); }
    private static final ModConfigSpec.BooleanValue WETLANDS=CONFIG.comment("Generate peat, wet meadows and floating mats at freshwater margins.").define("generateWetlands",true);
    static boolean wetlands() { return WETLANDS.get(); }
    private static final ModConfigSpec.BooleanValue STRAND=CONFIG.comment("Generate eelgrass, shell beds, crab burrows and driftwood.").define("generateShoreDetails",true);
    static boolean strand() { return STRAND.get(); }
    private static final ModConfigSpec.BooleanValue REEFS=CONFIG.comment("Add small coral gardens to shallow warm ocean floors.").define("generateReefs",true);
    private static final ModConfigSpec.BooleanValue SEA_LIFE=CONFIG.comment("Allow natural spawning of Strata marine animals.").define("spawnMarineLife",true);
    static final ModConfigSpec.IntValue BURROW_CHANCE=CONFIG.comment("Percent chance of a fiddler crab when a player digs out a burrow.").defineInRange("burrowCrabChance",30,0,100);
    private static final ModConfigSpec.BooleanValue WATER_EDGES=CONFIG.comment("Decorate banks and extend spring runs in the Continents preset.").define("generateWaterEdges",true);
    static boolean waterEdges() { return WATER_EDGES.get(); }
    private static final ModConfigSpec.BooleanValue GROUNDWATER=CONFIG.comment("Allow waterfall caves and deeper karst springs from layout 18. Also fill layout 19 caves with water. Volcanic pools require generateHotSprings.").define("generateGroundwater",true);
    static boolean groundwater() { return GROUNDWATER.get(); }
    private static final ModConfigSpec.BooleanValue CAVERNS=CONFIG.comment("Generate local karst, volcanic and contact cavities in new layout 19 chunks.").define("generateGeologicalCaves",true);
    static boolean caverns() { return CAVERNS.get(); }
    static boolean reefs() { return REEFS.get(); }
    static boolean marineLife() { return SEA_LIFE.get(); }
    private static final ModConfigSpec.BooleanValue FRESH=CONFIG.comment("Allow natural spawning of Strata stream and lake animals.").define("spawnFreshwaterLife",true);
    static boolean freshwater() { return FRESH.get(); }
    static final ModConfigSpec.BooleanValue VANILLA_BOUGHS=CONFIG.comment("Add perching branches to newly generated vanilla trees.").define("vanillaBranches",true);
    static final ModConfigSpec.BooleanValue STRATA_BOUGHS=CONFIG.comment("Add perching branches to newly generated Strata trees.").define("regionalBranches",true);
    static final ModConfigSpec.BooleanValue DETAILS=CONFIG.comment("Generate thin branches, dead limbs and hollow entrances.").define("treeDetails",true);
    static final ModConfigSpec.BooleanValue NESTS=CONFIG.comment("Allow occasional twig nests on new tree forks.").define("treeNests",true);
    static final ModConfigSpec.BooleanValue BREEDING=CONFIG.comment("Allow woodland birds to nest in tree hollows.").define("hollowBreeding",true);
    static final ModConfigSpec.BooleanValue BIRDS=CONFIG.comment("Allow natural bird spawns. Forest birds also require spawnWoodlandLife.").define("spawnBirds",true);
    static final ModConfigSpec.BooleanValue INSECTS=CONFIG.comment("Allow forest beetles and wetland insects.").define("spawnInsects",true);
    static final ModConfigSpec.BooleanValue REGIONAL_LIFE=CONFIG.comment("Spawn fauna of grasslands, wetlands, mountains, tundra, deserts and caves.").define("spawnRegionalLife",true);
    static final ModConfigSpec.BooleanValue GRASSLAND=CONFIG.comment("Allow natural spawning in the dedicated grassland category.").define("spawnGrasslandLife",true);
    static final ModConfigSpec.BooleanValue LARGE=CONFIG.comment("Allow large woodland animals to spawn naturally.").define("spawnLargeWoodlandAnimals",true);
    static final ModConfigSpec.BooleanValue LEOPARD_HUNT=CONFIG.comment("Allow wild leopards to hunt unprotected wild Strata sika deer.").define("leopardPredation",true);
    static final ModConfigSpec.BooleanValue COLD=CONFIG.comment("Allow musk ox, arctic fox, chamois and snow leopard spawns in the alpine budget.").define("spawnColdFauna",true);
    static final ModConfigSpec.BooleanValue COLD_FOOD=CONFIG.comment("Allow alpine grazers to feed and predators to track prey.").define("alpineForaging",true);
    static final ModConfigSpec.BooleanValue COLD_HUNT=CONFIG.comment("Allow wild arctic foxes to hunt pikas and snow leopards to hunt ibex.").define("alpinePredation",true);
    static final ModConfigSpec.BooleanValue ALPINE=CONFIG.comment("Allow eagle, ibex, pika and reindeer natural spawns.").define("spawnAlpineLife",true);
    static final ModConfigSpec.BooleanValue CAVE_LIFE=CONFIG.comment("Allow Strata cave fauna including crickets and salamanders.").define("spawnCaveLife",true);
    static final ModConfigSpec.BooleanValue CAVE_GROWTH=CONFIG.comment("Grow moss and fungi in new wet limestone caverns.").define("generateCaveGrowth",true);
    static final ModConfigSpec.BooleanValue RAINFOREST=CONFIG.comment("Spawn toucans, sloths, tapirs, dart frogs and morphos.").define("spawnRainforestLife",true);
    static final ModConfigSpec.BooleanValue REGIONAL_FEED=CONFIG.comment("Enable foraging and hunting for all six regional groups.").define("regionalForaging",true);
    static final ModConfigSpec.BooleanValue BANK_LIFE=CONFIG.comment("Allow beavers, crocodiles, capybaras and flamingos to spawn.").define("spawnBankLife",true);
    static final ModConfigSpec.BooleanValue BANK_HUNT=CONFIG.comment("Kingfisher and crocodile fishing, restricted to wild Strata fish.").define("bankFishing",true);
    static final ModConfigSpec.BooleanValue BANK_FOOD=CONFIG.comment("Shore feeding and cosmetic beaver branch collection. Never changes blocks.").define("bankForaging",true);
    static final ModConfigSpec.BooleanValue REGIONAL_HUNT=CONFIG.comment("Hunt only wild prey of the same habitat group.").define("regionalPredation",true);
    static final ModConfigSpec.BooleanValue FORAGE=CONFIG.comment("Enable woodland food searches, acorn feeding and hunting.").define("forestForaging",true);
    static final ModConfigSpec.BooleanValue PREDATION=CONFIG.comment("Allow boar and raccoon dogs to hunt wild, unprotected beetles.").define("beetlePredation",true);
    private static final ModConfigSpec.BooleanValue WOODS=CONFIG.define("spawnWoodlandLife",true);
    static boolean woodlandLife() { return WOODS.get(); }
    static final ModConfigSpec.BooleanValue SPRINGS=CONFIG.comment("Place hot springs in volcanic terrain. Match this setting for seed comparisons.").define("generateHotSprings",true);
    private static final ModConfigSpec.BooleanValue OUTCROPS=CONFIG.define("generateOutcrops",true);
    private static final ModConfigSpec.BooleanValue TIMBERS=CONFIG.comment(
            "Mark an ore-bearing support beam in vanilla mineshafts in new Continents chunks. Match this setting when comparing worlds by seed.").define("markMineTimbers",true);
    static final ModConfigSpec.BooleanValue LOCAL_WOOD=CONFIG.comment("Use local timber in vanilla houses, farms, stalls and lamps. Match this setting for seed comparisons.").define("regionalVillageWood",true);
    static final ModConfigSpec.BooleanValue PROSPECTS=CONFIG.comment("Cut short drifts through natural stone to exposed ore faces. Match this setting for seed comparisons.").define("generateProspectDrifts",true);
    static final ModConfigSpec.BooleanValue WORKINGS=CONFIG.comment("Add mining camps and abandoned trial workings in new layout 25 chunks. Match this setting for seed comparisons.").define("generateMineWorkings",true);
    static final ModConfigSpec.BooleanValue RUINS=CONFIG.comment("Place old stone chambers in karst and crystal cave walls. Match this setting for seed comparisons.").define("generateCaveRuins",true);
    static final ModConfigSpec.BooleanValue MARINE_SITES=CONFIG.comment("Reject unsuitable shipwreck and ocean ruin sites. Match this setting for seed comparisons.").define("filterMarineSites",true);
    static boolean mineTimbers() { return TIMBERS.get(); }
    static boolean outcrops() { return OUTCROPS.get(); }

    static void register(ModContainer mod) {
        mod.registerConfig(ModConfig.Type.SERVER,CONFIG.build(),"strata-server.toml");
        NeoForge.EVENT_BUS.addListener(RiverNavigation::onRider);
    }

    // Player-controlled boats integrate on the local pilot. Do not also push on the server.
    private static void onRider(PlayerTickEvent.Post event) {
        var player=event.getEntity();
        if(!player.level().isClientSide || !player.isLocalPlayer()
                || !(player.getVehicle() instanceof Boat boat)
                || boat.getControllingPassenger()!=player || !ENABLED.get()) return;
        apply(boat,boat.getPaddleState(0) && boat.getPaddleState(1));
    }

    private record Column(BlockState bed,double surface,boolean clear) {}
    private static boolean water(BlockState state) {
        return state.is(Blocks.WATER) || state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS)
                || state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT);
    }
    // Follow the wet column through aquatic plants. Never request missing chunks.
    private static Column column(Level level,BlockPos p) {
        if(!level.hasChunkAt(p)) return null;
        if(level.getBlockState(p).isAir()) p=p.below();
        if(!water(level.getBlockState(p))) return null;
        for(int i=0;i<3 && water(level.getBlockState(p.above()));i++) p=p.above();
        if(!level.getBlockState(p.above()).isAir()) return null;
        double surface=p.getY()+level.getFluidState(p).getOwnHeight();
        for(int i=1;i<=10;i++) {
            var state=level.getBlockState(p.below(i));
            if(state.is(Strata.BED.get())) return new Column(state,surface,level.getBlockState(p.above(2)).isAir() && level.getBlockState(p.above(3)).isAir());
            if(!water(state)) break;
        }
        return null;
    }

    // Buoyancy is independent of paddle input. In vanilla a submerged hull
    // loses buoyancy even after the pilot dismounts. Never teleport through
    // ceilings or assist a boat in a bubble column or a waterfall.
    public static void resurface(Boat boat) {
        if(!boat.isUnderWater() || !ENABLED.get() || boat.isRemoved()
                || boat.getType()!=EntityType.BOAT && boat.getType()!=EntityType.CHEST_BOAT) return;
        Level level=boat.level();
        BlockPos start=boat.blockPosition(),p=start;
        if(!level.hasChunkAt(start) || !water(level.getBlockState(start))) return;
        for(int i=0;i<24 && water(level.getBlockState(p.above()));i++) p=p.above();
        if(!level.getBlockState(p.above()).isAir() || !level.getBlockState(p.above(2)).isAir()) return;
        double surface=p.getY()+level.getFluidState(p).getOwnHeight();
        if(surface-boat.getY()<.54 || !level.noCollision(boat,boat.getBoundingBox().move(0,.23,0))) return;
        boolean river=false;
        for(int i=1;i<=24;i++) {
            var bed=level.getBlockState(p.below(i));
            if(water(bed)) continue;
            if(bed.is(Strata.BED.get())) {
                if(bed.getValue(Riverbed.FLOW)>=3) return;
                river=bed.getValue(Riverbed.NATURAL);
            }
            break;
        }
        if(!river && !(level.getBiome(p).is(net.minecraft.tags.BiomeTags.IS_RIVER) && level.canSeeSky(p.above()))) return;
        var v=boat.getDeltaMovement();
        boat.setDeltaMovement(v.x,Math.max(v.y,Math.min(.22,(surface-.37-boat.getY())*.55)),v.z);
    }

    static void apply(Boat boat,boolean paddling) {
        if((boat.getType()!=EntityType.BOAT && boat.getType()!=EntityType.CHEST_BOAT)
                || boat.isRemoved() || boat.onGround()) return;
        Level level=boat.level();
        BlockPos p=boat.blockPosition();
        Column here=column(level,p);
        if(here==null || boat.getY()<here.surface-1.45 || boat.getY()>here.surface+.2) return;
        int flow=here.bed.getValue(Riverbed.FLOW);
        if(flow==0 || flow==4) return;
        Direction down=here.bed.getValue(Riverbed.DOWNSTREAM);
        int dx=down.getStepX(),dz=down.getStepZ();
        Vec3 v=boat.getDeltaMovement();
        double along=dx*v.x+dz*v.z;
        // Capped input to vanilla drag, in blocks per tick per tick.
        double force=switch(flow) { case 1 -> .006; case 2 -> .023; default -> .052; };
        double push=Math.min(force,Math.max(0,.55-along));
        double vy=v.y;
        if(paddling && here.clear && flow<=2 && vy>-.38) {
            // A diagonal channel can change cardinal heading on the step.
            // Sample the actual bow path rather than the stored axis alone.
            double speed=v.horizontalDistance();
            double ux=speed>.012?v.x/speed:-dx,uz=speed>.012?v.z/speed:-dz;
            double goal=here.surface;
            if(along<.01) for(int i=1;i<=3;i++) {
                var q=BlockPos.containing(boat.getX()+ux*i,boat.getY(),boat.getZ()+uz*i);
                Column next=column(level,q);
                if(next==null || !next.clear || next.bed.getValue(Riverbed.FLOW)<1
                        || next.bed.getValue(Riverbed.FLOW)>2 || next.surface-here.surface>1.01) break;
                goal=Math.max(goal,next.surface-.13*(i-1));
            }
            // Continue restoring freeboard after the bow crosses the lip,
            // even when the next column is level or the current stalls us.
            double deficit=goal-.37-boat.getY();
            if(deficit>0 && (goal>here.surface || here.surface-boat.getY()>.52)) {
                vy=Math.max(vy,Math.min(.21,deficit*.65));
                if(along<0) push*=.35;
            }
        }
        boat.setDeltaMovement(v.x+dx*push,vy,v.z+dz*push);
    }
}
