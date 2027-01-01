package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.MiscOverworldFeatures;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.neoforge.event.level.LevelEvent;
import java.util.function.Function;

/** First creation only. Test a bounded set of actual chunks after a cheap
 * climate scan; never load the intervening ocean or alter an existing save. */
final class WatershedSpawn {
    static void create(LevelEvent.CreateSpawnPosition event) {
        if(!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || !(level.getChunkSource().getGenerator() instanceof Continents g) || g.layout!=46)return;
        var state=level.getChunkSource().randomState();
        var origin=new ChunkPos(state.sampler().findSpawnPosition()).getMiddleBlockPosition(0);
        if(room(g,state,level,origin))return;
        var spawn=find(g,state,level,origin,p->verify(level,p));
        if(spawn==null)return; // retain vanilla search if no confirmed site
        event.getSettings().setSpawn(spawn,0);
        event.setCanceled(true);
        if(level.getServer().getWorldData().worldGenOptions().generateBonusChest())
            level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE)
                    .getHolder(MiscOverworldFeatures.BONUS_CHEST)
                    .ifPresent(f->f.value().place(level,g,level.random,spawn));
        com.mojang.logging.LogUtils.getLogger().info("Strata initial spawn {} -> {}",origin,spawn);
    }

    static boolean room(Continents g,RandomState state,LevelHeightAccessor level,BlockPos p) {
        int lo=Integer.MAX_VALUE,hi=Integer.MIN_VALUE;
        for(int dz=-12;dz<=12;dz+=12)for(int dx=-12;dx<=12;dx+=12) {
            int x=p.getX()+dx,z=p.getZ()+dz;
            var s=g.waterProfile(state,x,z,0);
            if(s.wet() || s.floor()<g.getSeaLevel() || s.floor()+3>=level.getMaxBuildHeight())return false;
            lo=Math.min(lo,s.floor());hi=Math.max(hi,s.floor());
            if(hi-lo>10)return false;
        }
        return true;
    }

    static BlockPos find(Continents g,RandomState state,LevelHeightAccessor level,BlockPos origin,
                         Function<BlockPos,BlockPos> confirm) {
        int trials=0,loads=0;
        for(int radius=64;radius<=16384;radius+=Math.max(64,radius/4)) {
            int steps=Math.min(128,8+radius/24);
            for(int i=0;i<steps;i++) {
                double angle=(i+.37)*2*Math.PI/steps;
                int x=((origin.getX()+(int)Math.round(radius*Math.cos(angle)))&~15)+8;
                int z=((origin.getZ()+(int)Math.round(radius*Math.sin(angle)))&~15)+8;
                var c=Landform.single(state.sampler(),x,z);
                if(c.coast()<-.045 || Math.abs(c.valley())<.075)continue;
                var biome=g.getBiomeSource().getNoiseBiome(x>>2,18,z>>2,state.sampler());
                if(TropicalShelf.aquatic(biome))continue;
                if(++trials>96)return null;
                var p=new BlockPos(x,0,z);
                if(!room(g,state,level,p))continue;
                var site=confirm.apply(p);
                if(site!=null)return site;
                if(++loads>=6)return null;
            }
        }
        return null;
    }

    static BlockPos verify(ServerLevel level,BlockPos center) {
        if(!level.getWorldBorder().isWithinBounds(center))return null;
        // Restrict inspection to the chosen chunk. Use the decorated terrain.
        var chunk=level.getChunkAt(center);
        for(int r=0;r<=6;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
            int x=center.getX()+dx,z=center.getZ()+dz;
            int y=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x&15,z&15);
            var floor=new BlockPos(x,y,z);
            var b=chunk.getBlockState(floor);
            if(y<level.getSeaLevel() || !level.getWorldBorder().isWithinBounds(floor)
                    || !b.getFluidState().isEmpty() || !b.isFaceSturdy(level,floor,Direction.UP)
                    || b.is(Blocks.MAGMA_BLOCK) || b.is(Blocks.CACTUS) || b.is(Blocks.POWDER_SNOW)
                    || !chunk.getBlockState(floor.above()).isAir() || !chunk.getBlockState(floor.above(2)).isAir())continue;
            return floor.above();
        }
        return null;
    }
}
