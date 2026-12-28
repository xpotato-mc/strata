package dev.xpotato.mc.strata;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Masonry {
    static final Map<String,Supplier<Block>> parts=new LinkedHashMap<>();
    static void register(DeferredRegister.Blocks blocks,DeferredRegister.Items items) {
        for(var g:Geology.values()) family(blocks,items,g.id,g.block);
        family(blocks,items,"spring_sinter",Strata.SINTER);
    }
    private static void family(DeferredRegister.Blocks blocks,DeferredRegister.Items items,
                               String rock,Supplier<Block> raw) {
        var polished=add(blocks,items,"polished_"+rock,()->new Block(copy(Blocks.STONE)));
        var bricks=add(blocks,items,rock+"_bricks",()->new Block(copy(Blocks.STONE_BRICKS)));
        add(blocks,items,"chiseled_"+rock,()->new Block(copy(Blocks.CHISELED_STONE_BRICKS)));
        add(blocks,items,rock+"_pillar",()->new RotatedPillarBlock(copy(Blocks.STONE)));
        shapes(blocks,items,rock,raw);
        shapes(blocks,items,"polished_"+rock,polished);
        shapes(blocks,items,rock+"_brick",bricks);
    }
    private static BlockBehaviour.Properties copy(Block b) { return BlockBehaviour.Properties.ofFullCopy(b); }
    private static void shapes(DeferredRegister.Blocks blocks,DeferredRegister.Items items,
                               String name,Supplier<Block> full) {
        add(blocks,items,name+"_stairs",()->new StairBlock(full.get().defaultBlockState(),copy(Blocks.STONE_STAIRS)) {});
        add(blocks,items,name+"_slab",()->new SlabBlock(copy(Blocks.STONE_SLAB)));
        add(blocks,items,name+"_wall",()->new WallBlock(copy(Blocks.STONE_BRICK_WALL)) {});
    }
    private static Supplier<Block> add(DeferredRegister.Blocks blocks,DeferredRegister.Items items,
                                       String id,Supplier<Block> make) {
        Supplier<Block> b=blocks.register(id,make);
        parts.put(id,b);
        items.registerSimpleBlockItem(id,b);
        return b;
    }
}
