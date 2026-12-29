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
            var p=site.at(t,0,-11);
            h.assertTrue(area.read(p).is(Blocks.WATER) && area.read(p.above(2)).isAir(),"channel "+p);
            if(t<20) h.assertTrue(p.distManhattan(site.at(t+1,0,-11))==1,"broken river "+t);
        }
        h.assertTrue(area.read(site.at(0,0,-14)).is(Blocks.WATER) && area.read(site.at(0,0,-15)).blocksMotion(),"lake");
        for(int i=-10;i<=4;i++) h.assertTrue(area.read(site.at(17,site.meander(17),i)).isAir(),"spring opening");
    }

    static void check(GameTestHelper h,Continents g,RandomState state) {
        var level=h.getLevel();
        var registry=level.registryAccess().registryOrThrow(Registries.BIOME);
        for(var dir:Direction.Plane.HORIZONTAL) {
            var site=new KarstGallery(new BlockPos(-48,99,-64),dir,1);
            Area previous=null;
            for(int sign:new int[]{1,-1}) {
                var area=new Area();
                for(int i=0;i<4;i++) {
                    var pos=member(site,sign>0?i:3-i);
                    var chunk=new ProtoChunk(pos,UpgradeData.EMPTY,level,registry,null);
                    chunk.setPersistedStatus(ChunkStatus.NOISE);
                    for(var p:BlockPos.betweenClosed(pos.getMinBlockX(),83,pos.getMinBlockZ(),pos.getMaxBlockX(),99,pos.getMaxBlockZ()))
                        chunk.setBlockState(p,Blocks.STONE.defaultBlockState(),false);
                    if(i==3) h.assertTrue(!site.place(area) && area.writes==0,"missing neighbor");
                    area.add(chunk);
                }
                var neighbor=(ProtoChunk)area.chunks.get(new ChunkPos(site.at(16,0,0)));
                neighbor.setPersistedStatus(ChunkStatus.FEATURES);
                h.assertTrue(!site.place(area) && area.writes==0,"protected completed neighbor");
                neighbor.setPersistedStatus(ChunkStatus.NOISE);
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
                var pillar=site.at(0,3,-8);
                area.chunks.get(new ChunkPos(pillar)).setBlockState(pillar,Blocks.IRON_ORE.defaultBlockState(),false);
                h.assertTrue(site.place(area) && area.read(pillar).is(Blocks.IRON_ORE)
                        && area.read(pillar.below()).is(Blocks.STONE),"preserve ore pillar "+dir);
                var opening=site.at(17,site.meander(17),6);
                var leaves=Blocks.BIRCH_LEAVES.defaultBlockState();
                area.set(opening,leaves);
                area.set(opening.above(),leaves.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT,true));
                area.set(opening.above(2),leaves.setValue(net.minecraft.world.level.block.LeavesBlock.WATERLOGGED,true));
                area.set(opening.above(5),leaves);
                site.trim(area.chunks.get(new ChunkPos(opening)),area::set);
                h.assertTrue(area.read(opening).isAir() && area.read(opening.above()).is(Blocks.BIRCH_LEAVES)
                        && area.read(opening.above(2)).getFluidState().isSource()
                        && area.read(opening.above(5)).is(Blocks.BIRCH_LEAVES),"skylight "+dir);
                var member=area.chunks.get(new ChunkPos(opening));
                var later=site.identify(member,Integer.MIN_VALUE);
                h.assertTrue(site.equals(later) && site.equals(site.identify(member,88)),"late shaft recognition "+dir);
                area.set(opening,leaves);
                later.trim(member,area::set);
                h.assertTrue(area.read(opening).isAir(),"late canopy "+dir);
                verify(h,site,area);
                if(previous!=null) for(int t=-16;t<16;t++) for(int s=-16;s<16;s++) for(int y=-16;y<=10;y++) {
                    var p=site.origin().offset(t,y,s);
                    h.assertTrue(previous.read(p).equals(area.read(p)),"order "+p);
                }
                previous=area;
            }
            var anchor=previous.chunks.get(member(site,0));
            var center=site.origin();
            previous.set(center.below(3),Blocks.GLOW_LICHEN.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.UP,true));
            previous.set(center.below(10),Blocks.POINTED_DRIPSTONE.defaultBlockState());
            previous.set(center.below(11),Blocks.POINTED_DRIPSTONE.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED,true));
            h.assertTrue(KarstGallery.occupied(anchor),"decorated pool protection "+dir);
            previous.set(center.below(11),Blocks.LAVA.defaultBlockState());
            h.assertTrue(!KarstGallery.occupied(anchor),"reject lava "+dir);
        }
        var rng=new java.util.Random(20027);
        int probes=0,plans=0;
        for(int sample=0;sample<150000 && probes<20;sample++) {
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
            for(int i=1;i<4;i++) {
                var p=member(site,i).getMiddleBlockPosition(0);
                area.add(TerrainProbe.run(h,g,state,p.getX(),p.getZ(),Landform.Kind.BASE));
            }
            site=site.tryDirections(area);
            if(site==null) continue;
            verify(h,site,area);
            com.mojang.logging.LogUtils.getLogger().info("KARST_OK {} probes={} writes={}",site,probes,area.writes);
            decorated(h);
            return;
        }
        h.assertTrue(false,"no gallery "+probes+" "+plans);
    }

    private static ChunkPos member(KarstGallery site,int i) {
        return new ChunkPos((site.origin().getX()>>4)-(i&1),(site.origin().getZ()>>4)-(i>>1));
    }
    static void decorated(GameTestHelper h) {
        var key=net.minecraft.resources.ResourceKey.create(Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.parse("strata:cave_probe"));
        var world=h.getLevel().getServer().getLevel(key);
        h.assertTrue(world!=null,"gallery test dimension");
        var state=world.getChunkSource().randomState();
        var g=(Continents)world.getChunkSource().getGenerator();
        long seed=world.getSeed();
        var rng=new java.util.Random(20027);
        int attempts=0;
        for(int n=0;n<150000 && attempts<12;n++) {
            int x=rng.nextInt(-4096,4096),z=rng.nextInt(-4096,4096);
            if(!KarstGallery.owner(seed,x,z)) continue;
            var p=new ChunkPos(x,z).getMiddleBlockPosition(0);
            if(Geology.zone(Landform.network(Landform.single(state.sampler(),p.getX(),p.getZ())))!=Geology.KARST) continue;
            var center=TerrainProbe.run(h,g,state,p.getX(),p.getZ(),Landform.Kind.BASE);
            var site=KarstGallery.plan(center,seed);
            if(site==null) continue;
            attempts++;
            world.getChunk(x,z);
            for(int shift:new int[]{0,3,-3}) for(var d:Direction.Plane.HORIZONTAL) {
                var trial=new KarstGallery(site.origin().above(shift),d,site.bend());
                if(!world.getBlockState(trial.origin().below(11)).is(Blocks.WATER)) continue;
                var outlet=trial.at(17,trial.meander(17),-11);
                if(!world.getBlockState(outlet).is(Blocks.WATER) || !world.canSeeSky(outlet.above())) continue;
                var area=new Area();
                for(int i=0;i<4;i++) area.add(world.getChunkAt(member(site,i).getMiddleBlockPosition(0)));
                verify(h,trial,area);
                var reverse=h.getLevel().getServer().getLevel(net.minecraft.resources.ResourceKey.create(Registries.DIMENSION,
                        net.minecraft.resources.ResourceLocation.parse("strata:reverse_probe")));
                h.assertTrue(reverse!=null && reverse.getSeed()==seed,"second test world");
                var other=new Area();
                for(int i=3;i>=0;i--) other.add(reverse.getChunkAt(member(site,i).getMiddleBlockPosition(0)));
                verify(h,trial,other);
                var samples=new Area[]{area,other};
                for(var sample:samples) h.assertTrue(KarstGallery.occupied(sample.chunks.get(member(site,0))),"recognize pool");
                for(int u=-20;u<=20;u++) for(int v=-trial.halfWidth(u);v<=trial.halfWidth(u);v++)
                        for(int y=trial.floor(u,v)+1;y<=trial.roof(u,v);y++) {
                    var at=trial.at(u,v,y);
                    var first=area.read(at);
                    var second=other.read(at);
                    h.assertTrue(first.isAir()==second.isAir() && first.getFluidState().equals(second.getFluidState()),
                            "order mismatch "+at+" "+first+" "+second);
                    for(var generated:samples) {
                        if(!generated.read(at).isAir()) continue;
                        for(var direction:Direction.values()) {
                            var near=generated.read(at.relative(direction));
                            h.assertTrue(near.getFluidState().isEmpty() || near.is(Blocks.WATER) && direction==Direction.DOWN,
                                    "exposed fluid "+at+" "+direction);
                        }
                    }
                }
                com.mojang.logging.LogUtils.getLogger().info("KARST_LIVE seed={} site={} attempts={}",seed,trial,attempts);
                return;
            }
        }
        h.assertTrue(false,"decorated gallery missing "+attempts+" seed="+seed);
    }
}
