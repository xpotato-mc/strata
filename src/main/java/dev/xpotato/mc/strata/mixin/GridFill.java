package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.CellGrid;
import dev.xpotato.mc.strata.CellScratch;
import net.minecraft.world.level.levelgen.material.MaterialRuleList;
import net.minecraft.world.level.block.state.BlockState;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.level.levelgen.*;
import java.util.List;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NoiseChunk.class)
abstract class GridFill implements CellGrid.Target {
    @Shadow @Final private List<?> interpolators;
    @Shadow @Final private int cellWidth,cellHeight;
    @Shadow private boolean fillingCell;
    @Shadow private int inCellX,inCellY,inCellZ,arrayIndex;
    @Unique private boolean strata$grid;
    @Shadow @Final private NoiseChunk.BlockStateFiller blockStateRule;
    @Unique private boolean strata$reuse;
    @Unique private NoiseChunk.BlockStateFiller strata$materials;
    public boolean strata$reuseBuffers(){return strata$reuse;}
    public void strata$referenceGrid(){
        strata$materials=null;
        strata$reuse=false;
    }
    public void strata$enableGrid(){
        strata$grid=cellWidth==4 && cellHeight==8;
        strata$reuse=strata$grid && CellScratch.enabled();
        if(strata$reuse && blockStateRule instanceof MaterialRuleList rules
                && rules.materialRuleList() instanceof com.google.common.collect.ImmutableList<?>){
            var entries=rules.materialRuleList().toArray(NoiseChunk.BlockStateFiller[]::new);
            strata$materials=context->{
                for(var rule:entries){
                    BlockState result=rule.calculate(context);
                    if(result!=null)return result;
                }
                return null;
            };
        }
    }

    @ModifyExpressionValue(method="getInterpolatedState",at=@At(value="FIELD",
            target="Lnet/minecraft/world/level/levelgen/NoiseChunk;blockStateRule:Lnet/minecraft/world/level/levelgen/NoiseChunk$BlockStateFiller;"))
    private NoiseChunk.BlockStateFiller strata$evaluate(NoiseChunk.BlockStateFiller original){
        return strata$materials!=null && original==blockStateRule?strata$materials:original;
    }

    @Inject(method="fillAllDirectly",at=@At("HEAD"),cancellable=true)
    private void strata$fillGrid(double[] out,DensityFunction fn,CallbackInfo ci){
        if(strata$grid && fillingCell && out.length==128 && fn instanceof CellGrid grid
                && interpolators.contains(fn)){
            grid.strata$fill(out);
            inCellX=3;
            inCellY=0;
            inCellZ=3;
            arrayIndex=128;
            ci.cancel();
        }
    }
}
