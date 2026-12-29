package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.block.Blocks;
import static dev.xpotato.mc.strata.Landform.*;

final class ValleyTests {
    private static Shape profile(Continents g,RandomState state,HangingValley h,int u,int v) {
        int x=h.a(u,v),z=h.b(u,v);
        return g.profile(state,x,z,75,network(single(state.sampler(),x,z)));
    }

    static void check(GameTestHelper test,Continents g,Continents old,RandomState state) {
        var rng=new java.util.Random(37281);
        int sites=0,candidates=0;
        for(int i=0;i<600000 && sites<3;i++) {
            int a=rng.nextInt(-512,512)*1024,b=rng.nextInt(-512,512)*1024;
            if(Fjord.at(state.sampler(),a,b)==null) continue;
            candidates++;
            long start=System.nanoTime();
            var h=Fjord.valley(state.sampler(),a,b);
            long micros=(System.nanoTime()-start)/1000;
            if(h==null) continue;
            var lake=profile(g,state,h,216,0);
            test.assertTrue(lake.kind()==Kind.LAKE && lake.water()-lake.floor()>=16
                    && !lake.equals(profile(old,state,h,216,0)),"lake depth and layout gate");
            int cells=0,lips=0;
            for(int u=60;u<=279;u++) for(int v=-40;v<=40;v++) {
                var s=profile(g,state,h,u,v);
                if(!s.channel() || profile(old,state,h,u,v).channel()) continue;
                cells++;
                int x=h.a(u,v),z=h.b(u,v);
                if((x&15)==0 || (z&15)==0 || (x&15)==15 || (z&15)==15) {
                    int bx=(x+((x&15)==15?1:-1))&~15,bz=(z+((z&15)==15?1:-1))&~15;
                    var grid=new Landform(state.sampler(),bx,bz,g.layout);
                    test.assertTrue(s.equals(grid.localNeighbour(x-bx,z-bz,62)),"tributary seam");
                }
                for(int k=0;k<4;k++) {
                    int du=k==0?-1:k==1?1:0,dv=k==2?-1:k==3?1:0;
                    var near=profile(g,state,h,u+du,v+dv);
                    if(near.water()>=s.water()) continue;
                    if(du!=-1 || !h.lip(u) || !near.wet() || Math.abs(v)>3)
                        test.assertTrue(false,"leak "+u+" "+v+" "+s+" "+near);
                    lips++;
                }
            }
            test.assertTrue(lips==28,"four seven-wide lips "+lips);
            for(int u=48;u<=225;u++) {
                var s=profile(g,state,h,u,0);
                test.assertTrue(s.wet() && s.water()==h.level(u,62),"broken centre "+u);
            }
            if(sites==0) {
                for(int u:new int[]{60,92,124,156}) {
                    int x=h.a(u-1,0),z=h.b(u-1,0);
                    var c=TerrainProbe.run(test,g,state,x,z,Kind.BASE);
                    for(int y=h.level(u-1,62)+1;y<=h.level(u,62);y++) {
                        var fluid=c.getBlockState(new BlockPos(x,y,z)).getFluidState();
                        test.assertTrue(!fluid.isEmpty() && !fluid.isSource(),"curtain "+u+" "+y);
                    }
                    int px=h.a(u,0),pz=h.b(u,0);
                    var src=TerrainProbe.run(test,g,state,px,pz,Kind.BASE);
                    test.assertTrue(src.getBlockState(new BlockPos(px,h.level(u,62),pz)).getFluidState().isSource(),"lip source");
                }
                int x=h.a(216,0),z=h.b(216,0);
                var basin=TerrainProbe.run(test,g,state,x,z,Kind.BASE);
                test.assertTrue(basin.getBlockState(new BlockPos(x,lake.floor(),z)).blocksMotion(),"lake bed");
                for(int y=lake.floor()+1;y<=lake.water();y++)
                    test.assertTrue(basin.getBlockState(new BlockPos(x,y,z)).is(Blocks.WATER),"lake column");
                int gravel=0;
                x=h.a(166,12);z=h.b(166,12);
                var ridge=TerrainProbe.run(test,g,state,x,z,Kind.BASE);
                for(int u=160;u<=174;u++) for(int v=8;v<=23;v++) {
                    if(!h.moraine(u,v)) continue;
                    var p=new BlockPos(h.a(u,v),profile(g,state,h,u,v).floor(),h.b(u,v));
                    if(!ridge.getPos().equals(new net.minecraft.world.level.ChunkPos(p))) continue;
                    var rock=ridge.getBlockState(p);
                    if(rock.is(Blocks.GRAVEL) || rock.is(Blocks.COBBLESTONE) || rock.is(Blocks.ANDESITE)) gravel++;
                }
                test.assertTrue(gravel>0,"moraine surface");
            }
            com.mojang.logging.LogUtils.getLogger().info("VALLEY_OK seed=42 lake={},{},{} coast={},{} drop={} step={} cells={} lips={} candidates={} us={}",
                    h.a(216,0),lake.water(),h.b(216,0),h.a(60,0),h.b(60,0),h.drop(),h.step(),cells,lips,candidates,micros);
            sites++;
        }
        test.assertTrue(sites==3,"valley count "+sites+" fjords "+candidates);
        decorated(test);
    }

