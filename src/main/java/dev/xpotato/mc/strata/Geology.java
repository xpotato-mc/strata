package dev.xpotato.mc.strata;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.neoforge.registries.DeferredRegister;

enum Geology {
    KARST("bedded_limestone"), VOLCANIC("volcanic_breccia"), CONTACT("skarn");
    final String id;
    Supplier<Block> block;
    Geology(String id) { this.id=id; }

    static void register(DeferredRegister.Blocks blocks,DeferredRegister.Items items) {
        for(var g:values()) {
            g.block=blocks.register(g.id,()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)));
            items.registerSimpleBlockItem(g.id,g.block);
        }
    }
    static boolean rock(BlockState b) {
        return b.is(KARST.block.get()) || b.is(VOLCANIC.block.get()) || b.is(CONTACT.block.get());
    }
    // One continuous field shared with topography. The contact zone cuts the carbonate belt.
    static Geology zone(Landform.Point p) {
        if(p.coast()<.08 || Math.abs(p.valley())<.21) return null;
        if(p.erosion()<-.56 && Math.abs(p.valley())>.46) return VOLCANIC;
        if(p.erosion()<-.54 || p.erosion()>-.22 || p.valley()<0) return null;
        if(Landform.fault(p)>.35) return CONTACT;
        return KARST;
    }
    Block layer(int depth) {
        if(this==CONTACT) {
            if(depth==4 || depth==6 || depth==7) return KARST.block.get();
            if(depth>=15) return Blocks.GRANITE;
        }
        return block.get();
    }
    static void apply(ChunkAccess chunk,Landform.Shape[] shapes,Landform grid,int x0,int z0) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++) {
            var s=shapes[i];
            if(s.floor()<68 || s.floor()>192 || (s.kind()!=Landform.Kind.BASE && s.kind()!=Landform.Kind.RIDGE)) continue;
            int u=i&15,v=i>>4;
            var p=grid.at(u,v);
            var g=zone(p);
            if(g==null) continue;
            int x=x0+u,z=z0+v;
            boolean fault=Belts.kind(s,p)==Belts.Kind.FAULT;
            if(fault && g!=CONTACT) continue;
            // Leave the original marker pair at depths 2 and 3 untouched.
            for(int dy=4;dy<=16;dy++) {
                cursor.set(x,s.floor()-dy,z);
                var old=chunk.getBlockState(cursor);
                if(!old.is(Blocks.STONE) && !(fault && (old.is(Blocks.GRANITE)||old.is(Blocks.ANDESITE)))) continue;
                var rock=g.layer(dy);
                if(!old.is(rock)) chunk.setBlockState(cursor,rock.defaultBlockState(),false);
            }
            // Clues on exposed rock only. Never strip soil or add a new solid column.
            cursor.set(x,s.floor(),z);
            if(chunk.getBlockState(cursor).is(Blocks.STONE) && chunk.getBlockState(cursor.above()).isAir())
                chunk.setBlockState(cursor,g.block.get().defaultBlockState(),false);
        }
    }
}
