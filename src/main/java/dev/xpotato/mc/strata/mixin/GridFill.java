package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.CellGrid;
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
    public void strata$enableGrid(){strata$grid=cellWidth==4 && cellHeight==8;}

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