    private static void decorated(GameTestHelper test) {
        var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.parse("strata:cave_probe"));
        var world=test.getLevel().getServer().getLevel(key);
        test.assertTrue(world!=null,"valley test dimension");
        var sampler=world.getChunkSource().randomState().sampler();
        var rng=new java.util.Random(2900);
        for(int i=0;i<600000;i++) {
            var h=Fjord.valley(sampler,rng.nextInt(-512,512)*1024,rng.nextInt(-512,512)*1024);
            if(h==null) continue;
            int blocks=0;
            for(int u:new int[]{156,124,92,60}) for(int v=-3;v<=3;v++) {
                var top=new BlockPos(h.a(u,v),h.level(u,62),h.b(u,v));
                test.assertTrue(world.getFluidState(top).isSource(),"source "+top);
                for(int y=h.level(u-1,62)+1;y<=h.level(u,62);y++) {
                    var at=new BlockPos(h.a(u-1,v),y,h.b(u-1,v));
                    var fluid=world.getFluidState(at);
                    test.assertTrue(fluid.is(net.minecraft.tags.FluidTags.WATER) && !fluid.isSource(),"flow "+at);
                    blocks++;
                }
            }
            var lake=new BlockPos(h.a(216,0),h.level(216,62),h.b(216,0));
            test.assertTrue(world.getFluidState(lake.below(12)).isSource(),"deep lake "+lake);
            int banks=0;
            var state=world.getChunkSource().randomState();
            var g=(Continents)world.getChunkSource().getGenerator();
            for(int u=170;u<=279;u++) for(int v=-40;v<=40;v++) {
                var s=profile(g,state,h,u,v);
                if(s.kind()!=Kind.LAKE) continue;
                for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    int du=dir.getStepX(),dv=dir.getStepZ();
                    if(profile(g,state,h,u+du,v+dv).wet()) continue;
                    var at=new BlockPos(h.a(u+du,v+dv),s.water(),h.b(u+du,v+dv));
                    test.assertTrue(world.getBlockState(at).blocksMotion(),"open shore "+at);
                    banks++;
                }
            }
            test.assertTrue(banks>200,"lake perimeter "+banks);
            com.mojang.logging.LogUtils.getLogger().info("VALLEY_LIVE seed={} lake={} coastalLip={} flowBlocks={} banks={}",
                    world.getSeed(),lake,new BlockPos(h.a(60,0),h.level(60,62),h.b(60,0)),blocks,banks);
            return;
        }
        test.assertTrue(false,"missing live site");
    }
}
