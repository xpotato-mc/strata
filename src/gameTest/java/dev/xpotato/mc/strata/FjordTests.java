package dev.xpotato.mc.strata;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;

final class FjordTests {
    static void check(GameTestHelper h,Continents g,Continents old,RandomState state) {
        var sampler=state.sampler();
        var rng=new java.util.Random(37281);
        int found=0;
        for(int n=0;n<120000 && found<3;n++) {
            int a=rng.nextInt(-512,512)*1024,b=rng.nextInt(-512,512)*1024;
            var f=Fjord.at(sampler,a,b);
            if(f==null) continue;
            int min=999;
            for(int t=-352;t<=304;t++) for(int side=-24;side<=24;side++) {
                int x=f.worldX(t,side),z=f.worldZ(t,side);
                var p=network(single(sampler,x,z));
                var shape=g.profile(state,x,z,96,p);
                h.assertTrue(shape.kind()==Kind.SEA && shape.water()==62 && shape.floor()<=42,
                        "fjord obstruction "+f+" "+t+" "+side+" "+shape);
                min=Math.min(min,62-shape.floor());
                if(side==0 && (x%16==0 || z%16==0)) {
                    var grid=new Landform(sampler,x&~15,z&~15,21);
                    h.assertTrue(grid.column(x&15,z&15,96,62).equals(shape),"fjord seam");
                }
            }
            var dry=new Shape(Kind.BASE,76,76);
            var river=new Shape(Kind.RIVER,60,65);
            var pt=network(single(sampler,f.x(),f.z()));
            h.assertTrue(f.apply(f.x(),f.z(),pt,river,62)==river,"river protection");
            h.assertTrue(!old.profile(state,f.x(),f.z(),96,pt).equals(g.profile(state,f.x(),f.z(),96,pt)),"layout gate");
            for(int s:new int[]{-100,100}) {
                var wall=f.apply(f.worldX(0,s),f.worldZ(0,s),pt,dry,62);
                h.assertTrue(wall.floor()>96 && wall.form()==Erosion.Form.CLIFF,"fjord shoulder");
            }
            for(int t:new int[]{-432,408})
                h.assertTrue(f.apply(f.worldX(t,0),f.worldZ(t,0),pt,dry,62)==dry,"fjord ends");
            if(found==0) for(int t:new int[]{-352,-254,0,304}) {
                int x=f.worldX(t,0),z=f.worldZ(t,0);
                var chunk=TerrainProbe.run(h,g,state,x,z,Kind.SEA);
                int floor=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z);
                int water=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z);
                h.assertTrue(floor<=42 && water>=62 && !chunk.getBlockState(new net.minecraft.core.BlockPos(x,58,z)).getFluidState().isEmpty(),
                        "generated fjord "+t+" "+floor+" "+water);
            }
            com.mojang.logging.LogUtils.getLogger().info("FJORD_OK seed=42 site={} minimum={} mouth={},{} head={},{}",
                    f,min,f.worldX(-352,0),f.worldZ(-352,0),f.worldX(304,0),f.worldZ(304,0));
            found++;
        }
        h.assertTrue(found==3,"insufficient fjord sites "+found);
    }
}
