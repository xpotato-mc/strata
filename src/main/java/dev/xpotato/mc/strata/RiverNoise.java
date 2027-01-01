package dev.xpotato.mc.strata;

/** Continuous world-space value noise. No chunk boundaries or mutable RNG. */
final class RiverNoise {
    private static double lattice(int x,int z,int salt) {
        long h=x*0x9e3779b97f4a7c15L+z*0x632be59bd9b4e019L+salt*0xd1b54a32d192ed03L;
        h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;
        h=(h^(h>>>27))*0x94d049bb133111ebL;
        return ((h^(h>>>31))>>>11)*0x1.0p-52-1;
    }
    static double sample(double x,double z,int spacing,int salt) {
        double u=x/spacing,v=z/spacing;
        int i=(int)Math.floor(u),j=(int)Math.floor(v);
        u-=i;v-=j;u*=u*(3-2*u);v*=v*(3-2*v);
        return (1-v)*((1-u)*lattice(i,j,salt)+u*lattice(i+1,j,salt))
              +v*((1-u)*lattice(i,j+1,salt)+u*lattice(i+1,j+1,salt));
    }
}
