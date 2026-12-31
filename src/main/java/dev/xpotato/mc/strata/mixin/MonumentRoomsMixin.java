package dev.xpotato.mc.strata.mixin;

import java.util.List;
import dev.xpotato.mc.strata.Seabed;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentPieces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(OceanMonumentPieces.MonumentBuilding.class)
public interface MonumentRoomsMixin extends Seabed.Rooms {
    @Override @Accessor("childPieces") List<? extends StructurePiece> strata$rooms();
}
