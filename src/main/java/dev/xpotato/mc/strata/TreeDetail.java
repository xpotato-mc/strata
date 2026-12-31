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

/** Facing points out of the supporting log. Only occupied hollows schedule work. */
class TreeDetail extends Block {
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    enum Bark implements net.minecraft.util.StringRepresentable {
        OAK, DARK_OAK, BIRCH, ACACIA, SPRUCE, JUNGLE, MANGROVE, CHERRY,
        UBAME_OAK, SUGI, RED_PINE, KAYA, GINKGO, MULBERRY, ALDER, EUCALYPTUS,
        EUROPEAN_BEECH, JAPANESE_MAPLE, KAPOK, LARCH, SILVER_FIR, UMBRELLA_THORN;
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    static final net.minecraft.world.level.block.state.properties.EnumProperty<Bark> BARK=
            net.minecraft.world.level.block.state.properties.EnumProperty.create("bark",Bark.class);
    static final net.minecraft.world.level.block.state.properties.BooleanProperty PEELED=
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("peeled");
    static BlockState match(BlockState state,Block log) {
        String id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(log).getPath();
        boolean peeled=id.startsWith("stripped_");
        if(peeled) id=id.substring(9);
        int suffix=id.lastIndexOf('_');
        String stem=suffix<0?id:id.substring(0,suffix);
        for(Bark bark:Bark.values()) if(bark.getSerializedName().equals(stem))
            return state.setValue(BARK,bark).setValue(PEELED,peeled);
        return state.setValue(BARK,Bark.OAK).setValue(PEELED,false);
    }
    enum Kind { TWIG, DEAD, HOLLOW }
    final Kind kind;
    private final VoxelShape[] shapes=new VoxelShape[4];

    private static BlockBehaviour.Properties properties(Kind kind) {
        var p=BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).strength(.4f).noOcclusion();
        return kind==Kind.HOLLOW?p.noLootTable():p;
    }
    TreeDetail(Kind kind) {
        super(properties(kind));
        this.kind=kind;
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.NORTH).setValue(BARK,Bark.OAK).setValue(PEELED,false));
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
        b.add(FACE,BARK,PEELED);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        var dir=c.getClickedFace();
        return dir.getAxis().isHorizontal()?match(defaultBlockState().setValue(FACE,dir),c.getLevel().getBlockState(c.getClickedPos().relative(dir.getOpposite())).getBlock()):null;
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
        if(side==s.getValue(FACE).getOpposite())
            return neighbor.is(BlockTags.LOGS)?match(s,neighbor.getBlock()):Blocks.AIR.defaultBlockState();
        return super.updateShape(s,side,neighbor,world,p,q);
    }
}
