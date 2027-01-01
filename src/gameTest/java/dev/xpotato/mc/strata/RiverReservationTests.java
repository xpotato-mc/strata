package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class RiverReservationTests {
    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=100)
    public static void settlementClearance(GameTestHelper h) {
        var river=new AtlasTerrain.Column(124,130,true);
        var coast=new AtlasTerrain.Column(44,62,false);
        var channel=new RiverReservation((x,z)->x==-17 && z==15 ? river : coast);
        h.assertTrue(channel.inLane(new BlockPos(-17,133,15)),"Mountain channel must retain headroom");
        h.assertTrue(!channel.inLane(new BlockPos(-17,122,15)),"Deep underground should remain available");
        h.assertTrue(!channel.inLane(new BlockPos(-16,62,15)),"Open sea should remain available to harbours");
        h.assertTrue(channel.overlaps(new BoundingBox(-25,180,12,-12,181,18)),"Projected road misses one-cell stream");
        h.assertTrue(channel.overlaps(new BoundingBox(-14,90,18,-9,98,24)),"Corner of grading apron intersects bend");
        h.assertTrue(!channel.overlaps(new BoundingBox(-13,90,18,-9,98,24)),"Dry neighbouring house should stay");
        var origin=new ChunkPos(-1,0);
        h.assertTrue(RiverReservation.reachable(origin,new BoundingBox(-144,62,-128,127,70,143)),"Inclusive reference window");
        h.assertTrue(!RiverReservation.reachable(origin,new BoundingBox(-145,62,-128,127,70,143)),"Unsafe negative chunk");
        h.succeed();
    }

    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=1200)
    public static void integratedSurface(GameTestHelper h) {
        var level=h.getLevel().getServer().getLevel(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.parse("strata:watershed_probe")));
        if(level==null)throw new AssertionError("missing watershed dimension");
        var generator=(Continents)level.getChunkSource().getGenerator();
        h.assertTrue(generator.layout==46,"independent preset");
        var state=level.getChunkSource().randomState();
        int wet=0;
        for(int cx:new int[]{-1,0}) {
            var chunk=level.getChunk(cx,0);
            for(int i=0;i<256;i++) {
                int x=cx*16+(i&15),z=i>>4;
                var column=generator.getBaseColumn(x,z,level,state);
                for(var type:new net.minecraft.world.level.levelgen.Heightmap.Types[]{
                        net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,
                        net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG}) {
                    int y=generator.getBaseHeight(x,z,type,level,state)-1;
                    if(!type.isOpaque().test(column.getBlock(y)) || type.isOpaque().test(column.getBlock(y+1)))
                        throw new AssertionError("base column mismatch "+x+","+y+","+z);
                }
                var s=generator.waterProfile(state,x,z,0);
                if(!s.wet())continue;
                wet++;
                var b=chunk.getBlockState(new BlockPos(x,s.water(),z));
                if(b.isAir())throw new AssertionError("empty planned water "+x+","+s.water()+","+z);
            }
        }
        System.out.println("WATERSHED_OK columns=512 wet="+wet);
        h.succeed();
    }
}
