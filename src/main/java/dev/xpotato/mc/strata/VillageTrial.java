package dev.xpotato.mc.strata;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Only speculative relocation runs on this thread may stop expanding a failed layout. */
public final class VillageTrial {
    private static final ThreadLocal<VillageTrial> CURRENT=new ThreadLocal<>();
    private final Predicate<StructurePiece> invalid;
    private List<?> owner;
    private int checked;
    private boolean failed;

    private VillageTrial(Predicate<StructurePiece> invalid){this.invalid=invalid;}

    static StructureStart generate(Predicate<StructurePiece> invalid,Supplier<StructureStart> work){
        if(CURRENT.get()!=null)return work.get();
        var trial=new VillageTrial(invalid);
        CURRENT.set(trial);
        try {
            var start=work.get();
            return trial.failed?StructureStart.INVALID_START:start;
        } finally {
            CURRENT.remove();
        }
    }

    public static boolean stop(List<? extends StructurePiece> placed){
        var trial=CURRENT.get();
        if(trial==null)return false;
        if(trial.owner==null)trial.owner=placed;
        if(trial.owner!=placed)return false;
        // Only committed pieces are visible here. Remaining children cannot
        // remove a building or move it to a different foundation.
        while(!trial.failed && trial.checked<placed.size())
            trial.failed=trial.invalid.test(placed.get(trial.checked++));
        return trial.failed;
    }
}
