package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

final class Springs {
    static final class Sinter extends Block {
        Sinter() { super(Properties.ofFullCopy(Blocks.CALCITE)); }
        @Override public void animateTick(BlockState state,Level world,BlockPos p,RandomSource random) {
            if(random.nextInt(3)!=0 || !world.getBlockState(p.above()).is(Blocks.WATER)
                    || !world.isEmptyBlock(p.above(2))) return;
            world.addParticle(ParticleTypes.CLOUD,p.getX()+random.nextDouble(),p.getY()+2.05,
                    p.getZ()+random.nextDouble(),0,.035,0);
        }
    }

    static void surface(WorldGenLevel w,ChunkPos chunk) {
        long bits=w.getSeed() ^ chunk.toLong();
        bits=(bits^(bits>>>30))*0xbf58476d1ce4e5b9L;
        bits=(bits^(bits>>>27))*0x94d049bb133111ebL;
        if(((bits^(bits>>>31))&7)!=0) return;
        var p=chunk.getMiddleBlockPosition(0);
        int y=w.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,p.getX(),p.getZ())-1;
        if(y>=68 && y<=192 && w.getBlockState(p.atY(y-5)).is(Geology.VOLCANIC.block.get()))
            pool(w,p.atY(y));
    }
    // The shallow bowl has a closed rim and a solid bottom before any source is placed.
    static boolean pool(WorldGenLevel w,BlockPos p) {
        for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++) {
            if(x*x+z*z>10) continue;
            var q=p.offset(x,0,z);
            if(!ForestFloor.sameChunk(p,q) || !w.ensureCanWrite(q) || !w.ensureCanWrite(q.below())) return false;
            var b=w.getBlockState(q);
            if(!(Underground.host(b)||b.is(Blocks.DIRT)||b.is(Blocks.GRASS_BLOCK))
                    || !w.isEmptyBlock(q.above()) || !w.isEmptyBlock(q.above(2))) return false;
            var floor=w.getBlockState(q.below());
            if(!(Underground.host(floor)||floor.is(Blocks.DIRT))) return false;
        }
        for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++) {
            int r=x*x+z*z;
            var q=p.offset(x,0,z);
            if(r<=4) w.setBlock(q.below(),(r<=1?Strata.SINTER.get():Blocks.CALCITE).defaultBlockState(),2);
            else if(r<=10) w.setBlock(q,(r<=6?Blocks.CALCITE:Blocks.SMOOTH_BASALT).defaultBlockState(),2);
        }
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++)
            if(x*x+z*z<=4) w.setBlock(p.offset(x,0,z),Blocks.WATER.defaultBlockState(),2);
        return true;
    }

    // Extend the existing karst basin under the centre of the vault, bounded by calcite.
    static boolean runnel(WorldGenLevel w,BlockPos p,Direction dir) {
        for(int v=2;v<=5;v++) for(int u=-1;u<=1;u++) {
            var q=p.relative(dir,v).relative(dir.getClockWise(),u);
            if(!ForestFloor.sameChunk(p,q) || !w.getBlockState(q.below()).is(Blocks.CALCITE)
                    || !Underground.host(w.getBlockState(q.below(2))) || !w.isEmptyBlock(q)) return false;
        }
        if(!w.getBlockState(p.relative(dir,6).below()).is(Blocks.WATER)) return false;
        for(int v=3;v<=5;v++) w.setBlock(p.relative(dir,v).below(),Blocks.WATER.defaultBlockState(),2);
        return true;
    }

    // Deepen only the centre of an already connected karst pool. Preserve its calcite sill.
    static boolean karst(WorldGenLevel w,BlockPos p,Direction dir) {
        var pool=p.relative(dir,7);
        var side=dir.getClockWise();
        for(int v=-1;v<=1;v++) for(int u=-1;u<=1;u++) {
            var q=pool.relative(dir,v).relative(side,u);
            if(!ForestFloor.sameChunk(p,q) || !w.getBlockState(q.below()).is(Blocks.WATER)) return false;
            for(int y=2;y<=4;y++) if(!Underground.host(w.getBlockState(q.below(y)))) return false;
        }
        var source=p.relative(dir,9).below();
        if(!ForestFloor.sameChunk(p,source.relative(dir)) || !ForestFloor.sameChunk(p,source)
                || !w.ensureCanWrite(source) || !w.ensureCanWrite(pool.below(3))) return false;
        if(!w.getBlockState(source).is(Blocks.CALCITE) || !w.isEmptyBlock(source.above())) return false;
        for(Direction d:Direction.values()) {
            if(d==dir.getOpposite() || d==Direction.UP) continue;
            var q=source.relative(d);
            if(!ForestFloor.sameChunk(p,q) || !Underground.host(w.getBlockState(q))) return false;
        }
        w.setBlock(pool.below(2),Blocks.WATER.defaultBlockState(),2);
        w.setBlock(pool.below(3),Blocks.WATER.defaultBlockState(),2);
        w.setBlock(source,Blocks.WATER.defaultBlockState(),2);
        return true;
    }
}
