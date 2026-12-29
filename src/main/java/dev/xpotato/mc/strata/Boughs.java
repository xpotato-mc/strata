package dev.xpotato.mc.strata;

import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;

/** An optional side crown on a live tree placement. No searches through existing forests. */
public final class Boughs {
    private Boughs() {}
    static Block foliage(Block log) {
        if(log==Blocks.OAK_LOG) return Blocks.OAK_LEAVES;
        if(log==Blocks.DARK_OAK_LOG) return Blocks.DARK_OAK_LEAVES;
        if(log==Blocks.BIRCH_LOG) return Blocks.BIRCH_LEAVES;
        if(log==Blocks.SPRUCE_LOG) return Blocks.SPRUCE_LEAVES;
        if(log==Blocks.ACACIA_LOG) return Blocks.ACACIA_LEAVES;
        if(log==Blocks.CHERRY_LOG) return Blocks.CHERRY_LEAVES;
        if(log==Blocks.JUNGLE_LOG) return Blocks.JUNGLE_LEAVES;
        if(log==Strata.LOG.get()) return Strata.LEAVES.get();
        for(var wood:RegionalTrees.WOODS.values()) if(log==wood.log().get()) return wood.leaves().get();
        return null;
    }

    public static void decorate(WorldGenRegion world,BlockPos base,BiConsumer<BlockPos,BlockState> logs,
            FoliagePlacer.FoliageSetter leaves) {
        if(world.getLevel().dimension()!=Level.OVERWORLD && !(world.getLevel().getChunkSource().getGenerator() instanceof Continents)) return;
        var log=world.getBlockState(base).getBlock();
        var leaf=foliage(log);
        if(leaf==null) return;
        boolean vanilla=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(log).getNamespace().equals("minecraft");
        if(!(vanilla?RiverNavigation.VANILLA_BOUGHS:RiverNavigation.STRATA_BOUGHS).get()) return;
        long hash=Mth.getSeed(base)^world.getSeed();
        hash=(hash^(hash>>>27))*0x94d049bb133111ebL;
        if(((hash>>>16)&3)==0) return;
        grow(world,base,log,leaf,logs,leaves,hash,RiverNavigation.NESTS.get());
    }

    static int grow(WorldGenLevel world,BlockPos base,Block log,Block leaf,
            BiConsumer<BlockPos,BlockState> logs,FoliagePlacer.FoliageSetter leaves,long hash,boolean nests) {
        int height=0;
        while(height<24 && world.getBlockState(base.above(height)).is(log)) height++;
        if(height<4 || base.getY()+height+2>=world.getMaxBuildHeight()) return 0;
        boolean needle=log==Blocks.SPRUCE_LOG || log==RegionalTrees.WOODS.get(RegionalTrees.Tree.SUGI).log().get()
                || log==RegionalTrees.WOODS.get(RegionalTrees.Tree.LARCH).log().get()
                || log==RegionalTrees.WOODS.get(RegionalTrees.Tree.SILVER_FIR).log().get();
        int first=(int)(hash>>>22)&3,placed=0;
        int y=Math.max(2,height-(needle?5:4)-(int)((hash>>>25)&1));
        for(int turn=0;turn<4;turn++) {
            var dir=ForestFloor.direction((first+turn)&3);
            int dy=placed==0?y:y+2;
            boolean fork=!needle && height>=5 && placed==0;
            if(arm(world,base.above(dy),dir,log,leaf,logs,leaves,needle,fork,
                    ((hash>>>29)&1)==0,nests && fork && ((hash>>>32)&3)==0)) {
                placed++;
                if(height<8 || placed==2 || ((hash>>>39)&1)==0) break;
                turn++; // leave a gap between whorls
            }
        }
        return placed;
    }

    static boolean arm(WorldGenLevel world,BlockPos stem,Direction dir,Block log,Block leaf,
            BiConsumer<BlockPos,BlockState> logs,FoliagePlacer.FoliageSetter leaves,
            boolean needle,boolean fork,boolean left,boolean nest) {
        int length=needle?2:3;
        Direction side=left?dir.getCounterClockWise():dir.getClockWise();
        if(needle && ForestFloor.sameChunk(stem,stem.relative(dir,3))
                && world.getBlockState(stem.relative(dir,2).above()).is(leaf)) length++;
        var tip=stem.relative(dir,length);
        var spur=tip.relative(side);
        var approach=tip.relative(dir);
        if(!ForestFloor.sameChunk(stem,approach) || !ForestFloor.sameChunk(stem,spur.relative(side))
                || !world.getBlockState(stem).is(log)) return false;
        // Only the trunk path may replace foliage, and only this tree's own leaves.
        // Reserve a two-block-high landing and a clear entrance from outside.
        for(int i=1;i<=2;i++) if(!world.isEmptyBlock(tip.above(i)) || !world.isEmptyBlock(approach.above(i))) return false;
        for(int i=1;i<=length;i++) {
            var p=stem.relative(dir,i);
            var s=world.getBlockState(p);
            if(!world.ensureCanWrite(p) || !(s.isAir() || (s.is(leaf) && leaves.isSet(p)
                    && !s.getValue(LeavesBlock.PERSISTENT) && s.getFluidState().isEmpty()))) return false;
            for(Direction d:Direction.values()) {
                var q=p.relative(d);
                if(!ForestFloor.sameChunk(stem,q) || (!q.equals(stem) && world.getBlockState(q).is(net.minecraft.tags.BlockTags.LOGS))) return false;
            }
        }
        if(!world.isEmptyBlock(spur) || !world.ensureCanWrite(spur) || !world.ensureCanWrite(tip.above())) return false;
        if(fork) for(Direction d:Direction.values()) {
            var q=spur.relative(d);
            if(!ForestFloor.sameChunk(stem,q) || world.getBlockState(q).is(net.minecraft.tags.BlockTags.LOGS)) return false;
        }
        var wood=log.defaultBlockState();
        for(int i=1;i<=length;i++) logs.accept(stem.relative(dir,i),wood.setValue(RotatedPillarBlock.AXIS,dir.getAxis()));
        if(fork) logs.accept(spur,wood.setValue(RotatedPillarBlock.AXIS,side.getAxis()));
        else leaves.set(spur,leaf.defaultBlockState());
        var fan=fork?spur:tip;
        for(var q:new BlockPos[]{spur.above(),spur.relative(side),spur.relative(dir.getOpposite()),fan.below()})
            if(world.isEmptyBlock(q) && world.ensureCanWrite(q)) leaves.set(q,leaf.defaultBlockState());
        if(fork) {
            for(var q:new BlockPos[]{spur.above(2),spur.above().relative(side),spur.above().relative(dir.getOpposite())})
                if(world.isEmptyBlock(q) && world.ensureCanWrite(q)) leaves.set(q,leaf.defaultBlockState());
        }
        if(nest) world.setBlock(tip.above(),Strata.NEST.get().defaultBlockState(),19);
        return true;
    }
}
