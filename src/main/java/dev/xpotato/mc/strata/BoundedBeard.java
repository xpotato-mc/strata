package dev.xpotato.mc.strata;

import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;

/** Skip density work only outside the vertical support of every piece and junction. */
public final class BoundedBeard extends Beardifier {
    private final int low,high;

    private BoundedBeard(ObjectListIterator<Rigid> pieces, ObjectListIterator<JigsawJunction> joints) {
        super(pieces,joints);
        int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
        while(pieces.hasNext()) {
            var piece=pieces.next();
            var box=piece.box();
            int ground=box.minY()+piece.groundLevelDelta();
            min=Math.min(min,Math.min(ground,box.minY()));
            max=Math.max(max,Math.max(ground,box.maxY()));
        }
        pieces.back(Integer.MAX_VALUE);
        while(joints.hasNext()) {
            int y=joints.next().getSourceGroundY();
            min=Math.min(min,y);
            max=Math.max(max,y);
        }
        joints.back(Integer.MAX_VALUE);
        // The kernel spans [-12,11]. Burial radius is 6 with Y divided by two.
        low=min-12;
        high=max+12;
    }

    public static Beardifier bound(Beardifier original, LevelAccessor source,
            ObjectListIterator<Rigid> pieces, ObjectListIterator<JigsawJunction> joints) {
        if(original.getClass()!=Beardifier.class || (!pieces.hasNext() && !joints.hasNext()))return original;
        ServerLevel level=source instanceof WorldGenRegion r?r.getLevel():source instanceof ServerLevel s?s:null;
        if(level==null || !HeightBands.enabled(level.getChunkSource().getGenerator()))return original;
        return new BoundedBeard(pieces,joints);
    }

    @Override public double compute(DensityFunction.FunctionContext point) {
        int y=point.blockY();
        return y<low || y>high ? 0.0 : super.compute(point);
    }
}
