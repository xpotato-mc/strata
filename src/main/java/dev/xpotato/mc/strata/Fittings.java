package dev.xpotato.mc.strata;

import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredRegister;

// Static joinery. The facade contains no machine inventory or source of power.
enum Fittings {
    WIND_SAIL, MILL_WHEEL, WOODEN_GEAR, MILLSTONE, NET_RACK;
    Supplier<Block> block;
    static void register(DeferredRegister.Blocks blocks,DeferredRegister.Items items) {
        for(var k:values()) {
            String name=k.name().toLowerCase(Locale.ROOT);
            k.block=blocks.register(name,()->new Panel(k));
            items.registerSimpleBlockItem(name,k.block);
        }
    }
    BlockState face(Direction d) {
        return block.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,d);
    }
    static final class Panel extends Block {
        private static final VoxelShape FLAT=box(1,0,1,15,8,15), X=box(5,0,0,11,16,16), Z=box(0,0,5,16,16,11);
        private final Fittings kind;
        Panel(Fittings kind) {
            super(BlockBehaviour.Properties.ofFullCopy(kind==MILLSTONE?Blocks.STONE:Blocks.OAK_PLANKS).noOcclusion());
            this.kind=kind;
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
            b.add(BlockStateProperties.HORIZONTAL_FACING);
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return kind.face(context.getHorizontalDirection().getOpposite());
        }
        @Override protected BlockState rotate(BlockState s,Rotation r) {
            return s.setValue(BlockStateProperties.HORIZONTAL_FACING,r.rotate(s.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
        @Override protected BlockState mirror(BlockState s,Mirror m) {
            return rotate(s,m.getRotation(s.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter level,BlockPos p,CollisionContext c) {
            return kind==MILLSTONE?FLAT:s.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis()==Direction.Axis.X?X:Z;
        }
    }
}
