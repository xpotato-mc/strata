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
