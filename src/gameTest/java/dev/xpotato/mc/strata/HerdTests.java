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

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import static dev.xpotato.mc.strata.GrasslandAnimal.Species.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class HerdTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void separateCaps(GameTestHelper h) {
        var w=h.getLevel();
        var reg=w.registryAccess().registryOrThrow(Registries.BIOME);
        var p=h.absolutePos(new BlockPos(5,36,5));
        var cat=GrasslandAnimal.CATEGORY;
        h.assertTrue(cat.getMaxInstancesPerChunk()==6 && cat.isPersistent() && cat.isFriendly(),"herd budget");
        for(var k:GrasslandAnimal.Species.values()) {
            var type=k.type.get();
            h.assertTrue(type.getCategory()==cat && SpawnEggItem.byId(type)==k.egg.get(),"category "+k);
            for(var biome:List.of(Biomes.PLAINS,Biomes.SUNFLOWER_PLAINS,Biomes.MEADOW,Biomes.SAVANNA,
                    Biomes.SAVANNA_PLATEAU,Biomes.WINDSWEPT_SAVANNA,Biomes.FOREST)) {
                var settings=reg.getHolderOrThrow(biome).value().getMobSettings();
                boolean plains=biome==Biomes.PLAINS || biome==Biomes.SUNFLOWER_PLAINS || biome==Biomes.MEADOW;
                boolean present=biome!=Biomes.FOREST && plains==(k==BISON || k==EUROPEAN_HARE || k==RED_FOX);
                for(var c:MobCategory.values()) {
                    var rows=settings.getMobs(c).unwrap().stream().filter(e->e.type==type).toList();
                    h.assertTrue(rows.size()==(present && c==cat?1:0),"table "+k+" "+biome+" "+c);
                    if(!rows.isEmpty()) h.assertTrue(rows.get(0).maxCount==SpawnSettings.max(k.id),"cluster "+k);
                }
            }
        }
        List<Entity> entities=new ArrayList<>(List.of(EntityType.COW.create(w),EntityType.SHEEP.create(w),EntityType.ZOMBIE.create(w)));
        for(var a:entities) a.moveTo(p,0,0);
        var chunk=w.getChunkAt(p);
        var before=NaturalSpawner.createState(289,entities,(key,f)->f.accept(chunk),
                new LocalMobCapCalculator(w.getChunkSource().chunkMap)).getMobCategoryCounts();
        var herd=new ArrayList<GrasslandAnimal>();
        for(var k:List.of(ZEBRA,ZEBRA,ZEBRA,ZEBRA,LION,SPOTTED_HYENA)) {
            h.assertTrue(GrasslandAnimal.room(k,herd),"room "+k);
            var a=k.type.get().create(w);
            a.moveTo(p,0,0);
            a.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.NATURAL,null);
            herd.add(a);
            entities.add(a);
        }
        var after=NaturalSpawner.createState(289,entities,(key,f)->f.accept(chunk),
                new LocalMobCapCalculator(w.getChunkSource().chunkMap)).getMobCategoryCounts();
        for(var c:MobCategory.values()) if(c!=cat) h.assertTrue(before.getInt(c)==after.getInt(c),"cap changed "+c);
        h.assertTrue(before.getInt(MobCategory.CREATURE)==2 && before.getInt(MobCategory.MONSTER)==1
                && before.getInt(cat)==0 && after.getInt(cat)==6,"counts");
        h.assertTrue(!GrasslandAnimal.room(GIRAFFE,herd) && !GrasslandAnimal.room(ZEBRA,herd.subList(0,4))
                && !GrasslandAnimal.room(CHEETAH,herd.subList(4,6)),"density");
        var follower=herd.get(3);
        h.assertTrue(follower.elect(herd)==herd.get(0),"leader");
        herd.get(0).setCustomName(Component.literal("protected"));
        herd.get(1).discard();
        h.assertTrue(!herd.get(0).wild() && follower.elect(herd)==herd.get(2),"succession");
        h.assertTrue(LION.hunts(ZEBRA) && !CHEETAH.hunts(ZEBRA) && !LION.hunts(AFRICAN_ELEPHANT),"diet");
        var lion=herd.get(4);
        lion.moveTo(p.east(19),0,0);
        follower.moveTo(p.east(14),0,0);
        lion.warnPrey(herd);
        h.assertTrue(follower.elect(herd)==herd.get(2) && follower.alerted() && !herd.get(2).alerted(),"rear guard alert");
        follower.moveTo(p,0,0);
        for(var a:herd.subList(2,4)) a.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.SPAWN_EGG,null);
        h.assertTrue(!follower.wild() && !follower.alerted() && follower.elect(herd.subList(2,4))==herd.get(2) && follower.elect(herd)==herd.get(0),"protected group");
        var old=w.getBlockState(p.above());
        try {
            w.setBlock(p.above(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
            h.assertTrue(p.above(2).equals(follower.landing(p)),"uphill");
            h.assertTrue(p.above(2).equals(follower.landing(p.above(5))),"downhill");
        } finally { w.setBlock(p.above(),old,2); }
        System.out.println("STRATA_HERD_OK creature=2->2 monster=1->1 grassland=0->6");
        h.succeed();
    }
}
