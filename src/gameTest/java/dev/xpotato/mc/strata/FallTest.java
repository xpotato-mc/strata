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
    private static Sample sample,pair,rock,side;
    private static int length;
    static void sideSample(long seed,AtlasTerrain terrain) {
        if(side!=null)return;
        for(var s:terrain.springs) {
            if(s.drop()<16 || s.path().size()>13)continue;
            int dx=s.foot().x()-s.source().x(),dz=s.foot().z()-s.source().z();
            int[][] bed=new int[19][17],stage=new int[19][17],high=new int[19][17];
            for(int i=0;i<19;i++)for(int j=0;j<17;j++) {
                int x=s.source().x()+dx*(i-3)-dz*(j-8),z=s.source().z()+dz*(i-3)+dx*(j-8);
                var c=terrain.column(x,z);
                bed[i][j]=c.bed()-s.stage()+9;
                stage[i][j]=c.top()-s.stage()+9;
                high[i][j]=Math.max(c.top(),terrain.fallingTop(x,z))-s.stage()+9;
            }
            side=new Sample(seed,s.source().x(),s.source().z(),s.drop(),bed,stage,high);
            length=s.path().size();
            break;
        }
    }
    static void capture(long seed,Highlands.Ridge r,AtlasTerrain terrain) {
        if(rock==null)for(var b:terrain.splits) {
            if(!b.center().equals(r.at(b.u(),b.v())) || b.radius()<2 || Math.abs(b.v())>2)continue;
            int y=terrain.column(b.center().x(),b.center().z()).bed();
            int[][] bed=new int[19][17],stage=new int[19][17],high=new int[19][17];
            for(int i=0;i<19;i++)for(int j=0;j<17;j++) {
                var p=r.at(b.u()+i-9,b.v()+j-8);
                var c=terrain.column(p.x(),p.z());
                bed[i][j]=c.bed()-y+15;
                high[i][j]=stage[i][j]=c.top()-y+15;
            }
            rock=new Sample(seed,b.center().x(),b.center().z(),20,bed,stage,high);
            break;
        }
        if(terrain.curved() && r.lowerLift()>0) {
            if(pair==null)pair=section(seed,r,terrain,3,r.footLip());
            return;
        }
        var single=section(seed,r,terrain,5,r.lip());
        if(sample==null || sample.drop<single.drop)sample=single;
    }
    private static Sample section(long seed,Highlands.Ridge r,AtlasTerrain terrain,int start,int last) {
        var foot=r.at(r.lip()+1,0);
        var base=r.at(last+1,0);
        int pool=terrain.column(base.x(),base.z()).top();
        int drop=terrain.fallingTop(foot.x(),foot.z())-pool;

        int[][] bed=new int[19][17],stage=new int[19][17],high=new int[19][17];
        for(int x=0;x<19;x++) for(int z=0;z<17;z++) {
            var p=r.at(r.lip()+1+x-start,z-8);
            var c=terrain.column(p.x(),p.z());
            bed[x][z]=c.bed()-pool+9;
            stage[x][z]=c.top()-pool+9;
            high[x][z]=Math.max(c.top(),terrain.fallingTop(p.x(),p.z()))-pool+9;
        }
        return new Sample(seed,foot.x(),foot.z(),drop,bed,stage,high);
    }
    static void replay(GameTestHelper h) {
        var s=java.util.Objects.requireNonNull(sample,"no generated waterfall");
        var second=pair;
        var lateral=side;
        side=null;
        var fork=rock;
        sample=null;pair=null;rock=null;
        var o=h.absolutePos(new BlockPos(0,0,0));
        if("1".equals(System.getenv("STRATA_CURVES")))java.util.Objects.requireNonNull(second,"no pair");
        if("1".equals(System.getenv("STRATA_CURVES")))java.util.Objects.requireNonNull(fork,"no boulder");
        if(fork!=null)place(h,o.above(160),fork);
        if("1".equals(System.getenv("STRATA_CURVES")))java.util.Objects.requireNonNull(lateral,"no tributary");
        if(lateral!=null)place(h,o.above(220),lateral);
        place(h,o,s);
        if(second!=null)place(h,o.above(80),second);
        for(int delay:new int[]{200,1200})h.runAfterDelay(delay,()->{
            verify(h,o,s,1,delay);
            if(second!=null)verify(h,o.above(80),second,2,delay);
            if(fork!=null) {
                var origin=o.above(160);
                for(int i=6;i<=12;i++)for(int j=6;j<=10;j++) {
                    var p=origin.offset(i,fork.stage[i][j],j);
                    boolean wet=fork.stage[i][j]>fork.bed[i][j];
                    h.assertTrue(wet==(h.getLevel().getFluidState(p).isSource()),"fork changed "+p);
                    if(i==6 || i==12 || j==6 || j==10)h.assertTrue(wet,"missing bypass");
                    if(j==8 && i>6 && i<12)h.assertTrue(!wet && h.getLevel().getFluidState(p.above()).isEmpty(),"submerged rock");
                }
                System.out.printf("FORK,%d,%d,%d,%d%n",fork.seed,fork.x,fork.z,delay);
            }
            if(lateral!=null) {
                var p=o.above(220);
                for(int i=3;i<=3+length;i++)
                    h.assertTrue(h.getLevel().getFluidState(p.offset(i,lateral.stage[i][8],8)).isSource(),"tributary dry "+i);
                for(int y=10;y<=9+lateral.drop;y++) {
                    var f=h.getLevel().getFluidState(p.offset(4,y,8));
                    h.assertTrue(f.is(net.minecraft.tags.FluidTags.WATER) && !f.isSource(),"side fall "+y);
                }
                for(int i=3;i<3+length-1;i++)for(int j:new int[]{7,9}) {
                    var q=p.offset(i,lateral.bed[i][j]+1,j);
                    h.assertTrue(h.getLevel().getFluidState(q).isEmpty(),"spill "+q);
                }
                System.out.printf("SIDE,%d,%d,%d,%d,%d%n",lateral.seed,lateral.x,lateral.z,lateral.drop,delay);
            }
            if(delay==1200)h.succeed();
        });
    }
    private static void place(GameTestHelper h,BlockPos o,Sample s) {
        var level=h.getLevel();
        for(int x=0;x<19;x++) for(int z=0;z<17;z++) for(int y=0;y<=s.drop+14;y++) {
            var pos=o.offset(x,y,z);
            var b=x==0 || x==18 || z==0 || z==16 || y<=s.bed[x][z] ? Blocks.STONE.defaultBlockState()
                    :y<=s.stage[x][z]?Blocks.WATER.defaultBlockState()
                    :y<=s.high[x][z]?AtlasBlocks.curtain(y==s.high[x][z]):Blocks.AIR.defaultBlockState();
            level.setBlock(pos,b,2);
            if(!b.getFluidState().isEmpty()) level.scheduleTick(pos,Fluids.WATER,1);
        }
    }
    private static void verify(GameTestHelper h,BlockPos o,Sample s,int expected,int delay) {
        var level=h.getLevel();
        for(int z=7;z<=9;z++) {
            int curtains=0;
            for(int x=1;x<18;x++) {
                int stage=s.stage[x][z],high=s.high[x][z];
                if(high>stage)curtains++;
                for(int y=stage+1;y<=high;y++) {
                    var f=level.getFluidState(o.offset(x,y,z));
                    h.assertTrue(f.is(net.minecraft.tags.FluidTags.WATER) && !f.isSource(),"broken fall "+x+","+y+","+z);
                }
                h.assertTrue(level.getFluidState(o.offset(x,stage,z)).isSource(),"lost pool or lip "+x+","+z);
            }
            h.assertTrue(curtains==expected,"wrong cascade count");
        }
        for(int x=1;x<18;x++) for(int z:new int[]{1,15}) for(int y=0;y<=s.drop+14;y++)
            if(s.stage[x][z]==s.bed[x][z])
                h.assertTrue(level.getFluidState(o.offset(x,y,z)).isEmpty(),"side leak "+x+","+z);
        System.out.printf("REPLAY,%d,%d,%d,%d,%d,%d%n",s.seed,s.x,s.z,s.drop,expected,delay);
    }
}
