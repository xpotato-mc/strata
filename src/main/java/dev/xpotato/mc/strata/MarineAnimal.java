package dev.xpotato.mc.strata;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

final class MarineAnimal extends AbstractFish {
    final MarineLife.Species kind;
    MarineAnimal(EntityType<? extends AbstractFish> type,Level world,MarineLife.Species kind) {
        super(type,world);
        this.kind=kind;
    }
    @Override public int getMaxSpawnClusterSize() { return kind.cave()?SpawnSettings.max(kind.id):SpawnSettings.cluster(kind.id,super.getMaxSpawnClusterSize()); }
    @Override public ItemStack getBucketItemStack() { return new ItemStack(kind.bucket.get()); }
    @Override protected SoundEvent getFlopSound() { return SoundEvents.COD_FLOP; }
    @Override protected void registerGoals() {
        // AbstractFish registers a flee goal even when random swimming is disabled.
        if(!getType().equals(MarineLife.Species.BRACKISH_CLAM.type.get())) super.registerGoals();
    }
    @Override protected boolean canRandomSwim() { return !kind.bottom; }
    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide && kind==MarineLife.Species.MOON_JELLY && isInWater() && !isNoAi()
                && (tickCount+getId())%36==0 && level().getBlockState(blockPosition().above()).is(Blocks.WATER))
            setDeltaMovement(getDeltaMovement().add(0,.055,0));
        if(level().isClientSide || !kind.bottom || !isInWater() || isNoAi()) return;
        if(!onGround()) setDeltaMovement(getDeltaMovement().add(0,-.018,0));
        if(kind==MarineLife.Species.BRACKISH_CLAM) return;
        if((tickCount+getId())%40!=0 || !getNavigation().isDone()) return;
        var q=blockPosition().offset(random.nextInt(7)-3,0,random.nextInt(7)-3);
        if(!level().hasChunkAt(q)) return;
        for(int dy=1;dy>=-1;dy--) {
            var p=q.above(dy);
            if(level().getBlockState(p).is(Blocks.WATER) && level().getBlockState(p.below()).blocksMotion()) {
                getNavigation().moveTo(p.getX()+.5,p.getY()+.1,p.getZ()+.5,
                        kind==MarineLife.Species.BLUE_DORIS?.32:.85);
                break;
            }
        }
    }
}
