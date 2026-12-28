package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class EcotoneTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void ecotones(GameTestHelper h) {
        var w=h.getLevel();
        var biomes=w.registryAccess().registryOrThrow(Registries.BIOME);
        var rocks=w.registryAccess().registryOrThrow(Registries.PLACED_FEATURE)
                .get(ResourceLocation.parse("strata:surface_rocks"));
        var configured=w.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        for(var t:RegionalTrees.Tree.values()) h.assertTrue(configured.get(t.young)!=null,"young feature "+t);
        var forest=biomes.getHolderOrThrow(Biomes.FOREST);
        var meadow=biomes.getHolderOrThrow(Biomes.MEADOW);
        var river=biomes.getHolderOrThrow(Biomes.RIVER);
        var plain=biomes.getHolderOrThrow(Biomes.PLAINS);
        h.assertTrue(rocks!=null && meadow.value().getGenerationSettings().hasFeature(rocks),"rocks registered");
        h.assertTrue(Ecotones.line(biomes.getHolderOrThrow(Biomes.SNOWY_TAIGA))==48 &&
                Ecotones.line(biomes.getHolderOrThrow(Biomes.TAIGA))==68,"cold line");
        h.assertTrue(Ecotones.canopyChance(forest,64)==1 && Ecotones.canopyChance(forest,76)==.5
                && Ecotones.canopyChance(forest,88)==0,"canopy taper");
        h.assertTrue(!Ecotones.eligible(plain,false,false) && Ecotones.eligible(plain,false,true),"grassland");
        h.assertTrue(!Ecotones.eligible(river,false,true) && Ecotones.eligible(river,true,false)
                && RegionalTrees.choose(river,1,true,0)==RegionalTrees.Tree.ALDER,"riverbank");
        var p=h.absolutePos(new BlockPos(8,30,3));
        var q=p.offset((p.getX()&15)<8?4:-4,4,0);
        w.setBlock(q,Blocks.OAK_LEAVES.defaultBlockState(),2);
        h.assertTrue(Ecotones.nearbyCrown(w,p),"tree edge");
        w.setBlock(q,Blocks.AIR.defaultBlockState(),2);
        w.setBlock(p.below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
        h.assertTrue(!SurfaceRocks.placeRock(w,p,false),"preserve turf");
        w.setBlock(p.below(),Blocks.STONE.defaultBlockState(),2);
        w.setBlock(p,Blocks.WATER.defaultBlockState(),2);
        h.assertTrue(!SurfaceRocks.placeRock(w,p,true),"preserve water");
        w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        h.assertTrue(SurfaceRocks.placeRock(w,p,true) && w.getBlockState(p).is(Blocks.MOSSY_COBBLESTONE),"moss");
        w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        w.setBlock(p.below(),Blocks.AIR.defaultBlockState(),2);
        int lift=0;
        var pt=new Landform.Point(-.23,0,.52);
        var ground=new Landform.Shape(Landform.Kind.BASE,65,65);
        h.assertTrue(Coasts.inShoreBand(pt) && !Coasts.inShoreBand(new Landform.Point(.25,0,0)),"inland sand");
        var previous=Coasts.apply(pt,ground,62);
        for(int x=-128;x<128;x++) {
            var s=Coasts.profile(pt,ground,62,x,0,true);
            int diff=s.floor()-previous.floor();
            h.assertTrue(Coasts.profile(pt,ground,62,x,0,false).equals(previous) &&
                    diff>=0 && diff<=3 && !s.wet(),"dry dune");
            lift=Math.max(lift,diff);
        }
        h.assertTrue(lift==3,"dune crest");
        com.mojang.logging.LogUtils.getLogger().info("STRATA_EDGES_OK dune={}",lift);
        h.succeed();
    }
}
