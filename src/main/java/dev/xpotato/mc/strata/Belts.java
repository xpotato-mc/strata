package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Natural rock contacts. Core can recognize these without linking either mod. */
final class Belts {
    enum Kind { NONE, OCEAN, FAULT }
    static Kind kind(Landform.Shape shape,Landform.Point p) {
        if(shape.kind()==Landform.Kind.SEA && shape.floor()<=22 && Landform.oceanRidge(p)>.38)
            return Kind.OCEAN;
        if(shape.kind()==Landform.Kind.RIDGE && shape.floor()>=105 && Landform.fault(p)>.45)
            return Kind.FAULT;
        return Kind.NONE;
    }
    static void apply(ChunkAccess chunk,Landform.Shape[] shapes,Landform grid,int x0,int z0) {
        var pos=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++) {
            var s=shapes[i];
            if(s.kind()!=Landform.Kind.SEA && s.kind()!=Landform.Kind.RIDGE) continue;
            int x=i&15,z=i>>4;
            var band=kind(s,grid.at(x,z));
            if(band==Kind.NONE) continue;
            pos.set(x0+x,s.floor()-2,z0+z);
            var a=chunk.getBlockState(pos);
            var b=chunk.getBlockState(pos.below());
            if(!(a.is(Blocks.STONE) || a.is(Blocks.DEEPSLATE))
                    || !(b.is(Blocks.STONE) || b.is(Blocks.DEEPSLATE))) continue;
            chunk.setBlockState(pos,(band==Kind.OCEAN?Blocks.TUFF:Blocks.GRANITE).defaultBlockState(),false);
            chunk.setBlockState(pos.below(),Blocks.ANDESITE.defaultBlockState(),false);
        }
    }
}
