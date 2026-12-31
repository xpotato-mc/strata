package dev.xpotato.mc.strata;

import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class CaveRegionTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void depth(GameTestHelper h) {
        var level=h.getLevel();
        var reg=level.registryAccess();
        var preset=reg.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.parse("strata:continents"));
        var gen=(Continents)preset.overworld().orElseThrow().generator();
        var ops=reg.createSerializationContext(JsonOps.INSTANCE);
        var data=ChunkGenerator.CODEC.encodeStart(ops,gen).getOrThrow().getAsJsonObject();
        var src=(TropicalShelf)ChunkGenerator.CODEC.parse(ops,data).getOrThrow().getBiomeSource();
        data.getAsJsonObject("biome_source").remove("caves");
        // Compare the same river routing with only the cave overlay removed.
        var noCaves=(TropicalShelf)ChunkGenerator.CODEC.parse(ops,data).getOrThrow().getBiomeSource();
        data.addProperty("layout",23);
        var old=(TropicalShelf)ChunkGenerator.CODEC.parse(ops,data).getOrThrow().getBiomeSource();
        var caves=src.caves.orElseThrow();
        var biomes=reg.registryOrThrow(Registries.BIOME);
        for(var b:caves.all().toList()) {
            h.assertTrue(b.is(BiomeTags.IS_OVERWORLD) && src.possibleBiomes().contains(b)
                    && !old.possibleBiomes().contains(b),"registration "+b);
            var rows=b.value().getMobSettings().getMobs(SpawnSettings.AQUATIC).unwrap();
            h.assertTrue(rows.stream().anyMatch(r->r.type==MarineLife.Species.OLM.type.get())
                    ==(b.equals(caves.lake()) || b.equals(caves.limestone())),"olm habitat "+b);
        }
        var state=RandomState.create(gen.generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),42);
        var sampler=state.sampler();
        var missing=new java.util.HashSet<>(caves.all().toList());
        var rng=new java.util.Random(41660);
        for(int i=0;i<32000 && (i<512 || !missing.isEmpty());i++) {
            int x=rng.nextInt(-64000,64000),z=rng.nextInt(-64000,64000);
            for(int y:new int[]{-13,-9,-6,0,4,9,16}) {
                var b=src.getNoiseBiome(x,y,z,sampler);
                var before=noCaves.getNoiseBiome(x,y,z,sampler);
                if(y<=8) h.assertTrue(before.equals(old.getNoiseBiome(x,y,z,sampler)),"legacy cave baseline");
                if(b.equals(before)) continue;
                h.assertTrue(y>=-12 && y<=8 && CaveFeatures.member(caves,b) && !before.is(Biomes.DEEP_DARK)
                        && !before.is(Biomes.DRIPSTONE_CAVES) && !before.is(Biomes.LUSH_CAVES)
                        && !before.is(BiomeTags.IS_OCEAN),"protected "+before+" at "+y);
                if(missing.remove(b)) System.out.println("STRATA_CAVE_SITE "+b.unwrapKey().orElseThrow().location()
                        +" seed=42 x="+x*4+" y="+y*4+" z="+z*4);
            }
        }
        h.assertTrue(missing.isEmpty(),"unreachable "+missing);
        var pos=new ChunkPos(-3,4);
        var p=pos.getMiddleBlockPosition(-12);
        for(var b:caves.all().toList()) {
            var c=new ProtoChunk(pos,UpgradeData.EMPTY,level,biomes,null);
            c.setPersistedStatus(ChunkStatus.NOISE);
            for(var a:BlockPos.betweenClosed(p.offset(-6,-3,-6),p.offset(6,-1,6)))
                c.setBlockState(a,Blocks.STONE.defaultBlockState(),false);
            h.assertTrue(!CaveFeatures.place(c,p.east(2),caves,b,2,true,true),"edge");
            if(b.equals(caves.lake()) || b.equals(caves.volcanic())) {
                for(var obstacle:java.util.List.of(Blocks.IRON_ORE,Blocks.LAVA,Blocks.CHEST,Blocks.CAVE_AIR)) {
                    var q=p.east(3).below();
                    c.setBlockState(q,obstacle.defaultBlockState(),false);
                    h.assertTrue(!CaveFeatures.place(c,p,caves,b,2,true,true) && c.getBlockState(q).is(obstacle)
                            && c.getBlockState(p.below()).is(Blocks.STONE),"shell "+obstacle);
                    c.setBlockState(q,Blocks.STONE.defaultBlockState(),false);
                }
            }
            if(b.equals(caves.fungal()) || b.equals(caves.lake()))
                h.assertTrue(!CaveFeatures.place(c,p,caves,b,2,false,false),"config gate");
            h.assertTrue(CaveFeatures.place(c,p,caves,b,2,true,true),"place "+b);
            if(b.equals(caves.lake())) h.assertTrue(c.getBlockState(p.below(2)).is(Blocks.WATER)
                    && c.getBlockState(p.below(3)).is(Geology.KARST.block.get()),"pool");
            if(b.equals(caves.crystal())) h.assertTrue(c.getBlockState(p.above(5)).is(Blocks.AMETHYST_BLOCK),"spire");
            if(b.equals(caves.fungal())) h.assertTrue(c.getBlockState(p.below()).is(Blocks.MYCELIUM),"fungi");
            if(b.equals(caves.volcanic())) h.assertTrue(c.getBlockState(p.below()).is(Blocks.SMOOTH_BASALT),"tube");
            if(b.equals(caves.limestone())) h.assertTrue(c.getBlockState(p.above()).is(Blocks.POINTED_DRIPSTONE),"limestone");
        }
        // Noise and surface passes at seed 42. These sites were found by searching natural
        // openings, independently of the flat fixtures. No world chunks are requested here.
        record Site(BlockPos point,net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome,
                    net.minecraft.world.level.block.Block marker) {}
        for(var site:java.util.List.of(
                new Site(new BlockPos(120230,-31,58104),caves.crystal(),Blocks.AMETHYST_BLOCK),
                new Site(new BlockPos(-110682,-8,21286),caves.limestone(),Blocks.POINTED_DRIPSTONE),
                new Site(new BlockPos(67702,17,69782),caves.fungal(),Blocks.MYCELIUM),
                new Site(new BlockPos(67990,-11,-35646),caves.lake(),Geology.KARST.block.get()),
                new Site(new BlockPos(-71879,-42,53521),caves.volcanic(),Blocks.SMOOTH_BASALT))) {
            var q=site.point();
            var chunk=TerrainProbe.run(h,gen,state,q.getX(),q.getZ(),Landform.Kind.BASE);
            h.assertTrue(chunk.getNoiseBiome(q.getX()>>2,q.getY()>>2,q.getZ()>>2).equals(site.biome())
                    && !chunk.getBlockState(q).is(site.marker()),"natural base "+q);
            CaveFeatures.decorate(chunk,42L,caves);
            h.assertTrue(chunk.getBlockState(q).is(site.marker()),"natural decoration "+q);
        }
        System.out.println("STRATA_CAVE_REGIONS_OK");
        h.succeed();
    }
}
