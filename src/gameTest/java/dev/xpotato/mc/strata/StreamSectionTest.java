package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class StreamSectionTest {
    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=320)
    public static void streamDrop(GameTestHelper h) {
        if("1".equals(System.getenv("STRATA_GORGES"))) {FallTest.run(h);return;}
        var world=h.getLevel();
        var origin=h.absolutePos(new BlockPos(0,0,0));
        for(int z:new int[]{1,5}) {
            int drop=z==1?2:3;
            for(int x=1;x<=18;x++) for(int off=-1;off<=1;off++) for(int y=0;y<=7;y++) {
                int stage=x<9?6:6-drop;
                Block block=x==1 || x==18?Blocks.STONE:switch(StreamSection.block(y,off,stage,x==9?6:stage,x==2)) {
                    case AIR -> Blocks.AIR;
                    case ROCK -> Blocks.STONE;
                    case SOURCE -> Blocks.WATER;
                };
                world.setBlock(origin.offset(x,y,z+off),block.defaultBlockState(),2);
            }
            for(int x=2;x<=17;x++) for(int y=0;y<=6;y++) {
                var pos=origin.offset(x,y,z);
                if(!world.getFluidState(pos).isEmpty()) world.scheduleTick(pos,Fluids.WATER,1);
            }
        }
        h.runAfterDelay(100,()->{
            for(int z:new int[]{1,5}) {
                int drop=z==1?2:3;
                for(int y=7-drop;y<=6;y++) {
                    var f=world.getFluidState(origin.offset(9,y,z));
                    h.assertTrue(!f.isEmpty() && !f.isSource(),"missing flow or raised source at "+y);
                }
                h.assertTrue(world.getFluidState(origin.offset(2,6,z)).isSource(),"spring dried");
                h.assertTrue(world.getFluidState(origin.offset(16,6-drop,z)).isSource(),"pool lost");
                h.assertTrue(world.getFluidState(origin.offset(16,7-drop,z)).isEmpty(),"pool rose");
            }
            for(int x=0;x<20;x++) for(int y=0;y<8;y++)
                h.assertTrue(world.getFluidState(origin.offset(x,y,3)).isEmpty(),"bank breach");
            h.succeed();
        });
    }

    // The three-step profile exported by RiverScale. A separate trough
    // catches water escaping through either shoulder.
    static void torrent(GameTestHelper h) {
        var world=h.getLevel();
        var origin=h.absolutePos(new BlockPos(0,0,0));
        for(int x=1;x<=18;x++) {
            int stage=6-Math.clamp(x-8,0,3);
            for(int off=-1;off<=1;off++) for(int y=0;y<=7;y++) {
                Block block=x==1 || x==18?Blocks.STONE:switch(StreamSection.block(y,off,stage,6-Math.clamp(x-9,0,3),x==2)) {
                    case AIR -> Blocks.AIR;
                    case ROCK -> Blocks.STONE;
                    case SOURCE -> Blocks.WATER;
                };
                var p=origin.offset(x,y,3+off);
                world.setBlock(p,block.defaultBlockState(),2);
                if(block==Blocks.WATER) world.scheduleTick(p,Fluids.WATER,1);
            }
        }
        h.runAfterDelay(100,()->{
            for(int x=2;x<18;x++) {
                int stage=6-Math.clamp(x-8,0,3);
                h.assertTrue(world.getFluidState(origin.offset(x,stage,3)).isSource(),"lost source "+x);
                h.assertTrue(!world.getFluidState(origin.offset(x,stage+1,3)).isSource(),"raised source "+x);
                for(int side:new int[]{1,5}) for(int y=0;y<=7;y++)
                    h.assertTrue(world.getFluidState(origin.offset(x,y,side)).isEmpty(),"torrent leak");
            }
            h.succeed();
        });
    }
}
