package dev.xpotato.atlas;

import java.util.Arrays;
import java.util.Locale;

public final class Verify {
    private static void require(boolean ok) { if(!ok) throw new AssertionError(); }

    private static void verify(Watershed w) {
        int sum=0;
        for(int i=0;i<w.area.length;i++) {
            int j=w.downstream(i);
            require(w.water[i]>=w.ground[i]);
            if(j<0) sum+=w.area[i];
            else require(w.water[i]>=w.water[j] && w.area[i]<w.area[j]);
        }
        require(sum==w.area.length);
    }

    public static void main(String[] args) {
        var bowl=new Watershed(9);
        Arrays.fill(bowl.ground,(short)100);
        for(int i=2;i<7;i++) for(int j=2;j<7;j++) bowl.ground[i*9+j]=-20;
        bowl.ground[4]=0; bowl.ground[13]=60;
        bowl.route(); verify(bowl);
        require(bowl.water[40]==60 && !bowl.sea(40) && bowl.area[4]>=27);
        Arrays.fill(bowl.ground,(short)12); bowl.route(); verify(bowl);
        Arrays.fill(bowl.ground,(short)-5); bowl.route(); verify(bowl);
        var left=new Watershed(130);
        var right=new Watershed(130);
        for(long seed:new long[]{0,42,-731,20261227}) {
            left.sample(seed,-8192,-4096,64); right.sample(seed,0,-4096,64);
            for(int i=0;i<130;i++) require(left.ground[i*130+128]==right.ground[i*130]);
            left.route(); verify(left);
            int[] prior=left.area.clone(); byte[] dirs=left.direction.clone();
            left.route(); require(Arrays.equals(prior,left.area) && Arrays.equals(dirs,left.direction));
        }
        var w=new Watershed(1088);
        w.sample(42,-34816,-34816,64); w.route(); verify(w);
        require(w.arrayBytes()<16*1024*1024);
        for(int n:new int[]{128,256,512,576}) benchmark(n);
        System.out.println("PASS max grid primitive bytes="+w.arrayBytes());
    }
    private static void benchmark(int n) {
        var w=new Watershed(n);
        long[] height=new long[24],flow=height.clone(),total=height.clone();
        for(int k=-6;k<24;k++) {
            long a=System.nanoTime();
            w.sample(k,-n*32,-n*32,64);
            long b=System.nanoTime();
            w.route();
            long c=System.nanoTime();
            if(k>=0) { height[k]=b-a; flow[k]=c-b; total[k]=c-a; }
            verify(w);
        }
        Arrays.sort(height); Arrays.sort(flow); Arrays.sort(total);
        System.out.printf(Locale.ROOT,"%d cells/side | arrays %.2f MiB | height %.2f ms | flow %.2f ms | total p50 %.2f ms p95 %.2f ms%n",
                n,w.arrayBytes()/1048576.,(height[11]+height[12])/2e6,(flow[11]+flow[12])/2e6,(total[11]+total[12])/2e6,total[22]/1e6);
    }
}
