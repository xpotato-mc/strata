package dev.xpotato.mc.strata;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** One placement draw for the entire forest palette, independent of registry size. */
final class RegionalTrees extends Feature<NoneFeatureConfiguration> {
    enum Tree {
        SUGI, RED_PINE, KAYA, GINKGO, MULBERRY, EUROPEAN_BEECH, LARCH, EUCALYPTUS, KAPOK, UMBRELLA_THORN, JAPANESE_MAPLE, SILVER_FIR, ALDER;
        final String id=name().toLowerCase(Locale.ROOT);
        final ResourceKey<ConfiguredFeature<?,?>> key=ResourceKey.create(Registries.CONFIGURED_FEATURE,
                ResourceLocation.parse("strata:"+id));
        final ResourceLocation young=ResourceLocation.parse("strata:young_"+id);
        final ResourceLocation wild=ResourceLocation.parse("strata:wild_"+id);
    }
    record Wood(Supplier<? extends Block> log,Supplier<? extends Block> planks,
                Supplier<? extends Block> leaves,Supplier<? extends Block> sapling) {}
    static final EnumMap<Tree,Wood> WOODS=new EnumMap<>(Tree.class);
    static void register(IEventBus bus,DeferredRegister.Blocks blocks,DeferredRegister.Items items) {
        for(Tree t:Tree.values()) {
            var grower=new TreeGrower("strata:"+t.id,Optional.empty(),Optional.of(t.key),Optional.empty());
            var wood=new Wood(
                blocks.register(t.id+"_log",()->new RotatedPillarBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LOG))),
                blocks.register(t.id+"_planks",()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS))),
                blocks.register(t.id+"_leaves",()->new LeavesBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES))),
                blocks.register(t.id+"_sapling",()->new SaplingBlock(grower,BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_SAPLING))));
            WOODS.put(t,wood);
            items.registerSimpleBlockItem(t.id+"_log",wood.log);
            items.registerSimpleBlockItem(t.id+"_planks",wood.planks);
            items.registerSimpleBlockItem(t.id+"_leaves",wood.leaves);
            items.registerSimpleBlockItem(t.id+"_sapling",wood.sapling);
        }
        var features=DeferredRegister.create(Registries.FEATURE,"strata");
        features.register("surface_rocks",SurfaceRocks::new);
        features.register("regional_trees",RegionalTrees::new);
        features.register(bus);
    }
    private RegionalTrees() { super(NoneFeatureConfiguration.CODEC); }
    private static TagKey<Biome> tag(String key) {
        return TagKey.create(Registries.BIOME,ResourceLocation.parse("strata:"+key));
    }
    static final TagKey<Biome> HABITAT=tag("regional_trees");
    private static final TagKey<Biome> TROPICS=tag("tropical_flora"),SAVANNA=tag("savanna_flora");
    static Tree choose(Holder<Biome> biome,int height,boolean wet,int roll) {
        if(!biome.is(HABITAT) || height<0 || height>=Ecotones.line(biome)) return null;
        if(biome.is(Region.WOODS)) return roll<4?Tree.JAPANESE_MAPLE:roll<7?Tree.EUROPEAN_BEECH:Tree.RED_PINE;
        if(biome.is(SAVANNA)) return roll<5?Tree.UMBRELLA_THORN:Tree.EUCALYPTUS;
        if(biome.is(TROPICS)) return Tree.KAPOK;
        if(biome.value().getBaseTemperature()<=.30f || height>=56)
            return roll<3?Tree.LARCH:roll<6?Tree.SILVER_FIR:Tree.RED_PINE;
        if(wet) return roll<4?Tree.ALDER:roll<6?Tree.SUGI:Tree.MULBERRY;
        return switch(roll) {
            case 0 -> Tree.EUROPEAN_BEECH;
            case 1 -> Tree.JAPANESE_MAPLE;
            case 2 -> Tree.KAYA;
            case 3 -> Tree.GINKGO;
            case 4 -> Tree.MULBERRY;
            case 5 -> Tree.SUGI;
            default -> Tree.RED_PINE;
        };
    }
    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        var world=ctx.level();
        if(!RiverNavigation.regionalTrees() || !world.getLevel().dimension().equals(Level.OVERWORLD)) return false;
        var rng=ctx.random();
        int x=(ctx.origin().getX()&~15)+rng.nextInt(16),z=(ctx.origin().getZ()&~15)+rng.nextInt(16);
        double density=ForestFloor.density(world.getSeed(),x,z);
        if(rng.nextDouble()>=density) return false;
        int y=world.getHeight(Heightmap.Types.OCEAN_FLOOR,x,z);
        if(y<=world.getMinBuildHeight() || y+20>=world.getMaxBuildHeight()) return false;
        var p=new BlockPos(x,y,z);
        // Ocean floor includes solid leaves. A covered site may host understory only.
        var canopy=world.getBlockState(p.below());
        boolean shade=canopy.is(BlockTags.LEAVES);
        if(shade) {
            if(!RiverNavigation.understory()) return false;
            for(int i=0;i<18 && p.getY()>world.getMinBuildHeight()+1;i++) {
                var below=world.getBlockState(p.below());
                if(!below.isAir() && !below.is(BlockTags.LEAVES)) break;
                p=p.below();
            }
        }
        var b=world.getBiome(p);
        if(!b.is(HABITAT) || (b.is(SAVANNA) && rng.nextBoolean())) return false;
        if(!world.getBlockState(p.below()).is(BlockTags.DIRT) || !world.getFluidState(p).isEmpty()
                || !world.getBlockState(p).canBeReplaced() || !world.ensureCanWrite(p)) return false;
        int height=p.getY()-ctx.chunkGenerator().getSeaLevel();
        double chance=Ecotones.canopyChance(b,height);
        if(height<0 || chance<=0 || (chance<1 && rng.nextDouble()>=chance)) return false;
        boolean wet=WildPlants.waterside(world,p.below());
        boolean margin=b.is(Ecotones.OPEN);
        if(!Ecotones.eligible(b,wet,shade || (margin && !wet && Ecotones.nearbyCrown(world,p)))) return false;
        boolean low=(margin && !wet) || chance<.5;
        var t=choose(b,height,wet,ForestFloor.standRoll(world.getSeed(),x,z,rng.nextInt(32)));
        if(t==null) return false;
        boolean changed=false;
        if(!shade) {
            if(!low && RiverNavigation.fallenLogs() && rng.nextInt(12)==0) {
                var direction=ForestFloor.direction(rng.nextInt(4));
                int length=2+rng.nextInt(3);
                changed=ForestFloor.fall(world,p,WOODS.get(t).log().get(),direction,length);
                if(changed && (wet || b.is(TROPICS) || (b.value().hasPrecipitation() && rng.nextInt(4)==0))) {
                    int start=rng.nextInt(length);
                    ForestFloor.moss(world,p.relative(direction,start));
                    if(start+1<length && rng.nextBoolean()) ForestFloor.moss(world,p.relative(direction,start+1));
                }
            }
            if(!changed) {
                var feature=world.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(low?t.young:t.wild);
                changed=feature!=null && feature.place(world,ctx.chunkGenerator(),rng,p);
            }
        }
        if(RiverNavigation.understory() && (changed || shade)) {
            Block litter=RiverNavigation.litter() && !b.is(SAVANNA)
                    ?ForestFloor.litter(shade?canopy.getBlock():WOODS.get(t).leaves().get()):null;
            for(int i=0;i<4;i++) {
                var q=p.offset(rng.nextInt(5)-2,0,rng.nextInt(5)-2);
                if(!ForestFloor.sameChunk(p,q)) continue;
                Block cover=litter!=null && rng.nextBoolean()?litter:b.is(SAVANNA)?Blocks.SHORT_GRASS:
                        (wet || b.is(TROPICS)) && rng.nextBoolean()?Blocks.MOSS_CARPET:Blocks.FERN;
                changed|=ForestFloor.cover(world,q,cover);
            }
        }
        return changed;
    }
}
