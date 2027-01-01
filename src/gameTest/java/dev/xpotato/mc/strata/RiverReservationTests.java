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

    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=1200)
    public static void watershedBiomeSurface(GameTestHelper h) {
        var reg=h.getLevel().registryAccess();
        var g=(Continents)reg.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                .get(net.minecraft.resources.ResourceLocation.parse("strata:watershed_continents"))
                .overworld().orElseThrow().generator();
        long seed=7803732016140075732L;
        var state=net.minecraft.world.level.levelgen.RandomState.create(g.generatorSettings().value(),
                reg.registryOrThrow(net.minecraft.core.registries.Registries.NOISE).asLookup(),seed);
        var shelf=(TropicalShelf)g.getBiomeSource();
        int desert=0,removed=0;
        for(int x=640;x<=752;x+=16)for(int z=-4304;z<=-4192;z+=16) {
            if(desert>=256 && (x!=688 || z!=-4256))continue;
            if((x!=688 || z!=-4256) && !shelf.getNoiseBiome(x>>2,16,z>>2,state.sampler())
                    .is(net.minecraft.world.level.biome.Biomes.DESERT))continue;
            var chunk=TerrainProbe.run(h,g,state,x,z,Landform.Kind.BASE);
            for(int i=0;i<256;i++) {
                int u=x+(i&15),v=z+(i>>4);
                var c=g.waterProfile(state,u,v,0);
                if(c.wet() || !chunk.getNoiseBiome(u>>2,c.floor()>>2,v>>2)
                        .is(net.minecraft.world.level.biome.Biomes.DESERT))continue;
                var top=chunk.getBlockState(new BlockPos(u,c.floor(),v));
                h.assertTrue(!top.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK),"grass in desert "+u+","+v);
                if(top.is(net.minecraft.world.level.block.Blocks.SAND))desert++;
            }
        }
        for(int x=-128;x<128 && removed<8;x+=2)for(int z=-448;z<-320 && removed<8;z+=2) {
            if(!shelf.base.getNoiseBiome(x,16,z,state.sampler()).is(net.minecraft.tags.BiomeTags.IS_RIVER)
                    || g.waterProfile(state,x*4,z*4,0).wet())continue;
            var chunk=TerrainProbe.run(h,g,state,x*4,z*4,Landform.Kind.BASE);
            for(int y=-12;y<72;y++)h.assertTrue(!chunk.getNoiseBiome(x,y,z).is(net.minecraft.tags.BiomeTags.IS_RIVER),
                    "buried river in dry column "+x+","+y+","+z);
            removed++;
        }
        System.out.println("BIOME19 desertSand="+desert+" formerRiver="+removed);
        h.assertTrue(desert>=64 && removed>0,"missing desert or former river sample");
        h.succeed();
    }
}
