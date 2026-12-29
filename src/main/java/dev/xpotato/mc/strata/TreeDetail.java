package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.*;

/** Facing points out of the supporting log. No block entities or scheduled ticks. */
final class TreeDetail extends Block {
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    enum Kind { TWIG, DEAD, HOLLOW }
    final Kind kind;
    private final VoxelShape[] shapes=new VoxelShape[4];

    TreeDetail(Kind kind) {
        super(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).strength(.4f).noOcclusion());
        this.kind=kind;
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.NORTH));
        for(var d:Direction.Plane.HORIZONTAL) {
            var shape=switch(kind) {
                case TWIG -> Shapes.or(box(d,5,5,6,11,11,16),box(d,6,7,0,10,11,6));
                case DEAD -> Shapes.or(box(d,6,6,5,10,10,16),box(d,6,9,4,9,13,7));
                case HOLLOW -> Shapes.or(box(d,2,1,14,14,15,16),box(d,3,1,4,13,4,14));
            };
            shapes[d.get2DDataValue()]=shape;
        }
    }

    private static VoxelShape box(Direction d,int x,int y,int z,int u,int v,int w) {
        return switch(d) {
            case NORTH -> Block.box(x,y,z,u,v,w);
            case SOUTH -> Block.box(16-u,y,16-w,16-x,v,16-z);
            case EAST -> Block.box(16-w,y,x,16-z,v,u);
            case WEST -> Block.box(z,y,16-u,w,v,16-x);
            default -> throw new IllegalArgumentException();
        };
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        b.add(FACE);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        var dir=c.getClickedFace();
        return dir.getAxis().isHorizontal()?defaultBlockState().setValue(FACE,dir):null;
    }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACE,r.rotate(s.getValue(FACE))); }
    @Override protected BlockState mirror(BlockState s,Mirror m) { return rotate(s,m.getRotation(s.getValue(FACE))); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return shapes[s.getValue(FACE).get2DDataValue()];
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        return w.getBlockState(p.relative(s.getValue(FACE).getOpposite())).is(BlockTags.LOGS);
    }
    @Override protected BlockState updateShape(BlockState s,Direction side,BlockState neighbor,
            LevelAccessor world,BlockPos p,BlockPos q) {
        if(side==s.getValue(FACE).getOpposite() && !neighbor.is(BlockTags.LOGS)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(s,side,neighbor,world,p,q);
    }
}
