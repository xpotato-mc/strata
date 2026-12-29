package dev.xpotato.mc.strata;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.xpotato.mc.strata.LargeAnimal.Species.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class LargeAnimalTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void coldFauna(GameTestHelper h) {
        var w=h.getLevel();
        var reg=w.registryAccess().registryOrThrow(Registries.BIOME);
        var p=h.absolutePos(new BlockPos(5,49,4));
        for(var k:List.of(MUSK_OX,ARCTIC_FOX,CHAMOIS,SNOW_LEOPARD)) {
            var biome=switch(k) {
                case MUSK_OX,ARCTIC_FOX -> Biomes.SNOWY_PLAINS;
                case CHAMOIS -> Biomes.MEADOW;
                default -> Biomes.JAGGED_PEAKS;
            };
            h.assertTrue(reg.getHolderOrThrow(biome).value().getMobSettings().getMobs(SpawnSettings.ALPINE)
                    .unwrap().stream().anyMatch(row->row.type==k.type.get()),"alpine "+k);
            h.assertTrue(!LargeAnimal.substrate(k,Blocks.POWDER_SNOW.defaultBlockState())
                    && LargeAnimal.substrate(k,Blocks.SNOW_BLOCK.defaultBlockState()),"snow "+k);
        }
        var fox=ARCTIC_FOX.type.get().create(w);
        var cat=SNOW_LEOPARD.type.get().create(w);
        var goat=AlpineAnimal.Species.ALPINE_IBEX.type.get().create(w);
        var pika=AlpineAnimal.Species.PIKA.type.get().create(w);
        h.assertTrue(!LargeAnimal.room(SNOW_LEOPARD,List.of(fox)) && LargeAnimal.room(CHAMOIS,List.of(fox))
                && !LargeAnimal.room(MUSK_OX,List.of(fox,cat)) && LargeAnimal.room(MOOSE,List.of(fox,cat)),"limits");
        for(var mob:List.of(fox,cat,goat,pika)) {
            mob.moveTo(p,0,0);
            mob.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.NATURAL,null);
        }
        boolean hunt=RiverNavigation.COLD_HUNT.get();
        boolean forage=RiverNavigation.COLD_FOOD.get();
        boolean regional=RiverNavigation.REGIONAL_HUNT.get();
        try {
            RiverNavigation.COLD_HUNT.set(true);
            RiverNavigation.COLD_FOOD.set(true);
            RiverNavigation.REGIONAL_HUNT.set(true);
            h.assertTrue(cat.canHunt(goat) && fox.canHunt(pika) && !fox.canHunt(goat) && !cat.canHunt(pika),"cold diet");
            goat.setCustomName(Component.literal("safe"));
            h.assertTrue(!cat.canHunt(goat),"protected ibex");
            RiverNavigation.COLD_HUNT.set(false);
            h.assertTrue(!fox.canHunt(pika),"switch");
        } finally {
            RiverNavigation.COLD_HUNT.set(hunt);
            RiverNavigation.COLD_FOOD.set(forage);
            RiverNavigation.REGIONAL_HUNT.set(regional);
        }
        h.succeed();
    }

    @GameTest(templateNamespace="strata",template="channel")
    public static void woodland(GameTestHelper h) {
        var w=h.getLevel();
        var reg=w.registryAccess().registryOrThrow(Registries.BIOME);
        var p=h.absolutePos(new BlockPos(5,49,4));
        for(var k:LargeAnimal.Species.values()) {
            var type=k.type.get();
            h.assertTrue(type.getCategory()==k.category() && SpawnEggItem.byId(type)==k.egg.get(),"registration "+k);
            var animal=type.create(w);
            boolean climber=k==CHAMOIS || k==SNOW_LEOPARD;
            h.assertTrue((int)animal.maxUpStep()==(climber?2:0),"step height "+k);
            var body=new LargeModel(k);
            h.assertTrue(body.legs.size()==4 && !body.head.isEmpty() && !body.body.isEmpty(),"model "+k);
            for(var group:List.of(body.body,body.head,body.legs)) for(var box:group)
                h.assertTrue(box.w()>0 && box.h()>0 && box.d()>0 && box.y()>=box.h()/2
                        && box.y()+box.h()/2<=k.height*16+.01f && box.color()>=0 && box.color()<5,"geometry "+box);
            for(var b:List.of(Biomes.FOREST,Biomes.TAIGA,Biomes.PLAINS,Region.MONTANE,Region.WOODS,Biomes.JUNGLE)) {
                boolean expected=k.cold()?b==Region.MONTANE && (k==CHAMOIS || k==SNOW_LEOPARD):b==Biomes.FOREST || b==Region.WOODS?k==EUROPEAN_BISON || k==LEOPARD:
                        b==Biomes.TAIGA || b==Region.MONTANE?k==BROWN_BEAR || k==MOOSE:b==Biomes.JUNGLE && k==LEOPARD;
                var rows=reg.getHolderOrThrow(b).value().getMobSettings().getMobs(k.category()).unwrap();
                h.assertTrue(rows.stream().anyMatch(s->s.type==type)==expected,"biome "+k+" "+b);
            }
        }
        var bear=BROWN_BEAR.type.get().create(w);
        var bison=EUROPEAN_BISON.type.get().create(w);
        var cat=LEOPARD.type.get().create(w);
        h.assertTrue(GrasslandAnimal.Species.BISON.type.get().getCategory()==GrasslandAnimal.CATEGORY,"plains bison");
        h.assertTrue(!LargeAnimal.room(BROWN_BEAR,List.of(bear)) && LargeAnimal.room(EUROPEAN_BISON,List.of(bison))
                && !LargeAnimal.room(MOOSE,List.of(bear,bison)) && !LargeAnimal.room(LEOPARD,List.of(cat)),"population");
        int limit=SpawnSettings.largePredators.getAsInt();
        try {
            SpawnSettings.largePredators.set(0);
            h.assertTrue(!LargeAnimal.room(LEOPARD,List.of()) && LargeAnimal.room(MOOSE,List.of()),"predator off");
        } finally { SpawnSettings.largePredators.set(limit); }
        var deer=Wildlife.Species.SIKA_DEER.type.get().create(w);
        cat.moveTo(p,0,0);
        deer.moveTo(p.east(),0,0);
        cat.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.NATURAL,null);
        var boar=Wildlife.Species.WILD_BOAR.type.get().create(w);
        boar.moveTo(p.west(),0,0);
        boar.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.NATURAL,null);
        boolean hunt=RiverNavigation.LEOPARD_HUNT.get();
        boolean forage=RiverNavigation.FORAGE.get();
        boolean regional=RiverNavigation.REGIONAL_HUNT.get();
        try {
            RiverNavigation.FORAGE.set(true);
            RiverNavigation.REGIONAL_HUNT.set(true);
            RiverNavigation.LEOPARD_HUNT.set(true);
            deer.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.SPAWN_EGG,null);
            h.assertTrue(!cat.canHunt(deer),"egg protection");
            deer.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.NATURAL,null);
            h.assertTrue(cat.canHunt(deer) && !cat.canHunt(boar),"diet");
            RiverNavigation.LEOPARD_HUNT.set(false);
            h.assertTrue(!cat.canHunt(deer),"predation switch");
            RiverNavigation.LEOPARD_HUNT.set(true);
            deer.setCustomName(Component.literal("test"));
            h.assertTrue(!cat.canHunt(deer),"name protection");
        } finally {
            RiverNavigation.LEOPARD_HUNT.set(hunt);
            RiverNavigation.REGIONAL_HUNT.set(regional);
            RiverNavigation.FORAGE.set(forage);
        }
        var bush=Blocks.SWEET_BERRY_BUSH.defaultBlockState();
        var ripe=bush.setValue(SweetBerryBushBlock.AGE,3);
        var original=w.getBlockState(p.east());
        var base=w.getBlockState(p.east().below());
        try {
            w.setBlock(p.east().below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
            w.setBlock(p.east(),ripe,2);
            bear.moveTo(p,0,0);
            h.assertTrue(bear.nibble() && w.getBlockState(p.east())==ripe && !LargeAnimal.food(BROWN_BEAR,bush),"berries");
            h.assertTrue(LargeAnimal.food(MOOSE,Blocks.OAK_LEAVES.defaultBlockState())
                    && LargeAnimal.food(EUROPEAN_BISON,Blocks.GRASS_BLOCK.defaultBlockState()),"forage");
        } finally {
            w.setBlock(p.east(),original,2);
            w.setBlock(p.east().below(),base,2);
        }
        System.out.println("STRATA_LARGE_OK species="+LargeAnimal.Species.values().length+" woodland="+SpawnSettings.WOODLAND.getMaxInstancesPerChunk());
        h.succeed();
    }
}
