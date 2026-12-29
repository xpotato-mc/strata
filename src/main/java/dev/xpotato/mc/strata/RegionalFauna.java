package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import static dev.xpotato.mc.strata.Wildlife.Species.*;

final class RegionalFauna {
    private RegionalFauna() {}
    static boolean thinSnow(BlockState s) {
        return s.is(Blocks.SNOW) && s.getValue(SnowLayerBlock.LAYERS)==1;
    }
    static boolean stone(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.CALCITE) || s.is(Blocks.DRIPSTONE_BLOCK)
                || s.is(Blocks.TUFF) || s.is(Blocks.GRAVEL);
    }
    private static boolean caveRock(BlockState s) {
        return stone(s) || s.is(Geology.KARST.block.get()) || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT);
    }
    static boolean substrate(Wildlife.Range r,BlockState s) {
        return switch(r) {
            case MEADOW -> s.is(BlockTags.DIRT);
            case MARSH -> s.is(BlockTags.DIRT) || s.is(Blocks.MUD) || s.is(Blocks.CLAY);
            case ALPINE -> stone(s) || s.is(BlockTags.DIRT);
            case TUNDRA -> s.is(Blocks.SNOW_BLOCK) || s.is(BlockTags.DIRT);
            case DUNES -> s.is(BlockTags.SAND) || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.SANDSTONE);
            case CAVERN -> caveRock(s) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.CLAY);
        };
    }
    static boolean habitat(Wildlife.Species k,ServerLevelAccessor w,BlockPos p,int sea) {
        if(!RiverNavigation.REGIONAL_LIFE.get() || k.insect() && !RiverNavigation.INSECTS.get()
                || !w.hasChunkAt(p)) return false;
        if(k.range==Wildlife.Range.CAVERN && !RiverNavigation.CAVE_LIFE.get()) return false;
        var feet=w.getBlockState(p);
        var floor=p.below();
        var below=w.getBlockState(floor);
        // Surface height maps may put the spawn one block above a shallow cover.
        if(k.range==Wildlife.Range.CAVERN && below.is(Blocks.MOSS_CARPET)
                || k.range==Wildlife.Range.TUNDRA && thinSnow(below)) {
            floor=floor.below();
            below=w.getBlockState(floor);
        }
        if(!(feet.isAir() || thinSnow(feet) || feet.is(Blocks.SHORT_GRASS) || feet.is(Blocks.FERN))
                || !feet.getFluidState().isEmpty() || !below.getFluidState().isEmpty()
                || !substrate(k.range,below) || !(below.is(Blocks.MUD) || below.isFaceSturdy(w,floor,Direction.UP))) return false;
        if(k==CAVE_GROUND_BEETLE && !caveRock(below)) return false;
        int sky=w.getBrightness(LightLayer.SKY,p);
        return conditions(k.range,p.getY()-sea,sky,k.range==Wildlife.Range.CAVERN?w.getBrightness(LightLayer.BLOCK,p):0,
                k.range==Wildlife.Range.MARSH && WildPlants.waterside(w,p.below()));
    }
    static boolean dark(ServerLevelAccessor w,BlockPos p) {
        return w.hasChunkAt(p) && conditions(Wildlife.Range.CAVERN,p.getY()-w.getSeaLevel(),
                w.getBrightness(LightLayer.SKY,p),w.getBrightness(LightLayer.BLOCK,p),false);
    }
    static boolean conditions(Wildlife.Range range,int elevation,int sky,int light,boolean wet) {
        return switch(range) {
            case CAVERN -> elevation<=-8 && sky==0 && light<=7;
            case MARSH -> sky>0 && wet;
            case ALPINE -> sky>0 && elevation>=32;
            case MEADOW -> sky>0 && elevation<32;
            case TUNDRA,DUNES -> sky>0;
        };
    }
    static boolean active(Wildlife.Species k,boolean day) {
        return switch(k) {
            case HEDGEHOG,FENNEC,TREE_FROG,MARSH_CRICKET -> !day;
            case ROCK_PTARMIGAN,ALPINE_GRASSHOPPER -> day;
            default -> true;
        };
    }
    static boolean food(Wildlife.Species k,BlockState s) {
        return switch(k) {
            case FIELD_GRASSHOPPER,ALPINE_GRASSHOPPER,ROCK_PTARMIGAN,LEMMING -> s.is(Blocks.SHORT_GRASS) || s.is(Blocks.FERN);
            case MARSH_CRICKET -> s.is(Blocks.SUGAR_CANE) || s.is(Blocks.SHORT_GRASS);
            case DESERT_LOCUST -> s.is(Blocks.DEAD_BUSH) || s.is(Blocks.SHORT_GRASS);
            case CAVE_CRICKET,CAVE_GROUND_BEETLE -> s.is(Blocks.BROWN_MUSHROOM) || s.is(Blocks.RED_MUSHROOM) || s.is(Blocks.MOSS_CARPET);
            default -> false;
        };
    }
}
