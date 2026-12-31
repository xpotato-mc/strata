package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import static dev.xpotato.mc.strata.Landform.*;

final class WaterEdges {
    private static boolean natural(BlockState b) {
        return b.is(Blocks.STONE) || b.is(Blocks.GRAVEL) || b.is(Blocks.SAND) || b.is(Blocks.DIRT)
                || b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.CLAY) || b.is(Blocks.MUD);
    }
    // Extend upstream only within a sealed channel. Never excavate below a bank's surface.
    static int run(ChunkAccess chunk,Shape[] shapes,BlockPos mouth,Direction upstream) {
        int length=0;
        for(int i=1;i<=5;i++) {
            var q=mouth.relative(upstream,i);
            var back=q.relative(upstream);
            var left=q.relative(upstream.getClockWise());
            var right=q.relative(upstream.getCounterClockWise());
            if(!ForestFloor.sameChunk(mouth,back) || !ForestFloor.sameChunk(mouth,left)
                    || !ForestFloor.sameChunk(mouth,right)) break;
            var shape=shapes[(q.getX()&15)+16*(q.getZ()&15)];
            if(shape.kind()!=Kind.BANK || shape.floor()!=q.getY() || !natural(chunk.getBlockState(q))
                    || !chunk.getBlockState(q.above()).isAir() || !chunk.getBlockState(q.below()).blocksMotion()
                    || !chunk.getBlockState(left).blocksMotion() || !chunk.getBlockState(right).blocksMotion()
                    || !chunk.getBlockState(back).blocksMotion()) break;
            length=i;
        }
        for(int i=length;i>=0;i--) {
            var p=mouth.relative(upstream,i);
            chunk.setBlockState(p,Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,length-i),false);
            chunk.markPosForPostprocessing(p);
        }
        return length;
    }

    private static final net.minecraft.world.level.levelgen.synth.SimplexNoise DEPOSITS=
            new net.minecraft.world.level.levelgen.synth.SimplexNoise(net.minecraft.util.RandomSource.create(8351701L));

    // Continuous world coordinates. Climate displaces the field between seeds.
    static boolean patch(Point pt,int x,int z) {
        double u=x+19*pt.coast(),v=z+23*pt.erosion();
        return DEPOSITS.getValue(u*.073,v*.073)+.39*DEPOSITS.getValue(u*.193+31,v*.193-17)>.37;
    }

    static Block sediment(Shape s,Point pt,boolean lakeEdge,int sea,int x,int z) {
        boolean patch=((Math.floorDiv(x,4)*31+Math.floorDiv(z,3)*13)&3)==0;
        return material(s,pt,lakeEdge,sea,patch);
    }
    static Block material(Shape s,Point pt,boolean lakeEdge,int sea,boolean patch) {
        if(s.kind()==Kind.LAKE && s.water()-s.floor()<=2) return patch?Blocks.GRAVEL:Blocks.CLAY;
        if(s.form()==Erosion.Form.GRAVEL_BAR) return Blocks.GRAVEL;
        if(s.form()==Erosion.Form.SILT) return Blocks.MUD;
        if(s.form()==Erosion.Form.BRAID) return Blocks.SAND;
        if(s.kind()!=Kind.BANK || s.wet() || s.form()==Erosion.Form.WALL) return null;
        if(lakeEdge) return patch?Blocks.CLAY:Blocks.MUD;
        if(pt.coast()<0 && s.floor()<=sea+2) return patch?Blocks.GRAVEL:Blocks.SAND;
        if(s.form()==Erosion.Form.BAR) return patch?Blocks.GRAVEL:Blocks.SAND;
        return null;
    }
    static void decorate(ChunkAccess chunk,Landform grid,Shape[] shapes,int x,int z,int x0,int z0,int sea) {
        var s=shapes[x+16*z];
        boolean lake=false;
        if(s.kind()==Kind.BANK && !s.wet() && s.floor()<=sea+16 && grid.at(x,z).erosion()>.30) {
            for(int i=0;i<4;i++) {
                var d=ForestFloor.direction(i);
                int a=x+d.getStepX(),b=z+d.getStepZ();
                if(a<0 || a>15 || b<0 || b>15) continue;
                var other=shapes[a+16*b];
                if(other.kind()==Kind.LAKE && s.floor()==other.water()+1) { lake=true; break; }
            }
        }
        var point=grid.at(x,z);
        var block=grid.organicSediment()?material(s,point,lake,sea,patch(point,x0+x,z0+z))
                :sediment(s,point,lake,sea,x0+x,z0+z);
        if(block==null) return;
        var p=new BlockPos(x0+x,s.floor(),z0+z);
        if(!natural(chunk.getBlockState(p)) || !chunk.getBlockState(p.below()).blocksMotion()) return;
        var above=chunk.getBlockState(p.above());
        if(s.wet()?above.is(Blocks.WATER):above.isAir()) chunk.setBlockState(p,block.defaultBlockState(),false);
    }
}
