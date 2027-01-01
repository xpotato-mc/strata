package dev.xpotato.mc.strata;

import dev.xpotato.mc.strata.mixin.FluidAccess;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;

/** One survey lane owns this cell. No live world or cross-task interpolator state. */
final class SurveyCell extends NoiseChunk {
    private static final DensityFunctions.BeardifierOrMarker EMPTY=new DensityFunctions.BeardifierOrMarker(){
        public double compute(DensityFunction.FunctionContext c){return 0;}
        public double minValue(){return 0;}
        public double maxValue(){return 0;}
    };
    private final NoiseGeneratorSettings settings;
    private final int x0,z0;
    SurveyCell(Continents g,RandomState state,int x,int z) {
        super(1,state,x,z,g.generatorSettings().value().noiseSettings(),EMPTY,
                g.generatorSettings().value(),((FluidAccess)(Object)g).strata$fluids().get(),Blender.empty());
        settings=g.generatorSettings().value();
        x0=x;z0=z;
        initializeForFirstCellX();
        advanceCellX(0);
    }

    int[] floors(java.util.List<Long> points,int absent) {
        var result=new int[points.size()];
        java.util.Arrays.fill(result,absent);
        int pending=points.size();
        var noise=settings.noiseSettings();
        int h=cellHeight(),w=cellWidth();
        var solid=Heightmap.Types.OCEAN_FLOOR_WG.isOpaque();
        // Select each volume once. Keep the Y/X/Z update order per unresolved
        // point so CacheOnce sees a fresh interpolation counter on every sample.
        for(int cell=noise.height()/h-1;cell>=0;cell--) {
            selectCellYZ(cell,0);
            for(int step=h-1;step>=0;step--) {
                int y=noise.minY()+cell*h+step;
                for(int i=0;i<result.length;i++) {
                    if(result[i]!=absent)continue;
                    long pos=points.get(i);
                    int x=(int)pos,z=(int)(pos>>32);
                    updateForY(y,step/(double)h);
                    updateForX(x,(x-x0)/(double)w);
                    updateForZ(z,(z-z0)/(double)w);
                    var b=getInterpolatedState();
                    if(solid.test(b==null?settings.defaultBlock():b)) {
                        result[i]=y;
                        if(--pending==0)return result;
                    }
                }
            }
        }
        return result;
    }
}
