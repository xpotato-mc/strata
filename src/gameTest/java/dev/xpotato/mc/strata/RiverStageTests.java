package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;

final class RiverStageTests {
    static void check(GameTestHelper h,Continents gen) {
        var high=new Shape(Kind.RIVER,59,63);
        var bench=new RiverStage((x,z)->x<8?62:63);
        var hump=new RiverStage((x,z)->Math.abs(x-8)<6?63:62);
        var separate=new RiverStage((x,z)->x==4?0:x<4?62:63);
        h.assertTrue(bench.limit(high,8,8,62).equals(high),"upstream step lost");
        h.assertTrue(hump.limit(high,8,8,62).equals(new Shape(Kind.RIVER,58,62)),"raised ribbon");
        h.assertTrue(separate.limit(high,8,8,62).equals(high),"crossed dry divide");
        var noise=h.getLevel().registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        long seed=-5080052278462367133L;
        var sampler=RandomState.create(gen.generatorSettings().value(),noise,seed).sampler();
        int fixed=0;
        for(int[] section:new int[][]{{290,-246,-236},{183,-575,-561}}) {
            int z=section[0];
            for(int x=section[1];x<=section[2];x++) {
                var grid=new Landform(sampler,x&~15,z&~15,gen.layout);
                var s=grid.column(x&15,z&15,75,62);
                var old=new Landform(sampler,x&~15,z&~15,42).column(x&15,z&15,75,62);
                h.assertTrue(s.wet() && s.water()==62 && s.water()-s.floor()==old.water()-old.floor(),
                        "waterline "+x+" "+z);
                if(old.water()==63) fixed++;
                if((x&15)==0) {
                    var left=new Landform(sampler,x-16,z&~15,gen.layout);
                    h.assertTrue(left.localNeighbour(16,z&15,62).water()==s.water(),"flow seam");
                }
            }
        }
        h.assertTrue(fixed==11,"incorrect reference river");
        // An unmodified vanilla sea column is encoded as BASE, not a dry
        // terrace. Check both the coastal bank and the plan's channel core.
        var state=RandomState.create(gen.generatorSettings().value(),noise,seed);
        var bounds=net.minecraft.world.level.LevelHeightAccessor.create(-96,416);
        for(int z:new int[]{2076,2096,2116}) {
            var col=gen.getBaseColumn(1283,z,bounds,state);
            var floor=gen.getBaseHeight(1283,z,net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG,bounds,state)-1;
            h.assertTrue(floor<=48 && col.getBlock(floor).blocksMotion(),"ocean sill "+z+" "+floor);
            for(int y=floor+1;y<=62;y++)
                h.assertTrue(col.getBlock(y).getFluidState().is(net.minecraft.tags.FluidTags.WATER),"missing sea "+z+" "+y);
        }
        int arms=0,changed=0;
        for(int a=1552;a<1712;a+=16) for(int b=1920;b<2080;b+=16) {
            var window=Mainstem.window(sampler,a,b,true);
            for(int x=a;x<a+16;x++) for(int z=b;z<b+16;z++) {
                var old=window.cross(x,z);
                if(old==null || old.radius()!=3.25 || old.offset()>4) continue;
                var c=window.cross(x,z,true);
                h.assertTrue(c!=null && c.radius()>=3.25,"tributary narrowed");
                if(old.offset()<=.55) {
                    arms++;
                    h.assertTrue(c.offset()<c.radius(),"disconnected tributary "+x+" "+z);
                }
                if((old.offset()<old.radius())!=(c.offset()<c.radius())) changed++;
            }
        }
        h.assertTrue(arms>30 && changed>30,"missing taiga bends "+arms+" "+changed);
        System.out.println("TAIGA_BENDS_OK core="+arms+" changed="+changed);
        var cold=RandomState.create(gen.generatorSettings().value(),noise,3153243115628326228L).sampler();
        var basin=Mainstem.lookup(cold,0,-4096,true,true,true,true);
        h.assertTrue(basin.length>1180 && basin.springs.stream().anyMatch(s->s.x()==-448 && s.z()==128),
                "lost jungle headwater");
        int oldSteps=0,max=0;
        for(int layout:new int[]{43,44}) {
            var cells=new Shape[80*96];
            for(int a=0;a<80;a+=16) for(int b=0;b<96;b+=16) {
                var grid=new Landform(cold,a-544,b+2528,layout);
                for(int x=0;x<16;x++) for(int z=0;z<16;z++)
                    cells[a+x+80*(b+z)]=grid.column(x,z,95,62);
            }
            for(int k=0;k<cells.length;k++) if(cells[k].kind()==Kind.GORGE) {
                for(int next:new int[]{k%80==79?k:k+1,k+80}) {
                    if(next>=cells.length || cells[next].kind()!=Kind.GORGE) continue;
                    int d=Math.abs(cells[k].water()-cells[next].water());
                    if(layout==43 && d>=5) oldSteps++;
                    if(layout==44) max=Math.max(max,d);
                }
            }
        }
        h.assertTrue(oldSteps>0 && max<=1,"snowy gorge "+oldSteps+" "+max);
        // The climate profile formerly raised an already flooded bed at x=291
        // by twelve blocks, even without any structure references.
        var plains=RandomState.create(gen.generatorSettings().value(),noise,4993134318917478869L).sampler();
        int checked=0;
        for(int[] sample:new int[][]{{291,62,53},{143,-144,52},{-75,-164,55},{-311,180,55}}) {
            int a=sample[0],b=sample[1],bed=sample[2];
            var grid=new Landform(plains,a&~15,b&~15,gen.layout);
            var shape=grid.column(a&15,b&15,bed,62);
            h.assertTrue(shape.wet() && shape.water()==62 && shape.floor()<=bed,"perched water "+a+" "+b+" "+shape);
            checked++;
        }
        h.assertTrue(Landform.valleySite(Landform.single(plains,291,62),291,62),"unprotected village road");
        var edge=new Landform(plains,128,-144,gen.layout);
        var flood=new Shape[256];
        for(int k=0;k<256;k++) flood[k]=edge.column(k%16,k/16,54,62);
        for(int k=0;k<256;k++) {
            if(!flood[k].channel()) continue;
            var route=Channels.route(edge,flood,k%16,k/16,62);
            h.assertTrue(route==null || route.flow()<3,"false waterfall at flooded seam "+k);
        }
        System.out.println("VALLEY_FLOOR_OK samples="+checked);
        System.out.println("HEADWATER_OK oldSteps="+oldSteps+" max="+max);
        System.out.println("RIVER_STAGE_OK corrected="+fixed);
    }
}
