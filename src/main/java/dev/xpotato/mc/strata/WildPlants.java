package dev.xpotato.mc.strata;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

final class WildPlants extends Feature<NoneFeatureConfiguration> {
    enum Soil { EARTH, SAND, SCREE, CLAY, OTHER }
    enum Species {
        KOMAKUSA, COTTONGRASS, LINGONBERRY, WOOD_VIOLET, YARROW, OSTRICH_FERN,
        BIRDS_NEST_FERN, HELICONIA, RED_OAT_GRASS, AGAVE, CATTAIL, BEACH_MORNING_GLORY, SEA_THRIFT,
        EDELWEISS(KOMAKUSA), ALPINE_GENTIAN(KOMAKUSA), MOUNTAIN_AVENS(KOMAKUSA),
        MARSH_MARIGOLD(COTTONGRASS), BOG_ROSEMARY(COTTONGRASS), BOG_ASPHODEL(COTTONGRASS),
        HEATHER(LINGONBERRY), ARCTIC_STARFLOWER(LINGONBERRY), TWINFLOWER(LINGONBERRY),
        BLUEBELL(WOOD_VIOLET), WOOD_ANEMONE(WOOD_VIOLET), TRILLIUM(WOOD_VIOLET),
        OXEYE_DAISY(YARROW), CORN_POPPY(YARROW), LUPINE(YARROW),
        ROYAL_FERN(OSTRICH_FERN), SKUNK_CABBAGE(OSTRICH_FERN), FORGET_ME_NOT(OSTRICH_FERN),
        CALADIUM(BIRDS_NEST_FERN), JEWEL_ORCHID(BIRDS_NEST_FERN), ANTHURIUM(BIRDS_NEST_FERN),
        BIRD_OF_PARADISE(HELICONIA), TORCH_GINGER(HELICONIA), SCARLET_SAGE(HELICONIA),
        ELEPHANT_GRASS(RED_OAT_GRASS), GLORIOSA(RED_OAT_GRASS), LION_EAR(RED_OAT_GRASS),
        ALOE(AGAVE), DESERT_MARIGOLD(AGAVE), YUCCA(AGAVE),
        JAPANESE_IRIS(CATTAIL), PURPLE_LOOSESTRIFE(CATTAIL), BULRUSH(CATTAIL),
        BEACH_PEA(BEACH_MORNING_GLORY), BEACH_EVENING_PRIMROSE(BEACH_MORNING_GLORY), BEACH_VITEX(BEACH_MORNING_GLORY),
        SEA_HOLLY(SEA_THRIFT), OYSTERLEAF(SEA_THRIFT), SCURVY_GRASS(SEA_THRIFT),
        REED, GLASSWORT(REED), SEA_LAVENDER(REED), SEA_ASTER(REED);
        final Species habitat;
        Species() { habitat=this; }
        Species(Species habitat) { this.habitat=habitat; }
        String id() { return name().toLowerCase(Locale.ROOT); }
        boolean accepts(Soil ground) {
            return switch(habitat) {
                case KOMAKUSA -> ground==Soil.SCREE || ground==Soil.EARTH;
                case BEACH_MORNING_GLORY, AGAVE -> ground==Soil.SAND || ground==Soil.EARTH;
                case SEA_THRIFT -> ground==Soil.SCREE || ground==Soil.SAND || ground==Soil.EARTH;
                case REED, CATTAIL, COTTONGRASS -> ground==Soil.EARTH || ground==Soil.CLAY;
                default -> ground==Soil.EARTH;
            };
        }
    }
    private static final EnumMap<Species,Species[]> POOLS=new EnumMap<>(Species.class);
    static {
        var all=Species.values();
        for(var root:all) if(root==root.habitat) {
            var pool=java.util.Arrays.stream(all).filter(s->s.habitat==root).toArray(Species[]::new);
            if(pool.length!=4) throw new IllegalStateException("Expected four species for "+root);
            POOLS.put(root,pool);
        }
    }

