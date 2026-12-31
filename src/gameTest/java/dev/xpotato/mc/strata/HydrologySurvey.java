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
                try(var out=Files.newBufferedWriter(dir.resolve(seed+".grid"))) {
                    out.write("129 129 64 "+sea+"\n");
                    for(int z=-4096;z<=4096;z+=64) for(int x=-4096;x<=4096;x+=64) {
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
        h.succeed();
    }
}
