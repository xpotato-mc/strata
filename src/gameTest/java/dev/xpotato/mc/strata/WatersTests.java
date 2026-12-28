package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.xpotato.mc.strata.MarineLife.Species.*;
import static dev.xpotato.mc.strata.Waters.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class WatersTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void waters(GameTestHelper h) {
        var w=h.getLevel();
        var reg=w.registryAccess().registryOrThrow(Registries.BIOME);
        var cold=reg.getHolderOrThrow(Biomes.COLD_OCEAN);
        var warm=reg.getHolderOrThrow(Biomes.WARM_OCEAN);
        h.assertTrue(tagged(cold,2)==COLD && tagged(cold,24)==COLD && tagged(cold,25)==null,"cold shelf");
        h.assertTrue(tagged(warm,10)==null && tagged(warm,31)==null && tagged(cold,32)==DEEP
                && tagged(reg.getHolderOrThrow(Biomes.DEEP_OCEAN),64)==DEEP,"deep threshold");
        h.assertTrue(tagged(reg.getHolderOrThrow(Biomes.RIVER),2)==STREAM
                && tagged(reg.getHolderOrThrow(Biomes.SWAMP),2)==LAKE
                && tagged(reg.getHolderOrThrow(Biomes.PLAINS),32)==null,"freshwater tags");
        var lake=Landform.shape(new Landform.Point(.45,.78,0),85,62,true);
        var gorge=Landform.shape(new Landform.Point(.5,-.65,0),110,62,true);
        h.assertTrue(channel(lake,lake.water())==LAKE && channel(gorge,gorge.water())==STREAM
                && channel(lake,lake.floor())==null && channel(gorge,gorge.water()+1)==null,"terrain");
        int species=0;
        for(var water:Waters.values()) {
            for(var k:MarineLife.Species.values()) {
                boolean found=water.candidates().stream().anyMatch(s->s.type==k.type.get() && s.getWeight().asInt()==k.weight);
                h.assertTrue(found==(k.waters==water),"spawn list "+water+" "+k);
                if(found) species++;
            }
        }
        h.assertTrue(species==9,"nine habitat species");
        var p=h.absolutePos(new BlockPos(10,46,3));
        w.setBlock(p.below(),Blocks.GRAVEL.defaultBlockState(),2);
        for(int i=0;i<5;i++) w.setBlock(p.above(i),Blocks.WATER.defaultBlockState(),2);
        int sea=p.getY()-10;
        h.assertTrue(STREAM.column(STREAM_CRAB,w,p,sea) && !STREAM.column(STREAM_CRAB,w,p.above(),sea),"bottom");
        h.assertTrue(LAKE.column(COMMON_CARP,w,p.above(),sea) && !LAKE.column(COMMON_CARP,w,p.above(4),sea),"lake depth");
        h.assertTrue(STREAM.column(WHITE_SPOTTED_CHAR,w,p.above(4),sea),"shallow stream");
        h.assertTrue(DEEP.column(GIANT_ISOPOD,w,p,sea) && DEEP.column(FOOTBALLFISH,w,p.above(),sea),"open ocean");
        w.setBlock(p.above(5),Blocks.STONE.defaultBlockState(),2);
        h.assertTrue(!DEEP.column(FOOTBALLFISH,w,p.above(),sea) && !LAKE.column(COMMON_CARP,w,p.above(),sea),"cave");
        h.assertTrue(!bed(STREAM_CRAB,Strata.BED.get().defaultBlockState()) &&
                bed(STREAM_CRAB,Strata.BED.get().defaultBlockState().setValue(Riverbed.NATURAL,true)),"riverbed");
        for(int i=5;i>=-1;i--) w.setBlock(p.above(i),Blocks.AIR.defaultBlockState(),2);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_WATERS_OK species={}",species);
        h.succeed();
    }
}
