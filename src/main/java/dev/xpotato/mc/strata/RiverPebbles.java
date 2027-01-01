package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.shapes.*;

final class RiverPebbles extends CarpetBlock {
    private static final VoxelShape OUTLINE=Block.box(1,0,1,15,3,15);
    RiverPebbles() {
        super(BlockBehaviour.Properties.ofFullCopy(Blocks.MOSS_CARPET)
                .sound(SoundType.STONE).noCollission().noOcclusion());
    }
    @Override protected boolean canSurvive(BlockState state,LevelReader world,BlockPos p) {
        return world.getBlockState(p.below()).isFaceSturdy(world,p.below(),Direction.UP);
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter world,BlockPos p,CollisionContext context) {
        return OUTLINE;
    }
}
