package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

final class FallTest {
    static void run(GameTestHelper h) {
        var level=h.getLevel();
        var o=h.absolutePos(new BlockPos(0,0,0));
        for(int x=1;x<=18;x++) for(int z=1;z<=5;z++) for(int y=0;y<=31;y++) {
            int top=x<8?30:6;
            int depth=x>=8 && x<=14?5:2;
            var pos=o.offset(x,y,z);
            var b=x==1 || x==18 || z==1 || z==5 || y<=top-depth ? Blocks.STONE.defaultBlockState()
                    :y<=top?Blocks.WATER.defaultBlockState()
                    :x==8 && y<=30?AtlasBlocks.curtain(y==30):Blocks.AIR.defaultBlockState();
            level.setBlock(pos,b,2);
            if(!b.getFluidState().isEmpty()) level.scheduleTick(pos,Fluids.WATER,1);
        }
        h.runAfterDelay(200,()->{
            for(int z=2;z<=4;z++) {
                for(int y=7;y<=30;y++) {
                    var f=level.getFluidState(o.offset(8,y,z));
                    h.assertTrue(f.is(net.minecraft.tags.FluidTags.WATER) && !f.isSource(),"broken curtain "+y+" "+f);
                }
                h.assertTrue(level.getFluidState(o.offset(7,30,z)).isSource(),"dry lip");
                h.assertTrue(level.getFluidState(o.offset(9,6,z)).isSource(),"dry pool");
                h.assertTrue(!level.getFluidState(o.offset(9,7,z)).isSource(),"pool rose");
            }
            for(int x=1;x<=18;x++) for(int z:new int[]{0,6}) for(int y=0;y<=31;y++)
                h.assertTrue(level.getFluidState(o.offset(x,y,z)).isEmpty(),"side leak");
            h.succeed();
        });
    }

    private record Sample(long seed,int x,int z,int drop,int[][] bed,int[][] stage,int[][] high) {}
    private static Sample sample;
    static void capture(long seed,Highlands.Ridge r,AtlasTerrain terrain) {
        var foot=r.at(r.lip()+1,0);
        int pool=terrain.column(foot.x(),foot.z()).top();
        int drop=terrain.fallingTop(foot.x(),foot.z())-pool;
        if(sample!=null && sample.drop>=drop) return;
        int[][] bed=new int[19][17],stage=new int[19][17],high=new int[19][17];
        for(int x=0;x<19;x++) for(int z=0;z<17;z++) {
            var p=r.at(r.lip()+1+x-5,z-8);
            var c=terrain.column(p.x(),p.z());
            bed[x][z]=c.bed()-pool+9;
            stage[x][z]=c.top()-pool+9;
            high[x][z]=Math.max(c.top(),terrain.fallingTop(p.x(),p.z()))-pool+9;
        }
        sample=new Sample(seed,foot.x(),foot.z(),drop,bed,stage,high);
    }
    static void replay(GameTestHelper h) {
        var s=java.util.Objects.requireNonNull(sample,"no generated waterfall");
        sample=null;
        var level=h.getLevel();
        var o=h.absolutePos(new BlockPos(0,0,0));
        for(int x=0;x<19;x++) for(int z=0;z<17;z++) for(int y=0;y<=s.drop+14;y++) {
            var pos=o.offset(x,y,z);
            var b=x==0 || x==18 || z==0 || z==16 || y<=s.bed[x][z] ? Blocks.STONE.defaultBlockState()
                    :y<=s.stage[x][z]?Blocks.WATER.defaultBlockState()
                    :y<=s.high[x][z]?AtlasBlocks.curtain(y==s.high[x][z]):Blocks.AIR.defaultBlockState();
            level.setBlock(pos,b,2);
            if(!b.getFluidState().isEmpty()) level.scheduleTick(pos,Fluids.WATER,1);
        }
        h.runAfterDelay(200,()->{
            for(int z=7;z<=9;z++) {
                for(int y=s.stage[5][z]+1;y<=s.high[5][z];y++) {
                    var f=level.getFluidState(o.offset(5,y,z));
                    h.assertTrue(f.is(net.minecraft.tags.FluidTags.WATER) && !f.isSource(),"generated curtain "+y+" "+f);
                }
                h.assertTrue(level.getFluidState(o.offset(4,s.stage[4][z],z)).isSource(),"missing lip");
                h.assertTrue(level.getFluidState(o.offset(9,s.stage[9][z],z)).isSource(),"missing pool");
            }
            for(int x=1;x<18;x++) for(int z:new int[]{1,15}) for(int y=0;y<=s.drop+14;y++)
                h.assertTrue(level.getFluidState(o.offset(x,y,z)).isEmpty(),"generated side leak");
            System.out.printf("REPLAY16,%d,%d,%d,%d,200%n",s.seed,s.x,s.z,s.drop);
            h.succeed();
        });
    }
}
