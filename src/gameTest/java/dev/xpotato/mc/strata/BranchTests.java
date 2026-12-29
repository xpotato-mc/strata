package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class BranchTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void branches(GameTestHelper h) {
        for(int height:new int[]{3,4,6,10}) {
            int count=0;
            for(int i=0;i<8;i++) if(Boughs.eligible(height,(long)i<<16)) count++;
            h.assertTrue(count==(height==3?0:height==4?1:height==6?2:4),"wood budget");
        }
        var w=h.getLevel();
        var c=new net.minecraft.world.level.ChunkPos(h.absolutePos(BlockPos.ZERO));
        var base=c.getMiddleBlockPosition(150);
        var owned=new java.util.HashSet<BlockPos>();
        var saved=new java.util.HashMap<BlockPos,BlockState>();
        var setter=new FoliagePlacer.FoliageSetter() {
            public void set(BlockPos p,BlockState s) { saved.putIfAbsent(p,w.getBlockState(p)); w.setBlock(p,s,19); }
            public boolean isSet(BlockPos p) { return owned.contains(p); }
        };
        for(var log:new Block[]{Blocks.OAK_LOG,Blocks.BIRCH_LOG,Strata.LOG.get(),Blocks.SPRUCE_LOG}) {
            var leaf=Boughs.foliage(log);
            for(int i=0;i<6;i++) w.setBlock(base.above(i),log.defaultBlockState(),19);
            var cap=base.above(6);
            owned.add(cap);
            setter.set(cap,Blocks.AZALEA_LEAVES.defaultBlockState());
            h.assertTrue(!Boughs.matchesCrown(w,base,log,leaf,setter),"mismatched crown");
            setter.set(cap,leaf.defaultBlockState());
            h.assertTrue(Boughs.matchesCrown(w,base,log,leaf,setter),"matching crown");
            var stem=base.above(2);
            var obstacle=stem.north(2);
            w.setBlock(obstacle,leaf.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true),19);
            h.assertTrue(!Boughs.arm(w,stem,Direction.NORTH,log,leaf,setter::set,setter,false,true,true,true)
                    && w.isEmptyBlock(stem.north()),"protected leaf or partial write");
            w.setBlock(obstacle,Blocks.AIR.defaultBlockState(),19);
            h.assertTrue(Boughs.grow(w,base,log,leaf,setter::set,setter,0,true)==1,"growth "+log);
            boolean spruce=log==Blocks.SPRUCE_LOG;
            var tip=stem.north(spruce?2:3);
            h.assertTrue(w.getBlockState(tip).is(log) && w.getBlockState(tip).getValue(RotatedPillarBlock.AXIS)==Direction.Axis.Z,"axis");
            h.assertTrue(w.getBlockState(tip.above()).is(Strata.NEST.get())!=spruce,"fork");
            if(!spruce) {
                var bird=FieldAnimal.Species.JAPANESE_TIT.type.get().create(w);
                bird.setPos(Vec3.atBottomCenterOf(tip.above(2).north()));
                var perch=bird.perch();
                h.assertTrue(perch!=null && perch.equals(Vec3.atBottomCenterOf(tip.above()).add(0,.25,0)),"nest selection "+perch);
                w.setBlockAndUpdate(tip,Blocks.AIR.defaultBlockState());
                h.assertTrue(w.isEmptyBlock(tip.above()),"floating nest");
            }
            base=base.above(12);
        }
        var edge=new BlockPos(-1,201,-8);
        saved.clear();
        setter.set(edge,Blocks.OAK_LOG.defaultBlockState());
        try {
            h.assertTrue(!Boughs.arm(w,edge,Direction.EAST,Blocks.OAK_LOG,Blocks.OAK_LEAVES,
                    setter::set,setter,false,true,true,true),"boundary");
            h.assertTrue(Boughs.arm(w,edge,Direction.WEST,Blocks.OAK_LOG,Blocks.OAK_LEAVES,
                    setter::set,setter,false,true,true,false),"inward branch");
        } finally {
            saved.forEach((p,s)->w.setBlock(p,s,19));
        }
        natural(h);
        h.succeed();
    }

    private static void natural(GameTestHelper h) {
        var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.parse("strata:cave_probe"));
        var w=h.getLevel().getServer().getLevel(key);
        var src=w.getChunkSource();
        var biomes=src.getGenerator().getBiomeSource();
        var sampler=src.randomState().sampler();
        var r=new java.util.Random(310);
        int chunks=0;
        for(int i=0;i<50000 && chunks<16;i++) {
            int x=r.nextInt(-3000,3000),z=r.nextInt(-3000,3000);
            if(!biomes.getNoiseBiome(x*4+2,18,z*4+2,sampler).is(Biomes.BIRCH_FOREST)) continue;
            var chunk=w.getChunk(x,z);
            chunks++;
            for(int dx=0;dx<16;dx++) for(int dz=0;dz<16;dz++) {
                int top=chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,dx,dz);
                for(int y=top;y>top-14;y--) {
                    var p=new BlockPos(16*x+dx,y,16*z+dz);
                    var s=chunk.getBlockState(p);
                    if(!s.is(Blocks.BIRCH_LOG) || s.getValue(RotatedPillarBlock.AXIS)==Direction.Axis.Y) continue;
                    var d=s.getValue(RotatedPillarBlock.AXIS)==Direction.Axis.X?Direction.EAST:Direction.NORTH;
                    if(!ForestFloor.sameChunk(p,p.relative(d)) || !ForestFloor.sameChunk(p,p.relative(d.getOpposite()))) continue;
                    var trunk=Blocks.BIRCH_LOG.defaultBlockState();
                    var a=p.relative(d,2);
                    var b=p.relative(d.getOpposite(),2);
                    boolean connected=(ForestFloor.sameChunk(p,a) && chunk.getBlockState(a).equals(trunk)
                            && chunk.getBlockState(a.below()).equals(trunk))
                            || (ForestFloor.sameChunk(p,b) && chunk.getBlockState(b).equals(trunk)
                            && chunk.getBlockState(b.below()).equals(trunk));
                    if(connected && chunk.getBlockState(p.relative(d)).equals(s) && chunk.getBlockState(p.relative(d.getOpposite())).equals(s)) {
                        System.out.println("STRATA_BRANCH_OK birch="+p+" chunks="+chunks);
                        return;
                    }
                }
            }
        }
        h.fail("No generated birch bough in "+chunks+" chunks");
    }
}
