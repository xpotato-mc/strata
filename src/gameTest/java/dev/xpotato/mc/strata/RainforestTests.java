package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.xpotato.mc.strata.RainforestAnimal.Species.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class RainforestTests {
    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=150)
    public static void layers(GameTestHelper h) {
        var w=h.getLevel();
        var reg=w.registryAccess().registryOrThrow(Registries.BIOME);
        var p=h.absolutePos(new BlockPos(4,42,4));
        var old=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        for(var k:RainforestAnimal.Species.values()) {
            var type=k.type.get();
            h.assertTrue(type.getCategory()==k.category() && SpawnEggItem.byId(type)==k.egg.get(),"registration "+k);
            for(var biome:java.util.List.of(Biomes.JUNGLE,Biomes.BAMBOO_JUNGLE,Biomes.SPARSE_JUNGLE,Biomes.FOREST)) {
                var list=reg.getHolderOrThrow(biome).value().getMobSettings().getMobs(k.category()).unwrap();
                boolean expect=biome!=Biomes.FOREST && (biome!=Biomes.SPARSE_JUNGLE || k!=SLOTH && k!=POISON_DART_FROG);
                h.assertTrue(list.stream().anyMatch(row->row.type==type)==expect,"table "+k+" "+biome);
            }
        }
        var leaves=Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
        var tree=p.north(3);
        for(var q:java.util.List.of(p.below(),p.below().west(),p.east(4).below(),tree,tree.above(),tree.above(2),tree.above(3)))
            old.put(q,w.getBlockState(q));
        var bird=TOUCAN.type.get().create(w);
        Runnable cleanup=()->{
            bird.discard();
            old.forEach((pos,state)->w.setBlock(pos,state,2));
        };
        try {
            w.setBlock(p.below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
            h.assertTrue(RainforestAnimal.habitat(TAPIR,w,p) && !RainforestAnimal.layer(TOUCAN,w,p),"floor");
            h.assertTrue(!RainforestAnimal.layer(POISON_DART_FROG,w,p),"dry opening");
            w.setBlock(p.below().west(),Blocks.WATER.defaultBlockState(),2);
            h.assertTrue(RainforestAnimal.habitat(POISON_DART_FROG,w,p) && RainforestAnimal.bank(w,p),"wet bank");
            w.setBlock(p.below(),leaves,2);
            w.setBlock(p.east(4).below(),leaves,2);
            h.assertTrue(!RainforestAnimal.layer(TAPIR,w,p) && RainforestAnimal.habitat(BLUE_MORPHO,w,p),"canopy");
            h.assertTrue(SpawnPlacements.checkSpawnRules(TOUCAN.type.get(),w,MobSpawnType.NATURAL,p,w.random),"perch");
            for(int i=0;i<4;i++) w.setBlock(tree.above(i),Blocks.JUNGLE_LOG.defaultBlockState(),2);
            var grip=tree.south().above();
            h.assertTrue(RainforestAnimal.habitat(SLOTH,w,grip) && !RainforestAnimal.layer(SLOTH,w,p),"trunk only");
            var sloth=SLOTH.type.get().create(w);
            sloth.moveTo(grip,0,0);
            sloth.climb();
            h.assertTrue(sloth.suspended() && sloth.getDeltaMovement().y!=0,"attached");
            var root=tree.south().below();
            old.put(root,w.getBlockState(root));
            w.setBlock(root,Blocks.DIRT.defaultBlockState(),2);
            sloth.moveTo(p,0,0);
            boolean found=false;
            for(int i=0;i<11;i++) found|=root.above().equals(sloth.nextTrunk());
            h.assertTrue(found,"find replacement trunk");
            sloth.moveTo(grip,0,0);
            for(int i=0;i<4;i++) w.setBlock(tree.above(i),Blocks.AIR.defaultBlockState(),2);
            sloth.climb();
            h.assertTrue(!sloth.suspended(),"detached");
            bird.moveTo(p,0,0);
            h.assertTrue(w.addFreshEntity(bird),"spawn");
            bird.startFlight(p.east(4));
        } catch(RuntimeException | Error e) {
            cleanup.run();
            throw e;
        }
        boolean[] airborne={false};
        h.runAfterDelay(12,()->airborne[0]=bird.suspended() && bird.getX()>p.getX()+1);
        var high=p.above(9);
        h.runAfterDelay(36,()->{
            try {
                h.assertTrue(airborne[0] && !bird.suspended() && bird.blockPosition().equals(p.east(4))
                        && bird.onGround(),"flight and landing "+bird.position());
                old.put(high,w.getBlockState(high));
                w.setBlock(high,leaves,2);
                var top=bird.treetop(p);
                h.assertTrue(high.above().equals(top),"find high canopy");
                bird.startFlight(top);
            } catch(RuntimeException | Error e) {
                cleanup.run();
                throw e;
            }
        });
        h.runAfterDelay(117,()->{
            boolean perched=!bird.suspended() && bird.blockPosition().equals(high.above()) && bird.onGround();
            var end=bird.position();
            cleanup.run();
            h.assertTrue(perched,"return to high canopy "+end);
            System.out.println("STRATA_RAINFOREST_OK species=5 layers=3");
            h.succeed();
        });
    }
}
