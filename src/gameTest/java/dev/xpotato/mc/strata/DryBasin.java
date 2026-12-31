package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Local V8 geometry test. Only the outlet face of the proposed channel is open.
 * Never edits input terrain. A local pass is not a downstream connectivity proof. */
final class DryBasin {
    record Patch(int x,int z,int stage,int radius,int low,int[] floor,long[] solid) {
        int width() { return 2*radius+1; }
        int xAt(int i) { return x+i%width()-radius; }
        int zAt(int i) { return z+i/width()-radius; }
        static Patch read(Path file) throws IOException {
            try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
                int x=in.readInt(),z=in.readInt(),s=in.readInt(),r=in.readInt(),lo=in.readInt();
                if(r!=48 || s<lo+2 || s>lo+62) throw new IOException("bad vertical or spatial bounds");
                int n=(2*r+1)*(2*r+1);
                int[] floor=new int[n];
                long[] solid=new long[n];
                for(int i=0;i<n;i++) {
                    floor[i]=in.readInt();
                    solid[i]=in.readLong();
                }
                if(in.read()!=-1) throw new IOException("trailing bytes");
                return new Patch(x,z,s,r,lo,floor,solid);
            }
        }
    }
    enum Status { LOCAL, EDGE, DEEP, CAVITY, LOW_BANK, NO_ROUTE }
    record Check(Status status,int column,int y,int area,int bank,int volume,int maxCut) {}
    record Route(BitSet bed,BitSet gate) {}
    private record Visit(int i,long cost) {}
    private static final int MAX_CUT=4;

    // A 3x3 swept footprint keeps a 3-wide throat even on a turn. The route
    // stays in a corridor to the assigned receiver, never seeks another outlet.
    static Route route(Patch p,int stage,int dx,int dz) {
        if(Math.abs(dx)+Math.abs(dz)!=1) throw new IllegalArgumentException("outlet direction");
        int w=p.width(),n=w*w,r=p.radius(),origin=n/2;
        int along=dx+dz*w,across=dz-dx*w;
        int limit=Math.min(16,r/2);
        long[] cost=new long[n];
        Arrays.fill(cost,Long.MAX_VALUE);
        int[] prev=new int[n];
        Arrays.fill(prev,-1);
        var q=new PriorityQueue<>(Comparator.comparingLong(Visit::cost).thenComparingInt(Visit::i));
        cost[origin]=0;
        q.add(new Visit(origin,0));
        while(!q.isEmpty()) {
            var v=q.remove();
            int i=v.i;
            if(cost[i]!=v.cost) continue;
            int u=p.xAt(i)-p.x, b=p.zAt(i)-p.z;
            int f=u*dx+b*dz, side=u*dz-b*dx;
            int excavate=0;
            for(int a=-1;a<=1;a++) for(int k=-1;k<=1;k++) {
                int depth=Math.max(0,p.floor[i+a*along+k*across]-stage+2);
                if(depth>MAX_CUT) excavate=10000;
                excavate+=depth;
            }
            if(excavate>=10000) continue;
            if(f==r-1) {
                var bed=new BitSet(n);
                var gate=new BitSet(n);
                for(int k=-1;k<=1;k++) gate.set(i+along+k*across);
                for(int j=i;j>=0;j=prev[j])
                    for(int a=-1;a<=1;a++) for(int k=-1;k<=1;k++) bed.set(j+a*along+k*across);
                return new Route(bed,gate);
            }
            for(int dir=-1;dir<=1;dir++) {
                if(dir!=0 && Math.abs(side+dir)>limit) continue;
                int j=i+(dir==0?along:dir*across);
                long cand=v.cost+10+excavate*10L+Math.abs(side);
                if(cand<cost[j]) {
                    cost[j]=cand;
                    prev[j]=i;
                    q.add(new Visit(j,cand));
                }
            }
        }
        return null;
    }

    // Flood every face-connected void at or below the proposed stage. This is
    // conservative even for siphons. Open boundaries are unknown, not leaks.
    static Check inspect(Patch p,int stage,Route path) {
        int w=p.width(),n=w*w,center=n/2,h=stage-p.low;
        if(h<2 || h>62) throw new IllegalArgumentException("stage");
        if(path==null) return new Check(Status.NO_ROUTE,-1,stage,0,-1,0,0);
        long[] rock=p.solid.clone();
        int maxCut=0,volume=0;
        for(int i=path.bed.nextSetBit(0);i>=0;i=path.bed.nextSetBit(i+1)) {
            int cut=Math.max(0,p.floor[i]-(stage-2));
            if(cut>MAX_CUT) return new Check(Status.NO_ROUTE,i,stage,0,-1,0,0);
            volume+=cut;
            maxCut=Math.max(maxCut,cut);
            rock[i]&=(1L<<(h-1))-1;
        }
        long bit=1L<<h;
        if((rock[center]&bit)!=0) return new Check(Status.NO_ROUTE,center,stage,0,-1,0,0);
        long[] seen=new long[n];
        int[] queue=new int[(h+1)*n];
        int end=1,area=0,bank=Integer.MAX_VALUE,weak=-1,cave=-1,edge=-1,deep=-1;
        int caveY=0,edgeY=0;
        queue[0]=center*64+h;
        seen[center]=bit;
        int[] delta={1,-1,w,-w};
        for(int pos=0;pos<end;pos++) {
            int i=queue[pos]/64,y=queue[pos]%64;
            if(y==h) area++;
            if(y==0) { deep=i; continue; }
            if(i%w==0||i%w==w-1||i<w||i>=n-w) {
                if(!path.gate.get(i)||y<h-1) { edge=i; edgeY=y; }
                else {
                    int side=i%w==0||i%w==w-1?w:1;
                    for(int j:new int[]{i-side,i+side}) {
                        if(!path.gate.get(j) && (rock[j]&(1L<<y))==0) { edge=j; edgeY=y; }
                    }
                    if((rock[i]&(1L<<(h-2)))==0) { edge=i; edgeY=h-2; }
                }
                continue;
            }
            if(y<h && (rock[i]&bit)!=0) { cave=i; caveY=y; }
            for(int d=0;d<6;d++) {
                int j=d<4?i+delta[d]:i;
                int k=d<4?y:y+(d==4?-1:1);
                if(k>h) continue;
                long b=1L<<k;
                if((rock[j]&b)!=0) {
                    if(y==h && k==h && p.floor[j]<bank) { bank=p.floor[j]; weak=j; }
                    continue;
                }
                if((seen[j]&b)==0) {
                    seen[j]|=b;
                    queue[end++]=j*64+k;
                }
            }
        }
        if(bank==Integer.MAX_VALUE) bank=-1;
        if(deep>=0) return new Check(Status.DEEP,deep,p.low,area,bank,volume,maxCut);
        if(edge>=0) return new Check(Status.EDGE,edge,p.low+edgeY,area,bank,volume,maxCut);
        if(cave>=0) return new Check(Status.CAVITY,cave,p.low+caveY,area,bank,volume,maxCut);
        if(bank<stage+1) return new Check(Status.LOW_BANK,weak,stage,area,bank,volume,maxCut);
        return new Check(Status.LOCAL,weak,stage,area,bank,volume,maxCut);
    }
}
