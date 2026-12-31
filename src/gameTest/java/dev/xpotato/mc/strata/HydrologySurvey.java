package dev.xpotato.mc.strata;

import java.util.concurrent.*;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.*;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class HydrologySurvey {
    @GameTest(templateNamespace="strata",template="channel")
    public static void sampleHydrology(GameTestHelper h) throws Exception {
        if ("1".equals(System.getenv("STRATA_HYDROLOGY"))) {
            var level=h.getLevel();
            var reg=level.registryAccess();
            var preset=reg.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.parse("strata:continents"));
            var g=(Continents)preset.overworld().orElseThrow().generator();
            var settings=g.generatorSettings();
            var noises=reg.registryOrThrow(Registries.NOISE).asLookup();
            var bounds=net.minecraft.world.level.LevelHeightAccessor.create(g.getMinY(),g.getGenDepth());
            boolean trace="1".equals(System.getenv("STRATA_RELIEF"));
            var jobs=new java.util.ArrayList<Future<Void>>();
            try(var workers=Executors.newFixedThreadPool(trace?6:4)) {
                var dir=Files.createDirectories(Path.of("hydrology"));
                for(long seed:new long[]{4993134318917478869L,3153243115628326228L,-5080052278462367133L,1331092576155797310L,42,-731,20270101L,
                        0L,Long.MIN_VALUE,7816374533892785021L,-3846172975890130645L}) {
                    jobs.add(workers.submit(()->{
                        var base=new NoiseBasedChunkGenerator(g.getBiomeSource(),settings);
                        var state=RandomState.create(settings.value(),noises,seed);
                        int sea=base.getSeaLevel()-1;
                        long start=System.nanoTime();
                        if("1".equals(System.getenv("STRATA_GAPS"))) {
                            BasinChecks.gaps(dir.resolve(seed+".grid"),
                                    (x,z)->DrainageStartup.probe(base,state,bounds,sea,x,z));
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_SHORE"))) {
                            BasinChecks.shoreline(dir.resolve(seed+".grid"),
                                    (x,z)->DrainageStartup.probe(base,state,bounds,sea,x,z));
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_PASSES"))) {
                            var audit=new ReliefAudit(dir.resolve(seed+".grid"));
                            audit.checkPasses((x,z)->{
                                var sample=DrainageStartup.probe(base,state,bounds,sea,x,z);
                                int raw=base.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,bounds,state)-1;
                                boolean ridge=Landform.single(state.sampler(),x,z).coast()>-.10 &&
                                        ContinentalSurface.at(state.sampler(),x,z,raw,sea).kind()==Landform.Kind.RIDGE;
                                return new ReliefAudit.Probe(sample,raw,ridge);
                            });
                            return null;
                        }
                        if(trace) {
                            var grid=DrainageAtlas.read(dir.resolve(seed+".grid"));
                            var mesh=grid.mesh();
                            var climate=state.sampler();
                            try(var out=Files.newBufferedWriter(dir.resolve(seed+".relief"))) {
                                for(int i=0;i<mesh.size();i++) {
                                    var v=mesh.at(i);
                                    int x=v.x(),z=v.z();
                                    int raw=base.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,bounds,state)-1;
                                    var r=ContinentalSurface.trace(climate,x,z,raw,sea);
                                    if(r.surface().floor()!=v.sample().ground()) throw new AssertionError("grid mismatch "+seed+" @ "+i);
                                    var p=Landform.single(climate,x,z);
                                    out.write(x+" "+z+" "+raw+" "+r.relief()+" "+r.ridge()+" "+r.coast()+" "+r.surface().floor()
                                            +" "+p.coast()+" "+p.erosion()+" "+p.valley()+" "+r.surface().kind()+"\n");
                                }
                            }
                            System.out.println("RELIEF "+seed+" points="+mesh.size()+" ms="+(System.nanoTime()-start)/1000000);
                            return null;
                        }
                        if(!"1".equals(System.getenv("STRATA_REUSE_GRID"))) for(int step:new int[]{64,256,1024}) {
                            int inner=step==64?-1:step==256?4096:8192;
                            int radius=step==64?4096:32*step;
                            int width=radius*2/step+1;
                            var file=dir.resolve(seed+(step==64?".grid":"."+step+".ring"));
                            try(var out=Files.newBufferedWriter(file)) {
                                out.write(width+" "+width+" "+step+" "+sea+"\n");
                                for(int z=-radius;z<=radius;z+=step) for(int x=-radius;x<=radius;x+=step) {
                                    if(Math.max(Math.abs(x),Math.abs(z))<=inner) {
                                        out.write("- 0 0\n");
                                        continue;
                                    }
                                    var sample=DrainageStartup.probe(base,state,bounds,sea,x,z);
                                    out.write(sample.ground()+" "+sample.runoff()+" "+(sample.marine()?2:sample.wet()?1:0)+"\n");
                                }
                            }
                        }
                        var grid=DrainageAtlas.read(dir.resolve(seed+".grid"));
                        var mesh=grid.mesh();
                        var survey=new OutletSurvey(mesh,sea,(x,z)->DrainageStartup.probe(base,state,bounds,sea,x,z),12000);
                        var routes=survey.collect(DrainagePlan.continents(mesh,sea),grid.width()*grid.width());
                        try(var out=Files.newBufferedWriter(dir.resolve(seed+".detail"))) {
                            for(var entry:survey.samples.entrySet()) {
                                var p=entry.getKey();
                                var s=entry.getValue();
                                out.write(p.x()+" "+p.z()+" "+s.ground()+" "+(s.wet()?(s.marine()?2:1):0)+"\n");
                            }
                        }
                        BasinChecks.gaps(dir.resolve(seed+".grid"),(x,z)->DrainageStartup.probe(base,state,bounds,sea,x,z));
                        System.out.println("OUTLET "+seed+" samples="+survey.samples.size()+" routes="+routes.size()
                                +" groups="+survey.groups+" noTarget="+survey.unreachable+" tried="+survey.attempted+" marine="+routes.stream().filter(OutletSurvey.Route::ocean).count()+" ms="+(System.nanoTime()-start)/1000000);
                        return null;
                    }));
                }
                for(var job:jobs) job.get();
            }
        }
        h.succeed();
    }
}
