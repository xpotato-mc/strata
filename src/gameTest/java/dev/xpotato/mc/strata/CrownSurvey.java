package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

final class CrownSurvey {
    // Four hex digits per voxel: x+8, z+8, y, material (0 bark, 1 foliage).
    static void record(Level world,BlockPos base,Block log,Block leaf,String id) {
        var voxels=new StringBuilder();
        for(var q:BlockPos.betweenClosed(base.offset(-8,0,-8),base.offset(7,15,7))) {
            var s=world.getBlockState(q);
            if(!s.is(log) && !s.is(leaf)) continue;
            voxels.append(Character.forDigit(q.getX()-base.getX()+8,16))
                    .append(Character.forDigit(q.getZ()-base.getZ()+8,16))
                    .append(Character.forDigit(q.getY()-base.getY(),16))
                    .append(s.is(log)?'0':'1');
        }
        com.mojang.logging.LogUtils.getLogger().info("STRATA_CROWN {} {}",id,voxels);
    }
}
