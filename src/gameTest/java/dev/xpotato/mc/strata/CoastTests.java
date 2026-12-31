package dev.xpotato.mc.strata;

import static dev.xpotato.mc.strata.Landform.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;

final class CoastTests {
    static void survey(GameTestHelper h,Continents g,Continents previous) {
        var noises=h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.NOISE).asLookup();
        for(long seed:new long[]{42,-731,20261227,20261229}) {
            var state=RandomState.create(g.generatorSettings().value(),noises,seed);
            var rng=new java.util.Random(49281);
            int changed=0,seams=0;
            for(int n=0;n<1024;n++) {
                int a=rng.nextInt(-4096,4096)*16,b=rng.nextInt(-4096,4096)*16;
                var grid=new Landform(state.sampler(),a,b,g.layout);
                var prior=new Landform(state.sampler(),a,b,previous.layout);
                for(int i=0;i<256;i++) {
                    int x=i&15,z=i>>4;
                    int ground=63+n%6;
                    var s=grid.column(x,z,ground,62);
                    var old=prior.column(x,z,ground,62);
                    if(old.equals(s)) continue;
                    h.assertTrue(old.kind()==Kind.SHORE && s.kind()==Kind.SHORE
                            && !old.wet() && !s.wet(),"changed non-shore");
                    changed++;
                    if(x==0 || z==0 || x==15 || z==15) {
                        var p=network(single(state.sampler(),a+x,b+z));
                        h.assertTrue(s.equals(g.profile(state,a+x,b+z,ground,p)),"graded shore seam");
                        seams++;
                    }
                }
            }
            h.assertTrue(changed>0 && seams>0,"shore coverage "+seed);
            com.mojang.logging.LogUtils.getLogger().info("SHORE_OK seed={} changed={} seams={}",seed,changed,seams);
        }
    }

    static void transitions(GameTestHelper h) {
        int oldMax=0,newMax=0;
        for(int y=62;y<=68;y++) for(int x=-64;x<64;x++) {
            var base=new Shape(Kind.BASE,y,y);
            for(double edge:new double[]{-.20,.28}) {
                var a=new Point(-.23,edge-1e-7,.5);
                var b=new Point(-.23,edge+1e-7,.5);
                oldMax=Math.max(oldMax,Math.abs(Coasts.profile(a,base,62,x,0,true).floor()
                        -Coasts.profile(b,base,62,x,0,true).floor()));
                var left=Coasts.profile(a,base,62,x,0,true,true);
                var right=Coasts.profile(b,base,62,x,0,true,true);
                newMax=Math.max(newMax,Math.abs(left.floor()-right.floor()));
                h.assertTrue(!left.wet() && !right.wet(),"submerged beach");
            }
        }
        h.assertTrue(oldMax>=2 && newMax<=1,"shore steps "+oldMax+" -> "+newMax);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_SHORE_STEPS_OK old={} new={}",oldMax,newMax);
    }

    static void check(GameTestHelper h,Continents gen,Continents inland,RandomState state) {
        var level=h.getLevel();
        var reg=level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var chunk=new ProtoChunk(new net.minecraft.world.level.ChunkPos(0,0),UpgradeData.EMPTY,level,reg,null);
        chunk.setPersistedStatus(ChunkStatus.NOISE);
        var shapes=new Shape[256];
        java.util.Arrays.fill(shapes,new Shape(Kind.BASE,64,64));
        var forms=java.util.List.of(Erosion.Form.BEACH,Erosion.Form.FLAT,Erosion.Form.CLIFF);
        for(int i=0;i<3;i++) {
            var point=new Point(-.23,new double[]{0,.6,-.6}[i],.52);
            var s=Coasts.apply(point,new Shape(Kind.BASE,i==2?72:65,i==2?72:65),62);
            h.assertTrue(s.form()==forms.get(i) && !s.wet(),"shore "+i);
            shapes[i]=s;
            var pos=new BlockPos(i,s.floor(),0);
            chunk.setBlockState(pos.below(),Blocks.STONE.defaultBlockState(),false);
            chunk.setBlockState(pos,Blocks.DIRT.defaultBlockState(),false);
        }
        Erosion.surface(chunk,shapes,0,0);
        for(int i=0;i<3;i++) {
            var block=chunk.getBlockState(new BlockPos(i,shapes[i].floor(),0));
            h.assertTrue(i==0?block.is(Blocks.SAND):i==1?block.is(Blocks.CLAY):
                    block.is(Blocks.STONE)||block.is(Blocks.ANDESITE),"shore substrate "+i);
        }
        var counts=new java.util.EnumMap<Erosion.Form,Integer>(Erosion.Form.class);
        int contacts=0,dunes=0;
        for(int k=0;k<1024;k++) {
            int a=(k*53%1024-512)*32,b=(k*237%1024-512)*32;
            var grid=new Landform(state.sampler(),a,b,gen.layout);
            for(int j=0;j<256;j+=5) {
                int x=j&15,z=j>>4;
                var p=network(single(state.sampler(),a+x,b+z));
                int ground=switch(j&3) { case 0 -> 58; case 1 -> 49; case 2 -> 65; default -> 75; };
                var old=inland.profile(state,a+x,b+z,ground,p);
                var s=grid.column(x,z,ground,62);
                if(gen.layout==6) {
                    var before=Coasts.apply(p,old,62);
                    if(!s.equals(before)) {
                        h.assertTrue(before.form()==Erosion.Form.BEACH && before.floor()>62 && s.floor()>before.floor()
                                && s.floor()<=before.floor()+3 && !s.wet(),"dune scope");
                        dunes++;
                    }
                }
                h.assertTrue(s.equals(gen.profile(state,a+x,b+z,ground,p)),"shore seam");
                if(old.kind()==Kind.SEA) {
                    h.assertTrue(s.water()==62 && s.floor()<=old.floor() && s.floor()>=-48,"lost depth");
                    if(Belts.kind(old,p)==Belts.Kind.OCEAN) {
                        contacts++;
                        h.assertTrue(s.equals(old),"marine ore contact moved");
                    }
                } else if(old.kind()!=Kind.BASE) h.assertTrue(old.equals(s),"inland change");
                if(!old.equals(s)) counts.merge(s.form(),1,Integer::sum);
            }
        }
        for(var f:java.util.List.of(Erosion.Form.SHELF,Erosion.Form.TRENCH,Erosion.Form.BEACH,
                Erosion.Form.FLAT,Erosion.Form.CLIFF))
            h.assertTrue(counts.containsKey(f),"missing "+f+" "+counts);
        if(gen.layout==6) {
            h.assertTrue(dunes>0,"no natural dune candidates");
            com.mojang.logging.LogUtils.getLogger().info("STRATA_DUNES_OK lifted={}",dunes);
        }
        h.assertTrue(contacts>0,"no vent contacts");
        com.mojang.logging.LogUtils.getLogger().info("STRATA_COAST_OK {} contacts={}",counts,contacts);
    }
}
