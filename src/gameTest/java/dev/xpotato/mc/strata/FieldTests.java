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
            var target=woods?Biomes.FOREST:k==MALLARD || k==RED_CROWNED_CRANE?Biomes.SWAMP:k==BLACK_TAILED_GULL?Biomes.BEACH:k==BROWN_DIPPER?Region.GORGE_BIOME:k==FIREFLY?Biomes.SWAMP:Biomes.RIVER;
            var choices=biomes.getHolderOrThrow(target).value().getMobSettings().getMobs(k.category()).unwrap();
            h.assertTrue(choices.stream().anyMatch(e->e.type==type),"spawn table "+k);
            h.assertTrue(biomes.getHolderOrThrow(Biomes.DESERT).value().getMobSettings().getMobs(k.category())
                    .unwrap().stream().noneMatch(e->e.type==type),"desert "+k);
            h.assertTrue(SpawnPlacements.checkSpawnRules(type,w,MobSpawnType.NATURAL,p,w.random)==woods,"dry "+k);
            w.setBlock(p.below().east(),Blocks.WATER.defaultBlockState(),2);
            h.assertTrue(SpawnPlacements.checkSpawnRules(type,w,MobSpawnType.NATURAL,p,w.random),"bank "+k);
            w.setBlock(p.below().east(),Blocks.AIR.defaultBlockState(),2);
            entity.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,0,0);
            h.assertTrue(entity.loaded(Vec3.atCenterOf(p)) && !entity.loaded(Vec3.atCenterOf(p.east(2000))),"loaded bounds "+k);
            h.assertTrue(entity.removeWhenFarAway(256*256)==k.insect(),"despawn policy "+k);
            var tag=new CompoundTag();
            h.assertTrue(entity.save(tag) && EntityType.create(tag,w).orElseThrow() instanceof FieldAnimal other && other.kind==k,"save "+k);
            tag.putBoolean("StrataFlying",true);
            tag.putBoolean("NoGravity",true);
            var air=(FieldAnimal)EntityType.create(tag,w).orElseThrow();
            h.assertTrue(air.flying()==k.flies() && air.isNoGravity(),"flight restore "+k);
            CompoundTag again=new CompoundTag();
            h.assertTrue(air.save(again) && again.getBoolean("StrataFlying")==k.flies(),"flight write "+k);
            total++;
        }
        h.assertTrue(URAL_OWL.active(16000,false) && !URAL_OWL.active(2000,false) && JAPANESE_TIT.active(1000,false),"night");
        h.assertTrue(!FIREFLY.active(15000,true) && FIREFLY.active(13000,false) && !FIREFLY.active(18000,false)
                && !DRAGONFLY.active(1000,true) && DRAGONFLY.active(1000,false),"insects");
        w.setBlock(p.below(),Blocks.OAK_LEAVES.defaultBlockState(),2);
        h.assertTrue(FieldAnimal.habitat(GREAT_SPOTTED_WOODPECKER,w,p),"perch");
        w.setBlock(p.below(),Blocks.AIR.defaultBlockState(),2);
        generation(h);
        h.assertTrue(total==12,"species count");
        com.mojang.logging.LogUtils.getLogger().info("STRATA_FIELD_OK species={}",total);
        h.succeed();
    }

    // Field animals now use live category selection. Exercise the NeoForge list and placement hooks.
    private static void generation(GameTestHelper h) {
        var w=h.getLevel();
        var biomes=w.registryAccess().registryOrThrow(Registries.BIOME);
        var p=h.absolutePos(new BlockPos(5,28,5));
        var soil=w.getBlockState(p.below());
        var bank=w.getBlockState(p.below().east());
        int matched=0;
        try {
            w.setBlock(p.below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
            w.setBlock(p.below().east(),Blocks.WATER.defaultBlockState(),2);
            for(var k:FieldAnimal.Species.values()) {
                var key=k.habitat==FieldAnimal.Habitat.WOODS?Biomes.FOREST:k==MALLARD || k==RED_CROWNED_CRANE || k==FIREFLY
                        ?Biomes.SWAMP:k==BLACK_TAILED_GULL?Biomes.BEACH:k==BROWN_DIPPER?Region.GORGE_BIOME:Biomes.RIVER;
                var mobs=biomes.getHolderOrThrow(key).value().getMobSettings();
                var type=k.type.get();
                for(var c:new MobCategory[]{MobCategory.CREATURE,MobCategory.AMBIENT})
                    h.assertTrue(mobs.getMobs(c).unwrap().stream().noneMatch(s->s.type==type),"vanilla pool "+k);
                var list=net.neoforged.neoforge.event.EventHooks.getPotentialSpawns(w,k.category(),p,mobs.getMobs(k.category()));
                var random=net.minecraft.util.RandomSource.create(1234);
                boolean drawn=false;
                for(int i=0;i<512 && !drawn;i++) drawn=list.getRandom(random).orElseThrow().type==type;
                h.assertTrue(drawn && SpawnPlacements.checkSpawnRules(type,w,MobSpawnType.NATURAL,p,random),"placement "+k);
                matched++;
            }
        } finally {
            w.setBlock(p.below(),soil,2);
            w.setBlock(p.below().east(),bank,2);
        }
        com.mojang.logging.LogUtils.getLogger().info("FIELD_PLACEMENT_OK matched={}",matched);
    }
}
