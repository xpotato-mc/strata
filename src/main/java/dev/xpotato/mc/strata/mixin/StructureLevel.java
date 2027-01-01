package dev.xpotato.mc.strata.mixin;

import net.minecraft.world.level.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(StructureManager.class)
public interface StructureLevel {
    @Accessor("level") LevelAccessor strata$level();
}
