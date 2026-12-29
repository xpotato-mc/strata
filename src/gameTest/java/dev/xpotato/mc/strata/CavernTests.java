package dev.xpotato.mc.strata;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.RandomState;

final class CavernTests {
    static void check(GameTestHelper h,Continents g,Continents old,RandomState state) {
        var pos=new ChunkPos(-3,4);
        var level=h.getLevel();
        var registry=level.registryAccess().registryOrThrow(Registries.BIOME);
        for(var rock:Geology.values()) for(var axis:Direction.Plane.HORIZONTAL) for(boolean wet:new boolean[]{false,true}) {
            var chunk=new ProtoChunk(pos,UpgradeData.EMPTY,level,registry,null);
            chunk.setPersistedStatus(ChunkStatus.NOISE);
            var c=new Cavern(rock,pos.getMiddleBlockPosition(99),axis,wet && rock!=Geology.CONTACT);
            for(int x=-7;x<=7;x++) for(int z=-7;z<=7;z++) for(int y=-17;y<=0;y++)
                chunk.setBlockState(c.at(x,y,z),rock.block.get().defaultBlockState(),false);
            var end=c.at(5,-9,rock==Geology.CONTACT?1:0);
            for(var obstacle:java.util.List.of(Blocks.IRON_ORE,Blocks.LAVA,Blocks.WATER,Blocks.OAK_PLANKS)) {
                chunk.setBlockState(end,obstacle.defaultBlockState(),false);
                h.assertTrue(!c.carve(chunk) && chunk.getBlockState(end).is(obstacle)
                        && chunk.getBlockState(c.at(-2,-8,0)).is(rock.block.get()),"protected "+rock);
            }
            chunk.setBlockState(end,Blocks.STONE.defaultBlockState(),false);
            var wall=c.at(7,-8,rock==Geology.CONTACT?2:0);
            chunk.setBlockState(wall,Blocks.LAVA.defaultBlockState(),false);
            h.assertTrue(!c.carve(chunk),"lava at wall "+rock);
            chunk.setBlockState(wall,Blocks.STONE.defaultBlockState(),false);
            var cap=c.at(5,rock==Geology.KARST?-5:rock==Geology.CONTACT?-4:-5,1);
            var before=chunk.getBlockState(cap);
            chunk.setBlockState(cap,Blocks.GRAVEL.defaultBlockState(),false);
            h.assertTrue(!c.carve(chunk),"falling roof "+rock);
            chunk.setBlockState(cap,before,false);
            h.assertTrue(c.carve(chunk),"cavity "+rock);
            c.decorate(chunk);
            if(rock==Geology.KARST) h.assertTrue(chunk.getBlockState(c.at(1,-9,1)).is(Blocks.MOSS_CARPET)==wet
                    && chunk.getBlockState(c.at(1,-9,-1)).is(Blocks.MOSS_CARPET)==wet
                    && chunk.getBlockState(c.at(4,-9,-1)).is(Blocks.BROWN_MUSHROOM)==wet,"spring banks");
            if(!wet) {
                h.assertTrue(chunk.getBlockState(c.at(-4,-10,0)).getFluidState().isEmpty(),"dry variant");
                continue;
            }
            switch(rock) {
                case KARST -> {
                    for(int x=-2;x<=5;x++) h.assertTrue(chunk.getBlockState(c.at(x,-10,0)).is(Blocks.WATER),"connected spring");
                    h.assertTrue(chunk.getBlockState(c.at(-2,-12,0)).is(Blocks.WATER)
                            && chunk.getBlockState(c.at(-2,-13,0)).blocksMotion(),"sealed cenote");
                    h.assertTrue(chunk.getBlockState(c.at(2,-8,1)).is(Blocks.POINTED_DRIPSTONE),"stalagmite");
                }
                case VOLCANIC -> h.assertTrue(chunk.getBlockState(c.at(-4,-10,0)).is(Blocks.WATER)
                        && chunk.getBlockState(c.at(4,-10,0)).is(Blocks.MAGMA_BLOCK),"thermal tube");
                case CONTACT -> h.assertTrue(chunk.getBlockState(c.at(0,-14,0)).isAir(),"slot");
            }
        }
        var found=java.util.EnumSet.noneOf(Geology.class);
        int[] tries=new int[3];
        var rng=new java.util.Random(19026);
        for(int i=0;i<350000 && found.size()<3;i++) {
            int x=rng.nextInt(-8192,8192),z=rng.nextInt(-8192,8192);
            if(!Cavern.selected(42,x,z)) continue;
            int a=x*16+8,b=z*16+8;
            var rock=Geology.zone(Landform.network(Landform.single(state.sampler(),a,b)));
            if(rock==null || found.contains(rock) || tries[rock.ordinal()]>=24) continue;
            if(rock!=Geology.CONTACT && (Cavern.sample(42,x,z)&15)!=0) continue;
            tries[rock.ordinal()]++;
            var chunk=TerrainProbe.run(h,g,state,a,b,Landform.Kind.BASE);
            h.assertTrue(old.cavern(chunk,42,true,true,true)==null && g.cavern(chunk,42,false,true,true)==null,"cave gates");
            var site=g.cavern(chunk,42,true,true,true);
            if(site!=null) {
                found.add(site.rock());
                for(int dx=-6;dx<=6;dx++) for(int dz=-5;dz<=5;dz++) for(int y=-16;y<=0;y++) {
                    var p=site.at(dx,y,dz);
                    if(!chunk.getBlockState(p).is(Blocks.CAVE_AIR)) continue;
                    for(var d:Direction.values()) {
                        var neighbor=chunk.getBlockState(p.relative(d));
                        h.assertTrue(neighbor.getFluidState().isEmpty() || (d==Direction.DOWN && neighbor.is(Blocks.WATER)),
                                "fluid on cavity wall "+p+" "+d);
                    }
                }
                com.mojang.logging.LogUtils.getLogger().info("CAVERN_SITE {}",site);
            }
        }
        com.mojang.logging.LogUtils.getLogger().info("CAVERN_SCAN {} tries={}",found,java.util.Arrays.toString(tries));
        h.assertTrue(found.size()==3,"natural caverns "+found);
        com.mojang.logging.LogUtils.getLogger().info("CAVERN_OK");
    }
}
