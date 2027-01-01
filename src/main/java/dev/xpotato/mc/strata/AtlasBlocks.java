package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import java.util.EnumSet;

/** Experimental first writer. Never called as a repair pass on an existing chunk. */
final class AtlasBlocks {
    private final AtlasTerrain terrain;
    private final SimplexNoise cavity,table;
    AtlasBlocks(AtlasTerrain terrain,long seed) {
        this.terrain=terrain;
        cavity=new SimplexNoise(RandomSource.create(seed^0x61b16e54L));
        table=new SimplexNoise(RandomSource.create(seed^0x728139a5L));
    }
    static BlockState curtain(boolean top) {
        return Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,top?1:8);
    }
    void fill(ProtoChunk chunk) {
        for(var section:chunk.getSections()) if(!section.hasOnlyAir())
            throw new IllegalArgumentException("First writer requires a fresh chunk");
        var p=new BlockPos.MutableBlockPos();
        int low=chunk.getMinBuildHeight();
        for(int i=0;i<256;i++) {
            int x=chunk.getPos().getMinBlockX()+(i&15),z=chunk.getPos().getMinBlockZ()+(i>>4);
            var c=terrain.column(x,z);
            int high=Math.max(c.top(),terrain.fallingTop(x,z));
            if(c.bed()<low+5 || high>=chunk.getMaxBuildHeight()) throw new IllegalArgumentException("world height");
            int aquifer=-18+(int)Math.round(12*table.getValue(x/180.0,z/180.0));
            for(int y=low;y<=high;y++) {
                BlockState b;
                if(y==low) b=Blocks.BEDROCK.defaultBlockState();
                else if(y>c.top()) b=curtain(y==high);
                else if(y>c.bed()) b=Blocks.WATER.defaultBlockState();
                else if(y<=c.bed()-12 && y<32 && y>low+5 && cavity.getValue(x/42.0,y/23.0,z/42.0)>.56) {
                    if(y>aquifer) continue;
                    b=Blocks.WATER.defaultBlockState();
                } else b=(y<0?Blocks.DEEPSLATE:Blocks.STONE).defaultBlockState();
                chunk.setBlockState(p.set(x,y,z),b,false);
            }
        }
        Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
    }
}
