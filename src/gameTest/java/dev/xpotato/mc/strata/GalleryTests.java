package dev.xpotato.mc.strata;

import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.RandomState;

final class GalleryTests {
    static final class Area implements KarstGallery.Access {
        final HashMap<ChunkPos,ChunkAccess> chunks=new HashMap<>();
        int writes;
        BlockPos denied;
        public ChunkAccess get(int x,int z) { return chunks.get(new ChunkPos(x,z)); }
        public boolean writable(BlockPos p) { return !p.equals(denied) && chunks.containsKey(new ChunkPos(p)); }
        public void set(BlockPos p,BlockState b) {
            if(!writable(p)) throw new AssertionError("unauthorized write "+p);
            chunks.get(new ChunkPos(p)).setBlockState(p,b,false);
            writes++;
        }
        BlockState read(BlockPos p) { return chunks.get(new ChunkPos(p)).getBlockState(p); }
        void add(ChunkAccess chunk) { chunks.put(chunk.getPos(),chunk); }
    }

    static void verify(GameTestHelper h,KarstGallery site,Area area) {
        for(int t=-20;t<=20;t++) {
            var p=site.at(t,site.meander(t),-11);
            h.assertTrue(area.read(p).is(Blocks.WATER) && area.read(p.above(2)).isAir(),"channel "+p);
            if(t<20) h.assertTrue(area.read(p.relative(site.axis())).is(Blocks.WATER),"broken river "+t);
        }
        h.assertTrue(area.read(site.at(0,0,-14)).is(Blocks.WATER) && area.read(site.at(0,0,-15)).blocksMotion(),"lake");
        for(int i=-10;i<=4;i++) h.assertTrue(area.read(site.at(17,site.meander(17),i)).isAir(),"spring opening");
    }

    static void check(GameTestHelper h,Continents g,RandomState state) {
        var level=h.getLevel();
        var registry=level.registryAccess().registryOrThrow(Registries.BIOME);
        for(var dir:Direction.Plane.HORIZONTAL) {
            var site=new KarstGallery(new ChunkPos(-3,-4).getMiddleBlockPosition(99),dir,1);
            Area previous=null;
            for(int sign:new int[]{1,-1}) {
                var area=new Area();
                for(int i=-1;i<=1;i++) {
                    var pos=new ChunkPos(site.at(sign*i*16,0,0));
                    var chunk=new ProtoChunk(pos,UpgradeData.EMPTY,level,registry,null);
                    chunk.setPersistedStatus(ChunkStatus.NOISE);
                    for(var p:BlockPos.betweenClosed(pos.getMinBlockX(),83,pos.getMinBlockZ(),pos.getMaxBlockX(),99,pos.getMaxBlockZ()))
                        chunk.setBlockState(p,Blocks.STONE.defaultBlockState(),false);
                    if(i==1) h.assertTrue(!site.place(area) && area.writes==0,"missing neighbor");
                    area.add(chunk);
                }
                area.denied=site.at(20,2,-8);
                h.assertTrue(!site.place(area) && area.writes==0,"read-only neighbor");
                area.denied=null;
                var obstacle=site.at(20,0,-10);
                var last=area.chunks.get(new ChunkPos(obstacle));
                for(var b:java.util.List.of(Blocks.IRON_ORE,Blocks.WATER,Blocks.LAVA,Blocks.OAK_PLANKS)) {
                    last.setBlockState(obstacle,b.defaultBlockState(),false);
                    h.assertTrue(!site.place(area) && area.writes==0,"partial excavation "+b);
                }
                last.setBlockState(obstacle,Blocks.STONE.defaultBlockState(),false);
                h.assertTrue(site.place(area),"gallery "+dir);
                verify(h,site,area);
                if(previous!=null) for(int t=-21;t<=21;t++) for(int s=-7;s<=7;s++) for(int y=-16;y<=5;y++) {
                    var p=site.at(t,s,y);
                    h.assertTrue(previous.read(p).equals(area.read(p)),"order "+p);
                }
                previous=area;
            }
        }
        var rng=new java.util.Random(20027);
        int probes=0,plans=0;
        for(int i=0;i<150000 && probes<20;i++) {
            int x=rng.nextInt(-4096,4096),z=rng.nextInt(-4096,4096);
            if(!KarstGallery.owner(42,x,z)) continue;
            int a=16*x+8,b=16*z+8;
            if(Geology.zone(Landform.network(Landform.single(state.sampler(),a,b)))!=Geology.KARST) continue;
            probes++;
            var center=TerrainProbe.run(h,g,state,a,b,Landform.Kind.BASE);
            var site=KarstGallery.plan(center,42);
            if(site==null) continue;
            plans++;
            var area=new Area();
            area.add(center);
            for(int t:new int[]{-16,16}) {
                var p=site.at(t,0,0);
                area.add(TerrainProbe.run(h,g,state,p.getX(),p.getZ(),Landform.Kind.BASE));
            }
            if(!site.place(area)) continue;
            verify(h,site,area);
            com.mojang.logging.LogUtils.getLogger().info("KARST_OK {} probes={} writes={}",site,probes,area.writes);
            return;
        }
        h.assertTrue(false,"no gallery "+probes+" "+plans);
    }
}