    // Nearby clusters tend to share one species. One in four draws from the entire habitat.
    static Species patch(Species root,long seed,int x,int z,int roll) {
        long key=seed ^ ((x>>6)*0x9e3779b97f4a7c15L) ^ ((z>>6)*0xd1b54a32d192ed03L);
        key=(key^(key>>>30))*0xbf58476d1ce4e5b9L;
        key=(key^(key>>>27))*0x94d049bb133111ebL;
        int index=roll<4?roll:(int)(key>>>62);
        return POOLS.get(root)[index];
    }
    private static final Direction[] SIDES={Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST};
    static final EnumMap<Species,Supplier<? extends Block>> PLANTS=new EnumMap<>(Species.class);
    private static TagKey<Biome> tag(String id) {
        return TagKey.create(Registries.BIOME,ResourceLocation.parse("strata:"+id));
    }
    static final TagKey<Biome> HABITAT=tag("has_wild_plants");
    private static final TagKey<Biome> COAST=tag("coastal_flora"),TROPICAL=tag("tropical_flora"),
            ALPINE=tag("alpine_flora"),GRASSLAND=tag("savanna_flora"),MARSH=tag("marsh_flora");

    static void register(IEventBus bus,DeferredRegister.Blocks blocks,DeferredRegister.Items items) {
        for(var species:Species.values()) {
            var plant=blocks.register(species.id(),()->new Herb(species,BlockBehaviour.Properties.ofFullCopy(Blocks.DANDELION)));
            PLANTS.put(species,plant);
            items.registerSimpleBlockItem(species.id(),plant);
        }
        var features=DeferredRegister.create(Registries.FEATURE,"strata");
        features.register("wetland",Wetland::new);
        features.register("wild_plants",WildPlants::new);
        features.register("outcrops",Underground::new);
        features.register(bus);
    }
    private WildPlants() { super(NoneFeatureConfiguration.CODEC); }

    static Soil soil(BlockState block) {
        if(block.is(BlockTags.DIRT) || block.is(Blocks.MOSS_BLOCK) || block.is(Strata.PEAT.get()) || block.is(Strata.MAT.get())) return Soil.EARTH;
        if(block.is(BlockTags.SAND)) return Soil.SAND;
        if(block.is(Blocks.CLAY)) return Soil.CLAY;
        if(block.is(Blocks.GRAVEL) || block.is(Blocks.STONE) || block.is(Blocks.ANDESITE)) return Soil.SCREE;
        return Soil.OTHER;
    }
    private static final class Herb extends BushBlock {
        private final Species species;
        Herb(Species species,BlockBehaviour.Properties props) { super(props); this.species=species; }
        @Override public MapCodec<Herb> codec() { return simpleCodec(p->new Herb(species,p)); }
        @Override protected boolean mayPlaceOn(BlockState state,BlockGetter level,BlockPos pos) {
            return species.accepts(soil(state));
        }
    }

    // Permanent habitat. Never read current rain, season or server time during generation.
    static Species choose(Holder<Biome> biome,int aboveSea,Soil soil,boolean wet,boolean shade) {
        if(!biome.is(HABITAT) || soil==Soil.OTHER || aboveSea<0) return null;
        var b=biome.value();
        float t=b.getBaseTemperature();
        Species result;
        if(aboveSea>151) return null;
        if(biome.is(Region.GORGE_BIOME)) return soil==Soil.EARTH?Species.OSTRICH_FERN:
                wet && soil==Soil.CLAY?Species.CATTAIL:null;
        if(wet && !shade && aboveSea<=2 && (biome.is(Region.MARSH) || biome.is(Region.DELTA))) result=Species.REED;
        else if(aboveSea>=Ecotones.line(biome) && (t<=.8f || biome.is(ALPINE))) {
            if(shade) return null;
            result=Species.KOMAKUSA;
        } else if(aboveSea<=9 && biome.is(COAST)) {
            result=t<.55f || soil==Soil.SCREE?Species.SEA_THRIFT:Species.BEACH_MORNING_GLORY;
        } else if(wet || biome.is(MARSH)) {
            if(t<=.30f) result=Species.COTTONGRASS;
            else if(wet && !shade) result=Species.CATTAIL;
            else result=biome.is(TROPICAL)?Species.BIRDS_NEST_FERN:Species.OSTRICH_FERN;
        } else if(t<=.30f) result=Species.LINGONBERRY;
        else if(biome.is(TROPICAL)) result=shade?Species.BIRDS_NEST_FERN:Species.HELICONIA;
        else if(biome.is(GRASSLAND)) result=Species.RED_OAT_GRASS;
        else if(!b.hasPrecipitation()) result=Species.AGAVE;
        else result=shade?Species.WOOD_VIOLET:Species.YARROW;
        return result.accepts(soil)?result:null;
    }

