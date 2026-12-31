package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.xpotato.mc.strata.Landform.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class WaterEdgeTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void waterEdges(GameTestHelper h) {
        var level=h.getLevel();
        var chunk=new ProtoChunk(new ChunkPos(-1,0),UpgradeData.EMPTY,level,
                level.registryAccess().registryOrThrow(Registries.BIOME),null);
        chunk.setPersistedStatus(ChunkStatus.NOISE);
        var bank=new Shape(Kind.BANK,81,81);
        var shapes=new Shape[256];
        java.util.Arrays.fill(shapes,bank);
        var mouth=new BlockPos(-12,81,8);
        for(int x=0;x<=7;x++) for(int z=-1;z<=1;z++) for(int y=-1;y<=0;y++)
            chunk.setBlockState(mouth.offset(x,y,z),Blocks.STONE.defaultBlockState(),false);
        var gap=mouth.offset(4,0,1);
        chunk.setBlockState(gap,Blocks.AIR.defaultBlockState(),false);
        h.assertTrue(WaterEdges.run(chunk,shapes,mouth,Direction.EAST)==3,"bank containment");
        for(int i=0;i<=3;i++) {
            var s=chunk.getBlockState(mouth.east(i));
            h.assertTrue(s.is(Blocks.WATER) && s.getValue(LiquidBlock.LEVEL)==3-i,"gradient "+i);
        }
        h.assertTrue(chunk.getBlockState(mouth.east(4)).is(Blocks.STONE),"no spill");
        var pt=new Point(-.1,0,.09);
        h.assertTrue(WaterEdges.sediment(new Shape(Kind.RIVER,59,62),pt,false,62,1,1)==null,"open delta");
        h.assertTrue(WaterEdges.sediment(new Shape(Kind.BANK,63,63),pt,false,62,1,1)==Blocks.GRAVEL,"gravel");
        h.assertTrue(WaterEdges.sediment(new Shape(Kind.BANK,63,63),pt,false,62,5,1)==Blocks.SAND,"sand");
        h.assertTrue(WaterEdges.sediment(new Shape(Kind.LAKE,72,74),pt,false,62,5,1)==Blocks.CLAY,"shallows");
        h.assertTrue(WaterEdges.sediment(new Shape(Kind.LAKE,69,74),pt,false,62,5,1)==null,"deep lake");
        h.assertTrue(WaterEdges.sediment(bank,pt,true,62,5,1)==Blocks.MUD,"wet shore");
        int count=0,diagonal=0,east=0,south=0;
        for(int x=-64;x<64;x++) for(int z=-64;z<64;z++) {
            boolean v=WaterEdges.patch(pt,x,z);
            if(v) count++;
            if(v!=WaterEdges.patch(pt,x+4,z+3)) diagonal++;
            if(v!=WaterEdges.patch(pt,x+16,z)) east++;
            if(v!=WaterEdges.patch(pt,x,z+12)) south++;
        }
        h.assertTrue(count>1600 && count<8000 && Math.min(diagonal,Math.min(east,south))>2000,
                "periodic sediment "+count+" "+diagonal+" "+east+" "+south);
        System.out.println("SEDIMENT_OK gravel="+count+" diagonal="+diagonal+" east="+east+" south="+south);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_TIDE_OK");
        h.succeed();
    }
}
