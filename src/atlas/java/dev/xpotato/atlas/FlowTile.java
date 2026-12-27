package dev.xpotato.atlas;

/** Immutable after publication. Each tile includes its east and south sample edges. */
final class FlowTile {
    static final int WIDTH=128, STEP=64, BLOCKS=STEP*WIDTH;
    private final long[] data=new long[(WIDTH+1)*(WIDTH+1)];
    private final int x0,z0;

    static final class Workspace {
        final Watershed grid=new Watershed(WIDTH+1+2*LocalFlow.PAD);
        final LocalFlow flow=new LocalFlow(grid);
    }
    FlowTile(long seed,int tx,int tz) { this(seed,tx,tz,new Workspace()); }
    FlowTile(long seed,int tx,int tz,Workspace scratch) {
        if(Math.abs((long)tx)>3663 || Math.abs((long)tz)>3663)
            throw new IllegalArgumentException("tile bounds");
        x0=Math.multiplyExact(tx,BLOCKS); z0=Math.multiplyExact(tz,BLOCKS);
        int p=LocalFlow.PAD;
        var w=scratch.grid;
        w.sample(seed,x0-p*STEP,z0-p*STEP,STEP);
        if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
        scratch.flow.route();
        for(int z=0;z<=WIDTH;z++) for(int x=0;x<=WIDTH;x++)
            data[x+(WIDTH+1)*z]=pack(w,x+p+(z+p)*w.side);
    }

    static long pack(Watershed w,int i) {
        return (w.ground[i]&65535L) | ((long)w.water[i]<<16)
                | ((long)(w.direction[i]+1)<<32) | ((long)w.area[i]<<36)
                | ((long)LocalFlow.features(w,i)<<43);
    }

    long node(int x,int z) {
        int u=x-x0,v=z-z0;
        if(u<0 || v<0 || u>BLOCKS || v>BLOCKS || ((u|v)%STEP)!=0)
            throw new IllegalArgumentException("not a tile node");
        return data[u/STEP+(WIDTH+1)*(v/STEP)];
    }

    // Bilinear water surface, including the shared boundary at the far edge.
    double surface(int x,int z) {
        int a=Math.min(x0+BLOCKS-STEP,Math.floorDiv(x,STEP)*STEP);
        int b=Math.min(z0+BLOCKS-STEP,Math.floorDiv(z,STEP)*STEP);
        if(x>x0+BLOCKS || z>z0+BLOCKS) throw new IllegalArgumentException("outside tile");
        double u=(x-a)/(double)STEP,v=(z-b)/(double)STEP;
        return ((1-v)*((1-u)*water(a,b)+u*water(a+STEP,b))
                +v*((1-u)*water(a,b+STEP)+u*water(a+STEP,b+STEP)))/10;
    }

    private int water(int x,int z) { return (int)(node(x,z)>>>16)&65535; }
}
