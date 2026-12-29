package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;

/** A bounded search along four interior columns. Never request adjacent chunks. */
final class CaveFeatures {
    private CaveFeatures() {}

    static void decorate(ChunkAccess chunk,long seed,CaveRegions caves) {
        if(!chunk.getAllReferences().isEmpty() || !chunk.getAllStarts().isEmpty()) return;
        var pos=chunk.getPos();
        long hash=Cavern.sample(seed,pos.x,pos.z);
        int attempts=0;
        var cursor=new BlockPos.MutableBlockPos();
        for(int n=0;n<4;n++) {
            int corner=(n+(int)hash)&3;
            int x=pos.getMinBlockX()+6+(corner&1)*3,z=pos.getMinBlockZ()+6+(corner>>1)*3;
            for(int q=-12;q<=8;q++) {
                var biome=chunk.getNoiseBiome(x>>2,q,z>>2);
                if(!member(caves,biome)) continue;
                for(int y=q*4;y<q*4+4;y++) {
                    cursor.set(x,y,z);
                    if(!chunk.getBlockState(cursor).isAir() || !host(chunk,cursor.below())) continue;
                    if(interior(chunk,cursor,biome) && place(chunk,cursor.immutable(),caves,biome,hash+n,RiverNavigation.groundwater(),
                            RiverNavigation.CAVE_GROWTH.get())) return;
                    if(++attempts>=6) return;
                }
            }
        }
    }

    // Reserve the largest possible footprint only when it stays in one biome.
    private static boolean interior(ChunkAccess chunk,BlockPos p,Holder<Biome> biome) {
        for(int y=(p.getY()-3)>>2;y<=(p.getY()+5)>>2;y++)
            for(int x=(p.getX()-6)>>2;x<=(p.getX()+6)>>2;x++)
                for(int z=(p.getZ()-6)>>2;z<=(p.getZ()+6)>>2;z++)
                    if(!chunk.getNoiseBiome(x,y,z).equals(biome)) return false;
        return true;
    }

    static boolean member(CaveRegions c,Holder<Biome> b) {
        return b.equals(c.limestone()) || b.equals(c.crystal()) || b.equals(c.lake())
                || b.equals(c.volcanic()) || b.equals(c.fungal());
    }

    private static boolean host(ChunkAccess c,BlockPos p) {
        var s=c.getBlockState(p);
        return Underground.host(s) && !s.is(Blocks.CALCITE) && !s.is(MineTimbers.ORES);
    }

    static boolean place(ChunkAccess c,BlockPos p,CaveRegions caves,Holder<Biome> biome,long hash,
                         boolean water,boolean growth) {
        int x=p.getX()&15,z=p.getZ()&15;
        if(x<6 || x>9 || z<6 || z>9 || !c.getPos().equals(new net.minecraft.world.level.ChunkPos(p))
                || p.getY()-3<c.getMinBuildHeight() || p.getY()+7>=c.getMaxBuildHeight()
                || !c.getBlockState(p).isAir() || !host(c,p.below())) return false;
        if(biome.equals(caves.lake())) return water && pool(c,p,hash);
        if(biome.equals(caves.volcanic())) return tube(c,p,(hash&1)==0);
        boolean mushroom=biome.equals(caves.fungal()),crystal=biome.equals(caves.crystal());
        if(mushroom && !growth || !mushroom && !crystal && !biome.equals(caves.limestone())) return false;
        if(crystal) for(int i=1;i<6;i++) if(!c.getBlockState(p.above(i)).isAir()) return false;
        for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) {
            int r=dx*dx+dz*dz;
            if(r>10) continue;
            var at=p.offset(dx,0,dz);
            if(!c.getBlockState(at).isAir() || !host(c,at.below())) continue;
            long pattern=Cavern.sample(hash,dx,dz);
            if(mushroom) {
                var plant=(pattern&3)==0?Blocks.RED_MUSHROOM:Blocks.BROWN_MUSHROOM;
                boolean fruit=r==0 || (pattern&7)<2;
                c.setBlockState(at.below(),(fruit?Blocks.MYCELIUM:Blocks.MOSS_BLOCK).defaultBlockState(),false);
                c.setBlockState(at,(fruit?plant:Blocks.MOSS_CARPET).defaultBlockState(),false);
            } else if(crystal) {
                c.setBlockState(at.below(),Blocks.CALCITE.defaultBlockState(),false);
                int h=r==0?6:r<=1?3:r>=4 && (pattern&3)==0?2:0;
                for(int i=0;i<h && c.getBlockState(at.above(i)).isAir();i++)
                    c.setBlockState(at.above(i),(i==h-1?Blocks.AMETHYST_BLOCK:Blocks.CALCITE).defaultBlockState(),false);
            } else {
                c.setBlockState(at.below(),Geology.KARST.block.get().defaultBlockState(),false);
                if(r==0 || (pattern&7)==0) {
                    c.setBlockState(at,Blocks.DRIPSTONE_BLOCK.defaultBlockState(),false);
                    if(c.getBlockState(at.above()).isAir()) c.setBlockState(at.above(),Blocks.POINTED_DRIPSTONE.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.PointedDripstoneBlock.TIP_DIRECTION,net.minecraft.core.Direction.UP),false);
                }
            }
        }
        return true;
    }

    // Validate the whole rim and bed first. No ore removal or partial flooding on rejection.
    private static boolean pool(ChunkAccess c,BlockPos p,long hash) {
        int radius=(hash&1)==0?4:3;
        for(int dx=-radius-1;dx<=radius+1;dx++) for(int dz=-radius-1;dz<=radius+1;dz++) {
            int r=dx*dx+dz*dz;
            if(r>(radius+1)*(radius+1)) continue;
            var a=p.offset(dx,0,dz);
            if(r<=radius*radius && !c.getBlockState(a).isAir()) return false;
            for(int i=1;i<=3;i++) if(!host(c,a.below(i))) return false;
        }
        for(int dx=-radius;dx<=radius;dx++) for(int dz=-radius;dz<=radius;dz++) {
            int r=dx*dx+dz*dz;
            if(r>radius*radius) continue;
            var a=p.offset(dx,0,dz);
            int depth=r<=(radius-1)*(radius-1)?2:1;
            c.setBlockState(a.below(depth+1),Geology.KARST.block.get().defaultBlockState(),false);
            for(int i=1;i<=depth;i++) c.setBlockState(a.below(i),Blocks.WATER.defaultBlockState(),false);
        }
        return true;
    }

    // A dry, cooled tube intersecting an existing passage. Keep the enclosing rock intact.
    private static boolean tube(ChunkAccess c,BlockPos p,boolean east) {
        for(int pass=0;pass<2;pass++) for(int u=-6;u<=6;u++) for(int v=-3;v<=3;v++) {
            var col=p.offset(east?u:v,0,east?v:u);
            int roof=3-Math.abs(v);
            for(int y=-1;y<=roof+1;y++) {
                var a=col.above(y);
                if(pass==0) {
                    if(!host(c,a) && !(y>=0 && c.getBlockState(a).isAir())) return false;
                } else if(Math.abs(u)<=5 && Math.abs(v)<=2 && y<=roof) {
                    var b=y>=0?Blocks.CAVE_AIR:v==0?Blocks.SMOOTH_BASALT:Blocks.BASALT;
                    c.setBlockState(a,b.defaultBlockState(),false);
                }
            }
        }
        return true;
    }
}
