package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.xpotato.mc.strata.FieldAnimal.Species.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class FieldTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void field(GameTestHelper h) {
        var w=h.getLevel();
        var biomes=w.registryAccess().registryOrThrow(Registries.BIOME);
        var p=h.absolutePos(new BlockPos(5,28,5));
        w.setBlock(p.below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
        int total=0;
        for(var k:FieldAnimal.Species.values()) {
            var type=k.type.get();
            var entity=type.create(w);
            boolean woods=k.habitat==FieldAnimal.Habitat.WOODS;
            h.assertTrue(entity!=null && entity.kind==k && SpawnEggItem.byId(type)==k.egg.get(),"registration "+k);
            var target=woods?Biomes.FOREST:k==FIREFLY?Biomes.SWAMP:Biomes.RIVER;
            var choices=biomes.getHolderOrThrow(target).value().getMobSettings().getMobs(MobCategory.CREATURE).unwrap();
            h.assertTrue(choices.stream().anyMatch(e->e.type==type),"spawn table "+k);
            h.assertTrue(biomes.getHolderOrThrow(Biomes.DESERT).value().getMobSettings().getMobs(MobCategory.CREATURE)
                    .unwrap().stream().noneMatch(e->e.type==type),"desert "+k);
            h.assertTrue(SpawnPlacements.checkSpawnRules(type,w,MobSpawnType.NATURAL,p,w.random)==woods,"dry "+k);
            w.setBlock(p.below().east(),Blocks.WATER.defaultBlockState(),2);
            h.assertTrue(SpawnPlacements.checkSpawnRules(type,w,MobSpawnType.NATURAL,p,w.random),"bank "+k);
            w.setBlock(p.below().east(),Blocks.AIR.defaultBlockState(),2);
            entity.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,0,0);
            h.assertTrue(entity.loaded(Vec3.atCenterOf(p)) && !entity.loaded(Vec3.atCenterOf(p.east(2000))),"loaded bounds "+k);
            var tag=new CompoundTag();
            h.assertTrue(entity.save(tag) && EntityType.create(tag,w).orElseThrow() instanceof FieldAnimal other && other.kind==k,"save "+k);
            total++;
        }
        h.assertTrue(URAL_OWL.active(16000,false) && !URAL_OWL.active(2000,false) && JAPANESE_TIT.active(1000,false),"night");
        h.assertTrue(!FIREFLY.active(15000,true) && FIREFLY.active(13000,false) && !FIREFLY.active(18000,false)
                && !DRAGONFLY.active(1000,true) && DRAGONFLY.active(1000,false),"insects");
        w.setBlock(p.below(),Blocks.OAK_LEAVES.defaultBlockState(),2);
        h.assertTrue(FieldAnimal.habitat(GREAT_SPOTTED_WOODPECKER,w,p),"perch");
        w.setBlock(p.below(),Blocks.AIR.defaultBlockState(),2);
        h.assertTrue(total==8,"species count");
        com.mojang.logging.LogUtils.getLogger().info("STRATA_FIELD_OK species={}",total);
        h.succeed();
    }
}
