package dev.xpotato.mc.strata;

import net.minecraft.util.Mth;

/** Adjacent permutation bytes packed in sampling order. No world or chunk references. */
public final class NoisePairs {
    public static final boolean ENABLED=!Boolean.getBoolean("strata.noNoisePairs");
    private static final ThreadLocal<Boolean> ACTIVE=new ThreadLocal<>();
    public static boolean active(){return ACTIVE.get()==Boolean.TRUE;}
    public static void active(boolean enabled){
        if(enabled)ACTIVE.set(Boolean.TRUE);
        else ACTIVE.remove();
    }

    // Identity only: vanilla settings with the same height must not opt in.
    private static final java.util.List<java.lang.ref.WeakReference<Object>> SETTINGS=new java.util.ArrayList<>();
    static synchronized void register(Object settings){
        SETTINGS.removeIf(ref->ref.get()==null);
        if(!registered(settings))SETTINGS.add(new java.lang.ref.WeakReference<>(settings));
    }
    public static synchronized boolean registered(Object settings){
        for(var ref:SETTINGS)if(ref.get()==settings)return true;
        return false;
    }
    public interface Target { boolean strata$paired(); }

    private final int[] pairs=new int[256];
    public NoisePairs(byte[] p){
        for(int i=0;i<256;i++)pairs[i]=(p[i]&255)|((p[(i+1)&255]&255)<<8);
    }

    private static double dot(double[] g,int hash,double x,double y,double z){
        int offset=(hash&15)<<2;
        return g[offset]*x+g[offset+1]*y+g[offset+2]*z;
    }

    public double sample(double[] g,int i,int j,int k,double x,double y,double z,double fadeY){
        int xs=pairs[i&255];
        int left=pairs[(xs+j)&255],right=pairs[((xs>>>8)+j)&255];
        int a=pairs[(left+k)&255],b=pairs[(right+k)&255];
        int c=pairs[((left>>>8)+k)&255],d=pairs[((right>>>8)+k)&255];
        return Mth.lerp3(Mth.smoothstep(x),Mth.smoothstep(fadeY),Mth.smoothstep(z),
            dot(g,a,x,y,z),dot(g,b,x-1,y,z),dot(g,c,x,y-1,z),dot(g,d,x-1,y-1,z),
            dot(g,a>>>8,x,y,z-1),dot(g,b>>>8,x-1,y,z-1),
            dot(g,c>>>8,x,y-1,z-1),dot(g,d>>>8,x-1,y-1,z-1));
    }
}
