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
public final class WetlandTests {
    @GameTest(templateNamespace="strata",template="wetland")
    public static void margins(GameTestHelper h) {
        var w=h.getLevel();
        var reg=w.registryAccess();
        var biomes=reg.registryOrThrow(Registries.BIOME);
        var feature=reg.registryOrThrow(Registries.PLACED_FEATURE).get(ResourceLocation.parse("strata:wetland"));
        for(var key:java.util.List.of(Biomes.SWAMP,Wetland.LAKE,Biomes.RIVER,Region.DELTA,Region.MARSH,Biomes.OCEAN)) {
            var b=biomes.getHolderOrThrow(key);
            boolean allowed=key.equals(Biomes.SWAMP) || key.equals(Wetland.LAKE);
            h.assertTrue(feature!=null && b.is(Wetland.MARGINS)==allowed
                    && b.value().getGenerationSettings().hasFeature(feature)==allowed,"coverage "+key);
        }
        var a=h.absolutePos(new BlockPos(5,4,5));
        var p=a.offset((8-a.getX())&15,0,(8-a.getZ())&15);
        var clear=BlockPos.betweenClosed(p.offset(-4,-2,-4),p.offset(4,2,4));
        try {
            w.setBlock(p,Blocks.GRASS_BLOCK.defaultBlockState(),2);
            w.setBlock(p.below(),Blocks.DIRT.defaultBlockState(),2);
            h.assertTrue(!Wetland.bank(w,p,true,0),"dry bank");
            w.setBlock(p.east(),Blocks.WATER.defaultBlockState(),2);
            h.assertTrue(Wetland.bank(w,p,true,0) && w.getBlockState(p).is(Strata.PEAT.get())
                    && w.getBlockState(p.below()).is(Strata.PEAT.get())
                    && w.getBlockState(p.above()).is(WildPlants.PLANTS.get(WildPlants.Species.COTTONGRASS).get()),"peat");
            w.setBlock(p.above(),Blocks.AIR.defaultBlockState(),2);
            w.setBlock(p,Blocks.FARMLAND.defaultBlockState(),2);
            h.assertTrue(!Wetland.bank(w,p,true,1),"farmland");
            w.setBlock(p,Blocks.CLAY.defaultBlockState(),2);
            h.assertTrue(Wetland.bank(w,p,false,1) && w.getBlockState(p.above()).is(WildPlants.PLANTS.get(WildPlants.Species.REED).get()),"reed");
            for(var q:clear) w.setBlock(q,Blocks.AIR.defaultBlockState(),2);
            for(var q:BlockPos.betweenClosed(p.offset(-4,-2,-4),p.offset(4,-1,4)))
                w.setBlock(q,Blocks.WATER.defaultBlockState(),2);
            h.assertTrue(!Wetland.raft(w,p.east(4),false),"chunk edge");
            var end=p.offset(4,0,4);
            w.setBlock(end.below(2),Blocks.STONE.defaultBlockState(),2);
            h.assertTrue(!Wetland.raft(w,p,false) && w.getBlockState(p).isAir(),"shallow");
            w.setBlock(end.below(2),Blocks.WATER.defaultBlockState(),2);
            w.setBlock(end,Blocks.OAK_PLANKS.defaultBlockState(),2);
            h.assertTrue(!Wetland.raft(w,p,true) && w.getBlockState(p).isAir(),"obstacle");
            w.setBlock(end,Blocks.AIR.defaultBlockState(),2);
            h.assertTrue(Wetland.raft(w,p,true),"open water");
            int mats=0;
            for(var q:BlockPos.betweenClosed(p.offset(-4,0,-4),end)) {
                h.assertTrue(w.getFluidState(q.below()).isSource(),"lost source");
                if(w.getBlockState(q).is(Strata.MAT.get())) {
                    h.assertTrue(Math.abs(q.getX()-p.getX())<=1 && Math.abs(q.getZ()-p.getZ())<=1,"clearance");
                    mats++;
                } else h.assertTrue(w.getBlockState(q).isAir(),"obstructed ring");
            }
            h.assertTrue(mats==7 && !Wetland.raft(w,p,false),"repeated island");
        } finally {
            for(var q:clear) w.setBlock(q,Blocks.AIR.defaultBlockState(),2);
        }
        // Tick an isolated duck on a level pond. There is no dry target in its search radius.
        var pond=h.absolutePos(new BlockPos(14,5,14));
        var water=BlockPos.betweenClosed(pond.offset(-9,-1,-9),pond.offset(9,0,9));
        var duck=FieldAnimal.Species.MALLARD.type.get().create(w);
        try {
            for(var q:water) w.setBlock(q,Blocks.WATER.defaultBlockState(),2);
            duck.moveTo(pond.getX()+.5,pond.getY()+.74,pond.getZ()+.5,0,0);
            duck.getRandom().setSeed(421);
            duck.tickCount=Math.floorMod(-duck.getId(),10);
            boolean paddle=false;
            for(int i=0;i<20;i++) {
                duck.tick();
                if(duck.isInWater() && !duck.isUnderWater() && !duck.flying()
                        && duck.getDeltaMovement().horizontalDistanceSqr()>.0004) {
                    paddle=true;
                    break;
                }
            }
            h.assertTrue(paddle,"floating mallard must choose a swimming target");
        } finally {
            duck.discard();
            for(var q:water) w.setBlock(q,Blocks.AIR.defaultBlockState(),2);
        }
        com.mojang.logging.LogUtils.getLogger().info("STRATA_WETLAND_OK mats=7 clearance=3");
        h.succeed();
    }
}
