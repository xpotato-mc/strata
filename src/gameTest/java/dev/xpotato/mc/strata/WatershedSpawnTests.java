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
        int shelf=0,cut=0,sand=0,deep=0;
        for(int z=2768;z<2928;z++)for(int x=-1808;x< -1648;x++) {
            var before=reference.column(x,z);
            var after=mouth.column(x,z);
            if(before.river() || before.top()>before.bed()) {
                h.assertTrue(before.equals(after),"changed original channel or shelf at "+x+","+z);
                if(!before.river())shelf++;
            } else if(after.river()) {
                cut++;
                if(mouth.terrain().oases.tidalSand.contains(new OutletSurvey.Pos(x,z)))sand++;
                if(after.bed()<61)deep++;
                h.assertTrue(after.top()==62 && after.bed()<62,"invalid tidal stage");
            }
        }
        h.assertTrue(shelf>1000 && cut>30,"missing marine shelf or landward widening");
        h.assertTrue(sand>0 && deep>0,"missing sand or deeper flank");
        System.out.println("MOUTH23 shelf="+shelf+" cut="+cut);
        h.succeed();
    }

    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=2400)
    public static void springSites(GameTestHelper h) {
        var reg=h.getLevel().registryAccess();
        var g=(Continents)reg.registryOrThrow(Registries.WORLD_PRESET)
                .get(ResourceLocation.parse("strata:watershed_continents")).overworld().orElseThrow().generator();
        record Sample(long seed,int x,int z,SpringBowls.Style style) {}
        for(var s:java.util.List.of(
                new Sample(42,64,-832,SpringBowls.Style.MESA),
                new Sample(42,832,960,SpringBowls.Style.WOODS),
                new Sample(42,832,832,SpringBowls.Style.SNOW),
                new Sample(42,192,64,SpringBowls.Style.ROCK),
                new Sample(-5080052278462367133L,704,128,SpringBowls.Style.JUNGLE),
                new Sample(4993134318917478869L,-832,-128,SpringBowls.Style.MEADOW),
                new Sample(4993134318917478869L,1472,-1152,SpringBowls.Style.FEN))) {
            var state=RandomState.create(g.generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),s.seed);
            g.createState(reg.registryOrThrow(Registries.STRUCTURE_SET).asLookup(),state,s.seed);
            var t=g.atlas(state).tile(s.x,s.z).w().terrain();
            var head=new OutletSurvey.Pos(s.x,s.z);
            var type=t.oases.basins.get(head);
            var chunk=TerrainProbe.run(h,g,state,s.x,s.z,Landform.Kind.RIVER);
            int floor=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,s.x,s.z);
            int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,s.x,s.z);
            var bed=chunk.getBlockState(new BlockPos(s.x,floor,s.z));
            System.out.println("SOURCE24 "+s+" actual="+type+" floor="+bed+" depth="+(top-floor));
            h.assertTrue(type==s.style,"unexpected spring "+s+" got "+type);
            h.assertTrue(top==t.cell(head).y() && top>floor && bed.blocksMotion(),"dry or raised headwater");
            h.assertTrue(!bed.is(net.minecraft.world.level.block.Blocks.GRAVEL),"generic floor");
        }
        h.succeed();
    }

    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=2400)
    public static void bankSections(GameTestHelper h) {
        var reg=h.getLevel().registryAccess();
        var g=(Continents)reg.registryOrThrow(Registries.WORLD_PRESET)
                .get(ResourceLocation.parse("strata:watershed_continents")).overworld().orElseThrow().generator();
        long seed=8820207447823036703L;
        var state=RandomState.create(g.generatorSettings().value(),reg.registryOrThrow(Registries.NOISE).asLookup(),seed);
        g.createState(reg.registryOrThrow(Registries.STRUCTURE_SET).asLookup(),state,seed);
        var tile=g.atlas(state).tile(281,-635);
        var w=tile.w();
        int asymmetric=0,wall=0;
        for(int z=-675;z<=-545;z++) {
            int lo=245,hi=350;
            while(lo<hi && !w.column(lo,z).river())lo++;
            while(hi>lo && !w.column(hi,z).river())hi--;
            h.assertTrue(hi-lo>=9,"pinched section "+z);
            int diff=0;
            for(int x=lo;x<=hi;x++) {
                var c=w.column(x,z);var b=w.column(lo+hi-x,z);
                h.assertTrue(c.river() && c.bed()<c.top(),"dry rib "+x+" "+z);
                diff+=Math.abs((c.top()-c.bed())-(b.top()-b.bed()));
            }
            if(diff>=hi-lo)asymmetric++;
            if(w.column(lo-1,z).bed()>=w.column(lo,z).top()+2)wall++;
            if(w.column(hi+1,z).bed()>=w.column(hi,z).top()+2)wall++;
        }
        System.out.println("BANK25 offCentre="+asymmetric+" walls="+wall);
        h.assertTrue(asymmetric>35 && wall<130,"uniform trapezoidal channel");
        h.assertTrue(w.column(281,-635).top()==66 && w.column(282,-629).top()==65,"altered step");
        TerrainProbe.checkSeal(h,g,state,281,-635);
        TerrainProbe.checkSeal(h,g,state,114,-1030);
        TerrainProbe.checkSeal(h,g,state,592,-2078);
        var diagonal=g.atlas(state).tile(-1870,329).w().terrain();
        int isolated=0,painted=0;
        for(var p:diagonal.bankRelief.columns.keySet()) {
            if(Math.abs(p.x()+1870)>180 || Math.abs(p.z()-329)>160)continue;
            painted++;
            boolean joined=false;
            for(int k=0;k<4;k++)
                if(diagonal.bankRelief.columns.containsKey(AtlasTerrain.side(p,k)))joined=true;
            if(!joined)isolated++;
        }
        int min=999,max=-999;
        for(int z=336;z<=480;z+=8) {
            int x=-1536-z,sum=0,n=0;
            for(int i=x-36;i<=x+36;i++)if(diagonal.cell(new OutletSurvey.Pos(i,z))!=null) {
                sum+=i-x;n++;
            }
            h.assertTrue(n>0,"missing diagonal channel");
            min=Math.min(min,sum/n);max=Math.max(max,sum/n);
        }
        System.out.println("DIAGONAL25 painted="+painted+" isolated="+isolated+" spread="+(max-min));
        h.assertTrue(painted>50 && isolated==0 && max-min>=10,"checkerboard or straight reach");
        h.succeed();
    }
}
