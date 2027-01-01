package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.*;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class WatershedSpawnTests {
    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=1200)
    public static void oceanStart(GameTestHelper h) {
        var reg=h.getLevel().registryAccess();
        var g=(Continents)reg.registryOrThrow(Registries.WORLD_PRESET)
                .get(ResourceLocation.parse("strata:watershed_continents")).overworld().orElseThrow().generator();
        long seed=-4891662861754628627L;
        var state=RandomState.create(g.generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),seed);
        g.createState(reg.registryOrThrow(Registries.STRUCTURE_SET).asLookup(),state,seed);
        var origin=new ChunkPos(state.sampler().findSpawnPosition()).getMiddleBlockPosition(0);
        var original=g.waterProfile(state,origin.getX(),origin.getZ(),0);
        System.out.println("ORIGIN22 "+origin+" "+original);
        h.assertTrue(original.wet() && !WatershedSpawn.room(g,state,h.getLevel(),origin),"expected deep ocean");
        var safe=WatershedSpawn.find(g,state,h.getLevel(),origin,p->{
            int x=p.getX(),z=p.getZ();
            var c=TerrainProbe.run(h,g,state,x,z,Landform.Kind.BASE);
            int y=c.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z);
            var pos=new BlockPos(x,y,z);
            return y>=g.getSeaLevel() && c.getBlockState(pos).blocksMotion() && c.getBlockState(pos.above()).isAir()
                    && c.getBlockState(pos.above(2)).isAir()?pos.above():null;
        });
        h.assertTrue(safe!=null,"no dry initial spawn");
        System.out.println("SPAWN22 "+safe);
        var spring=new OutletSurvey.Pos(-2176,3520);
        var terrain=g.atlas(state).tile(spring.x(),spring.z()).w().terrain();
        var bowls=terrain.oases;
        h.assertTrue(bowls.centers.contains(spring),"missing desert headwater");
        long pool=bowls.sand.stream().filter(p->Math.hypot(p.x()-spring.x(),p.z()-spring.z())<=20).count();
        long fringe=bowls.green.stream().filter(p->Math.hypot(p.x()-spring.x(),p.z()-spring.z())<=24).count();
        h.assertTrue(pool>=28 && fringe>0,"missing sandy pool or vegetation");
        var chunk=TerrainProbe.run(h,g,state,spring.x(),spring.z(),Landform.Kind.RIVER);
        var y=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,spring.x(),spring.z());
        h.assertTrue(y==71,"source water stage changed");
        int mouths=terrain.estuaryColumns,shoulders=terrain.supportedBanks();
        var landing=g.atlas(state).tile(safe.getX(),safe.getZ()).w().terrain();
        mouths+=landing.estuaryColumns;
        shoulders+=landing.supportedBanks();
        h.assertTrue(terrain.estuaryColumns>0 && shoulders>0,"missing estuary or bank taper");
        System.out.println("LANDSCAPE22 sand="+pool+" fringe="+fringe+" mouth="+mouths+" shoulder="+shoulders);
        var mouth=g.atlas(state).tile(-1728,2848).w();
        var reference=new RegionalAtlas(AtlasClimate.cached(state.sampler(),62),62,true,true,true)
                .window(mouth.box());
        int shelf=0,cut=0;
        for(int z=2768;z<2928;z++)for(int x=-1808;x< -1648;x++) {
            var before=reference.column(x,z);
            var after=mouth.column(x,z);
            if(before.river() || before.top()>before.bed()) {
                h.assertTrue(before.equals(after),"changed original channel or shelf at "+x+","+z);
                if(!before.river())shelf++;
            } else if(after.river()) {
                cut++;
                h.assertTrue(after.top()==62 && after.bed()<62,"invalid tidal stage");
            }
        }
        h.assertTrue(shelf>1000 && cut>30,"missing marine shelf or landward widening");
        System.out.println("MOUTH23 shelf="+shelf+" cut="+cut);
        h.succeed();
    }
}
