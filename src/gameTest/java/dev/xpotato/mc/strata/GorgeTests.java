package dev.xpotato.mc.strata;

import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class GorgeTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void habitats(GameTestHelper h) {
        var w=h.getLevel();
        var registry=w.registryAccess().registryOrThrow(Registries.BIOME);
        var log=com.mojang.logging.LogUtils.getLogger();
        int count=0;
        for(var key:registry.keySet()) {
            if(!key.getNamespace().equals("strata")) continue;
            var biome=registry.getHolderOrThrow(Region.key(key.getPath()));
            var animals=new TreeSet<String>();
            var aquatic=new TreeSet<String>();
            var features=new TreeSet<String>();
            for(var category:MobCategory.values())
                for(var entry:biome.value().getMobSettings().getMobs(category).unwrap()) {
                    var id=BuiltInRegistries.ENTITY_TYPE.getKey(entry.type);
                    if(id.getNamespace().equals("strata")) animals.add(id.getPath());
                }
            for(var step:biome.value().getGenerationSettings().features())
                for(var feature:step) feature.unwrapKey().ifPresent(k->{
                    if(k.location().getNamespace().equals("strata")) features.add(k.location().getPath());
                });
            for(int depth:new int[]{-52,2,32,56,69}) {
                var water=Waters.tagged(biome,depth);
                if(water!=null) for(var entry:water.candidates(depth))
                    aquatic.add(BuiltInRegistries.ENTITY_TYPE.getKey(entry.type).getPath());
            }
            log.info("STRATA_AUDIT {} static={} water={} features={}",key,animals,aquatic,features);
            h.assertTrue(!animals.isEmpty() || !aquatic.isEmpty(),"no fauna "+key);
            h.assertTrue(animals.contains("brown_dipper")==(biome.is(Region.GORGE_BIOME)
                    || key.getPath().equals("mountain_stream")),"dipper "+key);
            if(biome.is(Region.GORGE_BIOME)) {
                h.assertTrue(features.contains("wild_plants"),"gorge decoration");
                h.assertTrue(Waters.tagged(biome,-52)==Waters.STREAM && aquatic.size()==3,"high gorge stream");
                h.assertTrue(WildPlants.choose(biome,52,WildPlants.Soil.EARTH,false,true)==WildPlants.Species.OSTRICH_FERN,"sheltered bank");
                h.assertTrue(WildPlants.choose(biome,52,WildPlants.Soil.CLAY,true,false)==WildPlants.Species.CATTAIL,"wet clay");
                h.assertTrue(WildPlants.choose(biome,52,WildPlants.Soil.SCREE,true,false)==null,"bare cliff");
            }
            count++;
        }
        h.assertTrue(count==11,"update biome audit for "+count+" biomes");
        var p=h.absolutePos(new BlockPos(6,28,6));
        w.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        var q=p.east(2);
        w.setBlock(q.below(4),Blocks.WATER.defaultBlockState(),2);
        h.assertTrue(!FieldAnimal.dipperBank(w,p),"too deep");
        w.setBlock(q.below(3),Blocks.WATER.defaultBlockState(),2);
        h.assertTrue(FieldAnimal.dipperBank(w,p),"rocky ledge");
        w.setBlock(q.below(),Blocks.STONE.defaultBlockState(),2);
        h.assertTrue(!FieldAnimal.dipperBank(w,p),"buried water");
        w.setBlock(q.below(),Blocks.AIR.defaultBlockState(),2);
        w.setBlock(p.east().above(),Blocks.STONE.defaultBlockState(),2);
        h.assertTrue(!FieldAnimal.dipperBank(w,p),"behind wall");
        log.info("STRATA_GORGE_OK biomes={}",count);
        h.succeed();
    }
}
