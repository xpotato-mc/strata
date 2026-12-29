package dev.xpotato.mc.strata;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class SpawnSettingsTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void budget(GameTestHelper h) {
        var w=h.getLevel();
        var p=h.absolutePos(new BlockPos(4,33,4));
        var reg=w.registryAccess().registryOrThrow(Registries.BIOME);
        var categories=SpawnSettings.caps;
        var entities=new ArrayList<Entity>();
        for(var type:List.of(EntityType.COW,EntityType.BAT,EntityType.COD,EntityType.ZOMBIE))
            entities.add(type.create(w));
        for(var k:Wildlife.Species.values()) entities.add(k.type.get().create(w));
        for(var k:FieldAnimal.Species.values()) entities.add(k.type.get().create(w));
        for(var k:GrasslandAnimal.Species.values()) entities.add(k.type.get().create(w));
        for(var k:LargeAnimal.Species.values()) entities.add(k.type.get().create(w));
        for(var k:AlpineAnimal.Species.values()) entities.add(k.type.get().create(w));
        for(var k:RainforestAnimal.Species.values()) entities.add(k.type.get().create(w));
        for(var k:CaveBat.Species.values()) entities.add(k.type.get().create(w));
        for(var k:MarineLife.Species.values()) entities.add(k.type.get().create(w));
        for(var e:entities) e.moveTo(p,0,0);
        var chunk=w.getChunkAt(p);
        var counts=NaturalSpawner.createState(289,entities,(key,f)->f.accept(chunk),
                new LocalMobCapCalculator(w.getChunkSource().chunkMap)).getMobCategoryCounts();
        for(var c:List.of(MobCategory.CREATURE,MobCategory.AMBIENT,MobCategory.WATER_AMBIENT,MobCategory.MONSTER))
            h.assertTrue(counts.getInt(c)==1,"vanilla cap "+c+" "+counts);
        int sum=0;
        for(var c:MobCategory.values()) {
            var value=categories.get(c.getName());
            if(value==null) continue;
            sum+=counts.getInt(c);
            int saved=value.getAsInt();
            try {
                value.set(0);
                h.assertTrue(c.getMaxInstancesPerChunk()==0 && MobCategory.CREATURE.getMaxInstancesPerChunk()==10,"disabled "+c);
                value.set(13);
                h.assertTrue(c.getMaxInstancesPerChunk()==13,"raised "+c);
            } finally { value.set(saved); }
        }
        h.assertTrue(sum==SpawnSettings.species.size() && sum==entities.size()-4,"registered counts "+counts);
        for(var biome:reg) for(var c:MobCategory.values()) {
            if(categories.containsKey(c.getName())) continue;
            for(var row:biome.getMobSettings().getMobs(c).unwrap())
                h.assertTrue(!categories.containsKey(row.type.getCategory().getName()),"leaked "+row.type);
        }
        var fish=MarineLife.Species.AYU.type.get().create(w);
        var bird=FieldAnimal.Species.JAPANESE_TIT.type.get().create(w);
        h.assertTrue(fish.getMaxSpawnClusterSize()==8 && bird.getMaxSpawnClusterSize()==4,"inherited cluster limits");
        var ayu=SpawnSettings.species.get("ayu");
        int fishLimit=ayu.maxCount.getAsInt();
        try {
            ayu.maxCount.set(2);
            h.assertTrue(fish.getMaxSpawnClusterSize()==2 && bird.getMaxSpawnClusterSize()==4,"fish cluster override");
        } finally { ayu.maxCount.set(fishLimit); }
        var cat=GrasslandAnimal.CATEGORY;
        var rows=reg.getHolderOrThrow(Biomes.SAVANNA).value().getMobSettings().getMobs(cat);
        var zebra=GrasslandAnimal.Species.ZEBRA;
        var profile=SpawnSettings.species.get(zebra.id);
        int weight=profile.selection.getAsInt(),lo=profile.minCount.getAsInt(),hi=profile.maxCount.getAsInt();
        try {
            profile.selection.set(0);
            var filtered=EventHooks.getPotentialSpawns(w,cat,p,rows).unwrap();
            h.assertTrue(filtered.size()==rows.unwrap().size()-1 && filtered.stream().noneMatch(s->s.type==zebra.type.get()),"disable one");
            profile.selection.set(21);
            profile.minCount.set(5);
            profile.maxCount.set(3);
            var result=EventHooks.getPotentialSpawns(w,cat,p,rows).unwrap().stream().filter(s->s.type==zebra.type.get()).findFirst().orElseThrow();
            h.assertTrue(result.getWeight().asInt()==21 && result.minCount==3 && result.maxCount==3
                    && zebra.type.get().create(w).getMaxSpawnClusterSize()==3,"group override");
            h.assertTrue(EventHooks.getPotentialSpawns(w,cat,p,rows).unwrap().contains(result),"stable selection");
        } finally {
            profile.selection.set(weight); profile.minCount.set(lo); profile.maxCount.set(hi);
        }
        System.out.println("STRATA_SPAWNS_OK isolated="+sum+" categories="+categories.size()+" vanilla=1/1/1/1");
        h.succeed();
    }
}
