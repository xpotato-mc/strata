package dev.xpotato.mc.strata;

import net.minecraft.world.level.levelgen.DensityFunction;

/** Temporary storage never escapes the current nested density evaluation. */
public final class CellScratch {
    private static final boolean OFF=Boolean.getBoolean("strata.noCellReuse");
    private static final ThreadLocal<CellScratch> LOCAL=ThreadLocal.withInitial(CellScratch::new);
    private final double[][] slots=new double[8][];
    private int depth;
    public static boolean enabled(){return !OFF;}

    public static void add(double[] out,DensityFunction rhs,DensityFunction.ContextProvider provider){
        var s=LOCAL.get();
        int d=s.depth;
        double[] temp;
        if(out.length!=128 || d>=s.slots.length)temp=new double[out.length];
        else {
            temp=s.slots[d];
            if(temp==null)s.slots[d]=temp=new double[128];
            else java.util.Arrays.fill(temp,0.0);
        }
        s.depth=d+1;
        try{
            rhs.fillArray(temp,provider);
            for(int i=0;i<out.length;i++)out[i]+=temp[i];
        }finally{s.depth=d;}
    }
}
