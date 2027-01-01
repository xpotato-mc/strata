package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class DeepStrataTests {
    private static final long SEED=1284863595303955787L;
    private static ProtoChunk run(GameTestHelper h,int cx,int cz){
        var registry=h.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        var c=new ProtoChunk(new ChunkPos(cx,cz),UpgradeData.EMPTY,
                LevelHeightAccessor.create(-1024,2048),registry,null);
        for(int i=c.getSectionIndex(-970);i<=c.getSectionIndex(-178);i++) {
            c.getSections()[i]=new HeightBands.Uniform(true,c.getSection(i).getBiomes());
        }
        DeepStrata.generate(c,SEED);
        return c;
    }

    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=200)
    public static void deepDeposits(GameTestHelper h) {
        int rails=0,posts=0,water=0,ore=0;
        for(boolean mine:new boolean[]{true,false}){
            var site=DeepStrata.site(SEED,-1634,-1923,mine);
            h.assertTrue(!site.east() && (mine?site.y()==-789:site.y()==-211),"deep anchor");
            for(int cx=(site.x()>>4)-1;cx<=(site.x()>>4)+1;cx++){
                for(int cz=(site.z()>>4)-1;cz<=(site.z()>>4)+1;cz++){
                    var c=run(h,cx,cz);
                    var again=run(h,cx,cz);
                    var cursor=new net.minecraft.core.BlockPos.MutableBlockPos();
                    for(int x=cx*16;x<cx*16+16;x++)for(int z=cz*16;z<cz*16+16;z++){
                        for(int y=site.y()-10;y<=site.y()+10;y++){
                            var b=c.getBlockState(cursor.set(x,y,z));
                            if(b!=again.getBlockState(cursor))h.fail("different deep replay");
                            if(b.is(Blocks.RAIL))rails++;
                            if(b.is(Blocks.SPRUCE_LOG))posts++;
                            if(b.is(Blocks.WATER)){
                                water++;
                                h.assertTrue(!mine && y<=site.y(),"water above lens or in gallery");
                            }
                            if(b.is(Blocks.DEEPSLATE_IRON_ORE) || b.is(Blocks.DEEPSLATE_GOLD_ORE)
                                    || b.is(Blocks.DEEPSLATE_COPPER_ORE) || b.is(Blocks.DEEPSLATE_REDSTONE_ORE)
                                    || b.is(Blocks.DEEPSLATE_LAPIS_ORE))ore++;
                        }
                    }
                }
            }
        }
        System.out.println("DEEP27 rails="+rails+" posts="+posts+" water="+water+" ore="+ore);
        h.assertTrue(rails==48 && posts>0 && water>100 && ore>0,"missing cross-boundary geometry");
        h.succeed();
    }
}
