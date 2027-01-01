package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.CellGrid;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.*;

@Mixin(net.minecraft.world.level.levelgen.NoiseChunk.NoiseInterpolator.class)
abstract class GridCorners implements CellGrid {
    @Shadow private double noise000,noise001,noise010,noise011,noise100,noise101,noise110,noise111;

    // Keep lerp3's X, Y, Z evaluation order and the descending Y layout.
    public void strata$fill(double[] out){
        for(int x=0;x<4;x++){
            double u=x*.25;
            double a=Mth.lerp(u,noise000,noise100),b=Mth.lerp(u,noise010,noise110);
            double c=Mth.lerp(u,noise001,noise101),d=Mth.lerp(u,noise011,noise111);
            for(int y=7,i=x*4;y>=0;y--,i+=16){
                double lo=Mth.lerp(y*.125,a,b),hi=Mth.lerp(y*.125,c,d);
                out[i]=Mth.lerp(0.,lo,hi);
                out[i+1]=Mth.lerp(.25,lo,hi);
                out[i+2]=Mth.lerp(.5,lo,hi);
                out[i+3]=Mth.lerp(.75,lo,hi);
            }
        }
    }
}
