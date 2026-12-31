package dev.xpotato.mc.strata.mixin;

import dev.xpotato.mc.strata.RiverOverworld;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldGenRegion.class)
abstract class LaneMixin {
    // A cluster originating in an adjacent chunk may write after decoration.
    @Inject(method="setBlock",at=@At("HEAD"),cancellable=true)
    private void strata$keepLane(BlockPos pos,BlockState block,int flags,int depth,CallbackInfoReturnable<Boolean> result) {
        if(pos.getY()<57 || pos.getY()>116 || !block.is(Blocks.POINTED_DRIPSTONE)) return;
        if(RiverOverworld.inLane((WorldGenRegion)(Object)this,pos)) result.setReturnValue(false);
    }
}
