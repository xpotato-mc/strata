package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

final class CrabBurrow extends CarpetBlock {
    CrabBurrow() {
        super(BlockBehaviour.Properties.ofFullCopy(Blocks.MOSS_CARPET).noCollission().instabreak().noLootTable());
    }
    @Override public void playerDestroy(Level world,Player player,BlockPos pos,BlockState state,BlockEntity entity,ItemStack tool) {
        super.playerDestroy(world,player,pos,state,entity,tool);
        if(world instanceof ServerLevel level && !player.isCreative() && !player.isSpectator()
                && level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                && RiverNavigation.marineLife() && SpawnSettings.allowsBurrowCrab())
            emerge(level,pos,RiverNavigation.BURROW_CHANCE.getAsInt(),level.random.nextInt(100));
    }
    static Wildlife emerge(ServerLevel level,BlockPos pos,int percent,int roll) {
        if(roll>=percent || !level.isEmptyBlock(pos)) return null;
        var crab=Wildlife.Species.FIDDLER_CRAB.type.get().create(level);
        if(crab==null) return null;
        double floor=level.getBlockState(pos.below()).getCollisionShape(level,pos.below())
                .max(net.minecraft.core.Direction.Axis.Y);
        if(!(floor>0)) return null;
        crab.moveTo(pos.getX()+.5,pos.getY()-1+floor,pos.getZ()+.5,level.random.nextFloat()*360,0);
        return level.noCollision(crab) && level.addFreshEntity(crab)?crab:null;
    }
}
