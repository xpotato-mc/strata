package dev.xpotato.mc.strata;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class HeightTests {
    private static void checkFlightQueue(GameTestHelper h) {
        class Queue extends net.minecraft.server.level.ChunkTaskPriorityQueue<String> {
            Queue(){super("strata_flight_test",4);}
            void put(int x,int z,String value){
                submit(java.util.Optional.of(value),ChunkPos.asLong(x,z),Math.max(Math.abs(x),Math.abs(z)));
            }
            void stage(int x,int z,int priority,String value){
                submit(java.util.Optional.of(value),ChunkPos.asLong(x,z),priority);
            }
            String take(){return pop().findFirst().orElseThrow().left().orElseThrow();}
        }
        var work=new Queue();
        work.stage(-5,0,32,"fifo");
        work.stage(8,0,32,"distant");
        work.stage(2,1,32,"near");
        work.stage(1,0,33,"later");
        work.stage(2,-1,32,"near2");
        ((FlightBias)work).strata$heading(new FlightBias.Heading(0,0,1,0,System.nanoTime()));
        h.assertTrue(work.take().equals("near") && work.take().equals("near2")
                && work.take().equals("fifo") && work.take().equals("distant")
                && work.take().equals("later"),"neighbour order and priority isolation");
        if(!Boolean.getBoolean("strata.legacyGroups")){
            var tiles=new Queue();
            tiles.stage(0,2,32,"right");
            tiles.stage(0,-2,32,"left");
            tiles.stage(1,-3,32,"left2");
            ((FlightBias)tiles).strata$heading(new FlightBias.Heading(0,0,1,0,System.nanoTime()));
            h.assertTrue(tiles.take().equals("left") && tiles.take().equals("left2")
                    && tiles.take().equals("right"),"finish one flank before mirror tie");
        }
        var motion=new FlightBias.Motion();
        long now=System.nanoTime();
        h.assertTrue(motion.update(7,5,-5,now)==null,"first sample");
        var east=motion.update(7,7,-5,now+1);
        var north=motion.update(7,7,-7,now+2);
        var south=motion.update(7,7,-5,now+3);
        h.assertTrue(east.dx()==1 && north.z()==-1 && north.dz()==-1 && north.turned()==now+2
                && south.dz()==1 && south.turned()==now+3,"sub-chunk turn and reversal");
        h.assertTrue(motion.update(7,70,-5,now+4)==null,"teleport resets heading");
        h.assertTrue(motion.update(7,72,-5,now+900_000_000L)==null,"idle reset");
        h.assertTrue(motion.update(8,74,-5,now+900_000_001L)==null,"player reset");
        var line=FlightPath.targets(north,12);
        h.assertTrue(line.size()==8 && line.contains(new ChunkPos(0,-9))
                && java.util.Collections.disjoint(line,FlightPath.targets(south,12)),"replace path on reversal");
        h.assertTrue(FlightPath.targets(null,12).isEmpty()
                && FlightPath.targets(east,4).size()==3
                && FlightPath.targets(new FlightBias.Heading(0,0,1,-1,now),12).size()==5,"bounded path");
        var strip=FlightPath.corridor(north,12);
        h.assertTrue(strip.contains(new ChunkPos(3,-8)) && strip.contains(new ChunkPos(-6,-1))
                && strip.contains(new ChunkPos(6,-1)) && !strip.contains(new ChunkPos(0,5)),"front and flanks");
        for(int view=2;view<=16;view++)for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
            if(dx==0 && dz==0)continue;
            var path=FlightPath.corridor(new FlightBias.Heading(-7,19,dx,dz,now),view);
            h.assertTrue(path.size()<=88,"path budget");
            for(var pos:path){
                int x=pos.x+7,z=pos.z-19;
                h.assertTrue(x*x+z*z<view*view,"path beyond view");
            }
        }
        h.assertTrue(FlightPath.corridor(null,12).isEmpty(),"clear on reset");
        var lanes=new Queue();
        for(int i=-3;i<=3;i++)lanes.put(5,i,"ahead");
        lanes.put(0,-4,"right");
        lanes.put(0,4,"left");
        lanes.put(-3,0,"fifo");
        ((FlightBias)lanes).strata$heading(new FlightBias.Heading(0,0,1,0,now,now));
        h.assertTrue(lanes.take().equals("ahead") && lanes.take().equals("right")
                && lanes.take().equals("ahead") && lanes.take().equals("fifo")
                && lanes.take().equals("ahead") && lanes.take().equals("left"),"turn slots");
        var steady=new Queue();
        for(int i=-7;i<=7;i++)steady.put(7,i,"forward");
        steady.put(0,6,"left");steady.put(0,-6,"right");
        ((FlightBias)steady).strata$heading(new FlightBias.Heading(0,0,1,0,now));
        // Keep closer FIFO candidates available while the forward queue stays full.
        for(int i=0;i<4;i++)steady.put(-5,i,"fifo");
        for(int i=0;i<16;i++){
            String want=i==5?"right":i==13?"left":i%4==3?"fifo":"forward";
            h.assertTrue(steady.take().equals(want),"steady slot "+i);
        }
        var near=new Queue();
        near.put(4,0,"far");near.put(1,1,"near");
        ((FlightBias)near).strata$heading(new FlightBias.Heading(0,0,1,0,now));
        h.assertTrue(near.take().equals("near"),"near before distant centerline");
        var q=new Queue();
        q.put(-1,0,"behind");
        q.put(0,1,"side");
        q.put(2,0,"east2");
        q.put(3,0,"east3");
        q.put(4,0,"east4");
        ((FlightBias)q).strata$heading(new FlightBias.Heading(0,0,1,0,System.nanoTime()));
        h.assertTrue(q.take().equals("east2") && q.take().equals("east3") && q.take().equals("east4"),"forward order");
        h.assertTrue(q.take().equals("behind"),"FIFO turn");
        q.put(1,0,"east1");
        ((FlightBias)q).strata$heading(new FlightBias.Heading(0,0,1,0,System.nanoTime()-2_000_000_000L));
        h.assertTrue(q.take().equals("side") && q.take().equals("east1") && q.pop()==null,"expired heading");
        q.put(1,0,"old");
        q.put(0,-2,"north");
        ((FlightBias)q).strata$heading(new FlightBias.Heading(0,0,0,-1,System.nanoTime()));
        h.assertTrue(q.take().equals("north") && q.take().equals("old") && q.pop()==null,"north turn");
    }


    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=1200)
    public static void heightBands(GameTestHelper h) {
        checkFlightQueue(h);
        if(NoisePairs.ENABLED){
            var rng=net.minecraft.util.RandomSource.create(823774);
            for(int seed=0;seed<8;seed++){
                long key=rng.nextLong();
                var noise=new net.minecraft.world.level.levelgen.synth.ImprovedNoise(net.minecraft.util.RandomSource.create(key));
                net.minecraft.world.level.levelgen.synth.ImprovedNoise paired;
                NoisePairs.active(true);
                try{paired=new net.minecraft.world.level.levelgen.synth.ImprovedNoise(net.minecraft.util.RandomSource.create(key));}
                finally{NoisePairs.active(false);}
                h.assertTrue(((NoisePairs.Target)(Object)paired).strata$paired()
                        && !((NoisePairs.Target)(Object)noise).strata$paired(),"paired sampler selection");
                for(int i=0;i<8192;i++){
                    double x=i<512?i-256-noise.xo:rng.nextDouble()*60000000-30000000;
                    double y=i<512?i-256-noise.yo:rng.nextDouble()*2048-1024;
                    double z=i<512?256-i-noise.zo:rng.nextDouble()*60000000-30000000;
                    double step=(i&1)==0?0:0.125;
                    double ref=noise.noise(x,y,z,step,0.375);
                    double fast=paired.noise(x,y,z,step,0.375);
                    if(Double.doubleToRawLongBits(ref)!=Double.doubleToRawLongBits(fast))
                        throw new AssertionError("noise pair "+seed+" "+i);
                }
            }
            System.out.println("STRATA_NOISE_PAIRS_OK 65536");
        }
        try(var pool=new java.util.concurrent.ForkJoinPool(4)){
            for(int mask=0;mask<64;mask++){
                int bits=mask;
                java.util.function.IntFunction<Integer> check=i->(bits&(1<<i))==0?null:i;
                var expected=RiverReservation.firstFit(6,check,false);
                var actual=pool.submit(()->RiverReservation.firstFit(6,check,true)).join();
                h.assertTrue(java.util.Objects.equals(expected,actual),"village rank "+bits);
            }
        }
        var reg=h.getLevel().registryAccess();
        var g=(Continents)reg.registryOrThrow(Registries.WORLD_PRESET)
                .get(ResourceLocation.parse("strata:tall_watershed")).overworld().orElseThrow().generator();
        long seed=8820207447823036703L;
        var state=RandomState.create(g.generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),seed);
        var cfg=g.generatorSettings().value();
        var referenceSettings=new net.minecraft.world.level.levelgen.NoiseGeneratorSettings(
                cfg.noiseSettings(),cfg.defaultBlock(),cfg.defaultFluid(),cfg.noiseRouter(),cfg.surfaceRule(),
                cfg.spawnTarget(),cfg.seaLevel(),cfg.disableMobGeneration(),cfg.aquifersEnabled(),
                cfg.oreVeinsEnabled(),cfg.useLegacyRandomSource());
        h.assertTrue(NoisePairs.registered(cfg) && !NoisePairs.registered(referenceSettings),"settings identity");
        var controlState=RandomState.create(referenceSettings,reg.registryOrThrow(Registries.NOISE).asLookup(),seed);
        g.createState(reg.registryOrThrow(Registries.STRUCTURE_SET).asLookup(),state,seed);

        // Compare actual vanilla village layout with and without the rejection hook.
        var village=reg.registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.withDefaultNamespace("village_plains"));
        var testBounds=net.minecraft.world.level.LevelHeightAccessor.create(-1024,2048);
        java.util.function.Supplier<StructureStart> generate=()->village.generate(reg,g,g.getBiomeSource(),state,
                h.getLevel().getServer().getStructureManager(),seed,new ChunkPos(121,-156),0,testBounds,b->true);
        var rejected=VillageTrial.generate(piece->true,generate);
        var accepted=VillageTrial.generate(piece->false,generate);
        var plain=generate.get();
        h.assertTrue(!rejected.isValid() && accepted.isValid() && plain.isValid()
                && accepted.getPieces().size()==plain.getPieces().size(),"village trial scope");
        for(int i=0;i<plain.getPieces().size();i++)
            h.assertTrue(plain.getPieces().get(i).getBoundingBox().equals(accepted.getPieces().get(i).getBoundingBox()),
                    "village trial changed piece "+i);
        System.out.println("VILLAGE_TRIAL_OK "+plain.getPieces().size());
        var parallel=AtlasClimate.page(state.sampler(),-2048,2048,32,62,true);
        var serial=AtlasClimate.page(state.sampler(),-2048,2048,32,62,false);
        h.assertTrue(java.util.Arrays.equals(parallel,serial),"climate worker mismatch");
        var slab=new net.minecraft.world.level.NoiseColumn(90,new net.minecraft.world.level.block.state.BlockState[]{
                Blocks.AIR.defaultBlockState(),Blocks.STONE.defaultBlockState(),Blocks.STONE.defaultBlockState(),
                Blocks.DIRT.defaultBlockState(),Blocks.GRASS_BLOCK.defaultBlockState()});
        h.assertTrue(!RiverReservation.supported(slab,93)&&RiverReservation.supported(slab,94),"floating shelf");
        var level=h.getLevel();
        var registry=reg.registryOrThrow(Registries.BIOME);
        var bounds=net.minecraft.world.level.LevelHeightAccessor.create(-1024,2048);
        h.assertTrue(HeightBands.enabled(g) && g.getMinY()==-96,"Strata noise band");
        var structures=new StructureManager(level,level.getServer().getWorldData().worldGenOptions(),null) {
            @Override public List<StructureStart> startsForStructure(ChunkPos pos,Predicate<Structure> filter) {
                return List.of();
            }
        };
        var blender=Blender.empty();
        var biomes=new BiomeManager((a,b,c)->g.getBiomeSource().getNoiseBiome(a,b,c,state.sampler()),seed);
        var controlBiomes=new BiomeManager((a,b,c)->g.getBiomeSource().getNoiseBiome(a,b,c,controlState.sampler()),seed);
        for(int[] point:new int[][]{{-1870,329},{532,1563},{281,-635}}) {
            int x=point[0],z=point[1];
            // A completed survey must satisfy prefetch anywhere inside its tile.
            var surveyed=g.atlas(state);
            surveyed.tile(x,z);
            int west=Math.floorDiv(x+512,1024)*1024-512;
            int north=Math.floorDiv(z+512,1024)*1024-512;
            h.assertTrue(surveyed.cached(west,north) && surveyed.cached(west+1023,north+1023),
                    "watershed prefetch missed a resident tile");
            var chunk=new ProtoChunk(new ChunkPos(x>>4,z>>4),UpgradeData.EMPTY,bounds,registry,null);
            if(HeightBands.SHARE)HeightBands.prepare(registry,chunk.getSections());
            g.createBiomes(state,blender,structures,chunk).join();
            chunk.setPersistedStatus(ChunkStatus.BIOMES);
            g.fillFromNoise(blender,state,structures,chunk).join();
            chunk.setPersistedStatus(ChunkStatus.NOISE);
            var control=new ProtoChunk(chunk.getPos(),UpgradeData.EMPTY,bounds,registry,null);
            if(HeightBands.SHARE)HeightBands.prepare(registry,control.getSections());
            g.createBiomes(controlState,blender,structures,control).join();
            control.setPersistedStatus(ChunkStatus.BIOMES);
            var refNoise=control.getOrCreateNoiseChunk(c->{throw new AssertionError("missing noise");});
            ((CellGrid.Target)(Object)refNoise).strata$referenceGrid();
            g.fillFromNoise(blender,controlState,structures,control).join();
            control.setPersistedStatus(ChunkStatus.NOISE);
            var fastNoise=chunk.getOrCreateNoiseChunk(c->{throw new AssertionError("missing noise");});
            if(CellScratch.enabled() && !Boolean.getBoolean("strata.noGrid"))
                h.assertTrue(((CellGrid.Target)(Object)fastNoise).strata$reuseBuffers(),"inactive grid");
            for(int i=0;i<chunk.getSections().length;i++){
                var left=chunk.getSections()[i];
                var right=control.getSections()[i];
                for(int k=0;k<4096;k++)
                    if(left.getBlockState(k&15,k>>8,(k>>4)&15)!=right.getBlockState(k&15,k>>8,(k>>4)&15))
                        throw new AssertionError("noise divergence "+i+" "+k);
            }
            g.buildSurface(chunk,new WorldGenerationContext(g,bounds),state,structures,biomes,registry,blender);
            SurfacePass.reference(()->g.buildSurface(control,new WorldGenerationContext(g,bounds),controlState,
                    structures,controlBiomes,registry,blender));
            var cursor=new BlockPos.MutableBlockPos();
            for(int xx=x&~15;xx<(x&~15)+16;xx++)for(int zz=z&~15;zz<(z&~15)+16;zz++){
                for(int yy=-1024;yy<1024;yy++){
                    cursor.set(xx,yy,zz);
                    if(chunk.getBlockState(cursor)!=control.getBlockState(cursor))
                        throw new AssertionError("surface divergence "+cursor);
                }
            }
            System.out.println("SURFACE_PARITY "+chunk.getPos());
            var column=g.getBaseColumn(x,z,bounds,state);
            for(int y:new int[]{-1024,-1023,-512,-97,320,1023}) {
                var expected=y==-1024?Blocks.BEDROCK:y<0?Blocks.DEEPSLATE:Blocks.AIR;
                h.assertTrue(chunk.getBlockState(new BlockPos(x,y,z)).is(expected) && column.getBlock(y).is(expected),"height "+y);
            }
            for(int y=-96;y<-90;y++)h.assertTrue(!chunk.getBlockState(new BlockPos(x,y,z)).is(Blocks.BEDROCK),"old floor");
            chunk.setBlockState(new BlockPos(x,-512,z),Blocks.GOLD_BLOCK.defaultBlockState(),false);
            h.assertTrue(chunk.getBlockState(new BlockPos(x,-512,z)).is(Blocks.GOLD_BLOCK)
                    && chunk.getBlockState(new BlockPos(x,-496,z)).is(Blocks.DEEPSLATE),"shared write");
            int actual=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z);
            int predicted=g.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,bounds,state)-1;
            System.out.println("HEIGHT26 x="+x+" z="+z+" predicted="+predicted+" actual="+actual);
            h.assertTrue(actual==predicted,"surface mismatch "+actual+" vs "+predicted);
        }
        // A road crossing a rigid piece must not win the grade tie.
        var site=new ProtoChunk(new ChunkPos(0,0),UpgradeData.EMPTY,bounds,registry,null);
        var shapes=new Landform.Shape[256];
        java.util.Arrays.fill(shapes,new Landform.Shape(Landform.Kind.BASE,90,90));
        var mask=site.getOrCreateCarvingMask(GenerationStep.Carving.AIR);
        shapes[0]=new Landform.Shape(Landform.Kind.SEA,-153,62);
        Continents.sealSea(mask,shapes,true);
        for(int y=-155;y<=62;y++)h.assertTrue(mask.get(0,y,0),"trench breach "+y);
        h.assertTrue(!mask.get(0,-156,0)&&!mask.get(1,-68,0),"overbroad trench guard");
        shapes[0]=new Landform.Shape(Landform.Kind.BASE,90,90);
        shapes[7+16*8]=new Landform.Shape(Landform.Kind.RIVER,86,89);
        var box=new net.minecraft.world.level.levelgen.structure.BoundingBox(5,101,5,11,108,11);
        var road=new VillageGround.Foot(box,Integer.MIN_VALUE);
        var house=new VillageGround.Foot(box,100);
        site.setPersistedStatus(ChunkStatus.NOISE);
        // A 25-block-thick floating plate. A fixed 14-deep probe would pass.
        for(int y=VillageGround.ROOT;y<=90;y++)
            if(y<=40 || y>=66)site.setBlockState(new BlockPos(8,y,8),Blocks.STONE.defaultBlockState(),false);
        // Next column has lateral support and a real cave. No fill here.
        for(int y=VillageGround.ROOT;y<=90;y++){
            site.setBlockState(new BlockPos(5,y,5),Blocks.STONE.defaultBlockState(),false);
            if(y>=66)site.setBlockState(new BlockPos(6,y,5),Blocks.STONE.defaultBlockState(),false);
        }
        VillageGround.grade(site,List.of(road,house),shapes);
        // Simulate carving that separates the two roof sections after grading.
        for(int z=0;z<16;z++)for(int y=90;y<=100;y++)
            site.setBlockState(new BlockPos(7,y,z),Blocks.AIR.defaultBlockState(),false);
        VillageGround.ground(site,List.of(house,road));
        h.assertTrue(site.getBlockState(new BlockPos(6,60,5)).isAir(),"connected cave filled");
        for(int y=VillageGround.ROOT;y<=100;y++)h.assertTrue(site.getBlockState(new BlockPos(8,y,8)).blocksMotion(),"foundation "+y);
        h.assertTrue(shapes[7+16*8].channel() && site.getBlockState(new BlockPos(7,89,8)).isAir(),"river exclusion");
        h.assertTrue(shapes[0].floor()==90 && shapes[8*16+3].floor()>90 && shapes[8*16+3].floor()<100,"slope");
        System.out.println("VILLAGE27_OK");
        // Exercise first writes on distinct wrappers using the same two templates.
        var decode=new HeightBands.Decode();decode.client=true;
        var packet=new net.minecraft.world.level.chunk.LevelChunkSection(registry);
        var received=HeightBands.receive(packet,decode);
        var repeated=HeightBands.duplicate(received);
        h.assertTrue(HeightBands.canRepeat(received) && received.getBiomes()==packet.getBiomes()
                && repeated.getBiomes() instanceof net.minecraft.world.level.chunk.PalettedContainer<?>
                && repeated.getBiomes()!=received.getBiomes(),"native client palette");
        System.out.println("NATIVE28_OK");
        var initial=new net.minecraft.world.level.chunk.LevelChunkSection(registry).getBiomes();
        var wrappers=new HeightBands.Uniform[128];
        for(int i=0;i<128;i++)wrappers[i]=new HeightBands.Uniform((i&1)==0,initial);
        java.util.stream.IntStream.range(0,128).parallel().forEach(i->{
            if(i%4<2)wrappers[i].setBlockState(0,0,0,Blocks.GOLD_BLOCK.defaultBlockState());
            wrappers[i].recalcBlockCounts();
        });
        for(int i=0;i<128;i++){
            var section=wrappers[i];
            var original=(i&1)==0?Blocks.DEEPSLATE:Blocks.AIR;
            h.assertTrue(section.hasOnlyAir()==(i%4==3),"empty count "+i);
            h.assertTrue(section.getBlockState(0,0,0).is(i%4<2?Blocks.GOLD_BLOCK:original),"isolation "+i);
            if(i%4==2)for(int k=0;k<4096;k++)
                h.assertTrue(section.getBlockState(k&15,k>>8,(k>>4)&15).is(Blocks.DEEPSLATE),"shared stone");
        }
        System.out.println("HEIGHT26_COW_OK");
        var live=level.getServer().getLevel(net.minecraft.resources.ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse("strata:height_check")));
        h.assertTrue(live!=null && live.getMinBuildHeight()==-1024 && live.getMaxBuildHeight()==1024,"dimension");
        verifyBeard(h,live);
        verifySurvey(h,g,state,bounds);
        var c=live.getChunk(0,0);
        System.out.println("LIVE26 "+c.getSectionsCount()+" sections shared="+java.util.Arrays.stream(c.getSections()).filter(HeightBands::canRepeat).count());
        var pos=new BlockPos(2,-700,2);
        var prev=pos.above(16);
        var high=new BlockPos(2,1023,2);
        live.setBlock(pos,Blocks.GOLD_BLOCK.defaultBlockState(),2);
        live.setBlock(high,Blocks.GLASS.defaultBlockState(),2);
        var tag=net.minecraft.world.level.chunk.storage.ChunkSerializer.write(live,c);
        var back=net.minecraft.world.level.chunk.storage.ChunkSerializer.read(live,live.getPoiManager(),new net.minecraft.world.level.chunk.storage.RegionStorageInfo("height26",live.dimension(),"chunk"),c.getPos(),tag);
        h.assertTrue(back.getBlockState(pos).is(Blocks.GOLD_BLOCK)&&back.getBlockState(high).is(Blocks.GLASS)
                &&back.getBlockState(prev).is(Blocks.DEEPSLATE),"readback");
        for(int y=-1024;y<1024;y++) {
            var at=new BlockPos(2,y,2);
            h.assertTrue(back.getBlockState(at)==c.getBlockState(at)&&back.getNoiseBiome(0,y>>2,0).equals(c.getNoiseBiome(0,y>>2,0)),"roundtrip "+y);
        }
        System.out.println("LIVE26 READBACK_OK");
        var site28=DeepStrata.site(live.getSeed(),0,0,true);
        var supply=DeepStrata.local(site28,3,site28.y(),-3);
        live.getChunk(supply.getX()>>4,supply.getZ()>>4);
        h.assertTrue(live.getBlockEntity(supply) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity cache
                && net.minecraft.world.level.storage.loot.BuiltInLootTables.ABANDONED_MINESHAFT.equals(cache.getLootTable()),
                "missing deep supplies");
        System.out.println("SUPPLY28_OK");
        h.succeed();
    }

    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=1200)
    public static void lowlandBanks29(GameTestHelper h){
        var reg=h.getLevel().registryAccess();
        var g=(Continents)reg.registryOrThrow(Registries.WORLD_PRESET)
                .get(ResourceLocation.parse("strata:tall_watershed")).overworld().orElseThrow().generator();
        long seed=1284863595303955787L;
        var state=RandomState.create(g.generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),seed);
        var atlas=new IntegratedAtlas(state,62,seed,g.getBiomeSource(),true);
        // The diagonal channel drops twice within this eight-column
        // transect. Check each wet neighbour as well as the total drop.
        int last=-1;
        for(int x=1445;x<=1452;x++){
            var c=atlas.shape(x,-2136);
            h.assertTrue(c.kind()==Landform.Kind.RIVER && c.wet(),"dry divider at "+x);
            System.out.println("BANK_STAGE29 x="+x+" y="+c.water());
            if(last!=-1)h.assertTrue(last>=c.water() && last-c.water()<=1,"reverse or abrupt step at "+x);
            if(x==1446)h.assertTrue(c.water()==65,"divider stage");
            last=c.water();
        }
        h.assertTrue(last>=64,"excessive total drop");
        for(int center:new int[]{1024,2048}){
            var tile=atlas.tile(center,-2048);
            var t=tile.w().terrain();
            int edges=0,walls=0,longest=0;
            for(var p:t.positions()){
                var a=t.cell(p);
                if(a.y()>76 || tile.w().box().distance(p.x(),p.z())>490)continue;
                for(int k=0;k<4;k++){
                    var q=AtlasTerrain.side(p,k);
                    var c=t.column(q.x(),q.z());
                    if(c.river()||c.bed()!=c.top())continue;
                    edges++;
                    if(c.top()>=a.y()+2)walls++;
                    int n=1;
                    for(;n<32;n++){
                        var o=new OutletSurvey.Pos(p.x()+(k%2==0?0:n),p.z()+(k%2==0?n:0));
                        if(t.cell(o)==null||t.cell(AtlasTerrain.side(o,k))!=null)break;
                    }
                    longest=Math.max(longest,n);
                }
            }
            System.out.println("BANKS29 "+center+" edges="+edges+" walls="+walls+" straight="+longest);
            h.assertTrue(edges>100 && walls*20<edges && longest<30,"sparse channel, steep or straight banks "+center);
        }
        h.succeed();
    }

    private static void verifySurvey(GameTestHelper h,Continents g,RandomState state,
            net.minecraft.world.level.LevelHeightAccessor bounds) {
        int count=0;
        for(int[] point:new int[][]{{-1872,328},{532,1560},{280,-636},{1488,-2136},{-4,-4},{0,0}}) {
            int x0=point[0],z0=point[1];
            var cell=new SurveyCell(g,state,x0,z0);
            try {
                var points=new java.util.ArrayList<Long>();
                for(int i=0;i<32;i++) {
                    int offset=i<16?i:((31-i)*7)&15;
                    points.add(ChunkPos.asLong(x0+(offset&3),z0+(offset>>2)));
                }
                int[] floors=cell.floors(points,bounds.getMinBuildHeight()-1);
                for(int i=0;i<32;i++) {
                    int offset=i<16?i:((31-i)*7)&15;
                    int x=x0+(offset&3),z=z0+(offset>>2);
                    int expected=g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,bounds,state)-1;
                    int actual=g.surveyBed(x,z,bounds,state,floors[i]);
                    h.assertTrue(actual==expected,"shared survey mismatch at "+x+","+z+" "+actual+" vs "+expected);
                    count++;
                }
            } finally {cell.stopInterpolation();}
        }
        System.out.println("SURVEY33_OK "+count);
    }

    private static void verifyBeard(GameTestHelper h,net.minecraft.server.level.ServerLevel live) {
        var joints=new it.unimi.dsi.fastutil.objects.ObjectArrayList<net.minecraft.world.level.levelgen.structure.pools.JigsawJunction>();
        joints.add(new net.minecraft.world.level.levelgen.structure.pools.JigsawJunction(7,-175,3,0,
                net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection.RIGID));
        for(var kind:net.minecraft.world.level.levelgen.structure.TerrainAdjustment.values()) {
            var pieces=new it.unimi.dsi.fastutil.objects.ObjectArrayList<Beardifier.Rigid>();
            pieces.add(new Beardifier.Rigid(new net.minecraft.world.level.levelgen.structure.BoundingBox(0,-80,0,8,-65,8),kind,21));
            pieces.add(new Beardifier.Rigid(new net.minecraft.world.level.levelgen.structure.BoundingBox(1,430,1,5,434,5),kind,-17));
            var raw=new Beardifier(pieces.iterator(),joints.iterator());
            var fast=BoundedBeard.bound(new Beardifier(pieces.iterator(),joints.iterator()),live,pieces.iterator(),joints.iterator());
            h.assertTrue(fast instanceof BoundedBeard,"tall beard bounds");
            for(int y=-1024;y<1024;y++)for(int x=-12;x<=20;x+=4) {
                var point=new DensityFunction.SinglePointContext(x,y,3);
                h.assertTrue(Double.doubleToLongBits(raw.compute(point))==Double.doubleToLongBits(fast.compute(point)),
                        "structure density changed");
            }
        }
    }
}
