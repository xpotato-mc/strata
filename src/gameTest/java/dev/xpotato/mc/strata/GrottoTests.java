package dev.xpotato.mc.strata;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;

final class GrottoTests {
    static void check(GameTestHelper h) {
        var level=h.getLevel();
        var reg=level.registryAccess().registryOrThrow(Registries.BIOME);
        var pos=new ChunkPos(-4,3);
        for(var d:Direction.Plane.HORIZONTAL) {
            var chunk=new ProtoChunk(pos,UpgradeData.EMPTY,level,reg,null);
            chunk.setPersistedStatus(ChunkStatus.NOISE);
            var m=new Grotto.Mouth(pos.getMiddleBlockPosition(78).relative(d.getOpposite(),5),d);
            h.assertTrue(m.fits() && !new Grotto.Mouth(pos.getMiddleBlockPosition(78),d).fits(),"chunk fit "+d);
            for(int v=0;v<=11;v++) for(int u=-4;u<=4;u++) for(int y=-3;y<=6;y++)
                chunk.setBlockState(m.column(v,u).above(y),Blocks.STONE.defaultBlockState(),false);
            for(int y:new int[]{chunk.getMinBuildHeight()+2,chunk.getMaxBuildHeight()-6})
                h.assertTrue(!Grotto.carve(chunk,new Grotto.Mouth(m.at().atY(y),d)),"vertical bounds");
            var out=m.column(-1,0);
            h.assertTrue(!Grotto.carve(chunk,m),"dry exit");
            chunk.setBlockState(out,Blocks.WATER.defaultBlockState(),false);
            for(var obstacle:java.util.List.of(Blocks.IRON_ORE,Blocks.LAVA,Blocks.WATER,Blocks.CAVE_AIR,Blocks.OAK_PLANKS)) {
                var last=m.column(11,4).above(6);
                chunk.setBlockState(last,obstacle.defaultBlockState(),false);
                h.assertTrue(!Grotto.carve(chunk,m) && chunk.getBlockState(last).is(obstacle)
                        && chunk.getBlockState(m.at()).is(Blocks.STONE),"preflight "+obstacle);
                chunk.setBlockState(last,Blocks.STONE.defaultBlockState(),false);
            }
            if(d==Direction.NORTH) {
                var village=level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(
                        net.minecraft.resources.ResourceLocation.parse("minecraft:village_plains"));
                chunk.addReferenceForStructure(village,pos.toLong());
                h.assertTrue(!Grotto.carve(chunk,m) && chunk.getBlockState(m.at()).is(Blocks.STONE),"structure reference");
                chunk.setAllReferences(java.util.Map.of());
            }
            h.assertTrue(Grotto.carve(chunk,m) && !Grotto.carve(chunk,m),"single carve");
            for(int v=-1;v<=9;v++) {
                var p=m.column(v,0);
                h.assertTrue(chunk.getBlockState(p).is(Blocks.WATER) && chunk.getBlockState(p.above()).isAir()
                        && chunk.getBlockState(p.above(2)).isAir(),"water and headroom");
            }
            h.assertTrue(chunk.getBlockState(m.column(7,0).below(3)).is(Blocks.STONE)
                    && chunk.getBlockState(m.column(10,0).above()).is(Blocks.WATER),"spring and seal");
        }
    }
}
