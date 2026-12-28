package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class ReefGarden extends Feature<NoneFeatureConfiguration> {
    static final TagKey<Biome> REEF=TagKey.create(Registries.BIOME,ResourceLocation.parse("strata:reef_waters"));
    private static final net.minecraft.resources.ResourceKey<Biome> RIM=net.minecraft.resources.ResourceKey.create(
            Registries.BIOME,ResourceLocation.parse("strata:coral_reef"));
    private static final Block[] BASE={Blocks.BRAIN_CORAL_BLOCK,Blocks.TUBE_CORAL_BLOCK,Blocks.HORN_CORAL_BLOCK,
            Blocks.BUBBLE_CORAL_BLOCK,Blocks.FIRE_CORAL_BLOCK};
    private static final Block[] TOP={Blocks.BRAIN_CORAL,Blocks.TUBE_CORAL,Blocks.HORN_CORAL,
            Blocks.BUBBLE_CORAL,Blocks.FIRE_CORAL};
    ReefGarden() { super(NoneFeatureConfiguration.CODEC); }
    static boolean column(WorldGenLevel w,BlockPos p,int sea,int color,int height) {
        int depth=sea-p.getY();
        if(depth<height+3 || depth>18) return false;
        var bottom=w.getBlockState(p.below());
        if(!bottom.is(Blocks.SAND) && !bottom.is(Strata.CORAL_SAND.get()) && !bottom.is(Blocks.GRAVEL) && !bottom.is(Blocks.STONE)) return false;
        for(int i=0;i<depth;i++) {
            var s=w.getBlockState(p.above(i));
            if(!s.is(Blocks.WATER) || !s.getFluidState().isSource()) return false;
        }
        if(!w.ensureCanWrite(p) || !w.ensureCanWrite(p.above(height))) return false;
        for(int i=0;i<height;i++) w.setBlock(p.above(i),BASE[color].defaultBlockState(),2);
        w.setBlock(p.above(height),TOP[color].defaultBlockState(),2);
        return true;
    }
    // A solid reef crest. The remaining water limits draft, without any navigation checks at runtime.
    static boolean crest(WorldGenLevel w,BlockPos p,int sea,int clearance,int color) {
        int depth=sea-p.getY(),rise=depth-clearance;
        if(clearance<1 || rise<2 || depth>18 || !w.getBlockState(p.below()).is(Strata.CORAL_SAND.get())) return false;
        if(!w.ensureCanWrite(p) || !w.ensureCanWrite(p.above(rise-1))) return false;
        var cursor=p.mutable();
        for(int i=0;i<depth;i++) {
            var state=w.getBlockState(cursor.setY(p.getY()+i));
            if(!state.is(Blocks.WATER) || !state.getFluidState().isSource()) return false;
        }
        for(int i=0;i<rise;i++) w.setBlock(cursor.setY(p.getY()+i),
                (i==rise-1?BASE[color]:Blocks.CALCITE).defaultBlockState(),2);
        return true;
    }
    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        var w=ctx.level();
        if(!RiverNavigation.reefs() || w.getLevel().dimension()!=Level.OVERWORLD) return false;
        var r=ctx.random();
        int a=(ctx.origin().getX()&~15)+4+r.nextInt(8), b=(ctx.origin().getZ()&~15)+4+r.nextInt(8);
        int sea=ctx.chunkGenerator().getSeaLevel(),color=r.nextInt(5);
        boolean changed=false;
        var center=w.getBiome(new BlockPos(a,sea-3,b));
        int attempts=center.is(net.minecraft.world.level.biome.Biomes.WARM_OCEAN)?12:24;
        if(center.is(RIM)) {
            boolean alongX=r.nextBoolean();
            for(int i=-4;i<=4;i++) for(int j=-2;j<=2;j++) {
                int distance=i*i+4*j*j;
                if(distance>16+r.nextInt(5)) continue;
                int x=a+(alongX?i:j),z=b+(alongX?j:i);
                int y=w.getHeight(Heightmap.Types.OCEAN_FLOOR,x,z);
                if(y<sea-18 || y>sea-3) continue;
                var p=new BlockPos(x,y,z);
                if(w.getBiome(p).is(RIM)) changed|=crest(w,p,sea,1+distance/3+r.nextInt(2),color);
            }
        }
        for(int i=0;i<attempts;i++) {
            int dx=r.nextInt(7)-3,dz=r.nextInt(7)-3;
            int y=w.getHeight(Heightmap.Types.OCEAN_FLOOR,a+dx,b+dz);
            if(y<sea-18 || y>sea-4) continue;
            var p=new BlockPos(a+dx,y,b+dz);
            if(w.getBiome(p).is(REEF)) changed|=column(w,p,sea,r.nextInt(4)==0?r.nextInt(5):color,
                    dx*dx+dz*dz<6?2:1);
        }
        return changed;
    }
}
