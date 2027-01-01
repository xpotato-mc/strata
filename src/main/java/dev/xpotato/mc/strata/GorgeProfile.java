package dev.xpotato.mc.strata;

import java.util.Arrays;
import java.util.function.IntBinaryOperator;

/** Longitudinal and transverse checks in local coordinates (along, across).
 * Distances and grades refer to terrain before river excavation. */
final class GorgeProfile {
    enum Kind { OPEN, GORGE, DEEP, GRAND }
    record Section(int height,int width) {}
    static Section section(IntBinaryOperator ground,int u) {
        int floor=ground.applyAsInt(u,0),height=Integer.MAX_VALUE,width=0;
        for(int sign:new int[]{1,-1}) {
            int[] bank=new int[96];
            int first=97;
            for(int i=1;i<=96;i++) {
                bank[i-1]=ground.applyAsInt(u,i*sign)-floor;
                if(bank[i-1]>=8 && first==97) first=i;
            }
            Arrays.sort(bank);
            height=Math.min(height,bank[86]);
            width+=first;
        }
        return new Section(height,width);
    }
    static Kind classify(IntBinaryOperator ground) {
        int[] run=new int[3];
        int[] steps={8,12,16},height={24,48,72},width={64,48,64};
        Kind best=Kind.OPEN;
        for(int i=0;i<16;i++) {
            var s=section(ground,72+16*i);
            for(int k=0;k<3;k++) {
                run[k]=((run[k]<<1)|(s.height>=height[k] && s.width<=width[k]?1:0))&((1<<steps[k])-1);
                if(i+1>=steps[k] && Integer.bitCount(run[k])*4>=steps[k]*3 && best.ordinal()<=k)
                    best=Kind.values()[k+1];
            }
        }
        return best;
    }
    static boolean sill(IntBinaryOperator ground,int lip) {
        for(int v=-1;v<=1;v++) {
            int top=ground.applyAsInt(lip,v),bottom=ground.applyAsInt(lip+1,v);
            if(top-bottom<16 || ground.applyAsInt(lip-8,v)<top-1 ||
                    ground.applyAsInt(lip+9,v)>bottom+1) return false;
        }
        return true;
    }
}
