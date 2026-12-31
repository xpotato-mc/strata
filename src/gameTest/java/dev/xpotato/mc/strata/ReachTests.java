package dev.xpotato.mc.strata;
import net.minecraft.gametest.framework.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class ReachTests {
    static final long REPORT=-7401689137358634793L;
    @GameTest(templateNamespace="strata",template="channel")
    public static void coverage(GameTestHelper h) {
        var reg=h.getLevel().registryAccess();
        var presets=reg.registryOrThrow(Registries.WORLD_PRESET);
        var gen=(Continents)presets.get(ResourceLocation.parse("strata:continents")).overworld().orElseThrow().generator();
        var normal=(NoiseBasedChunkGenerator)presets.get(WorldPresets.NORMAL).overworld().orElseThrow().generator();
        var noise=reg.registryOrThrow(Registries.NOISE).asLookup();
        var ops=reg.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        var codec=net.minecraft.world.level.chunk.ChunkGenerator.CODEC;
        var json=codec.encodeStart(ops,gen).getOrThrow();
        json.getAsJsonObject().addProperty("layout",37);
        var old=(Continents)codec.parse(ops,json).getOrThrow();
        int[] levels=new int[49];
        boolean[] active=new boolean[49];
        for(int x=0;x<7;x++) {
            active[21+x]=true;
            levels[21+x]=new int[]{69,68,65,65,67,64,62}[x];
        }
        var raised=Spillway.fill(levels,active,7);
        h.assertTrue(raised[23]==2 && raised[24]==2 && raised[26]==0,"lowest escape sill");
        for(int i=21;i<27;i++) h.assertTrue(levels[i]+raised[i]>=levels[i+1]+raised[i+1],"reverse step");
        var state0=RandomState.create(gen.generatorSettings().value(),noise,REPORT);
        var coast=gen.profile(state0,4889,-132,72,Landform.single(state0.sampler(),4889,-132));
        h.assertTrue(coast.kind()==Landform.Kind.SEA && coast.water()==62,"reported inlet");
        var level=net.minecraft.world.level.LevelHeightAccessor.create(-96,416);
        var cp=new net.minecraft.world.level.ChunkPos(4891>>4,-137>>4);
        var chunk=new net.minecraft.world.level.chunk.ProtoChunk(cp,net.minecraft.world.level.chunk.UpgradeData.EMPTY,level,
                reg.registryOrThrow(Registries.BIOME),null);
        chunk.setPersistedStatus(net.minecraft.world.level.chunk.status.ChunkStatus.NOISE);
        var p=new net.minecraft.core.BlockPos(4889,54,-132);
        chunk.setBlockState(p,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),false);
        TerrainIntegrity.inlet(chunk,new Landform(state0.sampler(),cp.getMinBlockX(),cp.getMinBlockZ(),38),62);
        for(int i=1;i<=8;i++) h.assertTrue(chunk.getFluidState(p.above(i)).isSource(),"dry inlet "+i);
        h.assertTrue(chunk.getBlockState(p.above(9)).isAir(),"elevated sea");
        var counts=new TreeMap<String,int[]>();
        for(var holder:normal.getBiomeSource().possibleBiomes()) counts.put(holder.unwrapKey().orElseThrow().location().getPath(),new int[6]);
        int mode=0;
        for(var g:List.of(normal,old,gen)) {
            for(long seed:new long[]{42,REPORT,-3798231996145433414L,1331092576155797310L}) {
                var state=RandomState.create(g.generatorSettings().value(),noise,seed);
                for(int i=-96;i<=96;i++) for(int j=-96;j<=96;j++) {
                    int k=Math.max(Math.abs(i),Math.abs(j));
                    for(int y:new int[]{17,-9}) {
                        var id=g.getBiomeSource().getNoiseBiome(i*32,y,j*32,state.sampler()).unwrapKey().orElseThrow().location();
                        if(!id.getNamespace().equals("minecraft")) continue;
                        var n=counts.computeIfAbsent(id.getPath(),v->new int[6]);
                        if((y<0)==Set.of("deep_dark","dripstone_caves","lush_caves").contains(id.getPath())) {
                            n[mode]++;
                            if(k<=32)n[mode+3]++;
                        }
                    }
                }
            }
            mode++;
        }
        counts.forEach((k,v)->System.out.println("REACH "+k+" "+Arrays.toString(v)));
        for(var entry:counts.entrySet()) if(entry.getValue()[0]>0)
            h.assertTrue(entry.getValue()[2]>0,"missing biome "+entry.getKey());
        for(String biome:List.of("snowy_plains","snowy_taiga","frozen_river","deep_frozen_ocean","ice_spikes","taiga"))
            h.assertTrue(counts.get(biome)[5]>0,"no near sample "+biome);
        System.out.println("REACH_OK biomes="+counts.size());
        h.succeed();
    }
}
