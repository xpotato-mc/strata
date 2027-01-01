package dev.xpotato.mc.strata;

import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Broad, warped mountain chains and subduction troughs shared by terrain and drainage.
 * Neither uplift nor depth is multiplied by local one-block terrain steps. */
final class TallRelief {
    private final int salt,sea;
    private final Climate.Sampler sampler;
    TallRelief(long seed,int sea) { this(seed,sea,null); }
    TallRelief(long seed,int sea,Climate.Sampler sampler) {
        salt=(int)(seed^(seed>>>32));
        this.sea=sea;
        this.sampler=sampler;
    }
    private static double fade(double a) {
        a=Math.clamp(a,0,1);
        return a*a*(3-2*a);
    }

    // Memoize immutable continentalness at the 64-block hydrology nodes.
    // This cache is thread-local and does not retain the world or sampler.
    private static final class Nodes {
        final long[] keys=new long[256];
        final double[] values=new double[256];
        Nodes(){ java.util.Arrays.fill(keys,Long.MIN_VALUE); }
    }
    private final ThreadLocal<Nodes> nodes=ThreadLocal.withInitial(Nodes::new);
    private double sample(Nodes cache,int i,int j) {
        long key=((long)i<<32)|(j&0xffffffffL);
        int slot=(i&15)+16*(j&15);
        if(cache.keys[slot]!=key) {
            double value=sampler.continentalness().compute(new DensityFunction.SinglePointContext(i*64,64,j*64));
            cache.keys[slot]=key;
            cache.values[slot]=value;
        }
        return cache.values[slot];
    }
    private double coast(int x,int z) {
        var c=nodes.get();
        int i=x>>6,j=z>>6;
        double u=(x&63)/64.,v=(z&63)/64.;
        return (1-v)*((1-u)*sample(c,i,j)+u*sample(c,i+1,j))
                +v*((1-u)*sample(c,i,j+1)+u*sample(c,i+1,j+1));
    }

    double mountain(int x,int z) {
        return mountain(x,z,sampler==null?.55:coast(x,z));
    }
    double mountain(int x,int z,double coast) {
        if(coast<=-.08)return 0;
        double u=.8*x+.6*z,v=.8*z-.6*x;
        double belt=fade((RiverNoise.sample(u,v,824,salt+511)+.33)/1.19);
        if(belt==0)return 0;
        double bend=RiverNoise.sample(x,z,406,salt+512);
        double fold=RiverNoise.sample(u+133*bend,v*.61,444,salt+513);
        double ridge=1/(1+6.5*fold*fold);
        double shoulder=RiverNoise.sample(v,u,261,salt+514);
        double crags=15*RiverNoise.sample(x,z,112,salt+515)
                +6*RiverNoise.sample(u,v,59,salt+516)+2.7*RiverNoise.sample(x,z,26,salt+517);
        return fade((coast+.08)/.47)*belt*(35+ridge*(356+49*shoulder)+crags);
    }

    Landform.Shape apply(int x,int z,Landform.Shape s,double weight,double floor) {
        if(weight<=0 || s.channel())return s;
        int bed=s.floor();
        double u=.8*x+.6*z,v=.8*z-.6*x;
        if(s.kind()==Landform.Kind.SEA && s.water()==sea && bed<sea-2) {
            double shelf=1.65*RiverNoise.sample(u,v,21,salt+501)
                    +.85*RiverNoise.sample(x,z,8,salt+502);
            double basin=5*RiverNoise.sample(u,v,83,salt+503)
                    +2.5*RiverNoise.sample(x,z,34,salt+504);
            double c=sampler==null?-1:coast(x,z);
            double gate=fade((-c-.33)/.41);
            double depth=0;
            if(gate>0) {
                double bend=RiverNoise.sample(x,z,361,salt+525);
                double axis=RiverNoise.sample(u+118*bend,v*.33,416,salt+526);
                depth=gate*(29+104/(1+23*axis*axis));
            }
            double delta=fade((sea-floor-2)/16)*shelf+fade((sea-floor-4)/25)*basin-depth;
            double target=floor+delta*weight;
            // A soft asymptote below the old floor keeps roof over the deepest workings.
            if(target< -125)target=-125-41*Math.tanh((-125-target)/41);
            int y=Math.min((int)Math.round(target),sea-3);
            return y==bed?s:new Landform.Shape(s.kind(),y,sea,s.form());
        }
        if(s.kind()!=Landform.Kind.BASE && s.kind()!=Landform.Kind.RIDGE || s.wet())return s;
        double rise=mountain(x,z);
        if(rise<=0)return s;
        // Fade into the apron without quantizing the source height. Avoid
        // cutting a plateau at the old noise ceiling or a crease at ridge axes.
        int y=Math.min(767,(int)Math.round(floor+rise*weight));
        return y<=bed?s:new Landform.Shape(Landform.Kind.RIDGE,y,y,s.form());
    }

    static BlockState cap(int x,int y,int z) {
        if(y<260)return null;
        double snow=301+27*RiverNoise.sample(x,z,97,5881)+8*RiverNoise.sample(x,z,22,5882);
        if(y>=snow)return Blocks.SNOW_BLOCK.defaultBlockState();
        if(y>=snow-31)return Blocks.STONE.defaultBlockState();
        return null;
    }
}
