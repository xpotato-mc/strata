package dev.xpotato.mc.strata;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.registries.DeferredRegister;

/** One axle per farm. Sails are visual only and require no server ticker. */
final class MillHub extends BlockEntity {
    static final net.minecraft.world.level.block.state.properties.BooleanProperty WATER=
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("water_drive");
    static Supplier<Block> block;
    static Supplier<BlockEntityType<MillHub>> type;
    static void register(DeferredRegister.Blocks blocks,net.neoforged.bus.api.IEventBus bus) {
        block=blocks.register("mill_hub",Axle::new);
        DeferredRegister<BlockEntityType<?>> entities=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"strata");
        type=entities.register("mill_hub",()->BlockEntityType.Builder.of(MillHub::new,block.get()).build(null));
        entities.register(bus);
    }
    MillHub(BlockPos p,BlockState s) { super(type.get(),p,s); }
    boolean connected() {
        var world=getLevel();
        if(world==null) return false;
        var behind=getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
        var head=getBlockPos().relative(behind,2);
        boolean wheel=getBlockState().getValue(WATER);
        if(wheel) {
            var wet=getBlockPos().relative(behind.getOpposite()).below(2);
            if(!world.hasChunkAt(wet) || !world.getFluidState(wet).is(net.minecraft.tags.FluidTags.WATER)) return false;
        }
        if(!world.hasChunkAt(head) || !world.getBlockState(getBlockPos().relative(behind)).is(Blocks.STRIPPED_OAK_LOG)
                || !world.getBlockState(head).is(Fittings.WOODEN_GEAR.block.get())
                || !world.getBlockState(head.below(wheel?1:7)).is(Fittings.MILLSTONE.block.get())) return false;
        if(wheel) return true;
        for(int i=1;i<=6;i++) if(!world.getBlockState(head.below(i)).is(Blocks.CHAIN)) return false;
        return true;
    }
    static float degrees(long time,float partial) { return (Math.floorMod(time,240)+partial)*1.5f; }
    static final class Axle extends Block implements EntityBlock {
        Axle() { super(BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_PLANKS)); registerDefaultState(defaultBlockState().setValue(WATER,false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
            b.add(BlockStateProperties.HORIZONTAL_FACING,WATER);
        }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s) { return new MillHub(p,s); }
        @Override protected BlockState rotate(BlockState s,Rotation r) {
            var f=BlockStateProperties.HORIZONTAL_FACING;
            return s.setValue(f,r.rotate(s.getValue(f)));
        }
        @Override protected BlockState mirror(BlockState s,Mirror m) {
            return rotate(s,m.getRotation(s.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
    }
}
