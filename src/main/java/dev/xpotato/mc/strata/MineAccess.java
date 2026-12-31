package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import static net.minecraft.world.level.block.Blocks.*;

// The selected corridor owns the entire exit. Never load or modify adjacent chunks.
final class MineAccess {
    record Door(BlockPos at,Direction out) {}
    static Door anchor(StructureStart start) {
        Door best=null;
        for(var piece:start.getPieces()) {
            var b=piece.getBoundingBox();
            if(b.getYSpan()!=3 || Math.min(b.getXSpan(),b.getZSpan())!=3 ||
                    Math.max(b.getXSpan(),b.getZSpan())<5) continue;
            var across=b.getXSpan()==3?Direction.EAST:Direction.SOUTH;
            var mid=b.getCenter().atY(b.minY());
            for(var dir:new Direction[]{across,across.getOpposite()}) {
                var p=mid.relative(dir);
                if(!fits(p,dir,8) || !ForestFloor.sameChunk(p,mid)) continue;
                if(best==null || best.at.getY()<p.getY()) best=new Door(p,dir);
            }
        }
        return best;
    }
    private static boolean fits(BlockPos p,Direction d,int n) {
        var side=d.getClockWise();
        return ForestFloor.sameChunk(p,p.relative(side,-1)) && ForestFloor.sameChunk(p,p.relative(side))
                && ForestFloor.sameChunk(p,p.relative(d,n));
    }
    static void decorate(WorldGenLevel w,ChunkAccess c,StructureManager manager) {
        var reg=w.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var mine=reg.get(ResourceLocation.withDefaultNamespace("mineshaft"));
        var mesa=reg.get(ResourceLocation.withDefaultNamespace("mineshaft_mesa"));
        if(c.getReferencesForStructure(mine).isEmpty() && c.getReferencesForStructure(mesa).isEmpty()) return;
        var starts=manager.startsForStructure(c.getPos(),s->true);
        if(starts.size()!=1) return;
        var start=starts.getFirst();
        if(start.getStructure()!=mine && start.getStructure()!=mesa) return;
        var door=anchor(start);
        if(door==null || !c.getPos().equals(new ChunkPos(door.at))) return;
        var side=door.out.getClockWise();
        for(int step:new int[]{0,-1,1}) {
            var p=door.at.relative(side,step);
            if(!fits(p,door.out,8) || !c.getBlockState(p).isAir() || !c.getBlockState(p.above()).isAir()) continue;
            int top=surface(c,p.relative(door.out,2));
            if(top<w.getSeaLevel() || top+6>=w.getMaxBuildHeight()) continue;
            int rise=top+1-p.getY();
            if(rise<0 || rise>96) continue;
            if(build(c,p,door.out,rise,start.getStructure()==mesa)) {
                var berth=p.above(rise).relative(door.out,portal(p,door.out,rise)+2);
                var cart=net.minecraft.world.entity.EntityType.MINECART.create(w.getLevel());
                if(cart!=null) {
                    cart.moveTo(berth.getX()+.5,berth.getY()+.0625,berth.getZ()+.5,door.out.toYRot(),0);
                    w.addFreshEntityWithPassengers(cart);
                }
                return;
            }
        }
    }
    private static int surface(ChunkAccess c,BlockPos p) {
        return c.getHeight(Heightmap.Types.WORLD_SURFACE_WG,p.getX()&15,p.getZ()&15);
    }
    private static boolean earth(BlockState b) {
        return b.getFluidState().isEmpty() && !b.hasBlockEntity() && (Underground.host(b)
                || b.is(BlockTags.DIRT) || b.is(BlockTags.TERRACOTTA) || b.is(SANDSTONE)
                || b.is(RED_SANDSTONE) || b.is(GRAVEL) || b.is(BlockTags.SAND) || b.is(CLAY));
    }
    private static boolean clear(ChunkAccess c,BlockPos p) {
        var b=c.getBlockState(p);
        if(!b.isAir() && !earth(b)) return false;
        for(var d:Direction.values()) {
            var q=p.relative(d);
            if(!ForestFloor.sameChunk(p,q) || !c.getFluidState(q).isEmpty()) return false;
        }
        return true;
    }
    private static void put(ChunkAccess c,BlockPos p,Block b) { c.setBlockState(p,b.defaultBlockState(),false); }
    static boolean inclined(BlockPos p,Direction d,int rise) {
        return rise<=9 && fits(p,d,rise+5);
    }
    static int portal(BlockPos p,Direction d,int rise) {
        return inclined(p,d,rise)?rise+1:2;
    }
    static boolean build(ChunkAccess c,BlockPos p,Direction d,int rise,boolean mesa) {
        if(rise<0 || rise>96 || !c.getPos().equals(new ChunkPos(p)) || !fits(p,d,8)) return false;
        var side=d.getClockWise();
        boolean slope=inclined(p,d,rise);
        int portal=portal(p,d,rise),end=portal+4;
        var top=p.above(rise);
        // Require a dry, nearly level landing. Validate the entire excavation before writing.
        for(int i=portal;i<=end;i++) for(int u=-1;u<=1;u++) {
            var a=top.relative(d,i).relative(side,u);
            int y=surface(c,a);
            if(y<a.getY()-2 || y>a.getY() || !earth(c.getBlockState(a.atY(y)))) return false;
            for(int j=-1;j<=3;j++) {
                var b=c.getBlockState(a.above(j));
                if(!b.isAir() && !earth(b)) return false;
            }
        }
        if(!c.getBlockState(p).isAir() || !c.getBlockState(p.above()).isAir()
                || !c.getBlockState(p.below()).isSolidRender(c,p.below())) return false;
        for(int i=1;i<=portal;i++) {
            var over=top.relative(d,i);
            if(!c.getFluidState(over).isEmpty() || !c.getFluidState(over.atY(surface(c,over))).isEmpty()) return false;
            int base=slope?Math.min(i-1,rise):0;
            var a=p.relative(d,i).above(base);
            if(!earth(c.getBlockState(a.below()))) return false;
            int high=!slope && i==2?rise+2:2;
            for(int j=0;j<=high;j++) {
                var v=a.above(j);
                if(!clear(c,v)) return false;
                if(!slope && i==2 && j<rise && !earth(c.getBlockState(v.relative(d)))) return false;
            }
            if(c.getBlockState(a.above(high+1)).getBlock() instanceof FallingBlock) return false;
        }
        var wood=mesa?DARK_OAK_LOG:OAK_LOG;
        var boards=mesa?DARK_OAK_PLANKS:OAK_PLANKS;
        for(int i=portal;i<=end;i++) for(int u=-1;u<=1;u++) {
            var a=top.relative(d,i).relative(side,u);
            put(c,a.below(),boards);
            for(int j=0;j<=3;j++) put(c,a.above(j),AIR);
        }
        c.setBlockState(p,Underground.rail(d),false);
        for(int i=1;i<=portal;i++) {
            var a=p.relative(d,i).above(slope?Math.min(i-1,rise):0);
            for(int j=0;j<=2;j++) put(c,a.above(j),CAVE_AIR);
            if(!slope && i==2) {
                for(int y=0;y<rise;y++) {
                    put(c,a.above(y).relative(d),wood);
                    c.setBlockState(a.above(y),LADDER.defaultBlockState().setValue(LadderBlock.FACING,d.getOpposite()),false);
                }
            } else {
                put(c,a.below(),boards);
                var rail=Underground.rail(d);
                if(slope && i<=rise) rail=rail.setValue(RailBlock.SHAPE,switch(d) {
                    case NORTH -> RailShape.ASCENDING_NORTH;
                    case SOUTH -> RailShape.ASCENDING_SOUTH;
                    case EAST -> RailShape.ASCENDING_EAST;
                    default -> RailShape.ASCENDING_WEST;
                });
                c.setBlockState(a,rail,false);
            }
        }
        for(int i=portal+1;i<end;i++) c.setBlockState(top.relative(d,i),Underground.rail(d),false);
        put(c,top.relative(d,end),wood);
        var gate=top.relative(d,portal);
        for(int u:new int[]{-1,1}) for(int y=0;y<=2;y++) put(c,gate.relative(side,u).above(y),wood);
        for(int u=-1;u<=1;u++) put(c,gate.relative(side,u).above(3),boards);
        if(!slope) put(c,gate.above(2),CHAIN);
        return true;
    }
}
