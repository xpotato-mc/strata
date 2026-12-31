package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;

final class LandscapeSurvey {
    static void check(GameTestHelper h,Continents gen) {
        int oldTriple=0,triple=0,joins=0,previous=0;
        for(int z=0;z<1024;z++) {
            int before=0,after=0;
            boolean wet=false,was=false;
            for(int x=-120;x<=120;x++) {
                var p=new Landform.Point(-.115,.05,x*.00125);
                boolean a=Landform.shape(Landform.network(p),72,62,true,true).channel();
                boolean b=Landform.shape(Landform.distributary(p,x,z),72,62,true,true).channel();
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
            if(seed==1331092576155797310L) {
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
                var grid=new Landform(state.sampler(),x,z,35);
                for(int a:new int[]{0,15,16}) for(int b:new int[]{0,15,16}) {
                    var p=grid.at(a,b);
                    var shape=grid.column(a,b,75,62);
                    h.assertTrue(shape.equals(gen.profile(state,x+a,z+b,75,p)),"seam "+seed+" "+x+" "+z);
                    if(shape.kind()==Landform.Kind.RIDGE && shape.floor()>76 && shape.floor()<=92) hills++;
                    if(shape.kind()==Landform.Kind.BASE) flat++;
                }
            }
            h.assertTrue(hills>0 && flat>0,"missing relief");
            System.out.println("LANDSCAPE_OK layout=35 seed="+seed+" hills="+hills+" base="+flat);
        }
    }
}
