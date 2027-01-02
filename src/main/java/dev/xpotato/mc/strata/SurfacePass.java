package dev.xpotato.mc.strata;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.SurfaceRules;

/** Optimisations apply only while building a Strata tall surface. */
public final class SurfacePass {
    private static final boolean OFF=Boolean.getBoolean("strata.noSurfaceReuse");
    private static final ThreadLocal<Boolean> ACTIVE=new ThreadLocal<>();
    static boolean begin(){
        if(OFF || ACTIVE.get()!=null)return false;
        ACTIVE.set(Boolean.TRUE);
        return true;
    }
    static void reference(Runnable test){
        if(ACTIVE.get()!=null)throw new IllegalStateException("nested surface check");
        ACTIVE.set(Boolean.FALSE);
        try{test.run();}finally{ACTIVE.remove();}
    }
    static void end(){ACTIVE.remove();}
    public static boolean active(){return ACTIVE.get()==Boolean.TRUE;}

    public static SurfaceRules.SurfaceRule compile(List<SurfaceRules.RuleSource> sources,SurfaceRules.Context ctx){
        var rules=new SurfaceRules.SurfaceRule[sources.size()];
        for(int i=0;i<rules.length;i++)rules[i]=sources.get(i).apply(ctx);
        return (x,y,z)->{
            for(var rule:rules){
                var hit=rule.tryApply(x,y,z);
                if(hit!=null)return hit;
            }
            return null;
        };
    }

    // Owned by exactly one SurfaceRules.Context. Reset even when the same
    // block is revisited, and retain the original lazy lookup semantics.
    public static final class Lookup implements Supplier<Holder<Biome>> {
        private final BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
        private final Function<BlockPos,Holder<Biome>> getter;
        private Holder<Biome> cached;
        public Lookup(Function<BlockPos,Holder<Biome>> getter){this.getter=getter;}
        public void move(int x,int y,int z){
            pos.set(x,y,z);
            cached=null;
        }
        public Holder<Biome> get(){
            if(cached==null)cached=getter.apply(pos);
            return cached;
        }
    }
}
