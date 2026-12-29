package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.xpotato.mc.strata.Wildlife.Range.*;
import static dev.xpotato.mc.strata.Wildlife.Species.*;
import static dev.xpotato.mc.strata.RegionalFauna.conditions;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class RangeTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void ranges(GameTestHelper h) {
        var w=h.getLevel();
        var reg=w.registryAccess().registryOrThrow(Registries.BIOME);
        var p=h.absolutePos(new BlockPos(5,36,5));
        var old=w.getBlockState(p.below());
        var predators=new Wildlife.Species[]{HEDGEHOG,TREE_FROG,ROCK_PTARMIGAN,STOAT,FENNEC,CAVE_SALAMANDER};
        var prey=new Wildlife.Species[]{FIELD_GRASSHOPPER,MARSH_CRICKET,ALPINE_GRASSHOPPER,LEMMING,DESERT_LOCUST,CAVE_CRICKET};
        var biomes=java.util.List.of(Biomes.PLAINS,Biomes.SWAMP,Biomes.STONY_PEAKS,Biomes.SNOWY_PLAINS,Biomes.DESERT,Biomes.LUSH_CAVES);
        var floors=java.util.List.of(Blocks.GRASS_BLOCK,Blocks.MUD,Blocks.STONE,Blocks.SNOW_BLOCK,Blocks.SAND,Blocks.DEEPSLATE);
        for(int i=0;i<6;i++) {
            for(var k:new Wildlife.Species[]{predators[i],prey[i]}) {
                var type=k.type.get();
                h.assertTrue(SpawnEggItem.byId(type)==k.egg.get(),"egg "+k);
                h.assertTrue(reg.getHolderOrThrow(biomes.get(i)).value().getMobSettings().getMobs(k.category()).unwrap()
                        .stream().anyMatch(e->e.type==type),"range "+k);
                h.assertTrue(reg.getHolderOrThrow(Biomes.DEEP_DARK).value().getMobSettings().getMobs(k.category()).unwrap()
                        .stream().noneMatch(e->e.type==type),"deep dark "+k);
                h.assertTrue(RegionalFauna.substrate(k.range,floors.get(i).defaultBlockState())
                        && !RegionalFauna.substrate(k.range,Blocks.MAGMA_BLOCK.defaultBlockState()),"floor "+k);
                var mob=type.create(w);
                h.assertTrue(mob.kind==k && mob.kind.terrestrial() && !mob.kind.woodland(),"entity "+k);
                mob.discard();
            }
            for(int j=0;j<6;j++) h.assertTrue(ForestForage.hunts(predators[i],prey[j])==(i==j),"diet "+i+" "+j);
        }
        h.assertTrue(conditions(MEADOW,31,15,0,false) && !conditions(MEADOW,32,15,0,false)
                && !conditions(ALPINE,31,15,0,false) && conditions(ALPINE,32,15,0,false),"elevation");
        h.assertTrue(!conditions(MARSH,0,15,0,false) && conditions(MARSH,0,15,0,true),"wetland");
        h.assertTrue(conditions(CAVERN,-8,0,7,false) && !conditions(CAVERN,-7,0,7,false)
                && !conditions(CAVERN,-8,1,0,false) && !conditions(CAVERN,-8,0,8,false),"caves");
        h.assertTrue(!RegionalFauna.active(FENNEC,true) && RegionalFauna.active(FENNEC,false)
                && !RegionalFauna.active(ROCK_PTARMIGAN,false),"activity");
        h.assertTrue(RegionalFauna.substrate(DUNES,Blocks.ORANGE_TERRACOTTA.defaultBlockState())
                && !RegionalFauna.substrate(DUNES,Blocks.ORANGE_GLAZED_TERRACOTTA.defaultBlockState()),"badlands");
        var hunter=STOAT.type.get().create(w);
        var rodent=LEMMING.type.get().create(w);
        try {
            w.setBlock(p.below(),Blocks.SNOW_BLOCK.defaultBlockState(),2);
            h.assertTrue(Wildlife.habitat(STOAT,w,p,w.getSeaLevel()) && !Wildlife.habitat(FENNEC,w,p,w.getSeaLevel()),"spawn");
            var under=w.getBlockState(p.below(2));
            try {
                w.setBlock(p.below(2),Blocks.DIRT.defaultBlockState(),2);
                w.setBlock(p.below(),Blocks.SNOW.defaultBlockState(),2);
                h.assertTrue(Wildlife.habitat(STOAT,w,p,w.getSeaLevel()),"thin cover");
            } finally {
                w.setBlock(p.below(),Blocks.SNOW_BLOCK.defaultBlockState(),2);
                w.setBlock(p.below(2),under,2);
            }
            hunter.setPos(Vec3.atBottomCenterOf(p));
            rodent.setPos(hunter.position().add(.55,0,0));
            rodent.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.SPAWN_EGG,null);
            h.assertTrue(!ForestForage.edible(hunter,rodent),"player animal");
            rodent.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.NATURAL,null);
            rodent.setCustomName(Component.literal("protected"));
            h.assertTrue(!ForestForage.edible(hunter,rodent),"named");
            rodent.setCustomName(null);
            h.assertTrue(w.addFreshEntity(rodent),"lemming");
            var goal=new ForestForage(hunter);
            h.assertTrue(goal.canUse(),"stoat");
            goal.start();
            goal.tick();
            h.assertTrue(hunter.fed() && !rodent.isAlive(),"catch");
        } finally {
            rodent.discard();
            hunter.discard();
            w.setBlock(p.below(),old,2);
        }
        System.out.println("STRATA_RANGES_OK");
        h.succeed();
    }
}
