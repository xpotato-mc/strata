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
        h.assertTrue(tagged(reg.getHolderOrThrow(Biomes.RIVER),2)==RIVER
                && tagged(reg.getHolderOrThrow(Biomes.SWAMP),2)==LAKE
                && tagged(reg.getHolderOrThrow(Biomes.PLAINS),32)==null,"freshwater tags");
        var delta=reg.getHolderOrThrow(Region.DELTA);
        var plains=reg.getHolderOrThrow(Biomes.PLAINS);
        var low=new Landform.Shape(Landform.Kind.RIVER,59,62);
        var high=new Landform.Shape(Landform.Kind.RIVER,68,71);
        h.assertTrue(classify(delta,2,low,63)==ESTUARY && tagged(delta,10)==null
                && tagged(reg.getHolderOrThrow(Region.MARSH),1)==ESTUARY,"tidal priority");
        h.assertTrue(classify(plains,2,low,63)==RIVER && classify(plains,-8,high,63)==STREAM
                && classify(reg.getHolderOrThrow(Region.GORGE_BIOME),2,low,63)==STREAM,"river zones");
        h.assertTrue(tagged(reg.getHolderOrThrow(Region.key("lagoon")),3)==INSHORE
                && tagged(reg.getHolderOrThrow(Region.key("coral_reef")),3)==null
                && tagged(reg.getHolderOrThrow(Biomes.DEEP_OCEAN),12)==OFFSHORE,"coastal zones");
        h.assertTrue(!WHITE_SPOTTED_CHAR.inhabits(ESTUARY) && !MASU_SALMON.inhabits(ESTUARY)
                && !STREAM_CRAB.inhabits(ESTUARY) && AYU.inhabits(RIVER)
                && JAPANESE_EEL.inhabits(RIVER) && JAPANESE_EEL.inhabits(ESTUARY)
                && FLATHEAD_MULLET.inhabits(ESTUARY) && FLATHEAD_MULLET.inhabits(INSHORE)
                && YELLOWFIN_GOBY.inhabits(ESTUARY) && YELLOWFIN_GOBY.inhabits(INSHORE)
                && JAPANESE_SARDINE.inhabits(INSHORE) && JAPANESE_SARDINE.inhabits(OFFSHORE),"overlap");
        var lake=Landform.shape(new Landform.Point(.45,.78,0),85,62,true);
        var gorge=Landform.shape(new Landform.Point(.5,-.65,0),110,62,true);
        h.assertTrue(channel(lake,lake.water())==LAKE && channel(gorge,gorge.water())==STREAM
                && channel(lake,lake.floor())==null && channel(gorge,gorge.water()+1)==null,"terrain");
        h.assertTrue(BLUE_SHARK.inhabits(OFFSHORE) && !BLUE_SHARK.inhabits(INSHORE)
                && MOON_JELLY.inhabits(OFFSHORE) && MOON_JELLY.inhabits(INSHORE)
                && HAWKSBILL.inhabits(INSHORE) && RED_STINGRAY.inhabits(INSHORE)
                && bed(RED_STINGRAY,Strata.CORAL_SAND.get().defaultBlockState())
                && !bed(RED_STINGRAY,Blocks.STONE.defaultBlockState()),"marine niches");
        h.assertTrue(DEEP.candidates(0).isEmpty() && DEEP.candidates(31).isEmpty()
                && tagged(reg.getHolderOrThrow(Biomes.DEEP_OCEAN),31)!=DEEP,"shallow summit");
        for(int depth:new int[]{32,47,48,55,56,68,69,110}) {
            var list=DEEP.candidates(depth);
            for(var k:MarineLife.Species.values()) if(k.inhabits(DEEP)) {
                boolean expected=k==LANTERNFISH?depth<=68:k==PACIFIC_VIPERFISH?depth>=56:k!=GRENADIER || depth>=48;
                h.assertTrue(list.stream().anyMatch(e->e.type==k.type.get())==expected
                        && depthAllowed(k,depth)==expected,"depth band "+depth+" "+k);
            }
        }
        int species=0;
        for(var water:Waters.values()) {
            for(var k:MarineLife.Species.values()) {
                boolean found=water.candidates().stream().anyMatch(s->s.type==k.type.get() && s.getWeight().asInt()==SpawnSettings.species.get(k.id).weight);
                h.assertTrue(found==k.inhabits(water),"spawn list "+water+" "+k);
                if(found) species++;
            }
        }
        h.assertTrue(species==27,"habitat entries including overlaps");
        var p=h.absolutePos(new BlockPos(10,46,3));
        w.setBlock(p.below(),Blocks.GRAVEL.defaultBlockState(),2);
        for(int i=0;i<5;i++) w.setBlock(p.above(i),Blocks.WATER.defaultBlockState(),2);
        h.assertTrue(!ESTUARY.column(BRACKISH_CLAM,w,p,p.getY()+5)
                && ESTUARY.column(YELLOWFIN_GOBY,w,p,p.getY()+5),"gravel");
        for(var sediment:new net.minecraft.world.level.block.Block[]{Blocks.SAND,Blocks.MUD,Blocks.CLAY}) {
            w.setBlock(p.below(),sediment.defaultBlockState(),2);
            h.assertTrue(ESTUARY.column(BRACKISH_CLAM,w,p,p.getY()+5)
                    && !ESTUARY.column(BRACKISH_CLAM,w,p.above(),p.getY()+5),"clam bed "+sediment);
        }
        w.setBlock(p.below(),Blocks.GRAVEL.defaultBlockState(),2);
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
