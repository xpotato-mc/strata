package dev.xpotato.mc.strata;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

public final class SpawnSettings {
    static final MobCategory WOODLAND=MobCategory.valueOf("STRATA_WOODLAND");
    static final MobCategory ALPINE=MobCategory.valueOf("STRATA_ALPINE");
    static final MobCategory REGIONAL=MobCategory.valueOf("STRATA_REGIONAL");
    static final MobCategory SMALL=MobCategory.valueOf("STRATA_SMALL");
    static final MobCategory AQUATIC=MobCategory.valueOf("STRATA_AQUATIC");
    static final Map<String,ModConfigSpec.IntValue> caps=new HashMap<>();
    static final Map<String,java.util.Set<String>> trailSpecies=new HashMap<>();
    static final Map<String,Profile> species=new HashMap<>();
    static ModConfigSpec.IntValue local,predators,radius,vertical;
    static ModConfigSpec.IntValue bankLimit,bankRadius,bankVertical,crocLimit;
    static ModConfigSpec.IntValue largeLimit,largeRadius,largeVertical,largePredators;
    static ModConfigSpec.BooleanValue defence;
    static ModConfigSpec.IntValue warningTicks,guardRadius,guardDamage,guardCooldown;
    static ModConfigSpec.BooleanValue vigilance,restCycles,grazing;
    static ModConfigSpec.IntValue firstMeal,huntHealth,pursuitTicks,pursuitRange,huntRoute,retryTicks,mealTicks,digestTicks;
    static ModConfigSpec.IntValue youngPercent,youngDuration,protectRadius;
    static ModConfigSpec.IntValue watchRadius,flightRadius,scanTicks,repathTicks;
    private static ModConfigSpec spec;

    private SpawnSettings() {}

    public static int configuredCap(String name) {
        if(spec==null || !spec.isLoaded()) return -1;
        var value=caps.get(name);
        return value==null?-1:value.getAsInt();
    }

