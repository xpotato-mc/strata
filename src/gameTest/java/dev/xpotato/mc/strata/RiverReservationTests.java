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
        var old=(Continents)reg.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                .get(net.minecraft.resources.ResourceLocation.parse("strata:continents"))
                .overworld().orElseThrow().generator();
        var type=net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG;
        for(int[] pos:new int[][]{{-512,-2304},{-512,-2560},{512,768},{3328,4096},{3840,-768},{4096,1024}}) {
            int x=pos[0],z=pos[1];
            int before=old.getBaseHeight(x,z,type,h.getLevel(),state)-1;
            int y=g.getBaseHeight(x,z,type,h.getLevel(),state)-1;
            var chunk=TerrainProbe.run(h,g,state,x,z,Landform.Kind.BASE);
            int built=chunk.getHeight(type,x,z);
            System.out.println("NATIVE20 x="+x+" z="+z+" old="+before+" new="+y+" built="+built);
            h.assertTrue(y==before && built==y && (x<=512?y>=120:y<20),"continental relief "+x+","+z);
        }
        var west=g.atlas(state).tile(-513,-2304);
        var east=g.atlas(state).tile(-512,-2304);
        // One absolute lattice for adjoining windows; compare against actual
        // dry columns before river carving, not the atlas's own predictions.
        var prior=WaterAtlas.heights(17,62,AtlasClimate.sample(state.sampler(),-512,-2048,17));
        var survey=AtlasClimate.cached(state.sampler(),62);
        var plan=WaterAtlas.heights(17,62,survey.sample(-512,-2048,17));
        var shifted=WaterAtlas.heights(17,62,survey.sample(-448,-2048,17));
        var base=new net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator(g.getBiomeSource(),g.generatorSettings());
        int dry=0,oldError=0,newError=0;
        for(int j=1;j<16;j++)for(int i=2;i<16;i++) {
            int k=i+17*j,x=-1024+i*64,z=-2560+j*64;
            h.assertTrue(plan[k]==shifted[k-1],"inconsistent elevation at "+x+","+z);
            int y=base.getBaseHeight(x,z,type,h.getLevel(),state)-1;
            if(y<=63)continue;
            y=Watershed.relief(Landform.single(state.sampler(),x,z),x,z,y,62,state.sampler());
            oldError+=Math.abs(y-prior[k]);newError+=Math.abs(y-plan[k]);dry++;
        }
        System.out.println("ELEVATION21 land="+dry+" absoluteError="+oldError+" -> "+newError);
        h.assertTrue(dry>0 && newError<oldError,"terrain survey did not improve over climate only");
        for(var tile:java.util.List.of(east,west)) {
            var links=tile.w().links();
            for(var link:links.values()) {
                if(link.next()==null)h.assertTrue(link.stage()==62,"mouth stage");
                else {
                    var receiver=links.get(link.next());
                    h.assertTrue(receiver!=null && receiver.stage()<=link.stage(),"broken or uphill channel");
                }
            }
        }
        for(int z=-2560;z<-1536;z++) {
            h.assertTrue(west.footprint().nativeWeight(-512,z)==east.footprint().nativeWeight(-512,z),
                    "discontinuous river influence z="+z);
        }
        int nativeCount=0,high=0,highest=0,run=0;
        for(int z=-2560;z<-1536;z+=32) {
            int consecutive=0;
            for(int x=-1024;x<0;x+=32) {
                int y=g.getBaseHeight(x,z,type,h.getLevel(),state)-1;
                var tile=x< -512?west:east;
                if(tile.footprint().nativeWeight(x,z)==1)nativeCount++;
                highest=Math.max(highest,y);
                if(y>=110) { high++;consecutive++; } else consecutive=0;
                run=Math.max(run,consecutive);
            }
        }
        System.out.println("RANGE20 samples=1024 native="+nativeCount+" above109="+high+" max="+highest+" longest="+run);
        h.assertTrue(nativeCount>256 && run>=4,"lost continuous terrain");
        var reach=g.atlas(state).tile(-176,-1486);
        var near=reach.w().terrain().positions().stream().filter(p->reach.w().box().distance(p.x(),p.z())<512 && reach.w().column(p.x(),p.z()).river())
                .min(java.util.Comparator.comparingDouble(p->Math.hypot(p.x()+176,p.z()+1486))).orElseThrow();
        var riverChunk=TerrainProbe.run(h,g,state,near.x(),near.z(),Landform.Kind.RIVER);
        int riverY=riverChunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,near.x(),near.z());
        var rb=riverChunk.getNoiseBiome(near.x()>>2,riverY>>2,near.z()>>2);
        System.out.println("CHANNEL21 "+near+" "+rb.unwrapKey());
        h.assertTrue(rb.is(net.minecraft.tags.BiomeTags.IS_RIVER) || rb.equals(shelf.inland.orElseThrow().stream())
                || rb.equals(shelf.inland.orElseThrow().delta()),"missing river biome in channel");
        int desert=0,removed=0;
        for(int x=640;x<=752;x+=16)for(int z=-4304;z<=-4192;z+=16) {
            if(desert>=256 && (x!=688 || z!=-4256))continue;
            if((x!=688 || z!=-4256) && !shelf.getNoiseBiome(x>>2,16,z>>2,state.sampler())
                    .is(net.minecraft.world.level.biome.Biomes.DESERT))continue;
            var chunk=TerrainProbe.run(h,g,state,x,z,Landform.Kind.BASE);
            for(int i=0;i<256;i++) {
                int u=x+(i&15),v=z+(i>>4);
                int surface=chunk.getHeight(type,u,v);
                var c=g.waterProfile(state,u,v,surface);
                if(c.wet() || !chunk.getNoiseBiome(u>>2,surface>>2,v>>2)
                        .is(net.minecraft.world.level.biome.Biomes.DESERT))continue;
                var top=chunk.getBlockState(new BlockPos(u,surface,v));
                h.assertTrue(!top.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK),"grass in desert "+u+","+v);
                if(top.is(net.minecraft.world.level.block.Blocks.SAND))desert++;
            }
        }
        for(int x=-128;x<128 && removed<8;x+=2)for(int z=-448;z<-320 && removed<8;z+=2) {
            if(!shelf.base.getNoiseBiome(x,16,z,state.sampler()).is(net.minecraft.tags.BiomeTags.IS_RIVER)
                    || g.waterProfile(state,x*4,z*4,0).wet())continue;
            var chunk=TerrainProbe.run(h,g,state,x*4,z*4,Landform.Kind.BASE);
            int top=chunk.getHeight(type,x*4,z*4);
            var biome=chunk.getNoiseBiome(x,top>>2,z);
            var inland=shelf.inland.orElseThrow();
            h.assertTrue(!TropicalShelf.aquatic(biome) && !biome.equals(inland.stream())
                    && !biome.equals(inland.lake()) && !biome.equals(inland.delta())
                    && !biome.equals(shelf.lagoon) && !biome.equals(shelf.reef),"wet surface biome on old river "+x+","+z);
            for(int y=chunk.getMinBuildHeight()>>2;y<chunk.getMaxBuildHeight()>>2;y++)
                h.assertTrue(!chunk.getNoiseBiome(x,y,z).is(net.minecraft.tags.BiomeTags.IS_RIVER),
                    "buried river in dry column "+x+","+y+","+z);
            removed++;
        }
        System.out.println("BIOME19 desertSand="+desert+" formerRiver="+removed);
        h.assertTrue(desert>=64 && removed>0,"missing desert or former river sample");
        h.succeed();
    }
}
