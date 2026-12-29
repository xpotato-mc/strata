package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class Strand extends Feature<NoneFeatureConfiguration> {
    static final TagKey<Biome> COAST=TagKey.create(Registries.BIOME,ResourceLocation.parse("strata:strand"));
    Strand() { super(NoneFeatureConfiguration.CODEC); }

    static boolean deposit(WorldGenLevel w,BlockPos p,int sea,boolean tidal,int roll) {
        int depth=sea-p.getY();
        if(depth>6 || depth< -2 || !w.ensureCanWrite(p)) return false;
        var floor=w.getBlockState(p.below());
        boolean sand=floor.is(BlockTags.SAND) || floor.is(Strata.CORAL_SAND.get());
        boolean mud=floor.is(Blocks.MUD) || floor.is(Blocks.CLAY);
        if(!sand && !mud && !floor.is(Blocks.GRAVEL)) return false;
        if(depth>0) {
            if(depth<2 || !(sand || mud)) return false;
            for(int i=0;i<depth;i++) {
                var s=w.getBlockState(p.above(i));
                if(!s.is(Blocks.WATER) || !s.getFluidState().isSource()) return false;
            }
            var grass=Strata.EELGRASS.get().defaultBlockState();
            return grass.canSurvive(w,p) && w.setBlock(p,grass,2);
        }
        if(!w.getBlockState(p).isAir() || !w.getBlockState(p.above()).isAir()) return false;
        var detail=tidal && (sand || mud) && roll<5?Strata.BURROW:
                roll==9?Strata.DRIFTWOOD:Strata.SHELLS;
        var state=detail.get().defaultBlockState();
        return state.canSurvive(w,p) && w.setBlock(p,state,2);
    }
    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        var w=ctx.level();
        if(!RiverNavigation.strand() || w.getLevel().dimension()!=Level.OVERWORLD) return false;
        int sea=ctx.chunkGenerator().getSeaLevel();
        var r=ctx.random();
        int x0=ctx.origin().getX()&~15,z0=ctx.origin().getZ()&~15;
        boolean changed=false;
        for(int group=0;group<2;group++) {
            int cx=x0+3+r.nextInt(10),cz=z0+3+r.nextInt(10);
            for(int i=0;i<12;i++) {
                int x=cx+r.nextInt(7)-3,z=cz+r.nextInt(7)-3;
                int y=w.getHeight(Heightmap.Types.OCEAN_FLOOR,x,z);
                if(y<sea-6 || y>sea+2 || (y>=sea && i>=3)) continue;
                var p=new BlockPos(x,y,z);
                var b=w.getBiome(p);
                if(!b.is(COAST)) continue;
                if(y>=sea && !WildPlants.waterside(w,p.below())) continue;
                changed|=deposit(w,p,sea,b.is(Waters.ESTUARY.tag),r.nextInt(10));
            }
        }
        return changed;
    }
}
