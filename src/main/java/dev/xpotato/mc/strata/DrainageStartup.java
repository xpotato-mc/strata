package dev.xpotato.mc.strata;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CancellationException;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Opt-in background survey only. This does not mutate terrain, load chunks
 * or make chunk generation depend on whether the worker has finished. */
@EventBusSubscriber(modid="strata")
public final class DrainageStartup {
    private static Thread worker;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();

    @SubscribeEvent public static synchronized void start(ServerStartedEvent event) {
        if(!Boolean.getBoolean("strata.hydrology.preview")) return;
        var server=event.getServer();
        var world=server.overworld();
        if(!(world.getChunkSource().getGenerator() instanceof Continents g) || g.layout!=45) return;
        var path=server.getWorldPath(LevelResource.ROOT).resolve("data/strata/continental-v6a.bin");
        long seed=world.getSeed();
        var settings=g.generatorSettings();
        var noises=world.registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        var bounds=LevelHeightAccessor.create(g.getMinY(),g.getGenDepth());
        var source=g.getBiomeSource();
        int sea=g.getSeaLevel()-1;
        worker=Thread.ofPlatform().daemon().name("Strata drainage preview").start(()->{
            long start=System.nanoTime();
            try {
                var snapshot=DrainageSnapshot.open(path,seed,g.layout,sea,()->{
                    var base=new NoiseBasedChunkGenerator(source,settings);
                    var state=RandomState.create(settings.value(),noises,seed);
                    return DrainageSnapshot.plan(seed,g.layout,sea,(x,z)->{
                        if(Thread.currentThread().isInterrupted()) throw new CancellationException();
                        return probe(base,state,bounds,sea,x,z);
                    });
                });
                LOG.info("Strata drainage preview ready, {} nodes, {} ms",snapshot.nodes().size(),
                        (System.nanoTime()-start)/1000000);
            } catch(CancellationException ignored) {
                LOG.info("Strata drainage preview cancelled on shutdown");
            } catch(IOException | RuntimeException ex) {
                LOG.warn("Strata drainage preview failed",ex);
            }
        });
    }

    @SubscribeEvent public static synchronized void stop(ServerStoppingEvent event) {
        if(worker!=null) {
            worker.interrupt();
            worker=null;
        }
    }

    static DrainagePlan.Sample probe(NoiseBasedChunkGenerator base,RandomState state,
            net.minecraft.world.level.LevelHeightAccessor bounds,int sea,int x,int z) {
        int bed=base.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,bounds,state)-1;
        var p=new DensityFunction.SinglePointContext(x,64,z);
        var climate=state.sampler();
        var land=ContinentalSurface.at(climate,x,z,bed,sea);
        if(land.channel()) throw new AssertionError("legacy waterway");
        boolean wet=land.kind()==Landform.Kind.BASE ? bed<sea && base.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,bounds,state)-1==sea
                :land.wet() && land.water()==sea;
        bed=land.floor();
        int rain=(int)Math.clamp(10+12*climate.humidity().compute(p),1,24);
        return new DrainagePlan.Sample(bed,rain,wet,wet && climate.continentalness().compute(p)<-.22);
    }
}
