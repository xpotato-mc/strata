package dev.xpotato.mc.strata;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class CaveLifeTests {
    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=200)
    public static void niches(GameTestHelper h) {
        var w=h.getLevel();
        var p=h.absolutePos(new BlockPos(5,32,5));
        var reg=w.registryAccess().registryOrThrow(Registries.BIOME);
        var fish=MarineLife.Species.BLIND_CAVEFISH.type.get();
        var olm=MarineLife.Species.OLM.type.get();
        var beetle=Wildlife.Species.CAVE_GROUND_BEETLE.type.get();
        var large=CaveBat.Species.GREATER_HORSESHOE_BAT.type.get();
        var small=CaveBat.Species.LITTLE_BROWN_BAT.type.get();
        for(var type:List.of(fish,olm,beetle,large,small)) {
            for(var b:List.of(Biomes.LUSH_CAVES,Biomes.DRIPSTONE_CAVES,Biomes.PLAINS,Biomes.DEEP_DARK)) {
                boolean expected=b==Biomes.LUSH_CAVES && type!=large || b==Biomes.DRIPSTONE_CAVES && type!=small;
                var rows=reg.getHolderOrThrow(b).value().getMobSettings().getMobs(type.getCategory()).unwrap();
                h.assertTrue(rows.stream().anyMatch(r->r.type==type)==expected,"biome "+b+" "+type);
            }
        }
        for(var q:BlockPos.betweenClosed(p.offset(-2,-2,-2),p.offset(2,4,2))) {
            boolean wall=Math.abs(q.getX()-p.getX())==2 || Math.abs(q.getZ()-p.getZ())==2
                    || q.getY()==p.getY()-2 || q.getY()==p.getY()+4;
            w.setBlock(q,wall?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
        }
        h.succeedWhen(()->{
            h.assertTrue(RegionalFauna.dark(w,p),"wait for enclosed chamber lighting "+p+" sea "+w.getSeaLevel());
            java.util.function.BiPredicate<EntityType<?>,BlockPos> fits=(type,q)->
                    SpawnPlacements.isSpawnPositionOk(type,w,q)
                    && SpawnPlacements.checkSpawnRules(type,w,MobSpawnType.NATURAL,q,w.random);
            w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            w.setBlock(p.below(),Blocks.CALCITE.defaultBlockState(),2);
            h.assertTrue(fits.test(beetle,p) && !fits.test(large,p),"floor");
            w.setBlock(p.below(),Blocks.SMOOTH_BASALT.defaultBlockState(),2);
            h.assertTrue(fits.test(beetle,p),"cooled lava tube");
            w.setBlock(p.below(),Blocks.CALCITE.defaultBlockState(),2);
            h.assertTrue(fits.test(large,p.above(3)) && fits.test(small,p.above(3)),"roost");
            w.setBlock(p,Blocks.WATER.defaultBlockState(),2);
            h.assertTrue(fits.test(olm,p) && !fits.test(fish,p) && !fits.test(beetle,p),"carbonate bed");
            w.setBlock(p.below(),Blocks.STONE.defaultBlockState(),2);
            h.assertTrue(!fits.test(olm,p),"ordinary rock");
            w.setBlock(p.below(),Blocks.WATER.defaultBlockState(),2);
            h.assertTrue(!fits.test(olm,p) && fits.test(fish,p),"deep water");
            w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            com.mojang.logging.LogUtils.getLogger().info("STRATA_CAVE_LIFE_OK species=5");
        });
    }
}
