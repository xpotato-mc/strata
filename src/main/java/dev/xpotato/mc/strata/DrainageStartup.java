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
        boolean streams=Boolean.getBoolean("strata.hydrology.streamPreview");
        boolean valley=streams || Boolean.getBoolean("strata.hydrology.valleyPreview");
        boolean wide=Boolean.getBoolean("strata.hydrology.widePreview");
        boolean grade=wide || Boolean.getBoolean("strata.hydrology.gradePreview");
        boolean join=grade || Boolean.getBoolean("strata.hydrology.freeJoin");
        var path=server.getWorldPath(LevelResource.ROOT).resolve(join
                ?"data/strata/continental-v9.bin":"data/strata/continental-v6c.bin");
        long seed=world.getSeed();
        var settings=g.generatorSettings();
        var noises=world.registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        var bounds=LevelHeightAccessor.create(g.getMinY(),g.getGenDepth());
        var source=g.getBiomeSource();
        int sea=g.getSeaLevel()-1;
        worker=Thread.ofPlatform().daemon().name("Strata drainage preview").start(()->{
            long start=System.nanoTime();
            try {
                boolean gorges=Boolean.getBoolean("strata.hydrology.gorgePreview");
                if(gorges || Boolean.getBoolean("strata.hydrology.regionalPreview")) {
                    var sampler=RandomState.create(settings.value(),noises,seed).sampler();
                    var atlas=new RegionalAtlas(AtlasClimate.cached(sampler),sea,gorges);
                    var survey=atlas.window(new RegionalAtlas.Box(0,0,4096));
                    survey.terrain().write(path.resolveSibling(gorges?"continental-v16-gorges.csv":"continental-v15-regional.csv"));
                    LOG.info("Strata regional preview: {} competing trees excluded, {}",
                            survey.blocked(),survey.terrain().stats);
                    return;
                }
                if(Boolean.getBoolean("strata.hydrology.atlasPreview")) {
                    var state=RandomState.create(settings.value(),noises,seed);
                    var plan=WaterAtlas.create(257,sea,AtlasClimate.sample(state.sampler(),257));
                    var terrain=new AtlasTerrain(plan);
                    terrain.write(path.resolveSibling("continental-v14-atlas.csv"));
                    LOG.info("Strata atlas preview: {} lakes, {}",plan.lakes(),terrain.stats);
                    return;
                }
                if(valley) {
                    var base=new NoiseBasedChunkGenerator(source,settings);
                    var state=RandomState.create(settings.value(),noises,seed);
                    var input=new DrainagePlan.Sample[129*129];
                    for(int i=0;i<input.length;i++) {
                        if(Thread.currentThread().isInterrupted()) throw new CancellationException();
                        input[i]=probe(base,state,bounds,sea,(i%129-64)*64,(i/129-64)*64);
                    }
                    var network=new ValleyNetwork(129,sea,input).solve(4,streams?512:1024);
                    if(streams) {
                        var terrain=new ContinentalRelief(129,input,network);
                        int count=RiverScale.write(path.resolveSibling("continental-v13-streams.csv"),network,terrain,sea);
                        LOG.info("Strata stream preview: {} river systems",count);
                        return;
                    }
                    ValleyNetwork.write(path.resolveSibling("continental-v12-valleys.csv"),network);
                    var relief=new ContinentalRelief(129,input,network);
                    int trees=ValleyTree.export(path.resolveSibling("continental-v12-water.csv"),network,relief,sea);
                    LOG.info("Strata preview river trees: {}",trees);
                    LOG.info("Strata valley candidates: {} springs (coarse survey only)",network.springs().size());
                    return;
                }
                var snapshot=DrainageSnapshot.open(path,seed,g.layout,sea,()->{
                    var base=new NoiseBasedChunkGenerator(source,settings);
                    var state=RandomState.create(settings.value(),noises,seed);
                    return DrainageSnapshot.plan(seed,g.layout,sea,(x,z)->{
                        if(Thread.currentThread().isInterrupted()) throw new CancellationException();
                        return probe(base,state,bounds,sea,x,z);
                    },join?p->faces(base,state,bounds,sea,p):null);
                });
                if(grade) {
                    var base=new NoiseBasedChunkGenerator(source,settings);
                    var state=RandomState.create(settings.value(),noises,seed);
                    int count=GradePreview.write(path.resolveSibling(wide?"continental-v11-grades.csv":"continental-v10-grades.csv"),
                            snapshot,p->gradeColumn(base,state,bounds,sea,p),wide?11:2);
                    if(wide) GradePreview.pairs(path.resolveSibling("continental-v11-pairs.csv"),
                            snapshot,p->gradeColumn(base,state,bounds,sea,p));
                    LOG.info("Strata local grade profiles: {}",count);
                }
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

    static JoinFaces.Column faces(NoiseBasedChunkGenerator base,RandomState state,
            LevelHeightAccessor bounds,int sea,OutletSurvey.Pos p) {
        if(Thread.currentThread().isInterrupted()) throw new CancellationException();
        int x=p.x(),z=p.z();
        var col=base.getBaseColumn(x,z,bounds,state);
        int top=bounds.getMaxBuildHeight()-1;
        while(top>=bounds.getMinBuildHeight() && col.getBlock(top).isAir()) top--;
        int bed=top;
        while(bed>=bounds.getMinBuildHeight() && !col.getBlock(bed).blocksMotion()) bed--;
        var shape=ContinentalSurface.at(state.sampler(),x,z,bed,sea);
        if(shape.channel()) throw new AssertionError("legacy");
        if(shape.kind()!=Landform.Kind.BASE) Continents.shapeColumn(shape,bed,top,bounds,col::setBlock);
        StringBuilder mask=new StringBuilder();
        for(int y=sea-2;y<=sea+3;y++) {
            var block=col.getBlock(y);
            mask.append(block.blocksMotion()?'S':block.isAir()?'A':
                    block.getFluidState().is(net.minecraft.tags.FluidTags.WATER)&&block.getFluidState().isSource()?'W':'?');
        }
        return new JoinFaces.Column(shape.floor(),mask.toString());
    }

    static GradePreview.Column gradeColumn(NoiseBasedChunkGenerator base,RandomState state,
            LevelHeightAccessor bounds,int sea,OutletSurvey.Pos pos) {
        if(Thread.currentThread().isInterrupted()) throw new CancellationException();
        int x=pos.x(),z=pos.z();
        var col=base.getBaseColumn(x,z,bounds,state);
        int top=bounds.getMaxBuildHeight()-1;
        while(top>=bounds.getMinBuildHeight() && col.getBlock(top).isAir()) top--;
        int bed=top;
        while(bed>=bounds.getMinBuildHeight() && !col.getBlock(bed).blocksMotion()) bed--;
        var shape=ContinentalSurface.at(state.sampler(),x,z,bed,sea);
        if(shape.channel()) throw new AssertionError();
        if(shape.kind()!=Landform.Kind.BASE) Continents.shapeColumn(shape,bed,top,bounds,col::setBlock);
        var mask=new StringBuilder();
        for(int y=shape.floor()-7;y<=shape.floor()+4;y++) {
            var b=col.getBlock(y);
            mask.append(b.blocksMotion()?'S':b.isAir()?'A':'?');
        }
        return new GradePreview.Column(shape.floor(),mask.toString());
    }
}
