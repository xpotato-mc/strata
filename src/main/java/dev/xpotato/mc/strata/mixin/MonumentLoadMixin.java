package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.Seabed;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(OceanMonumentStructure.class)
abstract class MonumentLoadMixin {
    @Inject(method="regeneratePiecesAfterLoad",at=@At("RETURN"))
    private static void strata$restore(ChunkPos pos,long seed,PiecesContainer saved,CallbackInfoReturnable<PiecesContainer> result) {
        if(saved.isEmpty() || result.getReturnValue().isEmpty()) return;
        var top=result.getReturnValue().pieces().getFirst();
        int y=saved.pieces().getFirst().getBoundingBox().minY();
        if(y>=Seabed.LOWEST_BASE && y<39 && top.getBoundingBox().minY()==39 && top instanceof Seabed.Rooms) Seabed.align(top,y);
    }
}
