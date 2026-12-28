package dev.xpotato.mc.strata;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Passive river metadata stored in the bed, never in the fluid or a ticking block entity. */
final class Riverbed extends Block {
    static final net.minecraft.world.level.block.state.properties.BooleanProperty NATURAL=net.minecraft.world.level.block.state.properties.BooleanProperty.create("natural");
    static final DirectionProperty DOWNSTREAM=BlockStateProperties.HORIZONTAL_FACING;
    static final IntegerProperty FLOW=IntegerProperty.create("flow",0,4);
    Riverbed() {
        super(Properties.ofFullCopy(Blocks.GRAVEL));
        registerDefaultState(defaultBlockState().setValue(DOWNSTREAM,Direction.NORTH).setValue(FLOW,0).setValue(NATURAL,false));
    }
    @Override public void animateTick(BlockState state,net.minecraft.world.level.Level world,net.minecraft.core.BlockPos p,
                                      net.minecraft.util.RandomSource random) {
        if(!state.getValue(NATURAL) || state.getValue(FLOW)!=4) return;
        var surface=p.above();
        for(int i=0;i<6 && world.getBlockState(surface).is(Blocks.WATER);i++) surface=surface.above();
        if(!world.getBlockState(surface).isAir() || !world.getBlockState(surface.below()).is(Blocks.WATER)) return;
        var up=surface.relative(state.getValue(DOWNSTREAM).getOpposite());
        if(!world.hasChunkAt(up) || !world.getBlockState(up.above()).is(Blocks.WATER)) return;
        for(int i=0;i<3;i++) world.addParticle(net.minecraft.core.particles.ParticleTypes.SPLASH,
                surface.getX()+random.nextDouble(),surface.getY(),surface.getZ()+random.nextDouble(),0,.12,0);
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        b.add(DOWNSTREAM,FLOW,NATURAL);
    }
}
