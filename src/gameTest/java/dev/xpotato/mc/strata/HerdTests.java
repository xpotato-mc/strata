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
    public static void boundedHunts(GameTestHelper h) {
        var w=h.getLevel();
        var p=h.absolutePos(new BlockPos(5,80,5));
        var lion=LION.type.get().create(w);
        var zebra=ZEBRA.type.get().create(w);
        var calf=THOMSONS_GAZELLE.type.get().create(w);
        var adult=THOMSONS_GAZELLE.type.get().create(w);
        for(var a:List.of(lion,zebra,calf,adult)) {
            a.moveTo(p.east(),0,0);
            a.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.NATURAL,null);
            a.setOnGround(true);
        }
        lion.moveTo(p,0,0);
        var start=new net.minecraft.nbt.CompoundTag();
        h.assertTrue(!lion.beginHunt(zebra),"no spawn kill");
        lion.addAdditionalSaveData(start);
        int hunger=start.getInt("StrataMealDelay");
        h.assertTrue(hunger>=600 && hunger<=1200,"staggered hunger");
        lion.tickCount=hunger;
        lion.setHealth(9);
        h.assertTrue(!lion.beginHunt(zebra),"injured hunter");
        lion.setHealth(lion.getMaxHealth());
        h.assertTrue(lion.preyCost(calf)<lion.preyCost(zebra),"size and injury risk");
        calf.setYoungTicks(300);
        adult.moveTo(p.east(3),0,0);
        h.assertTrue(w.addFreshEntity(adult),"adult added");
        try {
            h.assertTrue(calf.sheltered() && !lion.beginHunt(calf),"adult protects calf");
            var age=new net.minecraft.nbt.CompoundTag();
            calf.addAdditionalSaveData(age);
            var loaded=THOMSONS_GAZELLE.type.get().create(w);
            loaded.readAdditionalSaveData(age);
            h.assertTrue(loaded.isBaby() && loaded.getBbWidth()<adult.getBbWidth(),"age and size survive reload");
        } finally { adult.discard(); }
        h.assertTrue(!calf.sheltered(),"no ghost guardian");
        float hp=zebra.getHealth();
        h.assertTrue(lion.beginHunt(zebra) && zebra.getHealth()==hp-4 && lion.pursuing(),"first strike");
        var saved=new net.minecraft.nbt.CompoundTag();
        lion.addAdditionalSaveData(saved);
        h.assertTrue(saved.getInt("StrataMealDelay")==600,"reload cannot reset chase");
        lion.tickCount+=240;
        lion.customServerAiStep();
        h.assertTrue(!lion.pursuing() && !lion.hungry() && zebra.getHealth()==hp-4,"timeout before hit");
        lion.tickCount+=600;
        h.assertTrue(lion.beginHunt(zebra),"retry");
        zebra.moveTo(p.east(25),0,0);
        lion.tickCount++;
        lion.customServerAiStep();
        h.assertTrue(!lion.pursuing() && lion.getNavigation().isDone(),"distance abort");
        lion.tickCount+=600;
        calf.setHealth(1);
        h.assertTrue(lion.beginHunt(calf) && !calf.isAlive() && !lion.pursuing(),"successful hunt");
        lion.tickCount++;
        lion.customServerAiStep();
        h.assertTrue(lion.activity()==LandAnimal.Activity.REST && !lion.hungry(),"digest");
        lion.addAdditionalSaveData(saved);
        var reloaded=LION.type.get().create(w);
        reloaded.readAdditionalSaveData(saved);
        reloaded.tickCount=4798;
        h.assertTrue(!reloaded.hungry(),"satiety saved");
        reloaded.tickCount++;
        h.assertTrue(reloaded.hungry(),"satiety expires");
        h.succeed();
    }
    @GameTest(templateNamespace="strata",template="channel")
    public static void standGround(GameTestHelper h) {
        var w=h.getLevel();
        var bear=LargeAnimal.Species.BROWN_BEAR.type.get().create(w);
        h.assertTrue(bear.holdsGround() && BISON.type.get().create(w).holdsGround()
                && !ZEBRA.type.get().create(w).holdsGround() && !LION.type.get().create(w).holdsGround(),"species");
        var g=new LandAnimal.Guard();
        h.assertTrue(g.step(0,1,3,30,120,false)==LandAnimal.Activity.WARN,"first warning");
        h.assertTrue(g.step(29,1,1.5,30,120,true)==LandAnimal.Activity.WARN,"grace period");
        h.assertTrue(g.step(30,1,1.8,30,120,true)==LandAnimal.Activity.WATCH,"withdrawal");
        h.assertTrue(g.step(31,1,1,30,120,true)==LandAnimal.Activity.WATCH,"no instant re-attack");
        g.clear();
        h.assertTrue(g.step(32,1,1,30,120,true)==LandAnimal.Activity.WARN,"lost sight resets");
        h.assertTrue(g.step(62,2,1,30,120,true)==LandAnimal.Activity.WARN,"new visitor");
        h.assertTrue(g.step(92,2,1,30,120,true)==LandAnimal.Activity.STRIKE,"single hit");
        h.assertTrue(g.step(93,2,1,30,120,true)==LandAnimal.Activity.WATCH,"stop");
        g.clear();
        g.step(94,3,1,30,120,true);
        h.assertTrue(g.step(124,3,1,30,120,true)==LandAnimal.Activity.WATCH,"cooldown");
        h.assertTrue(g.step(220,3,1,30,120,true)!=LandAnimal.Activity.STRIKE,"no delayed hit");
        g.clear();
        g.step(221,4,1.4,30,120,true);
        h.assertTrue(g.step(251,4,1.45,30,120,true)==LandAnimal.Activity.WARN,"slight retreat");
        h.assertTrue(g.step(281,4,1.4,30,120,true)==LandAnimal.Activity.WATCH,"warning expires");
        h.succeed();
    }
    @GameTest(templateNamespace="strata",template="channel")
    public static void dailyRhythm(GameTestHelper h) {
        var w=h.getLevel();
        var p=h.absolutePos(new BlockPos(5,32,5));
        var zebra=ZEBRA.type.get().create(w);
        var lion=LION.type.get().create(w);
        var bear=LargeAnimal.Species.BROWN_BEAR.type.get().create(w);
        for(var a:List.of(zebra,lion,bear)) {
            a.moveTo(p,0,0);
            a.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.NATURAL,null);
            a.setOnGround(true);
        }
        h.assertTrue(LandAnimal.reaction(144,false,false,false)==LandAnimal.Activity.WATCH
                && LandAnimal.reaction(36,false,false,false)==LandAnimal.Activity.FLEE
                && LandAnimal.reaction(36,true,false,false)==LandAnimal.Activity.ACTIVE
                && LandAnimal.reaction(49,false,true,false)==LandAnimal.Activity.FLEE
                && LandAnimal.reaction(36,false,false,true)==LandAnimal.Activity.WATCH,"distance and approach");
        h.assertTrue(LandAnimal.sleepWindow(13500,zebra.nocturnal()) && !LandAnimal.sleepWindow(22500,false)
                && LandAnimal.sleepWindow(30000,lion.nocturnal()) && !LandAnimal.sleepWindow(13000,true),"daily windows");
        h.assertTrue(!GrasslandAnimal.browse(LION,Blocks.GRASS_BLOCK.defaultBlockState())
                && GrasslandAnimal.browse(GIRAFFE,Blocks.OAK_LEAVES.defaultBlockState())
                && !GrasslandAnimal.browse(GIRAFFE,Blocks.GRASS_BLOCK.defaultBlockState()),"diet");
        var at=p.east().below();
        var old=w.getBlockState(at);
        try {
            w.setBlock(at,Blocks.GRASS_BLOCK.defaultBlockState(),2);
            zebra.tickCount=80-Math.floorMod(zebra.getId(),40);
            var above=at.above();
            var prior=w.getBlockState(above);
            try {
                for(var plant:List.of(Blocks.SHORT_GRASS,Blocks.FERN,Blocks.POPPY,Blocks.SNOW)) {
                    w.setBlock(above,plant.defaultBlockState(),2);
                    h.assertTrue(zebra.clearFooting(above),"escape through "+plant);
                }
                w.setBlock(above,Blocks.GRASS_BLOCK.defaultBlockState(),2);
                h.assertTrue(!zebra.clearFooting(above) && !zebra.graze(),"solid bank");
                w.setBlock(above,Blocks.WATER.defaultBlockState(),2);
                h.assertTrue(!zebra.clearFooting(above),"water");
            } finally { w.setBlock(above,prior,2); }
            h.assertTrue(zebra.graze() && w.getBlockState(at).is(Blocks.GRASS_BLOCK),"non-destructive grazing");
            zebra.posture(LandAnimal.Activity.FEED);
            lion.warnPrey(List.of(zebra));
            zebra.customServerAiStep();
            h.assertTrue(zebra.activity()==LandAnimal.Activity.FLEE,"alarm interrupts grazing");
            zebra.setCustomName(Component.literal("safe"));
            zebra.customServerAiStep();
            h.assertTrue(zebra.activity()==LandAnimal.Activity.ACTIVE && !zebra.alerted(),"release on protection");
        } finally { w.setBlock(at,old,2); }
        bear.posture(LandAnimal.Activity.SLEEP);
        bear.hurtTime=5;
        h.assertTrue(!bear.routine(true,true,false,null) && bear.activity()==LandAnimal.Activity.ACTIVE,"damage wakes");
        h.succeed();
    }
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
