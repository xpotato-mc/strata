package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class LocateTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void starts(GameTestHelper h) {
        check(h,"strata:continents",false);
    }
    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=1200)
    public static void watershedStarts(GameTestHelper h) {
        check(h,"strata:watershed_continents",true);
    }
    private static void check(GameTestHelper h,String name,boolean watershed) {
        var w=h.getLevel();
        var reg=w.registryAccess();
        var preset=reg.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.parse(name));
        var stem=preset.overworld().orElseThrow();
        var gen=(Continents)stem.generator();
        var dim=stem.type().value();
        h.assertTrue(dim.minY()==-96 && dim.height()==416 && gen.getMinY()==-96 && gen.getGenDepth()==416,"deep world");
        var level=net.minecraft.world.level.LevelHeightAccessor.create(dim.minY(),dim.height());
        long seed=42;
        var state=RandomState.create(gen.generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),seed);
        var sets=gen.createState(reg.registryOrThrow(Registries.STRUCTURE_SET).asLookup(),state,seed);
        for(String id:watershed?new String[]{"desert_pyramid","village_plains","village_desert","shipwreck"}:new String[]{"desert_pyramid","village_desert","mansion","pillager_outpost","village_taiga","village_savanna","village_snowy","igloo","swamp_hut","jungle_pyramid","trail_ruins","ancient_city","ocean_ruin_warm","ocean_ruin_cold","shipwreck","shipwreck_beached"}) {
            var key=ResourceLocation.withDefaultNamespace(id);
            var holder=reg.registryOrThrow(Registries.STRUCTURE).getHolder(key).orElseThrow();
            var structure=holder.value();
            boolean found=false;
            int checked=0;
            for(var method:sets.getPlacementsForStructure(holder)) {
                if(!(method instanceof RandomSpreadStructurePlacement spread)) continue;
                for(int r=0;r<=128 && !found;r++) for(int i=-r;i<=r && !found;i++) for(int j=-r;j<=r && !found;j++) {
                    if(Math.max(Math.abs(i),Math.abs(j))!=r) continue;
                    var pos=spread.getPotentialStructureChunk(seed,i*spread.spacing(),j*spread.spacing());
                    if(!spread.isStructureChunk(sets,pos.x,pos.z)) continue;
                    checked++;
                    var source=gen.getBiomeSource();
                    var biome=source.getNoiseBiome(pos.x*4+2,id.equals("ancient_city")?-12:18,pos.z*4+2,state.sampler());
                    if(!structure.biomes().contains(biome)) continue;
                    var start=structure.generate(reg,gen,source,state,w.getStructureManager(),seed,pos,0,level,structure.biomes()::contains);
                    if(!start.isValid()) continue;
                    if(watershed && id.startsWith("village_")) {
                        var testChunk=new net.minecraft.world.level.chunk.ProtoChunk(pos,net.minecraft.world.level.chunk.UpgradeData.EMPTY,level,
                                reg.registryOrThrow(Registries.BIOME),null);
                        testChunk.setStartForStructure(structure,start);
                        var water=gen.reservation(state);
                        boolean underwater=RiverReservation.submerged(gen,sets,start);
                        water.protectVillages(gen,reg,sets,testChunk,w.getStructureManager());
                        start=testChunk.getStartForStructure(structure);
                        if(start==null || !start.isValid())continue;
                        System.out.println("FOUNDATION21 "+id+" submergedBefore="+underwater);
                        h.assertTrue(!RiverReservation.submerged(gen,sets,start),"submerged building "+id);
                        h.assertTrue(!water.blocksRoute(start),"settlement in river "+id);
                    }
                    if(MarineSites.kind(key)!=null) {
                        var chunk=new net.minecraft.world.level.chunk.ProtoChunk(pos,net.minecraft.world.level.chunk.UpgradeData.EMPTY,level,
                                reg.registryOrThrow(Registries.BIOME),null);
                        chunk.setStartForStructure(structure,start);
                        MarineSites.filter(gen,reg,state,chunk);
                        if(!chunk.getStartForStructure(structure).isValid()) continue;
                    }
                    System.out.println((watershed?"WATERSHED_SITE ":"STRUCTURE_SITE ")+id+" "+pos+" "+start.getBoundingBox().getCenter()+" pieces="+start.getPieces().size()+" candidates="+checked);
                    found=true;
                }
            }
            h.assertTrue(found,"missing "+id+" after "+checked);
        }
        h.succeed();
    }
}
