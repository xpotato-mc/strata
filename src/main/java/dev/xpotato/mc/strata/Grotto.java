package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;

/** A flooded notch under the lip. All reads, writes and the outlet belong to one chunk. */
final class Grotto {
    record Mouth(BlockPos at,Direction inward) {
        BlockPos column(int v,int u) {
            return at.relative(inward,v).relative(inward.getClockWise(),u);
        }
        boolean fits() {
            return ForestFloor.sameChunk(at,column(-1,-4)) && ForestFloor.sameChunk(at,column(11,4));
        }
    }

    static Mouth plan(Cataract site) {
        Direction dir=site.dx()==1?Direction.EAST:site.dx()==-1?Direction.WEST:
                site.dz()==1?Direction.SOUTH:Direction.NORTH;
        for(int i=0;i<=2*(site.radius()-6);i++) {
            int side=(i%2==0?1:-1)*((i+1)/2);
            int t=site.lip(side);
            if(site.lip(side-1)>t || site.lip(side+1)>t) continue;
            int x=site.x()+t*site.dx()-side*site.dz(),z=site.z()+t*site.dz()+side*site.dx();
            var mouth=new Mouth(new BlockPos(x,site.level(),z),dir);
            if(mouth.fits()) return mouth;
        }
        return null;
    }

    static boolean generate(ChunkAccess chunk,Cataract site) {
        if(Math.abs(site.along(chunk.getPos().getMinBlockX()+8,chunk.getPos().getMinBlockZ()+8)-48)>25) return false;
        var m=plan(site);
        return m!=null && carve(chunk,m);
    }

    static boolean carve(ChunkAccess chunk,Mouth m) {
        if(m.at().getY()-3<chunk.getMinBuildHeight() || m.at().getY()+6>=chunk.getMaxBuildHeight()) return false;
        if(!chunk.getPos().equals(new net.minecraft.world.level.ChunkPos(m.at())) || !m.fits() || !chunk.getAllReferences().isEmpty()
                || !chunk.getAllStarts().isEmpty()) return false;
        var outlet=m.column(-1,0);
        if(!chunk.getBlockState(outlet).is(Blocks.WATER) || !chunk.getBlockState(outlet.above()).isAir()) return false;

        // Preflight the whole vault, its floor, side walls and back before excavating.
        for(int v=0;v<=11;v++) {
            int width=v==0?1:v<=2?2:4;
            for(int u=-width;u<=width;u++) {
                var p=m.column(v,u);
                for(int h=-3;h<=6;h++) {
                    var b=chunk.getBlockState(p.above(h));
                    if(!(b.is(Blocks.STONE) || b.is(Blocks.ANDESITE) || b.is(Blocks.DIORITE)
                            || b.is(Blocks.CALCITE) || b.is(Geology.KARST.block.get()))) return false;
                }
            }
        }

        for(int v=0;v<=9;v++) {
            int width=v==0?0:v<=3?1:v==4 || v==9?2:3;
            for(int u=-width;u<=width;u++) {
                var p=m.column(v,u);
                int roof=v<4?3:5-Math.abs(u)/2;
                int depth=u==0?1:0;
                if(v>=5 && Math.abs(u)<=2 && (v!=9 || Math.abs(u)<=1))
                    depth=v>=6 && v<=8 && Math.abs(u)<=1?3:1;
                for(int h=1-depth;h<=roof;h++)
                    chunk.setBlockState(p.above(h),(h>0?Blocks.CAVE_AIR:Blocks.WATER).defaultBlockState(),false);
                if(depth==0 && (v+u)%3==0)
                    chunk.setBlockState(p,Blocks.CALCITE.defaultBlockState(),false);
                if(v>=5 && Math.abs(u)==2 && (v+u)%2==0)
                    chunk.setBlockState(p.above(roof),Blocks.DRIPSTONE_BLOCK.defaultBlockState(),false);
            }
        }
        // One exposed spring in a rock niche. The water below the outlet joins the plunge basin.
        var spring=m.column(10,0).above();
        chunk.setBlockState(spring,Blocks.WATER.defaultBlockState(),false);
        chunk.markPosForPostprocessing(spring);
        return true;
    }
}
