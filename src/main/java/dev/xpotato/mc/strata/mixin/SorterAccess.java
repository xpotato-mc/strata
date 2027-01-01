package dev.xpotato.mc.strata.mixin;
import java.util.Map;
import net.minecraft.server.level.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkTaskPriorityQueueSorter.class)
public interface SorterAccess {
    @Accessor("queues") Map<?,ChunkTaskPriorityQueue<?>> strata$queues();
}
