package dev.xpotato.mc.strata;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;

final class CataractTests {
    static void check(GameTestHelper h,Continents g,Continents old,RandomState state) {
        var sampler=state.sampler();
        int sites=0,edges=0;
        var gorge=Region.key("mist_gorge");
        var crossing=new Shape(Kind.RIVER,71,74);
        var test=new Cataract(0,0,1,0,74,32,24);
        for(int i=-48;i<=48;i++) {
            h.assertTrue(test.apply(80,i,crossing).equals(crossing),"crossing tributary");
            h.assertTrue(test.apply(84+i,0,crossing).equals(crossing),"parallel river");
        }
        for(int side:new int[]{-23,-5,5,23}) {
            h.assertTrue(test.accepts(38,side,crossing),"level confluence");
            for(int delta:new int[]{-2,2}) {
                var rapid=new Shape(Kind.RIVER,71+delta,74+delta);
                h.assertTrue(!test.accepts(38,side,rapid),"side rapid");
                h.assertTrue(!test.accepts(80,side,rapid),"headwater crossing");
            }
        }
        h.assertTrue(old.layout==16 && old.getBiomeSource().possibleBiomes().stream().noneMatch(b->b.is(gorge)),"old biome set");
        for(int a=-256;a<256;a++) for(int b=-256;b<256;b++) {
            var site=Cataract.at(sampler,a*512+256,b*512+256);
            if(site==null) continue;
            sites++;
            int x=site.x(),z=site.z(),dx=site.dx(),dz=site.dz();
            var p=network(single(sampler,x,z));
            var mouth=old.profile(state,x,z,75,p);
            h.assertTrue(mouth.channel() && g.profile(state,x,z,75,p).equals(mouth),"river mouth");
            for(int t=1;t<80;t++) {
                int u=x+dx*t,v=z+dz*t;
                var s=g.profile(state,u,v,75,network(single(sampler,u,v)));
                h.assertTrue(s.channel() && (s.water()==site.level()+(t>=48?site.height():0)),"waterway "+s+" at "+t+" "+site);
            }
            for(int side=-site.radius();side<=site.radius();side++) {
                int u=x+dx*site.lip(side)-dz*side,v=z+dz*site.lip(side)+dx*side;
                var grid=new Landform(sampler,u&~15,v&~15,17);
                var high=grid.column(u&15,v&15,75,62);
                var low=grid.localNeighbour((u&15)-dx,(v&15)-dz,62);
                h.assertTrue(high.channel() && low.channel() && high.water()-low.water()==site.height(),"broken curtain "+site);
                h.assertTrue(low.equals(g.profile(state,u-dx,v-dz,75,network(single(sampler,u-dx,v-dz)))),"curtain seam");
                if((u>>4)!=((u-dx)>>4) || (v>>4)!=((v-dz)>>4)) edges++;
            }
            // Independent layout-16 samples across the basin, including both flanks.
            for(int t=0;t<=44;t+=4) for(int side=-site.radius();side<=site.radius();side+=3) {
                int u=x+dx*t-dz*side,v=z+dz*t+dx*side;
                var before=old.profile(state,u,v,75,network(single(sampler,u,v)));
                if(before.channel()) h.assertTrue(before.water()==site.level(),"adjacent river mismatch");
            }
            if(sites==1) {
                int u=x+dx*48,v=z+dz*48;
                h.assertTrue(g.getBiomeSource().getNoiseBiome(u>>2,(site.level()+12)>>2,v>>2,sampler).is(gorge),"spray biome");
                h.assertTrue(!g.getBiomeSource().getNoiseBiome(u>>2,-10,v>>2,sampler).is(gorge),"underground");
                TerrainProbe.run(h,g,state,u,v,Kind.GORGE);
                TerrainProbe.run(h,g,state,u-dx,v-dz,Kind.GORGE);
                com.mojang.logging.LogUtils.getLogger().info("CATARACT_SITE x={} z={} site={}",u,v,site);
            }
        }
        h.assertTrue(sites>0 && edges>0,"natural falls crossing seams "+sites+" "+edges);
        com.mojang.logging.LogUtils.getLogger().info("CATARACT_OK sites={} seams={}",sites,edges);
    }
}
