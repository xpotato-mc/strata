package dev.xpotato.mc.strata;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.xpotato.mc.strata.AlpineAnimal.Species.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class AlpineTests {
    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=100)
    public static void ridge(GameTestHelper h) {
        var w=h.getLevel();
        var reg=w.registryAccess().registryOrThrow(Registries.BIOME);
        // Keep the complete eastbound circuit and its three-block lookahead
        // in the same ticking chunk even when the template straddles a border.
        var anchor=h.absolutePos(new BlockPos(5,38,5));
        var perch=new net.minecraft.world.level.ChunkPos(anchor);
        var p=new BlockPos(perch.getMinBlockX()+4,anchor.getY(),perch.getMinBlockZ()+8);
        var soil=w.getBlockState(p.below());
        var wall=w.getBlockState(p.north());
        var obstacle=w.getBlockState(p.east(3));
        var eagle=GOLDEN_EAGLE.type.get().create(w);
        var goat=ALPINE_IBEX.type.get().create(w);
        var pika=PIKA.type.get().create(w);
        var first=REINDEER.type.get().create(w);
        var second=REINDEER.type.get().create(w);
        for(var k:AlpineAnimal.Species.values()) {
            var type=k.type.get();
            var biome=k==REINDEER?Biomes.SNOWY_PLAINS:Biomes.STONY_PEAKS;
            h.assertTrue(type.getCategory()==SpawnSettings.ALPINE && SpawnEggItem.byId(type)==k.egg.get(),"registration "+k);
            h.assertTrue(reg.getHolderOrThrow(biome).value().getMobSettings().getMobs(SpawnSettings.ALPINE)
                    .unwrap().stream().anyMatch(row->row.type==type),"biome "+k);
            h.assertTrue(reg.getHolderOrThrow(Biomes.PLAINS).value().getMobSettings().getMobs(SpawnSettings.ALPINE)
                    .unwrap().stream().noneMatch(row->row.type==type),"plains "+k);
        }
        h.assertTrue(first==second.leader(List.of(first,second)),"herd");
        first.discard();
        h.assertTrue(second==second.leader(List.of(first,second)),"new leader");
        h.assertTrue(goat.maxUpStep()>2 && second.maxUpStep()<2,"step height");
        w.setBlock(p.below(),Blocks.STONE.defaultBlockState(),2);
        h.assertTrue(SpawnPlacements.checkSpawnRules(GOLDEN_EAGLE.type.get(),w,MobSpawnType.NATURAL,p,w.random),"ledge");
        h.assertTrue(AlpineAnimal.habitat(ALPINE_IBEX,w,p) && !AlpineAnimal.habitat(REINDEER,w,p),"rock");
        h.assertTrue(!AlpineAnimal.habitat(PIKA,w,p),"exposed");
        int exposed=pika.preference(p);
        w.setBlock(p.north(),Blocks.STONE.defaultBlockState(),2);
        h.assertTrue(AlpineAnimal.habitat(PIKA,w,p) && pika.preference(p)>exposed,"shelter");
        w.setBlock(p.below(),Blocks.SNOW_BLOCK.defaultBlockState(),2);
        h.assertTrue(AlpineAnimal.habitat(REINDEER,w,p) && !AlpineAnimal.habitat(GOLDEN_EAGLE,w,p),"snow");
        w.setBlock(p.below(),Blocks.POWDER_SNOW.defaultBlockState(),2);
        h.assertTrue(goat.preference(p)<0 && !AlpineAnimal.habitat(REINDEER,w,p),"powder snow");
        w.setBlock(p.below(),Blocks.STONE.defaultBlockState(),2);
        eagle.moveTo(p,0,0);
        eagle.launch(Direction.EAST);
        eagle.setPos(eagle.getX()+.34,eagle.getY()+.30,eagle.getZ());
        eagle.glideStep();
        h.assertTrue(eagle.gliding() && eagle.getDeltaMovement().x>0 && eagle.getDeltaMovement().y<0,"glide vector");
        w.setBlock(p.east(3),Blocks.STONE.defaultBlockState(),2);
        eagle.moveTo(p.east(4),0,0);
        eagle.glideStep();
        h.assertTrue(!eagle.gliding(),"blocked glide");
        w.setBlock(p.east(3),obstacle,2);
        w.setBlock(p.north(),wall,2);
        // Exercise real server ticks, not just the steering vector.
        var pilot=GOLDEN_EAGLE.type.get().create(w);
        pilot.moveTo(p,0,0);
        h.assertTrue(w.addFreshEntity(pilot),"pilot spawn");
        pilot.launch(Direction.EAST);
        h.runAfterDelay(18,()->h.assertTrue(pilot.gliding() && pilot.getX()>p.getX()+3 && pilot.getY()<p.getY(),
                "outbound "+pilot.position()));
        h.runAfterDelay(72,()->{
            boolean returned=!pilot.gliding() && pilot.onGround() && pilot.blockPosition().equals(p);
            System.out.println("STRATA_FLIGHT start="+p+" end="+pilot.position()+" grounded="+pilot.onGround());
            pilot.discard();
            w.setBlock(p.below(),soil,2);
            h.assertTrue(returned,"return to ledge, ticks="+pilot.tickCount+" end="+pilot.position());
            System.out.println("STRATA_ALPINE_OK species=4 category="+SpawnSettings.ALPINE.getMaxInstancesPerChunk());
            h.succeed();
        });
    }
}
