package dev.xpotato.mc.strata;

/** Secondary relief outside the protected drainage network of tall worlds.
 * World-space fields give chunk generation and column queries identical heights. */
final class TallRelief {
    private final int salt,sea;

    TallRelief(long seed,int sea) {
        this.salt=(int)(seed^(seed>>>32));
        this.sea=sea;
    }
    private static double fade(double a) {
        a=Math.clamp(a,0,1);
        return a*a*(3-2*a);
    }
    Landform.Shape apply(int x,int z,Landform.Shape s,double weight,double floor) {
        int bed=s.floor();
        double u=.8*x+.6*z,v=.8*z-.6*x;
        if(s.kind()==Landform.Kind.SEA && s.water()==sea && bed<sea-2 && bed>-58) {
            // Preserve shallow water and the existing bedrock margin. Keep
            // fractional elevations through the coastal transition.
            double shelf=1.65*RiverNoise.sample(u,v,21,salt+501)
                    +.85*RiverNoise.sample(x,z,8,salt+502);
            double basin=5*RiverNoise.sample(u,v,83,salt+503)
                    +2.5*RiverNoise.sample(x,z,34,salt+504);
            double delta=shelf+fade((sea-floor-4)/23)*basin;
            int y=Math.clamp(Math.round(floor+fade(weight*4)*delta),-58,sea-3);
            return y==bed?s:new Landform.Shape(s.kind(),y,sea,s.form());
        }
        if(s.kind()!=Landform.Kind.BASE && s.kind()!=Landform.Kind.RIDGE
                || s.wet() || bed<=sea+2 || bed>=304)return s;
        // Warp an elongated ridge field, then break the chains into massifs.
        double belt=fade((RiverNoise.sample(u,v,386,salt+511)+.31)/.84);
        if(belt==0)return s;
        double fold=RiverNoise.sample(u,v,159,salt+512);
        double ridge=1-Math.abs(RiverNoise.sample(u+94*fold,v*.53,177,salt+513));
        double crags=13*RiverNoise.sample(x,z,58,salt+514)
                +6*RiverNoise.sample(u,v,24,salt+515)+2*RiverNoise.sample(x,z,10,salt+516);
        double rise=weight*belt*Math.max(0,14+94*ridge*ridge*ridge+crags);
        // Gradually limit uplift in lowlands. Leave space above peaks for
        // structures and trees within the original surface generation range.
        double cap=3*(floor-sea-2);
        int y=Math.min(304,(int)Math.round(floor+rise*cap/Math.hypot(cap,rise)));
        return y<=bed?s:new Landform.Shape(Landform.Kind.RIDGE,y,y,s.form());
    }
}
