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
    final GorgeBanks banks;
    private final FanBlocks sediment;
    private final SimplexNoise cavity,table;
    AtlasBlocks(AtlasTerrain terrain,long seed) {
        this.terrain=terrain;
        banks=new GorgeBanks(terrain,seed);
        sediment=new FanBlocks(seed);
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
        for(int i=0;i<256;i++) {
            int x=chunk.getPos().getMinBlockX()+(i&15),z=chunk.getPos().getMinBlockZ()+(i>>4);
            var blocks=column(x,z,chunk);
            for(int j=0;j<blocks.length;j++) if(!blocks[j].isAir())
                chunk.setBlockState(p.set(x,j+chunk.getMinBuildHeight(),z),blocks[j],false);
        }
        Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
    }

    int height(int x,int z,Heightmap.Types type) {
        var c=terrain.column(x,z);
        if(!banks.cover.isEmpty()) {
            var overlay=banks.cover.get(new OutletSurvey.Pos(x,z));
            if(overlay!=null)for(var e:overlay.descendingMap().entrySet())
                if(e.getKey()>=c.bed() && type.isOpaque().test(e.getValue()))return e.getKey()+1;
        }
        return 1+(type.isOpaque().test(Blocks.WATER.defaultBlockState())?Math.max(c.top(),terrain.fallingTop(x,z)):c.bed());
    }
    BlockState[] column(int x,int z,net.minecraft.world.level.LevelHeightAccessor chunk) {
        return build(x,z,chunk,terrain.column(x,z),chunk.getMinBuildHeight(),new BlockState[chunk.getHeight()]);
    }
    // Only the immediate surface writer may borrow this buffer. Never let
    // a retained NoiseColumn refer to a subsequent column's scratch space.
    private static final ThreadLocal<BlockState[]> work=ThreadLocal.withInitial(()->new BlockState[2048]);
    BlockState[] slice(int x,int z,net.minecraft.world.level.chunk.ChunkAccess chunk,AtlasTerrain.Column c,int start){
        return build(x,z,chunk,c,start,work.get());
    }
    private BlockState[] build(int x,int z,net.minecraft.world.level.LevelHeightAccessor chunk,AtlasTerrain.Column c,int start,BlockState[] blocks){
        int low=chunk.getMinBuildHeight();
        java.util.Arrays.fill(blocks,start-low,blocks.length,Blocks.AIR.defaultBlockState());
        int high=Math.max(c.top(),terrain.fallingTop(x,z));
        if(c.bed()<low+5 || high>=chunk.getMaxBuildHeight()) throw new IllegalArgumentException("world height");
        var p=new OutletSurvey.Pos(x,z);
        var face=banks.faces.get(p);
        var deposit=terrain.fans.material(p);
        var bank=terrain.bankRelief.kinds.get(p);
        boolean bar=terrain.braid.bars.containsKey(p);
        boolean gravel=terrain.gravelFlat.columns.containsKey(p);
        boolean marsh=terrain.floodplain.columns.containsKey(p);
        boolean rock=!terrain.rocks.isEmpty() && terrain.rocks.containsKey(new OutletSurvey.Pos(x,z));
        int aquifer=-18+(int)Math.round(12*table.getValue(x/180.0,z/180.0));
        int active=low==-1024?-96:low;
        if(active>low && start==low) {
            java.util.Arrays.fill(blocks,1,active-low,Blocks.DEEPSLATE.defaultBlockState());
            blocks[0]=Blocks.BEDROCK.defaultBlockState();
        }
        for(int y=Math.max(active,start);y<=high;y++) {
            BlockState b;
            if(y==low) b=Blocks.BEDROCK.defaultBlockState();
            else if(y>c.top()) b=curtain(y==high);
            else if(y>c.bed()) b=Blocks.WATER.defaultBlockState();
            else if(gravel && y>=c.bed()-2) {
                double grain=RiverNoise.sample(x,z,9,841)+.48*RiverNoise.sample(x,z,3,842);
                b=(grain<-.52?Blocks.SAND:grain>.66 && y==c.bed()?Blocks.COARSE_DIRT:Blocks.GRAVEL).defaultBlockState();
            }
            else if(bar && y>=c.bed()-2)
                b=(RiverNoise.sample(x,z,6,817)>.22?Blocks.GRAVEL:Blocks.SAND).defaultBlockState();
            else if(bank!=null && y>=c.bed()-(bank==BankRelief.Kind.CLIFF?4:2)) {
                double patch=RiverNoise.sample(x,z,5,819);
                b=(switch(bank) {
                    case CLIFF -> patch>.33?Blocks.ANDESITE:Blocks.STONE;
                    case TALUS -> patch>.15?Blocks.COBBLESTONE:Blocks.GRAVEL;
                    case LEVEE -> y<c.bed()?Blocks.DIRT:patch>.29?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK;
                    case MARSH -> y<c.bed()?Blocks.CLAY:patch>-.18?Blocks.MUD:Blocks.GRASS_BLOCK;
                }).defaultBlockState();
            }
            else if(marsh && y==c.bed()) b=(c.bed()<c.top()?Blocks.CLAY:
                    RiverNoise.sample(x,z,5,321)>0?Blocks.MUD:Blocks.GRASS_BLOCK).defaultBlockState();
            else if(deposit!=null && c.bed()-y<deposit.depth())
                b=sediment.layer(p,deposit,c.bed()-y,c.top()>c.bed());
            else if(y<=c.bed()-12 && y<32 && y>active+5 && cavity.getValue(x/42.0,y/23.0,z/42.0)>.56) {
                if(y>aquifer) continue;
                b=Blocks.WATER.defaultBlockState();
            } else if(face!=null && c.bed()-y<face.depth())b=face.layer(y,c.bed()-y);
            else if(rock && y>=c.bed()-6)b=Blocks.ANDESITE.defaultBlockState();
            else if(terrain.curved() && y==c.bed()) {
                boolean sand=c.river() && terrain.cell(new OutletSurvey.Pos(x,z)).form()==RiverScale.Form.INNER;
                b=(sand?Blocks.SAND:c.river()?Blocks.GRAVEL:c.bed()<c.top()?Blocks.SAND:
                        c.bed()>115?Blocks.STONE:Blocks.GRASS_BLOCK).defaultBlockState();
            } else if(terrain.curved() && y>c.bed()-4 && c.bed()<=115) b=Blocks.DIRT.defaultBlockState();
            else b=(y<0?Blocks.DEEPSLATE:Blocks.STONE).defaultBlockState();
            blocks[y-low]=b;
        }
        int notch=terrain.notch(p);
        if(!c.river() && notch>low && notch>=start && notch<c.bed() && blocks[notch-low+1].blocksMotion()
                && !(blocks[notch-low+1].getBlock() instanceof net.minecraft.world.level.block.FallingBlock))
            blocks[notch-low]=Blocks.AIR.defaultBlockState();
        var overlay=banks.cover.get(p);
        if(overlay!=null)for(var e:overlay.entrySet()) {
            if(e.getKey()<=high && c.river())throw new IllegalStateException("covered water "+p);
            blocks[e.getKey()-low]=e.getValue();
        }
        return blocks;
    }
}
