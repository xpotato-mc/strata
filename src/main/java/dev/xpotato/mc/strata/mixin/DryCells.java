package dev.xpotato.mc.strata.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Aquifer.NoiseBasedAquifer.class)
abstract class DryCells implements dev.xpotato.mc.strata.DryBand {
    @Shadow @Final protected long[] aquiferLocationCache;
    @Shadow @Final private PositionalRandomFactory positionalRandomFactory;
    @Shadow @Final private NoiseChunk noiseChunk;
    @Shadow protected abstract int getIndex(int x,int y,int z);
    @Shadow private Aquifer.FluidStatus getAquiferStatus(long pos){throw new AssertionError();}
    @Unique private byte[] strata$dry;

    public void strata$enableDryBand(){
        strata$dry=new byte[aquiferLocationCache.length];
    }

    // Each 16x12x16 cell uses exactly twelve possible nearest sites. When
    // all twelve share a status, all pressure differences are zero.
    @Unique private boolean strata$check(int x,int y,int z){
        Aquifer.FluidStatus common=null;
        for(int a=x;a<=x+1;a++)for(int b=y-1;b<=y+1;b++)for(int c=z;c<=z+1;c++){
            int index=getIndex(a,b,c);
            long site=aquiferLocationCache[index];
            if(site==Long.MAX_VALUE){
                var rng=positionalRandomFactory.at(a,b,c);
                site=BlockPos.asLong(a*16+rng.nextInt(10),b*12+rng.nextInt(9),c*16+rng.nextInt(10));
                aquiferLocationCache[index]=site;
            }
            var status=getAquiferStatus(site);
            if(common==null)common=status;
            else if(status!=common)return false;
        }
        return common.at(y*12-1)==Blocks.AIR.defaultBlockState();
    }

    @Inject(method="computeSubstance",at=@At("HEAD"),cancellable=true)
    private void strata$air(DensityFunction.FunctionContext pos,double density,CallbackInfoReturnable<BlockState> cir){
        if(strata$dry==null || pos!=noiseChunk || density>0 || pos.blockY()<96)return;
        int x=(pos.blockX()-5)>>4,y=(pos.blockY()+1)/12,z=(pos.blockZ()-5)>>4;
        int i=getIndex(x,y,z);
        byte state=strata$dry[i];
        if(state==0)strata$dry[i]=state=(byte)(strata$check(x,y,z)?1:2);
        if(state==1)cir.setReturnValue(Blocks.AIR.defaultBlockState());
    }
}
