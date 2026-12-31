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
    // Lazy holder: the deferred registers must already be bound before resolving blocks.
    private static final class Palette {
        static final java.util.Map<Block,Block> TYPES=new java.util.IdentityHashMap<>();
        static {
            TYPES.put(Blocks.OAK_LOG,Blocks.OAK_LEAVES);
            TYPES.put(Blocks.DARK_OAK_LOG,Blocks.DARK_OAK_LEAVES);
            TYPES.put(Blocks.BIRCH_LOG,Blocks.BIRCH_LEAVES);
            TYPES.put(Blocks.SPRUCE_LOG,Blocks.SPRUCE_LEAVES);
            TYPES.put(Blocks.ACACIA_LOG,Blocks.ACACIA_LEAVES);
            TYPES.put(Blocks.CHERRY_LOG,Blocks.CHERRY_LEAVES);
            TYPES.put(Blocks.JUNGLE_LOG,Blocks.JUNGLE_LEAVES);
            TYPES.put(Strata.LOG.get(),Strata.LEAVES.get());
            for(var wood:RegionalTrees.WOODS.values()) TYPES.put(wood.log().get(),wood.leaves().get());
        }
    }
    static Block foliage(Block log) { return Palette.TYPES.get(log); }

    static boolean eligible(int height,long hash) {
        // Keep the expected wood bonus small, particularly on short trunks.
        int eighths=height<4?0:height<=5?1:height<=8?2:4;
        return ((hash>>>16)&7)<eighths;
    }

    public static void decorate(WorldGenRegion world,BlockPos base,BiConsumer<BlockPos,BlockState> logs,
            FoliagePlacer.FoliageSetter leaves) {
        var generator=world.getLevel().getChunkSource().getGenerator();
        if(world.getLevel().dimension()!=Level.OVERWORLD && !(generator instanceof Continents)) return;
        if(!world.getCenter().equals(new net.minecraft.world.level.ChunkPos(base))) return;
        var log=world.getBlockState(base).getBlock();
        var leaf=foliage(log);
        if(leaf==null) return;
        boolean vanilla=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(log).getNamespace().equals("minecraft");
        if(!(vanilla?RiverNavigation.VANILLA_BOUGHS:RiverNavigation.STRATA_BOUGHS).get()) return;
        long hash=Mth.getSeed(base)^world.getSeed();
        hash=(hash^(hash>>>27))*0x94d049bb133111ebL;
        if(((hash>>>16)&7)>=4) return;
        // A gallery owns four chunks including its open shaft. Keep those crowns
        // vanilla so additional leaves never overhang the protected skylight.
        if(generator instanceof Continents g && g.layout>=20 && RiverNavigation.caverns()
                && RiverNavigation.groundwater() && KarstGallery.occupied(world)) return;
        if(matchesCrown(world,base,log,leaf,leaves))
            grow(world,base,log,leaf,logs,leaves,hash,RiverNavigation.NESTS.get());
    }

    // Azaleas and third-party trees may share the trunk, but not the crown.
    static boolean matchesCrown(WorldGenLevel world,BlockPos base,Block log,Block leaf,
            FoliagePlacer.FoliageSetter leaves) {
        int top=0;
        while(top<24 && world.getBlockState(base.above(top)).is(log)) top++;
        for(int y=top+1;y>=Math.max(2,top-4);y--) {
            var center=base.above(y);
            if(leaves.isSet(center) && world.getBlockState(center).is(leaf)) return true;
            for(var side:Direction.Plane.HORIZONTAL) {
                var p=center.relative(side);
                if(leaves.isSet(p) && world.getBlockState(p).is(leaf)) return true;
            }
        }
        return false;
    }

    enum Age { YOUNG, MATURE, OLD }
    static Age age(int height,long hash) {
        int roll=(int)(hash>>>44)&7;
        if(height<5 || height<8 && roll==7) return Age.YOUNG;
        if(height>=6 && roll<(height>=9?4:2)) return Age.OLD;
        return Age.MATURE;
    }

    static boolean attach(WorldGenLevel world,BlockPos stem,Direction dir,Block log,Block detail) {
        var p=stem.relative(dir);
        var entry=p.relative(dir);
        if(!ForestFloor.sameChunk(stem,entry) || !world.getBlockState(stem).is(log)
                || !world.isEmptyBlock(p) || !world.isEmptyBlock(p.above())
                || !world.isEmptyBlock(entry) || !world.ensureCanWrite(p)) return false;
        var s=TreeDetail.match(detail.defaultBlockState().setValue(TreeDetail.FACE,dir),log);
        // Base foliage is complete at doPlace RETURN. Details are neither logs
        // nor leaves: adding them to either setter would alter leaf distances.
        return s.canSurvive(world,p) && world.setBlock(p,s,19);
    }

    static int grow(WorldGenLevel world,BlockPos base,Block log,Block leaf,
            BiConsumer<BlockPos,BlockState> logs,FoliagePlacer.FoliageSetter leaves,long hash,boolean nests) {
        return grow(world,base,log,leaf,logs,leaves,hash,nests,RiverNavigation.DETAILS.get());
    }

    // Counts main limbs, including the single slender perch on young trees.
    static int grow(WorldGenLevel world,BlockPos base,Block log,Block leaf,
            BiConsumer<BlockPos,BlockState> logs,FoliagePlacer.FoliageSetter leaves,long hash,boolean nests,boolean details) {
        int height=0;
        while(height<24 && world.getBlockState(base.above(height)).is(log)) height++;
        if(!eligible(height,hash) || base.getY()+height+2>=world.getMaxBuildHeight()) return 0;
        boolean needle=log==Blocks.SPRUCE_LOG || log==RegionalTrees.WOODS.get(RegionalTrees.Tree.SUGI).log().get()
                || log==RegionalTrees.WOODS.get(RegionalTrees.Tree.LARCH).log().get()
                || log==RegionalTrees.WOODS.get(RegionalTrees.Tree.SILVER_FIR).log().get();
        var age=details?age(height,hash):Age.MATURE;
        int first=(int)(hash>>>22)&3,placed=0;
        int y=Math.max(2,height-(needle?5:4)-(int)((hash>>>25)&1));
        if(details && age==Age.YOUNG) {
            for(int i=0;i<4;i++) if(attach(world,base.above(y),ForestFloor.direction((first+i)&3),log,Strata.TWIG.get())) return 1;
            return 0;
        }
        for(int turn=0;turn<4;turn++) {
            var dir=ForestFloor.direction((first+turn)&3);
            int dy=placed==0?y:y+2;
            boolean fork=!needle && height>=5 && placed==0;
            if(arm(world,base.above(dy),dir,log,leaf,logs,leaves,needle,fork,
                    ((hash>>>29)&1)==0,nests && fork && ((hash>>>32)&3)==0,details)) {
                placed++;
                if((details && age!=Age.OLD) || height<10 || placed==2 || ((hash>>>39)&3)!=0) break;
                turn++; // leave a gap between whorls
            }
        }
        if(details && age==Age.OLD) {
            int lower=Math.max(2,y-2);
            for(int i=0;i<4;i++) {
                var side=ForestFloor.direction((first+2+i)&3);
                if(attach(world,base.above(lower),side,log,Strata.HOLLOW.get())) break;
            }
            for(int i=0;i<4;i++) {
                var side=ForestFloor.direction((first+1+i)&3);
                if(attach(world,base.above(lower+1),side,log,Strata.DEAD.get())) break;
            }
        }
        return placed;
    }

    static boolean arm(WorldGenLevel world,BlockPos stem,Direction dir,Block log,Block leaf,
            BiConsumer<BlockPos,BlockState> logs,FoliagePlacer.FoliageSetter leaves,
            boolean needle,boolean fork,boolean left,boolean nest,boolean details) {
        // A short elbow carries a leaf fan. Reserve the timber fork for a nest.
        int length=needle || nest || left?2:1;
        Direction side=left?dir.getCounterClockWise():dir.getClockWise();
        if(!ForestFloor.sameChunk(stem,stem.relative(dir,length+1)) || !world.isEmptyBlock(stem.relative(dir,length+1))
                || !world.ensureCanWrite(stem.relative(dir,length+1))) return false;
        var tip=stem.relative(dir,length);
        var spur=tip.relative(side);
        var approach=tip.relative(dir);
        if(!ForestFloor.sameChunk(stem,approach) || !ForestFloor.sameChunk(stem,spur.relative(side))
                || !world.getBlockState(stem).is(log)) return false;
        // Do not invalidate the foliage positions used later by tree decorators.
        // Reserve a two-block-high landing and a clear entrance from outside.
        if(nest) for(int i=1;i<=2;i++) if(!world.isEmptyBlock(tip.above(i)) || !world.isEmptyBlock(approach.above(i))) return false;
        for(int i=1;i<=length;i++) {
            var p=stem.relative(dir,i);
            if(!world.isEmptyBlock(p) || !world.ensureCanWrite(p)) return false;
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
        if(fork && nest) logs.accept(spur,wood.setValue(RotatedPillarBlock.AXIS,side.getAxis()));
        else leaves.set(spur,leaf.defaultBlockState());
        var fan=fork?spur:tip;
        for(var q:new BlockPos[]{spur.above(),spur.relative(side),spur.relative(dir.getOpposite()),fan.below()})
            if(world.isEmptyBlock(q) && world.ensureCanWrite(q)) leaves.set(q,leaf.defaultBlockState());
        if(fork) {
            for(var q:new BlockPos[]{spur.above(2),spur.above().relative(side),spur.above().relative(dir.getOpposite())})
                if(world.isEmptyBlock(q) && world.ensureCanWrite(q)) leaves.set(q,leaf.defaultBlockState());
        }
        // Hide the end grain. Keep the two blocks above the approach clear for birds.
        leaves.set(approach,leaf.defaultBlockState());
        if(!nest) {
            if(world.isEmptyBlock(tip.above())) leaves.set(tip.above(),leaf.defaultBlockState());
            var outer=tip.relative(side.getOpposite());
            if(ForestFloor.sameChunk(stem,outer) && world.isEmptyBlock(outer) && world.ensureCanWrite(outer))
                leaves.set(outer,leaf.defaultBlockState());
        }
        if(nest) world.setBlock(tip.above(),Strata.NEST.get().defaultBlockState(),19);
        return true;
    }
}
