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
    public static void bankLife(GameTestHelper h) {
        var w=h.getLevel();
        var p=h.absolutePos(new BlockPos(5,34,4));
        var bird=COMMON_KINGFISHER.type.get().create(w);
        var croc=SALTWATER_CROCODILE.type.get().create(w);
        var beaver=EURASIAN_BEAVER.type.get().create(w);
        var flamingo=GREATER_FLAMINGO.type.get().create(w);
        var ayu=MarineLife.Species.AYU.type.get().create(w);
        var eel=MarineLife.Species.JAPANESE_EEL.type.get().create(w);
        for(var mob:java.util.List.of(bird,croc,beaver,flamingo,ayu,eel)) {
            mob.moveTo(p,0,0);
            mob.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.NATURAL,null);
        }
        h.assertTrue(Banks.canCatch(bird,ayu) && !Banks.canCatch(bird,eel) && Banks.canCatch(croc,eel),"fish diet");
        boolean fishing=RiverNavigation.BANK_HUNT.get();
        try {
            RiverNavigation.BANK_HUNT.set(false);
            h.assertTrue(!Banks.canCatch(bird,ayu) && !Banks.canCatch(croc,eel),"no fishing");
        } finally { RiverNavigation.BANK_HUNT.set(fishing); }
        ayu.setFromBucket(true);
        h.assertTrue(!Banks.canCatch(bird,ayu),"bucket protection");
        eel.setCustomName(net.minecraft.network.chat.Component.literal("pet"));
        h.assertTrue(!Banks.canCatch(croc,eel),"named fish");
        h.assertTrue(Banks.room(CAPYBARA,java.util.List.of(bird,croc)) && !Banks.room(SALTWATER_CROCODILE,java.util.List.of(croc))
                && !Banks.room(CAPYBARA,java.util.List.of(beaver,croc,flamingo)),"bank budget");
        h.assertTrue(EURASIAN_BEAVER.active(16000,false) && !EURASIAN_BEAVER.active(6000,false)
                && CAPYBARA.active(1000,false) && !CAPYBARA.active(6000,false),"activity");
        w.setBlock(p.east(),Blocks.OAK_LOG.defaultBlockState(),2);
        h.assertTrue(Banks.forage(beaver) && w.getBlockState(p.east()).is(Blocks.OAK_LOG),"branch");
        w.setBlock(p.east(),Blocks.AIR.defaultBlockState(),2);
        w.setBlock(p,Blocks.WATER.defaultBlockState(),2);
        w.setBlock(p.below(),Blocks.CLAY.defaultBlockState(),2);
        h.assertTrue(Banks.forage(flamingo),"shallow");
        w.setBlock(p.west(),Blocks.MUD.defaultBlockState(),2);
        h.assertTrue(Banks.site(GREATER_FLAMINGO,w,p.west().above()),"shallow bank");
        w.setBlock(p.below(),Blocks.WATER.defaultBlockState(),2);
        h.assertTrue(!Banks.forage(flamingo),"deep");
        h.assertTrue(!Banks.site(GREATER_FLAMINGO,w,p.west().above()),"deep bank");
        w.setBlock(p.west(),Blocks.AIR.defaultBlockState(),2);
        w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        w.setBlock(p.below(),Blocks.AIR.defaultBlockState(),2);
        for(var k:java.util.List.of(EURASIAN_BEAVER,CAPYBARA,SALTWATER_CROCODILE,GREATER_FLAMINGO)) {
            var names=new java.util.HashSet<String>();
            BankModel.build(k,(name,c,x,y,z,width,height,depth)->h.assertTrue(names.add(name) && c>=0 && c<8
                && width>0 && height>0 && depth>0 && y>=height/2 && y+height/2<=16*k.height,"mesh "+k+" "+name));
            h.assertTrue(names.contains("head") && names.contains("body"),"body");
        }
        h.succeed();
    }
    @GameTest(templateNamespace="strata",template="channel")
    public static void field(GameTestHelper h) {
        var w=h.getLevel();
        var biomes=w.registryAccess().registryOrThrow(Registries.BIOME);
        var p=h.absolutePos(new BlockPos(5,28,5));
        w.setBlock(p.below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
        var bed=w.getBlockState(p.below(2).east());
        int total=0;
        for(var k:FieldAnimal.Species.values()) {
            var type=k.type.get();
            var entity=type.create(w);
            boolean woods=k.habitat==FieldAnimal.Habitat.WOODS;
            h.assertTrue(entity!=null && entity.kind==k && SpawnEggItem.byId(type)==k.egg.get(),"registration "+k);
            var target=k==GREATER_FLAMINGO || k==SALTWATER_CROCODILE?Biomes.MANGROVE_SWAMP:k==CAPYBARA?Biomes.SWAMP:woods?Biomes.FOREST:k==MALLARD || k==RED_CROWNED_CRANE?Biomes.SWAMP:k==BLACK_TAILED_GULL?Biomes.BEACH:k==BROWN_DIPPER?Region.GORGE_BIOME:k==FIREFLY?Biomes.SWAMP:Biomes.RIVER;
            var choices=biomes.getHolderOrThrow(target).value().getMobSettings().getMobs(k.category()).unwrap();
            h.assertTrue(choices.stream().anyMatch(e->e.type==type),"spawn table "+k);
            h.assertTrue(biomes.getHolderOrThrow(Biomes.DESERT).value().getMobSettings().getMobs(k.category())
                    .unwrap().stream().noneMatch(e->e.type==type),"desert "+k);
            h.assertTrue(SpawnPlacements.checkSpawnRules(type,w,MobSpawnType.NATURAL,p,w.random)==woods,"dry "+k);
            w.setBlock(p.below(2).east(),Blocks.CLAY.defaultBlockState(),2);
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
        w.setBlock(p.below(2).east(),bed,2);
        h.assertTrue(total==16,"species count");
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
            w.setBlock(p.below(2).east(),Blocks.CLAY.defaultBlockState(),2);
            w.setBlock(p.below().east(),Blocks.WATER.defaultBlockState(),2);
            for(var k:FieldAnimal.Species.values()) {
                var key=k==GREATER_FLAMINGO || k==SALTWATER_CROCODILE?Biomes.MANGROVE_SWAMP:k==CAPYBARA?Biomes.SWAMP:k.habitat==FieldAnimal.Habitat.WOODS?Biomes.FOREST:k==MALLARD || k==RED_CROWNED_CRANE || k==FIREFLY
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
