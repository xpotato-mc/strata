package dev.xpotato.mc.strata;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Joinery {
    enum Shape {
        STAIRS, SLAB, FENCE, FENCE_GATE, DOOR, TRAPDOOR, STRIPPED,
        WOOD, STRIPPED_WOOD, BUTTON, PRESSURE_PLATE, MOSAIC, MOSAIC_STAIRS, MOSAIC_SLAB;
        String id(String tree) {
            if(this==STRIPPED_WOOD) return "stripped_"+tree+"_wood";
            return this==STRIPPED?"stripped_"+tree+"_log":tree+"_"+name().toLowerCase(Locale.ROOT);
        }
        Block create(Block planks) {
            return switch(this) {
                case STAIRS -> new StairBlock(planks.defaultBlockState(),copy(Blocks.OAK_STAIRS)) {};
                case SLAB -> new SlabBlock(copy(Blocks.OAK_SLAB));
                case FENCE -> new FenceBlock(copy(Blocks.OAK_FENCE));
                case FENCE_GATE -> new FenceGateBlock(WoodType.OAK,copy(Blocks.OAK_FENCE_GATE));
                case DOOR -> new DoorBlock(BlockSetType.OAK,copy(Blocks.OAK_DOOR)) {};
                case TRAPDOOR -> new TrapDoorBlock(BlockSetType.OAK,copy(Blocks.OAK_TRAPDOOR)) {};
                case WOOD -> new RotatedPillarBlock(copy(Blocks.OAK_WOOD));
                case STRIPPED_WOOD -> new RotatedPillarBlock(copy(Blocks.STRIPPED_OAK_WOOD));
                case BUTTON -> new ButtonBlock(BlockSetType.OAK,30,copy(Blocks.OAK_BUTTON)) {};
                case PRESSURE_PLATE -> new PressurePlateBlock(BlockSetType.OAK,copy(Blocks.OAK_PRESSURE_PLATE)) {};
                case MOSAIC -> new Block(copy(Blocks.OAK_PLANKS));
                case MOSAIC_STAIRS -> new StairBlock(planks.defaultBlockState(),copy(Blocks.OAK_STAIRS)) {};
                case MOSAIC_SLAB -> new SlabBlock(copy(Blocks.OAK_SLAB));
                case STRIPPED -> new RotatedPillarBlock(copy(Blocks.STRIPPED_OAK_LOG));
            };
        }
    }
    private static BlockBehaviour.Properties copy(Block b) { return BlockBehaviour.Properties.ofFullCopy(b); }
    static final Map<String,EnumMap<Shape,Supplier<Block>>> sets=new LinkedHashMap<>();
    private static final Map<Block,Block> stripped=new IdentityHashMap<>();
    static void register(DeferredRegister.Blocks blocks,DeferredRegister.Items items) {
        family(blocks,items,"ubame_oak",Strata.LOG,Strata.PLANKS);
        RegionalTrees.WOODS.forEach((tree,wood)->family(blocks,items,tree.id,wood.log(),wood.planks()));
        NeoForge.EVENT_BUS.addListener(Joinery::onStrip);
    }
    static void setup(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) {
        event.enqueueWork(()->{
            var fire=(FireBlock)Blocks.FIRE;
            for(var parts:sets.values()) {
                for(var s:List.of(Shape.STRIPPED,Shape.WOOD,Shape.STRIPPED_WOOD)) fire.setFlammable(parts.get(s).get(),5,5);
                for(var s:List.of(Shape.STAIRS,Shape.SLAB,Shape.FENCE,Shape.FENCE_GATE,Shape.MOSAIC,Shape.MOSAIC_STAIRS,Shape.MOSAIC_SLAB))
                    fire.setFlammable(parts.get(s).get(),5,20);
            }
        });
    }
    private static void family(DeferredRegister.Blocks blocks,DeferredRegister.Items items,String tree,
                               Supplier<? extends Block> log,Supplier<? extends Block> boards) {
        var parts=new EnumMap<Shape,Supplier<Block>>(Shape.class);
        sets.put(tree,parts);
        for(var s:Shape.values()) {
            String id=s.id(tree);
            Supplier<Block> block=blocks.register(id,()->{
                var b=s.create(s==Shape.MOSAIC_STAIRS?parts.get(Shape.MOSAIC).get():boards.get());
                if(s==Shape.STRIPPED_WOOD) stripped.put(parts.get(Shape.WOOD).get(),b);
                if(s==Shape.STRIPPED) stripped.put(log.get(),b);
                return b;
            });
            parts.put(s,block);
            if(s==Shape.DOOR) items.register(id,()->new DoubleHighBlockItem(block.get(),new Item.Properties()));
            else items.registerSimpleBlockItem(id,block);
        }
    }
    static BlockState strip(BlockState state) {
        var b=stripped.get(state.getBlock());
        return b==null?null:b.defaultBlockState().setValue(RotatedPillarBlock.AXIS,state.getValue(RotatedPillarBlock.AXIS));
    }
    private static void onStrip(BlockEvent.BlockToolModificationEvent e) {
        if(e.getItemAbility()!=ItemAbilities.AXE_STRIP) return;
        var result=strip(e.getState());
        if(result!=null) e.setFinalState(result);
    }
}
