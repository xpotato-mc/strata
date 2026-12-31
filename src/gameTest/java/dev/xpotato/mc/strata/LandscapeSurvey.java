package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;

final class LandscapeSurvey {
    static void check(GameTestHelper h,Continents gen) {
        CatchmentSurvey.bark(h);
        ReefSurvey.check(h);
        ChamberSurvey.check(h,gen);
        var sand=new Landform.Shape(Landform.Kind.BANK,63,63,Erosion.Form.BAR);
        var stone=net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var water=net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
        var data=new net.minecraft.world.level.block.state.BlockState[70];
        java.util.Arrays.fill(data,water);
        data[56]=data[61]=data[62]=data[63]=stone;
        TerrainIntegrity.rootBar(sand,62,y->data[y],(y,b)->data[y]=b);
        for(int y=56;y<=63;y++) h.assertTrue(data[y]==stone,"bar support "+y);
        java.util.Arrays.fill(data,water);
        data[61]=data[62]=data[63]=stone;
        TerrainIntegrity.rootBar(sand,62,y->data[y],(y,b)->data[y]=b);
        h.assertTrue(data[60]==water,"no deep artificial pier");
        int belt=0,plain=0,span=0,longest=0;
        for(int x=-2048;x<2048;x++) {
            var mountains=Watershed.country(new Landform.Point(.4,-.45,.54),x,100,0,0);
            var lowland=Watershed.country(new Landform.Point(.4,.5,.54),x,100,.1,.6);
            if(mountains.range()>.5) {belt++;longest=Math.max(longest,++span);} else span=0;
            if(lowland.range()==0 && lowland.lowland()>.9) plain++;
        }
        h.assertTrue(longest>=32 && belt<3500 && plain==4096,"range and wetland separation");
        System.out.println("RELIEF_BELT_OK longest="+longest+" plain="+plain);
        int oldTriple=0,triple=0,joins=0,previous=0;
        for(int z=0;z<1024;z++) {
            int before=0,after=0;
            boolean wet=false,was=false;
            for(int x=-120;x<=120;x++) {
                var p=new Landform.Point(-.115,.05,x*.00125);
                boolean a=Landform.shape(Landform.network(p),72,62,true,true).channel();
                boolean b=Landform.shape(Watershed.route(p,x,z),72,62,true,true).channel();
                if(a&&!was) before++;
                if(b&&!wet) after++;
                wet=b;
                was=a;
            }
            h.assertTrue(after>0,"missing main river");
            if(before>=3) oldTriple++;
            if(after>=3) triple++;
            if(previous>=2 && after==1) joins++;
            previous=after;
        }
        System.out.println("BRANCH_PROFILE oldTriple="+oldTriple+" triple="+triple+" joins="+joins);
        h.assertTrue(triple<oldTriple/2 && joins>=2,"parallel channels");
        for(long seed:new long[]{42,0,-17,1331092576155797310L}) {
            var state=RandomState.create(gen.generatorSettings().value(),h.getLevel().registryAccess().registryOrThrow(Registries.NOISE).asLookup(),seed);
            CatchmentSurvey.check(h,state,seed);
            if(seed==42) {
                var w=h.getLevel();
                var reg=w.registryAccess();
                var hamlet=reg.registryOrThrow(Registries.STRUCTURE).get(net.minecraft.resources.ResourceLocation.parse("strata:hamlet"));
                var set=reg.registryOrThrow(Registries.STRUCTURE_SET);
                var spread=(net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement)
                        set.get(net.minecraft.resources.ResourceLocation.parse("strata:hamlets")).placement();
                var villages=(net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement)
                        set.get(net.minecraft.resources.ResourceLocation.parse("minecraft:villages")).placement();
                int found=0;
                for(int i=0;i<1024 && found<2;i++) {
                    var pos=spread.getPotentialStructureChunk(seed,(i%32-16)*18,(i/32-16)*18);
                    boolean near=false;
                    for(int dx:new int[]{-5,5}) for(int dz:new int[]{-5,5}) {
                        var v=villages.getPotentialStructureChunk(seed,pos.x+dx,pos.z+dz);
                        if(Math.abs(v.x-pos.x)<=5 && Math.abs(v.z-pos.z)<=5) near=true;
                    }
                    if(near) continue;
                    var start=hamlet.generate(reg,gen,gen.getBiomeSource(),state,w.getStructureManager(),seed,
                            pos,0,w,b->hamlet.biomes().contains(b));
                    if(start.isValid() && start.getPieces().getFirst() instanceof Quay q && q.plan==Quay.Plan.FARM) {
                        System.out.println("FARM_SITE "+q.origin+" out="+q.out+" hub="+q.at(7,8,9));
                        found++;
                    }
                }
            }
            if(seed==1331092576155797310L) {
                SeabedSurvey.check(h,gen,state);
                int gaps=0;
                for(int z=-1976;z<=-1824;z+=8) for(int x=4376;x<=4528;x+=8) {
                    var col=gen.getBaseColumn(x,z,h.getLevel(),state);
                    int empty=0;
                    for(int y=72;y<320;y++) {
                        if(!col.getBlock(y).blocksMotion()) empty++;
                        else {
                            if(empty>=10) gaps++;
                            empty=0;
                        }
                    }
                }
                h.assertTrue(gaps==0,"detached roof near 4450 -1900: "+gaps);
                System.out.println("MOUNTAIN_OK columns=400 gaps="+gaps);
            }
            int hills=0,flat=0;
            for(int i=0;i<256;i++) {
                int x=(i-128)*112,z=(i*71%256-128)*96;
                var grid=new Landform(state.sampler(),x,z,gen.layout);
                for(int a:new int[]{0,15,16}) for(int b:new int[]{0,15,16}) {
                    var p=grid.at(a,b);
                    var shape=grid.column(a,b,75,62);
                    h.assertTrue(shape.equals(gen.profile(state,x+a,z+b,75,p)),"seam "+seed+" "+x+" "+z);
                    if(shape.kind()==Landform.Kind.RIDGE && shape.floor()>76 && shape.floor()<=92) hills++;
                    if(shape.kind()==Landform.Kind.BASE) flat++;
                }
            }
            h.assertTrue(hills>0 && flat>0,"missing relief");
            System.out.println("LANDSCAPE_OK layout="+gen.layout+" seed="+seed+" hills="+hills+" base="+flat);
        }
    }
}
