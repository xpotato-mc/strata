package dev.xpotato.mc.strata;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;

final class FjordTests {
    static void check(GameTestHelper h,Continents g,Continents old,RandomState state,long seed) {
        var sampler=state.sampler();
        var rng=new java.util.Random(37281);
        int found=0,bestPair=0;
        for(int n=0;n<120000 && found<3;n++) {
            int a=rng.nextInt(-512,512)*1024,b=rng.nextInt(-512,512)*1024;
            var f=Fjord.at(sampler,a,b);
            if(f==null) continue;
            int min=999;
            for(int t=-352;t<=304;t++) for(int side=-24;side<=24;side++) {
                int x=f.worldX(t,side),z=f.worldZ(t,side);
                var p=network(single(sampler,x,z));
                var shape=g.profile(state,x,z,96,p);
                if(shape.kind()!=Kind.SEA || shape.water()!=62 || shape.floor()>42) h.assertTrue(false,
                        "fjord obstruction "+f+" "+t+" "+side+" "+shape);
                min=Math.min(min,62-shape.floor());
                if(side==0 && (x%16==0 || z%16==0)) {
                    var grid=new Landform(sampler,x&~15,z&~15,g.layout);
                    h.assertTrue(grid.column(x&15,z&15,96,62).equals(shape),"fjord seam");
                }
            }
            h.assertTrue(f.overlaps(new Cataract(f.x(),f.z(),1,0,70,35,26))
                    && !f.overlaps(new Cataract(f.x()+1024,f.z(),1,0,70,35,26)),"cataract exclusion");
            var dry=new Shape(Kind.BASE,76,76);
            var river=new Shape(Kind.RIVER,60,65);
            var pt=network(single(sampler,f.x(),f.z()));
            h.assertTrue(f.apply(f.x(),f.z(),pt,river,62)==river,"river protection");
            h.assertTrue(!old.profile(state,f.x(),f.z(),96,pt).equals(g.profile(state,f.x(),f.z(),96,pt)),"layout gate");
            for(int s:new int[]{-100,100}) {
                var wall=f.apply(f.worldX(0,s),f.worldZ(0,s),pt,dry,62);
                h.assertTrue(wall.floor()>96 && wall.form()==Erosion.Form.CLIFF,"fjord shoulder");
                int x=f.worldX(0,s),z=f.worldZ(0,s);
                var box=new net.minecraft.world.level.levelgen.structure.BoundingBox(x-3,80,z-3,x+3,90,z+3);
                h.assertTrue(Continents.protect(wall,76,x,z,box).floor()<box.minY(),"rock over structure");
            }
            for(int t:new int[]{-432,408})
                h.assertTrue(f.apply(f.worldX(t,0),f.worldZ(t,0),pt,dry,62)==dry,"fjord ends");
            int actual=999,pair=0;
            for(int t=-352;t<=304;t+=16) {
                int x=f.worldX(t,0),z=f.worldZ(t,0);
                var chunk=TerrainProbe.run(h,g,state,x,z,Kind.SEA);
                int floor=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z);
                int water=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z);
                actual=Math.min(actual,62-floor);
                h.assertTrue(floor<=42 && water>=62 && !chunk.getBlockState(new net.minecraft.core.BlockPos(x,58,z)).getFluidState().isEmpty(),
                        "generated fjord "+t+" "+floor+" "+water);
            }
            for(int t=96;t<=288;t+=32) {
                int low=999;
                for(int s:new int[]{-100,100}) {
                    int x=f.worldX(t,s),z=f.worldZ(t,s);
                    var bank=TerrainProbe.run(h,g,state,x,z,Kind.SHORE);
                    low=Math.min(low,bank.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z)-62);
                }
                pair=Math.max(pair,low);
            }
            bestPair=Math.max(bestPair,pair);
            com.mojang.logging.LogUtils.getLogger().info("FJORD_OK seed={} site={} minimum={} mouth={},{} head={},{} sampledDepth={} pairedRelief={}",
                    seed,f,min,f.worldX(-352,0),f.worldZ(-352,0),f.worldX(304,0),f.worldZ(304,0),actual,pair);
            found++;
        }
        h.assertTrue(bestPair>=32,"missing high banks "+bestPair);
        h.assertTrue(found==3,"insufficient fjord sites "+found);
    }
}
