package dev.xpotato.mc.strata;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

import static dev.xpotato.mc.strata.Landform.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;

final class ErosionTests {
    // A sill occupies a narrow contour. Search coarse lattice nodes first,
    // then inspect the surrounding four chunks only near a likely crossing.
    private static void findPool(GameTestHelper h,Continents gen,RandomState state) {
        var sampler=state.sampler();
        var random=new java.util.Random(1405);
        int candidates=0;
        for(int k=0;k<250000;k++) {
            int a=random.nextInt(-8192,8192)*16,b=random.nextInt(-8192,8192)*16;
            var p=Point.sample(sampler,a,b);
            if(Math.abs(p.coast()-.38)>.035 || p.erosion()>-.30 || Math.abs(p.valley())>.22) continue;
            candidates++;
            for(int x0=a-16;x0<=a;x0+=16) for(int z0=b-16;z0<=b;z0+=16) {
                var grid=new Landform(sampler,x0,z0,4);
                for(int i=0;i<256;i++) {
                    int x=i&15,z=i>>4;
                    var point=grid.at(x,z);
                    if(point.coast()<.36 || point.coast()>=.38 || Math.abs(point.valley())>.024) continue;
                    var s=grid.column(x,z,75,62);
                    if(s.form()!=Erosion.Form.POOL) continue;
                    int wx=x0+x,wz=z0+z;
                    var old=Landform.shape(point,75,62,true);
                    h.assertTrue(old.floor()>s.floor() && s.water()==old.water(),"pool scour");
                    h.assertTrue(gen.profile(state,wx,wz,75,point).equals(s),"pool profile");
                    TerrainProbe.run(h,gen,state,wx,wz,Kind.GORGE);
                    com.mojang.logging.LogUtils.getLogger().info("STRATA_POOL_OK x={} z={} before={} after={} top={} sample={}",
                            wx,wz,old.floor(),s.floor(),s.water(),k);
                    return;
                }
            }
        }
        h.assertTrue(false,"no natural plunge pool, candidates="+candidates);
    }

    private static void blocks(GameTestHelper h) {
        var level=h.getLevel();
        var reg=level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var chunk=new net.minecraft.world.level.chunk.ProtoChunk(new net.minecraft.world.level.ChunkPos(-1,1),
                net.minecraft.world.level.chunk.UpgradeData.EMPTY,level,reg,null);
        chunk.setPersistedStatus(net.minecraft.world.level.chunk.status.ChunkStatus.NOISE);
        var shapes=new Shape[256];
        java.util.Arrays.fill(shapes,new Shape(Kind.BASE,80,80));
        for(int i=0;i<5;i++) {
            var pos=new BlockPos(-16+i,80,16);
            if(i!=3) chunk.setBlockState(pos.below(),Blocks.STONE.defaultBlockState(),false);
            chunk.setBlockState(pos,(i==2?Blocks.IRON_ORE:Blocks.DIRT).defaultBlockState(),false);
            shapes[i]=new Shape(Kind.BANK,80,80,i==1?Erosion.Form.WALL:Erosion.Form.BAR);
        }
        shapes[4]=Continents.protect(shapes[4],81,-12,16,
                new net.minecraft.world.level.levelgen.structure.BoundingBox(-12,79,16,-12,82,16));
        Erosion.surface(chunk,shapes,-16,16);
        var expected=java.util.List.of(Blocks.SAND,Blocks.ANDESITE,Blocks.IRON_ORE,Blocks.DIRT,Blocks.DIRT);
        for(int i=0;i<5;i++)
            h.assertTrue(chunk.getBlockState(new BlockPos(-16+i,80,16)).is(expected.get(i)),"bank surface "+i);
    }
    static void check(GameTestHelper h,Continents gen,Continents previous,RandomState state) {
        blocks(h);
        findPool(h,gen,state);
        var sampler=state.sampler();
        var oldState=RandomState.create(previous.generatorSettings().value(),
                h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.NOISE).asLookup(),42);
        h.assertTrue(Erosion.inside(.03,.029,.029,.018,.042),"inside bend");
        h.assertTrue(!Erosion.inside(.03,.031,.031,.018,.042),"outside bend");
        for(int depth=1;depth<=3;depth++) {
            var pool=Erosion.scour(new Shape(Kind.GORGE,80-depth,80));
            h.assertTrue(pool.water()==80 && pool.floor()==Math.max(76,78-depth),"bounded pool");
        }
        int[] counts=new int[Erosion.Form.values().length];
        int edges=0;
        var random=new java.util.Random(35137);
        for(int k=0;k<4096;k++) {
            int a=random.nextInt(-4096,4096)*16,b=random.nextInt(-4096,4096)*16;
            var p=Point.sample(sampler,a,b);
            h.assertTrue(p.equals(Point.sample(oldState.sampler(),a,b)),"basin compatibility");
            if(p.coast()<-.1 || Math.abs(p.valley())>.35) continue;
            var grid=new Landform(sampler,a,b,4);
            var old=new Landform(sampler,a,b,3);
            for(int j=0;j<256;j++) {
                int x=j&15,z=j>>4;
                var before=old.column(x,z,93,62);
                var after=grid.column(x,z,93,62);
                h.assertTrue(before.kind()==after.kind() && before.wet()==after.wet(),"channel footprint");
                if(before.wet()) h.assertTrue(before.water()==after.water(),"stage changed");
                if(after.form()==Erosion.Form.NONE) continue;
                h.assertTrue(before.form()==Erosion.Form.NONE,"legacy erosion");
                counts[after.form().ordinal()]++;
                if(x==0 || z==0 || x==15 || z==15 || (j&15)==7) {
                    var pt=network(single(sampler,a+x,b+z));
                    h.assertTrue(gen.profile(state,a+x,b+z,93,pt).equals(after),"profile seam");
                    edges++;
                }
            }
        }
        h.assertTrue(counts[2]>0 && counts[3]>0 && counts[4]>0 && edges>0,"erosion coverage "+java.util.Arrays.toString(counts));
        com.mojang.logging.LogUtils.getLogger().info("STRATA_EROSION_OK pool={} bar={} terrace={} wall={} comparisons={}",
                counts[1],counts[2],counts[3],counts[4],edges);
    }
}
