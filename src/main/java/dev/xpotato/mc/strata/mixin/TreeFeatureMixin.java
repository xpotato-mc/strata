package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.Boughs;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TreeFeature.class)
abstract class TreeFeatureMixin {
    @Inject(method="doPlace",at=@At("HEAD"),cancellable=true)
    private void strata$keepRootsOut(WorldGenLevel world,RandomSource random,BlockPos origin,
            BiConsumer<BlockPos,BlockState> roots,BiConsumer<BlockPos,BlockState> logs,
            FoliagePlacer.FoliageSetter leaves,TreeConfiguration config,CallbackInfoReturnable<Boolean> result) {
        if(world instanceof WorldGenRegion region && dev.xpotato.mc.strata.RiverOverworld.inLane(region,origin))
            result.setReturnValue(false);
    }

    // Before vanilla computes the leaf distances, while the per-tree setters are still available.
    @Inject(method="doPlace",at=@At("RETURN"))
    private void strata$branches(WorldGenLevel world,RandomSource random,BlockPos origin,
            BiConsumer<BlockPos,BlockState> roots,BiConsumer<BlockPos,BlockState> logs,
            FoliagePlacer.FoliageSetter leaves,TreeConfiguration config,CallbackInfoReturnable<Boolean> result) {
        if(result.getReturnValueZ() && world instanceof WorldGenRegion region)
            Boughs.decorate(region,origin,logs,leaves);
    }
}
