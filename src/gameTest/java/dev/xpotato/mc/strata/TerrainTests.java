package dev.xpotato.mc.strata;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class TerrainTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void continents(GameTestHelper h) {
        var reg=h.getLevel().registryAccess();
        var presets=reg.registryOrThrow(Registries.WORLD_PRESET);
        var preset=presets.get(ResourceLocation.parse("strata:continents"));
        var latest=preset.overworld().orElseThrow().generator();
        h.assertTrue(latest instanceof Continents && ((Continents)latest).layout==45 && ((Continents)latest).base.is(NoiseGeneratorSettings.LARGE_BIOMES),"continents");
        h.assertTrue(!(presets.get(WorldPresets.NORMAL).overworld().orElseThrow().generator() instanceof Continents),"normal isolation");
        var ops=reg.createSerializationContext(JsonOps.INSTANCE);
        var pilotId=ResourceLocation.parse("strata:watershed_continents");
        var pilot=presets.get(pilotId).overworld().orElseThrow().generator();
        var encoded=ChunkGenerator.CODEC.encodeStart(ops,pilot).getOrThrow().getAsJsonObject();
        h.assertTrue(encoded.get("type").getAsString().equals(pilotId.toString()) && !encoded.has("layout"),"independent watershed codec");
        var restored=ChunkGenerator.CODEC.parse(ops,encoded).getOrThrow();
        h.assertTrue(encoded.equals(ChunkGenerator.CODEC.encodeStart(ops,restored).getOrThrow()),"watershed reload");
        JsonElement json=ChunkGenerator.CODEC.encodeStart(ops,latest).getOrThrow();
        h.assertTrue(ChunkGenerator.CODEC.parse(ops,json).getOrThrow() instanceof Continents,"reload");
        for(int old:new int[]{38,39,40,41,42}) {
            json.getAsJsonObject().addProperty("layout",old);
            h.assertTrue(((Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow()).layout==old,"legacy river layout");
        }
        json.getAsJsonObject().addProperty("layout",34);
        var generator=ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        RiverStageTests.check(h,(Continents)latest);
        LandscapeSurvey.check(h,(Continents)latest);
        var forest=reg.registryOrThrow(Registries.BIOME).getHolderOrThrow(Region.MONTANE);
        h.assertTrue(forest.is(RegionalTrees.HABITAT),"montane trees");
        for(String name:java.util.List.of("village_taiga","mineshaft","trail_ruins")) {
            var site=reg.registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.parse("minecraft:"+name));
            h.assertTrue(site!=null && site.biomes().contains(forest),"montane structure "+name);
        }
        json.getAsJsonObject().addProperty("layout",33);
        var trial=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(trial.layout==33,"preserve first trial");
        json.getAsJsonObject().addProperty("layout",32);
        var villages=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(villages.layout==32,"preserve former coast protection");
        json.getAsJsonObject().addProperty("layout",31);
        var coves=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(coves.layout==31,"preserve former coves");
        json.getAsJsonObject().addProperty("layout",30);
        var beaches=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(beaches.layout==30,"preserve graded beaches");
        MushroomSurvey.check(h,trial,(Continents)latest);
        ShoreIntegrity.check(h,(Continents)latest);
        if(!"0".equals(System.getenv("STRATA_DRAINAGE"))) CoveSurvey.check(h,coves,beaches);
        json.getAsJsonObject().addProperty("layout",29);
        var rivers=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(rivers.layout==29,"preserve previous beaches");
        CoastTests.transitions(h);
        if(!"0".equals(System.getenv("STRATA_DRAINAGE"))) CoastTests.survey(h,beaches,rivers);
        json.getAsJsonObject().addProperty("layout",28);
        var cirques=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(cirques.layout==28,"preserve former rivers");
        if(!"0".equals(System.getenv("STRATA_DRAINAGE"))) AlluviumSurvey.check(h,rivers,cirques);
        json.getAsJsonObject().addProperty("layout",27);
        var shores=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(shores.layout==27,"preserve lake shores");
        json.getAsJsonObject().addProperty("layout",26);
        var foothills=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(foothills.layout==26,"preserve previous shores");
        json.getAsJsonObject().addProperty("layout",25);
        var oldTerrain=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(oldTerrain.layout==25,"preserve original mountain and shelf profiles");
        TransitionTests.check(h);
        if(!"0".equals(System.getenv("STRATA_DRAINAGE"))) GlacialSurvey.check(h,shores,foothills);
        if(!"0".equals(System.getenv("STRATA_DRAINAGE"))) CirqueSurvey.check(h,cirques,shores,(Continents)generator);
        json.getAsJsonObject().addProperty("layout",24);
        var depths=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(depths.layout==24 && ((TropicalShelf)depths.getBiomeSource()).caves.isPresent(),"layout 24 caves");
        json.getAsJsonObject().addProperty("layout",23);
        var abyss=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(((TropicalShelf)abyss.getBiomeSource()).caves.isEmpty(),"layout 23 ignores future fields");
        json.getAsJsonObject().getAsJsonObject("biome_source").remove("caves");
        abyss=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(abyss.layout==23 && ((TropicalShelf)abyss.getBiomeSource()).caves.isEmpty(),"layout 23 without caves");
        json.getAsJsonObject().addProperty("layout",22);
        var valleys=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(valleys.layout==22,"preserve valley layout");
        json.getAsJsonObject().addProperty("layout",21);
        var fjords=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(fjords.layout==21,"preserve fjord layout");
        json.getAsJsonObject().addProperty("layout",20);
        var galleries=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(galleries.layout==20,"preserve gallery layout");
        json.getAsJsonObject().addProperty("layout",19);
        var smallCaves=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(smallCaves.layout==19,"preserve local cave layout");
        json.getAsJsonObject().addProperty("layout",18);
        var previousWater=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(previousWater.layout==18,"preserve groundwater layout");
        json.getAsJsonObject().addProperty("layout",17);
        var previousGorge=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(previousGorge.layout==17,"preserve gorge layout");
        json.getAsJsonObject().addProperty("layout",16);
        json.getAsJsonObject().getAsJsonObject("biome_source").getAsJsonObject("regions").remove("gorge");
        var previousRelief=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        json.getAsJsonObject().addProperty("layout",15);
        var previousFlow=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(previousFlow.layout==15,"legacy channel layout");
        json.getAsJsonObject().addProperty("layout",8);
        json.getAsJsonObject().getAsJsonObject("biome_source").getAsJsonObject("regions").remove("montane");
        var layoutEight=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(!layoutEight.getBiomeSource().possibleBiomes().contains(forest),"layout 8 biome set");
        json.getAsJsonObject().addProperty("layout",6);
        json.getAsJsonObject().getAsJsonObject("biome_source").remove("regions");
        var dunes=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(((TropicalShelf)dunes.getBiomeSource()).regions.isEmpty(),"legacy coastline");
        json.getAsJsonObject().addProperty("layout",5);
        var nested=json.getAsJsonObject().getAsJsonObject("biome_source").get("base");
        json.getAsJsonObject().add("biome_source",nested);
        var coast=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(!(coast.getBiomeSource() instanceof TropicalShelf),"saved vanilla source");
        h.assertTrue(coast.layout==5,"preserve coast layout");
        json.getAsJsonObject().addProperty("layout",4);
        var inland=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(inland.layout==4,"keep river erosion layout");
        json.getAsJsonObject().addProperty("layout",3);
        var previous=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(previous.layout==3,"preserve previous layout");
        json.getAsJsonObject().remove("layout");
        var old=(Continents)ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
        h.assertTrue(old.layout==1 && old.generatorSettings().is(NoiseGeneratorSettings.LARGE_BIOMES),"legacy save");
        var state=RandomState.create(((Continents)generator).generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),42);
        var original=RandomState.create(reg.asGetterLookup(),NoiseGeneratorSettings.LARGE_BIOMES,42);
        h.assertTrue(Landform.single(state.sampler(),8100,512).coast()!=Landform.single(original.sampler(),8100,512).coast(),"continental scale");
        var hamlet=reg.registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.parse("strata:hamlet"));
        h.assertTrue(hamlet.biomes().contains(forest),"montane hamlets");
        var search=new java.util.Random(3981);
        boolean foundForest=false;
        for(int n=0;n<16000 && !foundForest;n++) {
            int x=search.nextInt(-65536,65536), z=search.nextInt(-65536,65536);
            if(!generator.getBiomeSource().getNoiseBiome(x>>2,24,z>>2,state.sampler()).is(Region.MONTANE)) continue;
            int y=generator.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,h.getLevel(),state)-1;
            if(!generator.getBiomeSource().getNoiseBiome(x>>2,y>>2,z>>2,state.sampler()).is(Region.MONTANE)) continue;
            com.mojang.logging.LogUtils.getLogger().info("STRATA_MONTANE_OK seed=42 x={} y={} z={}",x,y,z);
            // Detached chunk with water-only and unrelated starts over the same high ground.
            var pos=new net.minecraft.world.level.ChunkPos(x>>4,z>>4);
            var fixture=new net.minecraft.world.level.chunk.LevelChunk(h.getLevel(),pos);
            var wreck=reg.registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.parse("minecraft:shipwreck"));
            var piece=new Quay(new net.minecraft.core.BlockPos(x,y,z),net.minecraft.core.Direction.SOUTH);
            var pieces=new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(java.util.List.of(piece));
            for(var site:java.util.List.of(wreck,hamlet)) fixture.setStartForStructure(site,
                    new net.minecraft.world.level.levelgen.structure.StructureStart(site,pos,0,pieces));
            MarineSites.filter((Continents)generator,reg,state,fixture);
            h.assertTrue(!fixture.getStartForStructure(wreck).isValid()
                    && fixture.getStartForStructure(hamlet).isValid(),"reject inland shipwreck only");
            foundForest=true;
        }
        h.assertTrue(foundForest,"montane surface");
        HarbourTests.check(h,(Continents)generator,state);
        ShelfTests.check(h,(Continents)generator,state);
        AbyssTests.check(h,(Continents)generator,valleys,state);
        GrottoTests.check(h);
        ValleyTests.check(h,(Continents)generator,fjords,state);
        FjordTests.check(h,(Continents)generator,galleries,state,42L);
        GalleryTests.check(h,(Continents)generator,state);
        CavernTests.check(h,(Continents)generator,previousWater,state);
        CataractTests.check(h,(Continents)generator,previousRelief,previousGorge,state);
        TerrainProbe.contacts(h,state);
        TerrainProbe.outlets(h,state);
        TerrainProbe.routing(h,state);
        if(!"0".equals(System.getenv("STRATA_DRAINAGE"))) {
            DrainageSurvey.check(h,previousFlow);
            ReliefSurvey.check(h,previousRelief);
            ReliefSurvey.check(h,previousGorge);
            ReliefSurvey.check(h,previousWater);
            ReliefSurvey.check(h,smallCaves);
            ReliefSurvey.check(h,galleries);
            ReliefSurvey.check(h,fjords);
            ReliefSurvey.check(h,valleys);
            ReliefSurvey.check(h,abyss);
            ReliefSurvey.check(h,depths);
            ReliefSurvey.check(h,oldTerrain);
            ReliefSurvey.check(h,foothills);
            ReliefSurvey.check(h,shores);
            ReliefSurvey.check(h,cirques);
            ReliefSurvey.check(h,rivers);
            ReliefSurvey.check(h,beaches);
            ReliefSurvey.check(h,coves);
            ReliefSurvey.check(h,villages);
            ReliefSurvey.check(h,trial);
            ReliefSurvey.check(h,(Continents)generator);
            CascadeSites.check(h,(Continents)generator);
        }
        var legacyState=RandomState.create(inland.generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),42);
        ErosionTests.check(h,inland,previous,legacyState);
        CoastTests.check(h,coast,inland,legacyState);
        CoastTests.check(h,dunes,inland,legacyState);
        h.assertTrue(generator.getTypeNameForDataFixer().orElseThrow().location().equals(ResourceLocation.parse("strata:continents")),"Core selector");
        var sampler=state.sampler();
        var kinds=java.util.EnumSet.noneOf(Landform.Kind.class);
        var random=new java.util.Random(42);
        for(int k=0;k<8192;k++) {
            int x=random.nextInt(-65536,65536),z=random.nextInt(-65536,65536);
            var point=Landform.network(Landform.single(sampler,x,z));
            if(k%16==0) {
                var baseline=Landform.single(original.sampler(),x,z);
                h.assertTrue(point.coast()<=baseline.coast()+1e-8,"continental field filled an existing ocean");
            }
            var shape=((Continents)generator).profile(state,x,z,75,point);
            if(point.coast()<-.22) shape=((Continents)generator).profile(state,x,z,44,point);
            if(kinds.add(shape.kind())) {
                TerrainProbe.run(h,(Continents)generator,state,x,z,shape.kind());
                var col=generator.getBaseColumn(x,z,h.getLevel(),state);
                for(var type:new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG}) {
                    int height=generator.getBaseHeight(x,z,type,h.getLevel(),state);
                    h.assertTrue(type.isOpaque().test(col.getBlock(height-1)) && !type.isOpaque().test(col.getBlock(height)),"height "+shape.kind());
                }
            }
        }
        h.assertTrue(kinds.size()==Landform.Kind.values().length,"missing shapes "+kinds);
        var west=new Landform(sampler,-16,-16);
        var east=new Landform(sampler,0,-16);
        for(int z=0;z<=16;z++) h.assertTrue(west.at(16,z).equals(east.at(0,z)),"seam");
        for(int i=0;i<16;i++) for(int edge:new int[]{-1,16}) {
            h.assertTrue(west.border(edge,i).equals(Landform.single(sampler,edge-16,i-16)),"X fringe");
            h.assertTrue(west.border(i,edge).equals(Landform.single(sampler,i-16,edge-16)),"Z fringe");
        }
        var sea=Landform.shape(new Landform.Point(-.85,.7,.4),38,62);
        var axis=new Landform.Point(-.8,0,.44);
        var raised=Landform.shape(axis,38,62,true);
        h.assertTrue(raised.floor()==Landform.shape(axis,38,62).floor()+17 && Belts.kind(raised,axis)==Belts.Kind.OCEAN,"sea ridge");
        var fault=new Landform.Point(.6,-.48,.67);
        h.assertTrue(Belts.kind(Landform.shape(fault,122,62,true),fault)==Belts.Kind.FAULT,"fault");
        var ruin=new net.minecraft.world.level.levelgen.structure.BoundingBox(0,-51,0,30,-20,30);
        h.assertTrue(Continents.protect(sea,38,3,2,ruin).floor()>=-15,"submerged ruin");
        h.assertTrue(Continents.protect(sea,38,48,2,ruin)==sea,"distant ruin");
        var ridge=Landform.shape(new Landform.Point(.6,-.8,.67),140,62);
        var lip=Landform.shape(new Landform.Point(.38,-.7,0),110,62);
        var pool=Landform.shape(new Landform.Point(.37999,-.7,0),110,62);
        h.assertTrue(sea.floor()<0 && ridge.floor()>180 && lip.water()-pool.water()>=4,"relief");
        ChannelReach.check(h,42,384,-1024);
        ChannelReach.check(h,-731,-256,-256);
        ChannelReach.check(h,20261227,128,-128);
        for(double v:new double[]{-.092,0,.092}) {
            var delta=Landform.network(new Landform.Point(-.14,.1,v));
            h.assertTrue(Landform.shape(delta,70,62,true).water()==62 && Landform.shape(delta,70,62,true).channel(),"delta");
        }
        var arm=new Landform.Point(.40,.16,.135);
        h.assertTrue(!Landform.shape(arm,80,62).channel() && Landform.shape(Landform.network(arm),80,62,true).channel(),"tributary");
        TerrainSurvey.run(h,(Continents)generator,inland);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_TERRAIN_OK");
        h.succeed();
    }
}
