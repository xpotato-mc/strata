package dev.xpotato.mc.strata;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class ParityTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void downstream(GameTestHelper h) {
        var reg=h.getLevel().registryAccess();
        var preset=reg.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.parse("strata:continents"));
        var g=(Continents)preset.overworld().orElseThrow().generator();
        int total=0,changed=0,routed=0,cross=0;
        for(long seed:new long[]{42,ReachTests.REPORT,-3798231996145433414L,1331092576155797310L}) {
            var state=net.minecraft.world.level.levelgen.RandomState.create(g.generatorSettings().value(),
                    reg.registryOrThrow(Registries.NOISE).asLookup(),seed);
            var climate=state.sampler();
            var rng=new Random(seed);
            int found=0;
            for(int i=0;i<24000 && found<40;i++) {
                int a=rng.nextInt(-600,600)*16,b=rng.nextInt(-600,600)*16;
                var pt=Landform.Point.sample(climate,a+8,b+8);
                if(pt.coast()<.13 || Math.abs(pt.valley())>.03) continue;
                var grid=new Landform(climate,a,b,38);
                var old=new Landform(climate,a,b,37);
                var cols=new Landform.Shape[256];
                for(int k=0;k<256;k++) cols[k]=grid.column(k%16,k/16,75,62);
                found++;
                for(int k=0;k<256;k++) {
                    var here=cols[k];
                    if(here.kind()!=Landform.Kind.RIVER) continue;
                    total++;
                    int x=k%16,z=k/16;
                    int delta=here.water()-old.column(x,z,75,62).water();
                    h.assertTrue(delta>=0 && delta<=3,"unbounded change");
                    if(delta!=0) changed++;
                    var route=Channels.route(grid,cols,x,z,62);
                    if(route==null) continue;
                    int nx=x+route.downstream().getStepX(),nz=z+route.downstream().getStepZ();
                    boolean border=nx<0 || nx>=16 || nz<0 || nz>=16;
                    // Compare the same historical layout on both sides of a seam.
                    var next=border?new Landform(climate,(a+nx)&~15,(b+nz)&~15,38).column(nx&15,nz&15,75,62):cols[nx+16*nz];
                    h.assertTrue(next.channel() && (next.water()<here.water() ||
                            next.water()==here.water() && Landform.single(climate,a+nx,b+nz).coast()<grid.at(x,z).coast()),
                            "reverse current "+seed+" "+(a+x)+" "+(b+z));
                    routed++;
                    if(border) cross++;
                }
            }
        }
        System.out.println("DOWNSTREAM total="+total+" adjusted="+changed+" routed="+routed+" cross="+cross);
        h.assertTrue(changed>0 && cross>0,"no adjusted river or seam");
        h.succeed();
    }
    @GameTest(templateNamespace="strata",template="channel")
    public static void eligibility(GameTestHelper h) {
        var reg=h.getLevel().registryAccess();
        var presets=reg.registryOrThrow(Registries.WORLD_PRESET);
        var continents=presets.get(ResourceLocation.parse("strata:continents")).overworld().orElseThrow().generator();
        var normal=presets.get(WorldPresets.NORMAL).overworld().orElseThrow().generator();
        var expected=normal.getBiomeSource().possibleBiomes();
        var provided=continents.getBiomeSource().possibleBiomes();
        h.assertTrue(provided.containsAll(expected),"missing overworld biome");
        var features=new HashSet<Object>();
        var mobs=new HashSet<Object>();
        for(Holder<Biome> biome:expected) {
            var settings=continents.getBiomeGenerationSettings(biome);
            for(var step:normal.getBiomeGenerationSettings(biome).features()) for(var feature:step) {
                h.assertTrue(settings.hasFeature(feature.value()),"lost placed feature "+feature.unwrapKey());
                features.add(feature);
            }
            for(var cat:MobCategory.values()) for(var entry:biome.value().getMobSettings().getMobs(cat).unwrap())
                mobs.add(entry.type);
        }
        int structures=0;
        for(var structure:reg.registryOrThrow(Registries.STRUCTURE)) {
            if(expected.stream().noneMatch(structure.biomes()::contains)) continue;
            h.assertTrue(provided.stream().anyMatch(structure.biomes()::contains),"lost structure biome");
            structures++;
        }
        System.out.println("PARITY_OK biomes="+expected.size()+" features="+features.size()+" listedMobs="+mobs.size()+" structures="+structures);
        h.succeed();
    }
}
