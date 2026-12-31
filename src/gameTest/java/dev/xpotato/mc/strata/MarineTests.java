package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class MarineTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void marine(GameTestHelper h) {
        var w=h.getLevel();
        var reg=w.registryAccess();
        var biomes=reg.registryOrThrow(Registries.BIOME);
        var warm=biomes.getHolderOrThrow(Biomes.WARM_OCEAN);
        var cold=biomes.getHolderOrThrow(Biomes.COLD_OCEAN);
        var garden=reg.registryOrThrow(Registries.PLACED_FEATURE).get(ResourceLocation.parse("strata:reef_garden"));
        h.assertTrue(garden!=null && warm.value().getGenerationSettings().hasFeature(garden)
                && !cold.value().getGenerationSettings().hasFeature(garden),"reef biome");
        var p=h.absolutePos(new BlockPos(9,34,3));
        int sea=p.getY()+7;
        w.setBlock(p.below(),Blocks.STONE.defaultBlockState(),2);
        for(int i=0;i<7;i++) w.setBlock(p.above(i),Blocks.WATER.defaultBlockState(),2);
        var vanilla=warm.value().getMobSettings().getMobs(MobCategory.WATER_AMBIENT).unwrap();
        var list=warm.value().getMobSettings().getMobs(SpawnSettings.AQUATIC).unwrap();
        h.assertTrue(vanilla.stream().anyMatch(s->s.type==EntityType.TROPICAL_FISH),"retain tropical fish");
        int weight=0;
        for(var k:MarineLife.Species.values()) {
            var type=k.type.get();
            h.assertTrue(list.stream().anyMatch(s->s.type==type)==(k.waters==null && !k.cave()),"spawn "+k);
            h.assertTrue(cold.value().getMobSettings().getMobs(SpawnSettings.AQUATIC).unwrap()
                    .stream().noneMatch(s->s.type==type),"cold "+k);
            if(k.waters==null && !k.cave()) h.assertTrue(MarineLife.suitable(k,w,p,sea)==k.bottom && MarineLife.suitable(k,w,p.above(2),sea)!=k.bottom
                    && !MarineLife.suitable(k,w,p,sea+30),"habitat "+k);
            weight+=list.stream().filter(s->s.type==type).mapToInt(s->s.getWeight().asInt()).sum();
            var at=k.bottom?p:p.above(2);
            h.assertTrue(net.minecraft.world.entity.SpawnPlacements.isSpawnPositionOk(type,w,at),"water placement "+k);
            var animal=type.create(w);
            h.assertTrue(animal!=null && animal.kind==k && animal.getHealth()>0 && SpawnEggItem.byId(type)==k.egg.get(),"entity "+k);
            animal.setFromBucket(true);
            var stack=animal.getBucketItemStack();
            animal.saveToBucketTag(stack);
            h.assertTrue(stack.is(k.bucket.get()),"bucket "+k);
            ((net.minecraft.world.item.MobBucketItem)stack.getItem()).checkExtraContent(null,w,stack,at);
            var released=w.getEntitiesOfClass(MarineAnimal.class,new net.minecraft.world.phys.AABB(at).inflate(1));
            h.assertTrue(released.size()==1 && released.getFirst().kind==k && released.getFirst().fromBucket(),"release "+k);
            released.getFirst().discard();
            var tag=new CompoundTag();
            h.assertTrue(animal.save(tag),"save "+k);
            var restored=EntityType.create(tag,w).orElseThrow();
            h.assertTrue(restored instanceof MarineAnimal m && m.kind==k && m.fromBucket(),"reload "+k);
            animal.discard();
            restored.discard();
        }
        h.assertTrue(weight==16,"warm ocean spawn budget "+weight);
        h.assertTrue(!ReefGarden.column(w,p,sea+15,0,2) && !ReefGarden.column(w,p,p.getY()+4,0,2),"depth");
        w.setBlock(p.above(4),Blocks.STONE.defaultBlockState(),2);
        h.assertTrue(!ReefGarden.column(w,p,sea,0,2) && w.getBlockState(p).is(Blocks.WATER),"obstruction");
        w.setBlock(p.above(4),Blocks.WATER.defaultBlockState(),2);
        h.assertTrue(ReefGarden.column(w,p,sea,0,2) && w.getBlockState(p).is(Blocks.BRAIN_CORAL_BLOCK)
                && w.getBlockState(p.above(2)).is(Blocks.BRAIN_CORAL) && !w.getFluidState(p.above(2)).isEmpty(),"live coral");
        w.setBlock(p.below(),Strata.CORAL_SAND.get().defaultBlockState(),2);
        h.assertTrue(!ReefGarden.crest(w,p,sea,1,0),"preserve living coral");
        for(int i=0;i<7;i++) w.setBlock(p.above(i),Blocks.WATER.defaultBlockState(),2);
        h.assertTrue(!ReefGarden.crest(w,p,sea,0,0) && ReefGarden.crest(w,p,sea,1,0)
                && w.getBlockState(p.above(5)).is(Blocks.BRAIN_CORAL_BLOCK)
                && w.getBlockState(p.above(6)).is(Blocks.WATER)
                && w.getBlockState(p).is(Blocks.CALCITE),"submerged shoal with one block clearance");
        for(int i=6;i>=-1;i--) w.setBlock(p.above(i),Blocks.AIR.defaultBlockState(),2);
        var strand=reg.registryOrThrow(Registries.PLACED_FEATURE).get(ResourceLocation.parse("strata:strand"));
        h.assertTrue(strand!=null && biomes.getHolderOrThrow(Region.key("lagoon")).value().getGenerationSettings().hasFeature(strand)
                && !biomes.getHolderOrThrow(Region.key("coral_reef")).value().getGenerationSettings().hasFeature(strand),"shore coverage");
        w.setBlock(p.below(),Blocks.SAND.defaultBlockState(),2);
        h.assertTrue(Strand.deposit(w,p,p.getY(),true,2) && w.getBlockState(p).is(Strata.BURROW.get()),"burrow");
        h.assertTrue(!Strand.deposit(w,p,p.getY(),false,9),"preserve detail");
        var silk=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SHOVEL);
        silk.enchant(reg.registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH),1);
        for(var habitat:java.util.List.of(Strata.BURROW.get(),Strata.HOLLOW.get(),Strata.NEST.get())) {
            h.assertTrue(habitat.asItem()==net.minecraft.world.item.Items.AIR,"habitat item "+habitat);
            for(var tool:java.util.List.of(net.minecraft.world.item.ItemStack.EMPTY,silk)) {
                var loot=net.minecraft.world.level.block.Block.getDrops(habitat.defaultBlockState(),w,p,null,null,tool);
                h.assertTrue(habitat==Strata.NEST.get()?loot.size()==1 && loot.getFirst().is(net.minecraft.world.item.Items.STICK)
                        :loot.isEmpty(),"habitat drops "+habitat);
            }
        }
        h.assertTrue(CrabBurrow.emerge(w,p,100,0)==null,"intact burrow");
        w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        h.assertTrue(CrabBurrow.emerge(w,p,0,0)==null && CrabBurrow.emerge(w,p,30,30)==null,"empty burrow");
        var resident=CrabBurrow.emerge(w,p,30,29);
        h.assertTrue(resident!=null && resident.kind==Wildlife.Species.FIDDLER_CRAB && resident.isAlive(),"live crab");
        resident.discard();
        System.out.println("BURROW_OK");
        w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        h.assertTrue(Strand.deposit(w,p,p.getY(),false,9) && w.getBlockState(p).is(Strata.DRIFTWOOD.get()),"driftwood");
        w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        h.assertTrue(Strand.deposit(w,p,p.getY(),false,2) && w.getBlockState(p).is(Strata.SHELLS.get()),"shells");
        w.setBlock(p,Blocks.WATER.defaultBlockState(),2);
        h.assertTrue(!Strand.deposit(w,p,p.getY()+2,false,2),"incomplete column");
        w.setBlock(p.above(),Blocks.WATER.defaultBlockState(),2);
        h.assertTrue(Strand.deposit(w,p,p.getY()+2,false,2) && w.getBlockState(p).is(Strata.EELGRASS.get())
                && w.getFluidState(p).isSource(),"eelgrass");
        for(int i=1;i>=-1;i--) w.setBlock(p.above(i),Blocks.AIR.defaultBlockState(),2);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_MARINE_OK species={}",MarineLife.Species.values().length);
        h.succeed();
    }
}
