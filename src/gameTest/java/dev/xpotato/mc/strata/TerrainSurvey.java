package dev.xpotato.mc.strata;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Opt-in survey. Never runs in the distributed mod. */
final class TerrainSurvey {
    static void run(GameTestHelper h,Continents generator) {
        boolean full="1".equals(System.getenv("STRATA_SURVEY"));
        var level=h.getLevel();
        var vanilla=new NoiseBasedChunkGenerator(generator.getBiomeSource(),generator.base);
        try {
            var dir=Files.createDirectories(Path.of("survey"));
            if(full) for(long seed:new long[]{42,-731,20261227}) {
                var state=RandomState.create(level.registryAccess().asGetterLookup(),NoiseGeneratorSettings.LARGE_BIOMES,seed);
                var changed=RandomState.create(generator.generatorSettings().value(),level.registryAccess().registryOrThrow(Registries.NOISE).asLookup(),seed);
                int cx=0,cz=0,best=Integer.MAX_VALUE;
                try(var file=Files.newBufferedWriter(dir.resolve(seed+".csv"))) {
                    file.write("x,z,base,floor,top,kind,base_sea,belt\n");
                    long t=System.nanoTime();
                    for(int z=-8192;z<8192;z+=128) for(int x=-8192;x<8192;x+=128) {
                        int base=vanilla.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,state)-1;
                        int terrain=vanilla.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,changed)-1;
                        var point=Landform.network(Landform.Point.sample(changed.sampler(),x,z));
                        var shape=Landform.shape(point,terrain,62,true);
                        boolean ocean=base<62 && Landform.Point.sample(state.sampler(),x,z).coast()<-.22;
                        if(((x+z)&1023)==0)
                            h.assertTrue(shape.floor()==generator.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,changed)-1,"survey floor");
                        int distance=x*x+z*z;
                        if(shape.kind()==Landform.Kind.RIVER && distance<best) {
                            best=distance; cx=x; cz=z;
                        }
                        file.write(x+","+z+","+base+","+shape.floor()+","+shape.water()+","+shape.kind()+","+ocean+","+Belts.kind(shape,point)+"\n");
                    }
                    com.mojang.logging.LogUtils.getLogger().info("SURVEY seed={} gridMs={}",seed,(System.nanoTime()-t)/1000000);
                }
                h.assertTrue(best<Integer.MAX_VALUE,"river sample");
                // Channel membership and stage do not use the input ground height.
                try(var file=Files.newBufferedWriter(dir.resolve(seed+"-channel.csv"))) {
                    file.write("x,z,water\n");
                    for(int z=cz-512;z<cz+512;z+=16) for(int x=cx-512;x<cx+512;x+=16) {
                        var grid=new Landform(changed.sampler(),x,z,true);
                        for(int b=0;b<16;b++) for(int a=0;a<16;a++) {
                            var s=Landform.shape(grid.at(a,b),75,62,true);
                            if(s.channel()) file.write((x+a)+","+(z+b)+","+s.water()+"\n");
                        }
                    }
                }
            }
            var state=RandomState.create(level.registryAccess().asGetterLookup(),NoiseGeneratorSettings.LARGE_BIOMES,42);
            var changed=RandomState.create(generator.generatorSettings().value(),level.registryAccess().registryOrThrow(Registries.NOISE).asLookup(),42);
            try(var file=Files.newBufferedWriter(dir.resolve("timing.csv"))) {
                file.write("pair,x,z,mode,through_surface_us,surface_us,biomes_us,noise_us,lookups,computed\n");
                int[][] sites={{40245,-29961},{-49948,47947},{27326,3226},{27896,48672},{55766,55378},{25161,32868},{-3583,1532}};
                for(int i=-4;i<28;i++) {
                    int[] site=sites[Math.floorMod(i,7)];
                    int x=site[0]+16*Math.floorDiv(i,7),z=site[1];
                    for(int j=0;j<2;j++) {
                        boolean custom=((i+j)&1)==0;
                        var result=measure(h,custom?generator:vanilla,custom?changed:state,x,z);
                        if(i>=0) file.write(i+","+x+","+z+","+(custom?"strata":"vanilla")+","+result+"\n");
                    }
                }
            }
        } catch(IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    private static String measure(GameTestHelper h,NoiseBasedChunkGenerator gen,RandomState state,int x,int z) {
        var level=h.getLevel();
        var reg=level.registryAccess().registryOrThrow(Registries.BIOME);
        var chunk=new ProtoChunk(new ChunkPos(x>>4,z>>4),UpgradeData.EMPTY,level,reg,null);
        var structures=new StructureManager(level,level.getServer().getWorldData().worldGenOptions(),null) {
            @Override public List<StructureStart> startsForStructure(ChunkPos pos,Predicate<Structure> filter) {
                return List.of();
            }
        };
        var blender=Blender.empty();
        long t=System.nanoTime();
        gen.createBiomes(state,blender,structures,chunk).join();
        chunk.setPersistedStatus(ChunkStatus.BIOMES);
        long noise=System.nanoTime();
        gen.fillFromNoise(blender,state,structures,chunk).join();
        chunk.setPersistedStatus(ChunkStatus.NOISE);
        // Production reads precomputed biomes. Emulate that without loading neighbour chunks.
        var cache=new java.util.HashMap<Long,net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>>();
        int[] lookups={0};
        var biomes=new BiomeManager((a,b,c)->{
            lookups[0]++;
            if((a>>2)==(x>>4) && (c>>2)==(z>>4)) return chunk.getNoiseBiome(a,b,c);
            long key=net.minecraft.core.BlockPos.asLong(a,b,c);
            return cache.computeIfAbsent(key,k->gen.getBiomeSource().getNoiseBiome(a,b,c,state.sampler()));
        },BiomeManager.obfuscateSeed(42L));
        long surface=System.nanoTime();
        gen.buildSurface(chunk,new WorldGenerationContext(gen,level),state,structures,biomes,reg,blender);
        long end=System.nanoTime();
        return (end-t)/1000+","+(end-surface)/1000+","+(noise-t)/1000+","+(surface-noise)/1000
                +","+lookups[0]+","+cache.size();
    }
}
