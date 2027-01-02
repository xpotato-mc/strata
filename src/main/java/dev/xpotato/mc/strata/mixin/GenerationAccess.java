package dev.xpotato.mc.strata.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkMap.class)
public interface GenerationAccess {
    @Accessor("queueSorter") ChunkTaskPriorityQueueSorter strata$generationSorter();
}
