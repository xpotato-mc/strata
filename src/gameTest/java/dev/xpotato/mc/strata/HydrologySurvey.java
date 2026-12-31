package dev.xpotato.mc.strata;

import java.io.IOException;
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
    public static void sampleHydrology(GameTestHelper h) throws IOException {
        if ("1".equals(System.getenv("STRATA_HYDROLOGY"))) {
            var level=h.getLevel();
            var reg=level.registryAccess();
            var preset=reg.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.parse("strata:continents"));
            var g=(Continents)preset.overworld().orElseThrow().generator();
            var base=new NoiseBasedChunkGenerator(g.getBiomeSource(),g.base);
            var dir=Files.createDirectories(Path.of("hydrology"));
            for(long seed:new long[]{4993134318917478869L,3153243115628326228L,-5080052278462367133L,1331092576155797310L,42,-731}) {
                var state=RandomState.create(base.generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),seed);
                int sea=base.getSeaLevel()-1;
                for(int step:new int[]{64,256,1024}) {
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
                            int bed=base.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,state)-1;
                            var p=new DensityFunction.SinglePointContext(x,64,z);
                            var climate=state.sampler();
                            boolean wet=bed<sea && base.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,level,state)-1==sea;
                            int rain=(int)Math.clamp(10+12*climate.humidity().compute(p),1,24);
                            out.write(bed+" "+rain+" "+(wet?(climate.continentalness().compute(p)<-.22?2:1):0)+"\n");
                        }
                    }
                }
            }
        }
        h.succeed();
    }
}