    private static JsonObject source(String path) {
        try(var in=new InputStreamReader(Objects.requireNonNull(SpawnSettings.class.getResourceAsStream(path),path),
                StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        } catch(IOException ex) { throw new IllegalStateException(path,ex); }
    }

    static void register(ModContainer mod) {
        var b=new ModConfigSpec.Builder();
        b.comment("Natural spawn budget per 289 eligible chunks. Zero disables a category.").push("caps");
        for(var c:new MobCategory[]{GrasslandAnimal.CATEGORY,WOODLAND,ALPINE,REGIONAL,SMALL,AQUATIC})
            caps.put(c.getName(),b.defineInRange(c.getName().substring("strata:".length()),c.getMaxInstancesPerChunk(),0,64));
        b.pop().comment("Additional local limits for grassland herds. Distances are in blocks.").push("herds");
        local=b.defineInRange("localLimit",GrasslandAnimal.CATEGORY.getMaxInstancesPerChunk(),0,64);
        predators=b.defineInRange("predatorLimit",2,0,64);
        radius=b.defineInRange("horizontalRadius",48,1,96);
        vertical=b.defineInRange("verticalRadius",16,1,64);
        b.pop().comment("Nearby limits for woodland and cold-region animals, counted separately per region.").push("largeAnimals");
        largeLimit=b.defineInRange("localLimit",2,0,64);
        largePredators=b.defineInRange("predatorLimit",1,0,64);
        largeRadius=b.defineInRange("horizontalRadius",48,1,96);
        largeVertical=b.defineInRange("verticalRadius",16,1,64);
        b.pop().comment("Shared by beaver, capybara, flamingo and crocodile.").push("banks");
        bankLimit=b.defineInRange("localLimit",3,0,64);
        crocLimit=b.defineInRange("crocodileLimit",1,0,64);
        bankRadius=b.defineInRange("horizontalRadius",32,1,96);
        bankVertical=b.defineInRange("verticalRadius",12,1,64);
        b.pop().comment("Wild grassland and large woodland/alpine mammals. Distances in blocks, intervals in ticks.").push("behaviour");
        vigilance=b.define("playerAwareness",true);
        defence=b.define("defensiveEncounters",true);
        warningTicks=b.defineInRange("warningTicks",30,10,200);
        guardRadius=b.defineInRange("warningRadius",4,2,8);
        guardDamage=b.comment("Zero allows warnings only.").defineInRange("defensiveDamage",4,0,12);
        guardCooldown=b.defineInRange("defenceCooldownTicks",120,20,1200);
        restCycles=b.define("restCycles",true);
        grazing=b.define("grasslandGrazing",true);
        watchRadius=b.defineInRange("watchRadius",12,1,24);
        flightRadius=b.comment("Clamped to watchRadius.").defineInRange("flightRadius",6,1,24);
        scanTicks=b.defineInRange("playerScanTicks",10,5,40);
        repathTicks=b.defineInRange("escapeRepathTicks",30,20,100);
        b.pop().comment("Wild mammal hunts. Durations in loaded ticks, distances in blocks.").push("predation");
        firstMeal=b.comment("First hunger occurs between this delay and twice the delay.").defineInRange("initialHungerTicks",600,0,48000);
        huntHealth=b.defineInRange("minimumHealthPercent",60,0,100);
        pursuitTicks=b.defineInRange("maxPursuitTicks",240,20,1200);
        pursuitRange=b.defineInRange("maxPursuitRadius",24,4,32);
        huntRoute=b.defineInRange("repathTicks",30,10,80);
        retryTicks=b.defineInRange("failedHuntRestTicks",600,40,24000);
        mealTicks=b.defineInRange("satietyTicks",4800,200,96000);
        digestTicks=b.defineInRange("postMealRestTicks",200,0,2400);
        youngPercent=b.defineInRange("juvenileFollowerPercent",20,0,100);
        youngDuration=b.defineInRange("juvenileTicks",24000,200,96000);
        protectRadius=b.defineInRange("adultProtectionRadius",5,0,10);
        b.pop().comment("Weight -1 and group sizes 0 inherit the spawn table. Weight 0 disables natural spawning.",
                "If minCount exceeds maxCount, maxCount takes precedence.").push("species");
        var waters=source("/strata-waters.json");
        for(var k:GrasslandAnimal.Species.values()) define(b,k.id,null);
        for(var k:LargeAnimal.Species.values()) define(b,k.id,null);
        for(var k:AlpineAnimal.Species.values()) define(b,k.id,null);
        for(var k:RainforestAnimal.Species.values()) define(b,k.id,null);
        for(var k:CaveBat.Species.values()) define(b,k.id,null);
        for(var k:Wildlife.Species.values()) define(b,k.id,null);
        for(var k:FieldAnimal.Species.values()) define(b,k.id,null);
        for(var k:MarineLife.Species.values()) define(b,k.id,waters.getAsJsonObject(k.id));
        b.pop();
        spec=b.build();
        mod.registerConfig(ModConfig.Type.SERVER,spec,"strata-spawns.toml");
        NeoForge.EVENT_BUS.addListener(SpawnSettings::spawns);
    }

    private static void define(ModConfigSpec.Builder b,String id,JsonObject entry) {
        if(entry==null) {
            var data=source("/data/strata/neoforge/biome_modifier/"+id+".json");
            if(java.util.Set.of("zebra","bison","moose","european_bison","musk_ox","chamois","thomsons_gazelle").contains(id)
                    && data.get("biomes") instanceof com.google.gson.JsonArray biomes) {
                for(var biome:biomes) if(biome.isJsonPrimitive())
                    trailSpecies.computeIfAbsent(biome.getAsString(),ignored->new java.util.HashSet<>()).add(id);
            }
            entry=data.getAsJsonArray("spawners").get(0).getAsJsonObject();
        }
        var profile=new Profile(b,id,entry);
        if(species.put(id,profile)!=null) throw new IllegalStateException("Duplicate spawn profile "+id);
    }
    static SpawnerData base(String id,EntityType<?> type) {
        var p=species.get(id);
        return new SpawnerData(type,p.weight,p.min,p.max);
    }
    static boolean allowsBurrowCrab() {
        var p=species.get("fiddler_crab");
        return configuredCap(REGIONAL.getName())!=0 && (p==null || !spec.isLoaded() || p.selection.getAsInt()!=0);
    }
    static int max(String id) {
        return cluster(id,species.get(id).max);
    }
    // An engine cluster may include multiple rolls. Preserve the original cluster
    // limit unless the operator explicitly sets a per-species maximum.
    static int cluster(String id,int fallback) {
        int count=spec.isLoaded()?species.get(id).maxCount.getAsInt():0;
        return count>0?count:fallback;
    }

    static final class Profile {
        final int weight,min,max;
        final ModConfigSpec.IntValue selection,minCount,maxCount;
        private SpawnerData cached;
        Profile(ModConfigSpec.Builder b,String id,JsonObject source) {
            weight=source.get("weight").getAsInt();
            min=source.get("minCount").getAsInt();
            max=source.get("maxCount").getAsInt();
            b.comment("Built-in weight "+weight+", group "+min+".."+max).push(id);
            selection=b.defineInRange("weight",-1,-1,10000);
            minCount=b.defineInRange("minCount",0,0,32);
            maxCount=b.defineInRange("maxCount",0,0,32);
            b.pop();
        }
        SpawnerData apply(SpawnerData row) {
            int w=selection.getAsInt(),lo=minCount.getAsInt(),hi=maxCount.getAsInt();
            if(w==0) return null;
            if(w<0) w=row.getWeight().asInt();
            if(hi==0) hi=row.maxCount;
            lo=Math.min(lo==0?row.minCount:lo,hi);
            if(w==row.getWeight().asInt() && lo==row.minCount && hi==row.maxCount) return row;
            // NaturalSpawner checks membership again at the actual spawn position by identity.
            if(cached==null || cached.type!=row.type || cached.getWeight().asInt()!=w || cached.minCount!=lo || cached.maxCount!=hi)
                cached=new SpawnerData(row.type,w,lo,hi);
            return cached;
        }
    }

    static void spawns(LevelEvent.PotentialSpawns event) {
        var category=event.getMobCategory();
        if(!caps.containsKey(category.getName()) || !(event.getLevel() instanceof ServerLevel world)
                || !world.getServer().isSameThread() || !spec.isLoaded()) return;
        if(category==AQUATIC) Waters.spawns(event);
        var rows=event.getSpawnerDataList();
        // Iterate backwards so removals and replacements are safe even for an already mutable event.
        for(int i=rows.size()-1;i>=0;i--) {
            var row=rows.get(i);
            var id=BuiltInRegistries.ENTITY_TYPE.getKey(row.type);
            if(!id.getNamespace().equals("strata")) continue;
            var p=species.get(id.getPath());
            if(p==null) continue;
            var next=p.apply(row);
            if(next!=row) {
                event.removeSpawnerData(row);
                if(next!=null) event.addSpawnerData(next);
            }
        }
    }
}
