package dev.xpotato.mc.strata;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import static dev.xpotato.mc.strata.Landform.*;

/** Layout 36. Regional relief is independent of branch selection and chunk order. */
final class Watershed {
    private static final SimplexNoise FIELD=new SimplexNoise(RandomSource.create(360144L));
    record Country(double range,double hill,double lowland,double dry) {}
    static Country country(Point p,int x,int z,double heat,double humidity) {
        double eroded=ramp(-.34,.28,p.erosion());
        double dry=ramp(.18,.65,heat)*ramp(.1,-.4,humidity);
        double lowland=ramp(.07,.45,p.erosion())*ramp(.04,.42,humidity);
        // An elongated, warped divide and secondary spurs, with a broader piedmont.
        double warp=FIELD.getValue(x*.0009+p.coast(),z*.0009+p.erosion());
        double u=(x*.81+z*.59)*.00057+p.coast()*.45;
        double v=(z*.81-x*.59)*.0023+warp*.58+p.erosion()*.22;
        double axis=Math.abs(FIELD.getValue(u,v));
        double ridge=ramp(.53,.025,axis)*(1-eroded)*ramp(-.03,.32,p.coast());
        double rolling=ramp(-.42,.67,FIELD.getValue(x*.0021+warp,z*.0021+7))
                *(.28+.72*(1-eroded))*(1-.65*dry);
        return new Country(ridge,rolling,lowland,dry);
    }
    static int relief(Point p,int x,int z,int ground,int sea,Climate.Sampler climate) {
        if(ground<=sea+1 || p.coast()<=-.11) return ground;
        var ctx=new DensityFunction.SinglePointContext(x,64,z);
        var c=country(p,x,z,climate.temperature().compute(ctx),climate.humidity().compute(ctx));
        double spur=FIELD.getValue(x*.0082+4,z*.0082-9);
        double lift=c.range*(28+7*spur)+Math.sqrt(c.range)*10+c.hill*(13+4*spur);
        double wet=c.lowland*ramp(24,4,ground-sea);
        double rise=(lift*(1-c.lowland)+c.dry*(1.8+1.5*spur))*ramp(-.11,.035,p.coast())
                *ramp(1,9,ground-sea)*ramp(204,96,ground-sea);
        return Math.min(302,ground+(int)Math.round(rise-wet*Math.min(5,ground-sea-1)));
    }
    static Point route(Point p,int x,int z) {
        if(p.coast()<=-.22 || Math.abs(p.valley())>.30) return p;
        double delta=ramp(.035,-.105,p.coast())*ramp(-.22,-.16,p.coast());
        double floodplain=ramp(.07,.30,p.coast())*ramp(-.13,.18,p.erosion())*ramp(.48,.28,p.erosion());
        // A tributary crosses the trunk obliquely. It approaches from one bank,
        // narrowing into the same channel upstream of its junction.
        double n=FIELD.getValue(x*.0021+p.erosion(),z*.0021-p.coast());
        double side=FIELD.getValue(z*.0043+13,x*.0043+6);
        double width=(.115*delta+.17*floodplain)*ramp(.16,.81,Math.abs(n));
        if(width==0 || n*p.valley()<=0) return p;
        double gap=width*(.85+.15*side);
        double arm=(p.valley()-Math.copySign(gap,n))*(1.37+.22*side);
        return Math.abs(arm)<Math.abs(p.valley())?new Point(p.coast(),p.erosion(),arm):p;
    }
    static Shape bar(Point p,Point raw,Shape bank,int sea) {
        // Do not leave an additional sliver of land between a synthetic braid
        // and the real branch. Feather the bank down into the shallows.
        if(bank.kind()!=Kind.BANK || bank.water()>sea+2 || p.coast()<=-.20) return bank;
        double edge=Math.abs(p.valley())-.023;
        if(edge<0 || edge>.030 || p.erosion()<-.14 || p.erosion()>.30) return bank;
        boolean inner=Math.abs(raw.valley())>Math.abs(p.valley())+.001;
        if(edge<(inner?.008:.004) && bank.floor()<=sea+1)
            return new Shape(Kind.BANK,sea-1,sea,Erosion.Form.BRAID);
        if(bank.form()==Erosion.Form.BRAID)
            return new Shape(Kind.BANK,sea,sea,Erosion.Form.BAR);
        return bank;
    }
}
