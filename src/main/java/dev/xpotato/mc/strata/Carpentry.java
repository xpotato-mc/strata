package dev.xpotato.mc.strata;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Carpentry {
    record Family(Supplier<Block> sign,Supplier<Block> wall,Supplier<Block> hanging,
                  Supplier<Block> wallHanging,List<Supplier<Block>> solids) {}
    static final Map<String,Family> families=new LinkedHashMap<>();
    private static BlockBehaviour.Properties copy(Block b) { return BlockBehaviour.Properties.ofFullCopy(b); }
    static void register(DeferredRegister.Blocks blocks,DeferredRegister.Items items) {
        for(String tree:Joinery.sets.keySet()) {
            var wood=new WoodType("strata:"+tree,BlockSetType.OAK);
            String prefix=tree+"_";
            Supplier<Block> sign=blocks.register(prefix+"sign",()->new StandingSignBlock(WoodType.register(wood),copy(Blocks.OAK_SIGN)));
            Supplier<Block> wall=blocks.register(prefix+"wall_sign",()->new WallSignBlock(wood,copy(Blocks.OAK_WALL_SIGN).lootFrom(sign)));
            Supplier<Block> hanging=blocks.register(prefix+"hanging_sign",()->new CeilingHangingSignBlock(wood,copy(Blocks.OAK_HANGING_SIGN)));
            Supplier<Block> wallHanging=blocks.register(prefix+"wall_hanging_sign",()->new WallHangingSignBlock(wood,copy(Blocks.OAK_WALL_HANGING_SIGN).lootFrom(hanging)));
            items.register(prefix+"sign",()->new SignItem(new Item.Properties().stacksTo(16),sign.get(),wall.get()));
            items.register(prefix+"hanging_sign",()->new HangingSignItem(hanging.get(),wallHanging.get(),new Item.Properties().stacksTo(16)));
            var parts=new ArrayList<Supplier<Block>>();
            for(String id:List.of("bookshelf","lattice","beam","pillar","panel")) {
                Supplier<Block> block=blocks.register(prefix+id,()->switch(id) {
                    case "bookshelf" -> new Block(copy(Blocks.BOOKSHELF));
                    case "lattice" -> new IronBarsBlock(copy(Blocks.OAK_FENCE).noOcclusion().strength(1.5F));
                    default -> new RotatedPillarBlock(copy(Blocks.OAK_PLANKS));
                });
                items.registerSimpleBlockItem(prefix+id,block);
                parts.add(block);
            }
            families.put(tree,new Family(sign,wall,hanging,wallHanging,List.copyOf(parts)));
        }
    }
    static void signs(BlockEntityTypeAddBlocksEvent e) {
        for(var f:families.values()) {
            e.modify(BlockEntityType.SIGN,f.sign.get(),f.wall.get());
            e.modify(BlockEntityType.HANGING_SIGN,f.hanging.get(),f.wallHanging.get());
        }
    }
    static void setup(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) {
        e.enqueueWork(()->{
            for(var f:families.values()) for(var b:f.solids)
                ((FireBlock)Blocks.FIRE).setFlammable(b.get(),b==f.solids.getFirst()?30:5,20);
        });
    }
}
