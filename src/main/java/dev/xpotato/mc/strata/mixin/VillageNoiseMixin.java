package dev.xpotato.mc.strata.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.xpotato.mc.strata.VillageGround;
import java.util.List;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Beardifier.class)
abstract class VillageNoiseMixin {
    // A jigsaw at the planned final Y can create a second surface in the
    // *unraised* noise volume. Keep other structure adaptations intact.
    @ModifyExpressionValue(method="forStructuresInChunk",at=@At(value="INVOKE",
        target="Lnet/minecraft/world/level/StructureManager;startsForStructure(Lnet/minecraft/world/level/ChunkPos;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static List<StructureStart> strata$ground(List<StructureStart> starts,
            @Local(argsOnly=true) StructureManager manager) {
        if(starts.isEmpty())return starts;
        return VillageGround.filter(starts,manager,((StructureLevel)(Object)manager).strata$level());
    }
}
