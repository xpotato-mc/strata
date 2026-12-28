package dev.xpotato.mc.strata;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;

final class CataractTests {
    static void check(GameTestHelper h,Continents g,Continents old,Continents previousGorge,RandomState state) {
        var sampler=state.sampler();
        int sites=0,edges=0,eligible=0,attempts=0,carved=0;
        var gorge=Region.key("mist_gorge");
        // Place the known layout-16 rapid in each flank of a proposed pool and across its head.
        int rx=44687,rz=-70340;
        var rapid=old.profile(state,rx,rz,75,network(single(sampler,rx,rz)));
        h.assertTrue(rapid.channel() && rapid.water()==83,"layout 16 rapid");
        for(int side:new int[]{-18,18}) for(int t:new int[]{38,80}) {
            for(int delta:new int[]{-2,2}) {
                var trial=new Cataract(rx-t,rz-side,1,0,rapid.water()+delta,32,24);
                h.assertTrue(!trial.accepts(trial.along(rx,rz),trial.across(rx,rz),rapid)
                        && !trial.clear(sampler),"rapid intersects proposed basin");
                h.assertTrue(trial.apply(rx,rz,rapid).equals(rapid),"preserve channel");
            }
            var aligned=new Cataract(rx-t,rz-side,1,0,rapid.water(),32,24);
            h.assertTrue(aligned.accepts(t,side,rapid)==(t==38),"allow equal stage only below lip");
        }
        h.assertTrue(old.layout==16 && old.getBiomeSource().possibleBiomes().stream().noneMatch(b->b.is(gorge)),"old biome set");
        for(int a=-256;a<256;a++) for(int b=-256;b<256;b++) {
            var site=Cataract.at(sampler,a*512+256,b*512+256);
            if(site==null) continue;
            sites++;
            int x=site.x(),z=site.z(),dx=site.dx(),dz=site.dz();
            var p=network(single(sampler,x,z));
            var mouth=old.profile(state,x,z,75,p);
            h.assertTrue(mouth.channel() && mouth.water()==site.level() && g.profile(state,x,z,75,p).equals(mouth),"river mouth");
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
            for(int sign:new int[]{-1,1}) {
                int t=site.lip(sign*site.radius());
                for(int offset:new int[]{1,2,3,4,10}) {
                    int side=sign*(site.radius()+offset);
                    int u=x+dx*t-dz*side,v=z+dz*t+dx*side;
                    var rim=g.profile(state,u,v,75,network(single(sampler,u,v)));
                    if(offset<=4) h.assertTrue(!rim.wet() && rim.floor()>site.level()+site.height(),"open curtain end");
                    else h.assertTrue(rim.form()!=Erosion.Form.WALL,"excess stone rim");
                }
            }
            // Independent layout-16 samples across the basin, including both flanks.
            for(int t=0;t<=44;t+=4) for(int side=-site.radius();side<=site.radius();side+=3) {
                int u=x+dx*t-dz*side,v=z+dz*t+dx*side;
                var before=old.profile(state,u,v,75,network(single(sampler,u,v)));
                if(before.channel()) h.assertTrue(before.water()==site.level(),"adjacent river mismatch");
            }
            var m=Grotto.plan(site);
            if(m!=null) {
                eligible++;
                if(carved==0 && attempts<12) {
                    attempts++;
                    var pos=m.at();
                    var chunk=TerrainProbe.run(h,g,state,pos.getX(),pos.getZ(),Kind.GORGE);
                    h.assertTrue(!previousGorge.groundwater(chunk,state,true) && !g.groundwater(chunk,state,false),"legacy or disabled grotto");
                    if(g.groundwater(chunk,state,true)) {
                        carved++;
                        for(int v=0;v<10;v++) h.assertTrue(chunk.getBlockState(m.column(v,0)).is(net.minecraft.world.level.block.Blocks.WATER),"connected gallery");
                        h.assertTrue(chunk.getBlockState(m.column(7,0).below(2)).is(net.minecraft.world.level.block.Blocks.WATER),"deep pool");
                        com.mojang.logging.LogUtils.getLogger().info("AQUIFER_SITE {} {}",m,site);
                    }
                }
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
        com.mojang.logging.LogUtils.getLogger().info("AQUIFER_SCAN candidates={} attempts={} carved={}",eligible,attempts,carved);
        h.assertTrue(carved>0,"no natural grotto");
        h.assertTrue(sites>0 && edges>0,"natural falls crossing seams "+sites+" "+edges);
        com.mojang.logging.LogUtils.getLogger().info("CATARACT_OK sites={} seams={}",sites,edges);
    }
}
