package dev.xpotato.mc.strata;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class RiverFeatureTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void riverbed(GameTestHelper h) {
        var level=h.getLevel();
        var registry=level.registryAccess();
        var biomes=registry.registryOrThrow(Registries.BIOME);
        var key=ResourceLocation.parse("strata:riverbed");
        var feature=registry.registryOrThrow(Registries.PLACED_FEATURE).get(key);
        h.assertTrue(feature!=null && biomes.get(Biomes.RIVER).getGenerationSettings().hasFeature(feature),"river feature");
        for(var other:java.util.List.of(Biomes.OCEAN,Biomes.FROZEN_RIVER,Biomes.PLAINS))
            h.assertTrue(!biomes.get(other).getGenerationSettings().hasFeature(feature),"unexpected biome");
        h.assertTrue(RiverNavigation.generate(),"default generation");
        h.assertTrue(RiverFeature.heading(0,1,-1,0,4)==Direction.EAST,"coast outweighs conflicting map");
        h.assertTrue(RiverFeature.heading(0,1,0,1,-1)==null,"flat");
        h.assertTrue(RiverFeature.heading(0,1,0,1,4)==Direction.WEST,"aligned map");
        h.assertTrue(RiverFeature.heading(0,1,0,1,2)==null,"across river");
        for(int d=0;d<8;d+=2) {
            var expected=new Direction[]{Direction.EAST,Direction.SOUTH,Direction.WEST,Direction.NORTH}[d/2];
            h.assertTrue(RiverFeature.heading(expected.getStepZ(),-expected.getStepX(),0,0,d)==expected,"D8 "+d);
        }
        var map=new RiverMap(-1,-64,-64,2,".024");
        h.assertTrue(map.hint(-1,-32,-64)==0 && map.hint(-1,-33,-64)==-1
                && map.hint(-1,0,0)==4 && map.hint(-1,32,0)==-1 && map.hint(0,0,0)==-1,"survey bounds");
        h.assertTrue(RiverMap.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"width\":2,\"cells\":\"0\"}")).error().isPresent(),"malformed survey");
        var climate=RandomState.create(registry.asGetterLookup(),NoiseGeneratorSettings.OVERWORLD,42L).sampler();
        int resolved=0;
        for(int n=-128;n<128;n++) {
            var dir=RiverFeature.checkedHeading(climate,RiverMap.EMPTY,42L,n*16+8,62,8);
            if(dir!=null) {
                resolved++;
                var adjacent=RiverFeature.checkedHeading(climate,RiverMap.EMPTY,42L,n*16+8+16*dir.getStepX(),62,8+16*dir.getStepZ());
                h.assertTrue(adjacent!=dir.getOpposite(),"opposing boundary");
            }
            h.assertTrue(dir==RiverFeature.checkedHeading(climate,map,42L,n*16+8,62,8),"seed isolation");
        }
        h.assertTrue(resolved>0,"overworld sampler");
        var shovel=new ItemStack(Items.DIAMOND_SHOVEL);
        shovel.enchant(registry.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.FORTUNE),3);
        var water=Blocks.WATER.defaultBlockState();
        for(int i=1;i<=10;i++) {
            var floor=h.absolutePos(new BlockPos(i,2,3));
            level.setBlock(floor.below(),(i==9?Blocks.AIR:Blocks.STONE).defaultBlockState(),2);
            level.setBlock(floor,(i==6?Blocks.CLAY:Blocks.GRAVEL).defaultBlockState(),2);
            int depth=Math.min(i,5);
            if(i>5) depth=2;
            for(int j=1;j<=depth;j++) level.setBlock(floor.above(j),water,2);
            var top=floor.above(depth);
            level.setBlock(top.above(),(i==7?Blocks.ICE:Blocks.AIR).defaultBlockState(),2);
            if(i==8) level.setBlock(top,water.setValue(LiquidBlock.LEVEL,2),2);
            if(i==10) level.setBlock(floor.above(),Blocks.SEAGRASS.defaultBlockState(),2);
            var before=level.getBlockState(floor);
            h.assertTrue(RiverFeature.mark(level,top,Direction.WEST)==(i<=4),"column "+i);
            var state=level.getBlockState(floor);
            if(i>4) { h.assertTrue(state==before,"unchanged "+i); continue; }
            h.assertTrue(state.is(Strata.BED.get()) && state.getValue(Riverbed.NATURAL)
                    && state.getValue(Riverbed.FLOW)==1 && state.getValue(Riverbed.DOWNSTREAM)==Direction.WEST,"bed");
            for(int j=1;j<=depth;j++) h.assertTrue(level.getBlockState(floor.above(j))==water,"water");
            h.assertTrue(!RiverFeature.mark(level,top,Direction.EAST),"idempotence");
            var loot=Block.getDrops(state,level,floor,null,null,shovel);
            h.assertTrue(loot.size()==1 && loot.getFirst().is(Items.FLINT),"natural gravel fortune");
        }
        com.mojang.logging.LogUtils.getLogger().info("STRATA_BED_OK");
        h.succeed();
    }
}
