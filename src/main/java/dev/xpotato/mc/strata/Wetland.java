package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// Freshwater margins. No block entities, water simulation or lookups outside the current chunk.
final class Wetland extends Feature<NoneFeatureConfiguration> {
    static final TagKey<Biome> MARGINS=TagKey.create(Registries.BIOME,ResourceLocation.parse("strata:freshwater_margins"));
    static final net.minecraft.resources.ResourceKey<Biome> LAKE=Region.key("upland_lake");
    Wetland() { super(NoneFeatureConfiguration.CODEC); }

    static boolean soil(net.minecraft.world.level.block.state.BlockState s) {
        return s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.MUD) || s.is(Blocks.CLAY);
    }
    static boolean bank(WorldGenLevel w,BlockPos p,boolean bog,int roll) {
        if(!w.ensureCanWrite(p) || !w.ensureCanWrite(p.above()) || !soil(w.getBlockState(p))
                || !w.getBlockState(p.above()).isAir() || !w.getBlockState(p.above(2)).isAir()
                || !WildPlants.waterside(w,p)) return false;
        boolean changed=false;
        if(bog && soil(w.getBlockState(p.below()))) {
            changed=w.setBlock(p,Strata.PEAT.get().defaultBlockState(),2);
            if(roll<4 && w.ensureCanWrite(p.below())) w.setBlock(p.below(),Strata.PEAT.get().defaultBlockState(),2);
        }
        if(roll>=8 || !RiverNavigation.wildPlants()) return changed;
        var plant=bog?(roll<5?WildPlants.Species.COTTONGRASS:WildPlants.Species.BOG_ROSEMARY)
                :(roll<6?WildPlants.Species.REED:WildPlants.Species.CATTAIL);
        return WildPlants.plant(w,p.above(),plant) || changed;
    }

    // Validate the full patch before writing. A three-wide raft leaves a three-wide ring on every side.
    static boolean raft(WorldGenLevel w,BlockPos center,boolean alongX) {
        int x=center.getX()&15,z=center.getZ()&15;
        if(x<4 || x>11 || z<4 || z>11) return false;
        for(int i=-4;i<=4;i++) for(int j=-4;j<=4;j++) {
            var p=center.offset(i,0,j);
            if(!w.getBlockState(p).isAir() || !w.getBlockState(p.above()).isAir()
                    || !w.ensureCanWrite(p) || !w.ensureCanWrite(p.above())) return false;
            for(int d=1;d<=2;d++) {
                var s=w.getBlockState(p.below(d));
                if(!s.is(Blocks.WATER) || !s.getFluidState().isSource()) return false;
            }
        }
        for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) {
            if(i*j<0) continue;
            var p=center.offset(alongX?i:j,0,alongX?j:-i);
            w.setBlock(p,Strata.MAT.get().defaultBlockState(),2);
            if(RiverNavigation.wildPlants() && i*j==0)
                WildPlants.plant(w,p.above(),i==0?WildPlants.Species.REED:WildPlants.Species.COTTONGRASS);
        }
        return true;
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        var w=ctx.level();
        if(!RiverNavigation.wetlands() || w.getLevel().dimension()!=Level.OVERWORLD) return false;
        var r=ctx.random();
        int x0=ctx.origin().getX()&~15,z0=ctx.origin().getZ()&~15;
        boolean changed=false;
        for(int group=0;group<2;group++) {
            int x=x0+3+r.nextInt(10),z=z0+3+r.nextInt(10);
            boolean bog=r.nextInt(3)==0;
            for(int i=0;i<14;i++) {
                int a=x+r.nextInt(7)-3,b=z+r.nextInt(7)-3;
                int y=w.getHeight(Heightmap.Types.WORLD_SURFACE,a,b)-1;
                if(y<ctx.chunkGenerator().getSeaLevel()-2 || y>w.getMaxBuildHeight()-3) continue;
                var p=new BlockPos(a,y,b);
                if(soil(w.getBlockState(p)) && w.getBiome(p).is(MARGINS))
                    changed|=bank(w,p,bog,r.nextInt(10));
            }
        }
        if(r.nextInt(12)!=0) return changed;
        int x=x0+4+r.nextInt(8),z=z0+4+r.nextInt(8);
        var p=new BlockPos(x,w.getHeight(Heightmap.Types.WORLD_SURFACE,x,z),z);
        if(p.getY()<ctx.chunkGenerator().getSeaLevel() || p.getY()>=w.getMaxBuildHeight()-1) return changed;
        for(int i=-4;i<=4;i+=4) for(int j=-4;j<=4;j+=4)
            if(!w.getBiome(p.offset(i,-1,j)).is(LAKE)) return changed;
        return raft(w,p,r.nextBoolean()) || changed;
    }
}
