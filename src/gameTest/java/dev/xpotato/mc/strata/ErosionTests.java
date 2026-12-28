package dev.xpotato.mc.strata;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

import static dev.xpotato.mc.strata.Landform.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;

final class ErosionTests {
    // Fixed seed-42 crossing discovered by a coarse contour survey.
    private static void checkPool(GameTestHelper h,Continents gen,RandomState state) {
        int x=-126338,z=113749;
        var grid=new Landform(state.sampler(),x&~15,z&~15,4);
        var s=grid.column(x&15,z&15,75,62);
        var pt=network(single(state.sampler(),x,z));
        var old=Landform.shape(pt,75,62,true);
        h.assertTrue(s.form()==Erosion.Form.POOL && old.floor()==75 && s.floor()==73
                && old.water()==77 && s.water()==77,"natural pool depth");
        h.assertTrue(gen.profile(state,x,z,75,pt).equals(s),"pool profile");
        var pool=gen.waterProfile(state,x,z,s.floor());
        h.assertTrue(pool.equals(s) && Waters.channel(pool,74)==Waters.STREAM
                && Waters.channel(pool,73)==null && Waters.channel(pool,78)==null,"raised pool habitat");
        h.assertTrue(gen.waterProfile(state,x,z,s.floor())==pool,"reuse water column");
        h.assertTrue(gen.waterProfile(state,x,z,75)!=pool,"refresh on bed change");
        TerrainProbe.run(h,gen,state,x,z,Kind.GORGE);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_POOL_OK x={} z={} before={} after={} top={}",
                x,z,old.floor(),s.floor(),s.water());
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
        shapes[4]=Continents.protect(shapes[4],80,-12,16,
                new net.minecraft.world.level.levelgen.structure.BoundingBox(-12,79,16,-12,82,16));
        h.assertTrue(shapes[4].form()==Erosion.Form.NONE,"clear protected surface");
        Erosion.surface(chunk,shapes,-16,16);
        var expected=java.util.List.of(Blocks.SAND,Blocks.ANDESITE,Blocks.IRON_ORE,Blocks.DIRT,Blocks.DIRT);
        for(int i=0;i<5;i++)
            h.assertTrue(chunk.getBlockState(new BlockPos(-16+i,80,16)).is(expected.get(i)),"bank surface "+i);
    }
    static void check(GameTestHelper h,Continents gen,Continents previous,RandomState state) {
        blocks(h);
        checkPool(h,gen,state);
        var sampler=state.sampler();
        var oldState=RandomState.create(previous.generatorSettings().value(),
                h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.NOISE).asLookup(),42);
        h.assertTrue(Erosion.inside(.03,.029,.029,.018,.042),"inside bend");
        h.assertTrue(!Erosion.inside(.03,.031,.031,.018,.042),"outside bend");
        for(int depth=1;depth<=3;depth++) {
            var pool=Erosion.scour(new Shape(Kind.GORGE,80-depth,80));
            h.assertTrue(pool.water()==80 && pool.floor()==Math.max(76,78-depth),"bounded pool");
        }
        var deep=new Shape(Kind.GORGE,74,80);
        h.assertTrue(Erosion.scour(deep)==deep,"do not fill deep pools");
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
