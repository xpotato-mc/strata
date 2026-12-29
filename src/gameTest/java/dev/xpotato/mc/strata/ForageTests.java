package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.xpotato.mc.strata.Wildlife.Species.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class ForageTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void forage(GameTestHelper h) {
        var w=h.getLevel();
        var biomes=w.registryAccess().registryOrThrow(Registries.BIOME);
        var p=h.absolutePos(new BlockPos(4,30,4));
        var original=w.getBlockState(p);
        var ground=w.getBlockState(p.below());
        var boar=WILD_BOAR.type.get().create(w);
        var bug=RHINOCEROS_BEETLE.type.get().create(w);
        try {
            w.setBlock(p.below(),Blocks.DIRT.defaultBlockState(),2);
            w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            for(var k:new Wildlife.Species[]{WILD_BOAR,RACCOON_DOG,LARGE_JAPANESE_FIELD_MOUSE,RHINOCEROS_BEETLE,SAWTOOTH_STAG_BEETLE}) {
                var type=k.type.get();
                h.assertTrue(SpawnEggItem.byId(type)==k.egg.get(),"egg "+k);
                var list=biomes.getHolderOrThrow(Biomes.FOREST).value().getMobSettings().getMobs(k.category()).unwrap();
                h.assertTrue(list.stream().anyMatch(e->e.type==type),"forest "+k);
                h.assertTrue(biomes.getHolderOrThrow(Biomes.DESERT).value().getMobSettings().getMobs(k.category())
                        .unwrap().stream().noneMatch(e->e.type==type),"desert "+k);
                h.assertTrue(type.getCategory()==(k.beetle()?SpawnSettings.SMALL:SpawnSettings.WOODLAND),"budget "+k);
                h.assertTrue(Wildlife.habitat(k,w,p,w.getSeaLevel()),"soil "+k);
            }
            h.assertTrue(ForestForage.acorns(RED_SQUIRREL) && ForestForage.acorns(LARGE_JAPANESE_FIELD_MOUSE)
                    && !ForestForage.acorns(SAWTOOTH_STAG_BEETLE),"acorns");
            h.assertTrue(ForestForage.food(SIKA_DEER,Blocks.FERN.defaultBlockState())
                    && ForestForage.food(SAWTOOTH_STAG_BEETLE,Blocks.OAK_LOG.defaultBlockState())
                    && !ForestForage.food(WILD_BOAR,Blocks.WHEAT.defaultBlockState()),"diet");
            var litter=Strata.MAPLE.get().defaultBlockState();
            w.setBlock(p,litter,2);
            boar.setPos(Vec3.atBottomCenterOf(p).add(0,.0625,0));
            var q=p.east();
            var oldFloor=w.getBlockState(q.below());
            var oldFeet=w.getBlockState(q);
            var oldHead=w.getBlockState(q.above());
            try {
                var end=Vec3.atCenterOf(q);
                w.setBlock(q.above(),Blocks.AIR.defaultBlockState(),2);
                w.setBlock(q,Blocks.AIR.defaultBlockState(),2);
                w.setBlock(q.below(),Blocks.AIR.defaultBlockState(),2);
                h.assertTrue(!ForestForage.safeRoute(boar,end),"cliff");
                w.setBlock(q.below(),Blocks.DIRT.defaultBlockState(),2);
                h.assertTrue(ForestForage.safeRoute(boar,end),"flat");
                for(var danger:new net.minecraft.world.level.block.Block[]{Blocks.LAVA,Blocks.FIRE,Blocks.SWEET_BERRY_BUSH}) {
                    w.setBlock(q,danger.defaultBlockState(),2);
                    h.assertTrue(!ForestForage.safeRoute(boar,end),"avoid "+danger);
                }
            } finally {
                w.setBlock(q.below(),oldFloor,2);
                w.setBlock(q,oldFeet,2);
                w.setBlock(q.above(),oldHead,2);
            }
            var forage=new ForestForage(boar);
            h.assertTrue(forage.canUse(),"litter");
            forage.start();
            forage.tick();
            h.assertTrue(boar.fedTicks>0 && w.getBlockState(p).equals(litter),"preserve litter");
            var tag=new CompoundTag();
            h.assertTrue(boar.save(tag) && EntityType.create(tag,w).orElseThrow() instanceof Wildlife copy
                    && copy.fed() && copy.fedTicks==boar.fedTicks && !new ForestForage(copy).canUse(),"satiety restore");
            w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            bug.setPos(Vec3.atBottomCenterOf(p).add(.55,0,0));
            bug.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.SPAWN_EGG,null);
            h.assertTrue(bug.getSpawnType()==MobSpawnType.SPAWN_EGG && !ForestForage.edible(boar,bug),"egg protection");
            bug.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.NATURAL,null);
            bug.setCustomName(Component.literal("protected"));
            h.assertTrue(!ForestForage.edible(boar,bug),"named");
            bug.setCustomName(null);
            var squirrel=RED_SQUIRREL.type.get().create(w);
            h.assertTrue(ForestForage.edible(boar,bug) && !ForestForage.edible(squirrel,bug),"predator");
            squirrel.discard();
            var bugTag=new CompoundTag();
            h.assertTrue(bug.save(bugTag),"wild beetle save");
            var restored=(Wildlife)EntityType.create(bugTag,w).orElseThrow();
            h.assertTrue(restored.removeWhenFarAway(200) && ForestForage.edible(boar,restored),"wild identity");
            restored.discard();
            h.assertTrue(w.addFreshEntity(bug),"wild beetle");
            boar.fedTicks=0;
            var hunt=new ForestForage(boar);
            h.assertTrue(hunt.canUse(),"hunt");
            hunt.start();
            hunt.tick();
            h.assertTrue(!bug.isAlive() && boar.fedTicks>0,"capture");
            System.out.println("STRATA_FORAGE_OK");
        } finally {
            bug.discard();
            boar.discard();
            w.setBlock(p.below(),ground,2);
            w.setBlock(p,original,2);
        }
        h.succeed();
    }
}
