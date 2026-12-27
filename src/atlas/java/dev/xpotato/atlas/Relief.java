package dev.xpotato.atlas;

/** Seeded continuous fields in block coordinates. No world access, RNG state or tile cache. */
final class Relief {
    // Confined to a single survey. Retain only the last cell per noise layer.
    private final long[] key=new long[17];
    private final double[] samples=new double[68];
    private int valid;
    private final long seed;
    public Relief(long seed) { this.seed=seed; }

    private static double corner(long k) {
        k=(k^(k>>>30))*0xbf58476d1ce4e5b9L;
        k=(k^(k>>>27))*0x94d049bb133111ebL;
        return ((k^(k>>>31))>>>11)*0x1.0p-52-1;
    }
    private static double fade(double t) { return t*t*(3-2*t); }
    private static double limit(double t) { return Math.max(0,Math.min(1,t)); }

    private double noise(int layer,double x,double z,double scale) {
        double a=x/scale,b=z/scale;
        long ix=(long)Math.floor(a),iz=(long)Math.floor(b);
        double u=fade(a-ix),v=fade(b-iz);
        long dx=0x9e3779b97f4a7c15L,dz=0xd1b54a32d192ed03L;
        long k=seed+layer*0x632be59bd9b4e019L+ix*dx+iz*dz;
        int j=layer*4;
        if(key[layer]!=k || (valid & (1<<layer))==0) {
            key[layer]=k;
            valid|=1<<layer;
            samples[j]=corner(k); samples[j+1]=corner(k+dz);
            samples[j+2]=corner(k+dx); samples[j+3]=corner(k+dx+dz);
        }
        double p=samples[j],q=samples[j+1];
        return (p+(samples[j+2]-p)*u)*(1-v)+(q+(samples[j+3]-q)*u)*v;
    }

    /** Signed metres relative to sea level. Height is independent of survey bounds. */
    public double elevation(int x,int z) {
        double a=.8*x+.6*z,b=.8*z-.6*x;
        double u=a+3000*noise(1,x,z,8200)+580*noise(2,a,b,1850);
        double v=b+3000*noise(3,x,z,8200)+580*noise(4,a,b,1850);
        double coast=noise(5,u,v,16400)+.42*noise(6,x,z,7200)
                +.19*noise(7,u,v,3100)+.08*noise(8,x,z,1040)+.035*noise(9,u,v,360)-.06;
        double detail=noise(10,x,z,470)+.55*noise(11,u,v,205)+.24*noise(12,x,z,96);
        if(coast<0) {
            double shelf=fade(limit((-coast-.14)/.63));
            double trench=limit(1-7*Math.abs(noise(13,u,v,9200)));
            return Math.max(-277,coast*68-shelf*(101+56*trench+17*detail));
        }
        double spine=Math.abs(noise(14,u,v,6500)+.16*noise(15,x,z,1850));
        double ridge=fade(limit(1-2.25*spine));
        double hills=fade(limit(coast/.34));
        double peaks=1-Math.abs(noise(16,u,v,1300)+.25*detail);
        return Math.min(246,coast*45+hills*(14+7*detail+ridge*(40+104*peaks+12*detail)));
    }
}
