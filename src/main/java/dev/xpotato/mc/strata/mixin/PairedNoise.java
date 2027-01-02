package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.NoisePairs;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ImprovedNoise.class)
abstract class PairedNoise {
    @Shadow @Final private byte[] p;
    @Shadow private static double gradDot(int hash,double x,double y,double z){throw new AssertionError();}
    @Unique private static final double[] STRATA_GRADIENTS=strata$gradients();
    @Unique private volatile NoisePairs strata$pairs;

    @Unique private static double[] strata$gradients(){
        double[] g=new double[64];
        for(int i=0;i<16;i++){
            g[i*4]=gradDot(i,1,0,0);
            g[i*4+1]=gradDot(i,0,1,0);
            g[i*4+2]=gradDot(i,0,0,1);
        }
        return g;
    }

    @Inject(method="sampleAndLerp",at=@At("HEAD"),cancellable=true)
    private void strata$pair(int i,int j,int k,double x,double y,double z,double fadeY,
                              CallbackInfoReturnable<Double> cir){
        if(!NoisePairs.ENABLED || !NoisePairs.active())return;
        NoisePairs table=strata$pairs;
        if(table==null)strata$pairs=table=new NoisePairs(p);
        cir.setReturnValue(table.sample(STRATA_GRADIENTS,i,j,k,x,y,z,fadeY));
    }
}
