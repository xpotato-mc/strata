package dev.xpotato.mc.strata;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Grade clasts down-fan, with continuous patches across chunk boundaries. */
final class FanBlocks {
    private final SimplexNoise sediment;

    FanBlocks(long seed) {
        sediment=new SimplexNoise(RandomSource.create(seed^0x54be9205bL));
    }

    BlockState layer(Pos p,FanPlan.Deposit d,int k,boolean submerged) {
        // The hydraulic connection belongs to FanPlan. A full supporting block
        // marks the buried wet horizon without scheduling fluid or gravity ticks.
        if(d.aquifer() && k>0 && k==d.depth()-1)return Blocks.PACKED_MUD.defaultBlockState();
        if(d.outlet() && k==0)return Blocks.CLAY.defaultBlockState();

        double patch=sediment.getValue(p.x()/11.0,p.z()/11.0);
        double grain=d.progress()+.21*patch+.10*sediment.getValue(p.x()/3.5,k*.35,p.z()/3.5);
        if(d.dryBed() || submerged) {
            // Floods winnow fines out of the active bed and abandoned threads.
            return (grain<.16?Blocks.COBBLESTONE:grain<.81?Blocks.GRAVEL:Blocks.SAND).defaultBlockState();
        }
        if(k==0 && grain>.32 && patch<.38)
            return (grain<.52?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK).defaultBlockState();
        if(k==1 && grain>.52 && patch<.38)return Blocks.DIRT.defaultBlockState();
        return (grain<.13?Blocks.ANDESITE:grain<.48?Blocks.GRAVEL:
                grain<.79?Blocks.SAND:Blocks.CLAY).defaultBlockState();
    }
}
