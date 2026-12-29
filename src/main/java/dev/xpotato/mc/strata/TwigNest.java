package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class TwigNest extends CarpetBlock {
    private static final VoxelShape SHAPE=Block.box(2,0,2,14,4,14);
    TwigNest() { super(BlockBehaviour.Properties.ofFullCopy(Blocks.MOSS_CARPET).noOcclusion()); }
    @Override protected boolean canSurvive(BlockState s,LevelReader level,BlockPos p) {
        return level.getBlockState(p.below()).is(BlockTags.LOGS);
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter level,BlockPos p,CollisionContext ctx) {
        return SHAPE;
    }
}
