package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.NoisePairs;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ImprovedNoise.class)
abstract class PairedNoise implements NoisePairs.Target {
    @Shadow @Final private byte[] p;
    @Shadow private static double gradDot(int hash,double x,double y,double z){throw new AssertionError();}
    @Unique private static final double[] STRATA_GRADIENTS=strata$gradients();
    @Unique private NoisePairs strata$pairs;
    @Shadow private double sampleAndLerp(int i,int j,int k,double x,double y,double z,double fadeY){
        throw new AssertionError();
    }
    public boolean strata$paired(){return strata$pairs!=null;}

    @Unique private static double[] strata$gradients(){
        double[] g=new double[64];
        for(int i=0;i<16;i++){
            g[i*4]=gradDot(i,1,0,0);
            g[i*4+1]=gradDot(i,0,1,0);
            g[i*4+2]=gradDot(i,0,0,1);
        }
        return g;
    }

    @Inject(method="<init>",at=@At("RETURN"))
    private void strata$prepare(CallbackInfo ci){
        if(NoisePairs.ENABLED && NoisePairs.active())strata$pairs=new NoisePairs(p);
    }

    // Preserve the primitive return type. An injectable callback would box
    // every double, including billions of samples during extended travel.
    @Redirect(method="noise(DDDDD)D",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/levelgen/synth/ImprovedNoise;sampleAndLerp(IIIDDDD)D"),require=0)
    private double strata$pair(ImprovedNoise self,int i,int j,int k,double x,double y,double z,double fadeY){
        if(strata$pairs==null)return sampleAndLerp(i,j,k,x,y,z,fadeY);
        return strata$pairs.sample(STRATA_GRADIENTS,i,j,k,x,y,z,fadeY);
    }
}