    // Only read the current chunk. Check the ground and the level immediately below it.
    static boolean waterside(net.minecraft.world.level.LevelAccessor world,BlockPos ground) {
        for(Direction d:SIDES) for(int r=1;r<=3;r++) {
            var p=ground.relative(d,r);
            if((p.getX()>>4)!=(ground.getX()>>4) || (p.getZ()>>4)!=(ground.getZ()>>4)) break;
            if(world.getFluidState(p).is(FluidTags.WATER) || world.getFluidState(p.below()).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    static boolean plant(WorldGenLevel world,BlockPos p,Species species) {
        if(!world.getBlockState(p).isAir() || !world.ensureCanWrite(p)) return false;
        var state=PLANTS.get(species).get().defaultBlockState();
        return state.canSurvive(world,p) && world.setBlock(p,state,2);
    }
    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        var world=ctx.level();
        if(!RiverNavigation.wildPlants() || !world.getLevel().dimension().equals(Level.OVERWORLD)) return false;
        int x0=ctx.origin().getX()&~15,z0=ctx.origin().getZ()&~15,sea=ctx.chunkGenerator().getSeaLevel()-1;
        var random=ctx.random();
        boolean changed=false;
        int groups=1+random.nextInt(3);
        for(int i=0;i<groups;i++) {
            int cx=random.nextInt(16),cz=random.nextInt(16),roll=random.nextInt(16);
            for(int j=0;j<4;j++) {
                int x=cx+random.nextInt(5)-2,z=cz+random.nextInt(5)-2;
                if(x<0 || x>=16 || z<0 || z>=16) continue;
                int top=world.getHeight(Heightmap.Types.WORLD_SURFACE,x0+x,z0+z);
                if(top<=sea || top>=world.getMaxBuildHeight()) continue;
                var p=new BlockPos(x0+x,top,z0+z);
                boolean shade=world.getBlockState(p.below()).is(BlockTags.LEAVES);
                if(shade) {
                    for(int k=0;k<12;k++) {
                        var below=world.getBlockState(p.below());
                        if(!below.isAir() && !below.is(BlockTags.LEAVES)) break;
                        p=p.below();
                    }
                }
                var floor=p.below();
                var soil=soil(world.getBlockState(floor));
                if(soil==Soil.OTHER || !world.getBlockState(p).isAir()) continue;
                var b=world.getBiome(p);
                int h=floor.getY()-sea;
                boolean wet=waterside(world,floor);
                var species=choose(b,h,soil,wet,shade);
                if(!shade && b.is(HABITAT)) {
                    if(h>=0 && h<=9 && soil==Soil.SAND && !b.is(COAST)
                            && ctx.chunkGenerator() instanceof Continents gen && gen.layout>=6
                            && b.value().hasPrecipitation() && !b.is(GRASSLAND) && !b.is(TROPICAL)
                            && Coasts.inShoreBand(Landform.single(world.getLevel().getChunkSource().randomState().sampler(),
                                    floor.getX(),floor.getZ()))) {
                        species=b.value().getBaseTemperature()<.55f?Species.SEA_THRIFT:Species.BEACH_MORNING_GLORY;
                    } else if(species==Species.YARROW && b.is(Ecotones.OPEN) && (roll&1)==0
                            && Ecotones.nearbyCrown(world,p)) {
                        species=Species.WOOD_VIOLET;
                    } else if(species==Species.KOMAKUSA && soil==Soil.EARTH && (roll&3)==0) {
                        changed|=ForestFloor.cover(world,p,Blocks.SHORT_GRASS);
                        continue;
                    }
                }
                if(species!=null) changed|=plant(world,p,patch(species,world.getSeed(),x0+cx,z0+cz,roll));
            }
        }
        return changed;
    }
}
