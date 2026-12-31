package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/** Counterfactual only. Fit a complete rigid structure between cover and bottom clearance. */
final class ChamberSurvey {
    static void check(GameTestHelper h,Continents gen) {
        var w=h.getLevel();
        var level=net.minecraft.world.level.LevelHeightAccessor.create(gen.getMinY(),gen.getGenDepth());
        var reg=w.registryAccess();
        var id=ResourceLocation.parse("minecraft:trial_chambers");
        var placement=(RandomSpreadStructurePlacement)reg.registryOrThrow(Registries.STRUCTURE_SET).get(id).placement();
        var chamber=reg.registryOrThrow(Registries.STRUCTURE).get(id);
        for(long seed:new long[]{-3798231996145433414L,42,1331092576155797310L}) {
            var state=RandomState.create(gen.generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),seed);
            int count=0,conflict=0;
            int[] fit=new int[4];
            for(int a=-3;a<=3;a++) for(int b=-3;b<=3;b++) {
                var pos=placement.getPotentialStructureChunk(seed,(-6+a)*34,(-1+b)*34);
                int x=pos.getMinBlockX(),z=pos.getMinBlockZ();
                boolean site=Math.hypot(x+3129,z+326)<240;
                if(!site && !"1".equals(System.getenv("STRATA_SURVEY"))) continue;
                if(!site && Landform.Point.sample(state.sampler(),x,z).coast()>-.27) continue;
                var start=chamber.generate(reg,gen,gen.getBiomeSource(),state,w.getStructureManager(),seed,
                        pos,0,level,biome->chamber.biomes().contains(biome));
                if(!start.isValid()) continue;
                int min=320,max=-128,shift=0,floor=320;
                java.util.Map<Long,Integer> samples=new java.util.HashMap<>();
                for(var part:start.getPieces()) {
                    var q=part.getBoundingBox();
                    min=Math.min(min,q.minY());
                    max=Math.max(max,q.maxY());
                    for(int u:new int[]{q.minX(),q.getCenter().getX(),q.maxX()})
                        for(int v:new int[]{q.minZ(),q.getCenter().getZ(),q.maxZ()}) {
                            int y=samples.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(u,v),
                                    key->gen.getBaseHeight(u,v,Heightmap.Types.OCEAN_FLOOR_WG,level,state)-1);
                            shift=Math.max(shift,q.maxY()+5-y);
                            floor=Math.min(floor,y);
                        }
                }
                if(site) System.out.println("CHAMBER_SITE "+seed+" "+pos+" range="+min+".."+max+" floor="+floor+
                        " shift="+shift+" extra="+Math.max(0,shift-min+level.getMinBuildHeight()+10)+" box="+start.getBoundingBox());
                if(site && gen.layout>=37 && shift>0) {
                    var moved=Seabed.lower(gen,state,level,start);
                    int after=moved.getPieces().stream().mapToInt(p->p.getBoundingBox().minY()).min().orElseThrow();
                    h.assertTrue(after==Math.max(min-shift,level.getMinBuildHeight()+10),"chamber depth");
                    System.out.println("CHAMBER_MOVED "+seed+" min="+after+" shift="+(min-after));
                }
                if(floor>=62) continue;
                count++;
                if(shift==0) continue;
                conflict++;
                for(int i=0;i<fit.length;i++) if(min-shift>=level.getMinBuildHeight()+10-16*i) fit[i]++;
            }
            System.out.println("CHAMBER_FIT seed="+seed+" submerged="+count+" conflict="+conflict+" fit="+java.util.Arrays.toString(fit));
            for(int i=1;i<fit.length;i++) h.assertTrue(fit[i]>=fit[i-1] && fit[i]<=conflict,"chamber clearance");
        }
    }
}
