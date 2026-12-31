package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Delta verification for a sea-level channel. Existing water is a boundary,
 * never a claim that an entire sea is contained in the survey window. */
final class JoinFaces {
    record Column(int bed,String mask) {}
    record Metrics(int area,int cut,int deepest,int added,int exposed,int unknown,int blocked) {
        boolean safe() { return exposed==0 && unknown==0 && blocked==0 && deepest<=4; }
    }
    static Metrics inspect(int sea,List<Pos> line,Map<Pos,Column> map) {
        var footprint=new LinkedHashSet<Pos>();
        Pos prev=null;
        for(var p:line) {
            if(prev!=null && prev.distance(p)!=1) throw new AssertionError("disconnected route");
            prev=p;
            for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++)
                footprint.add(new Pos(p.x()+dx,p.z()+dz));
        }
        int cut=0,max=0,added=0,exposed=0,unknown=0,blocked=0;
        int[] d={1,0,-1,0,1};
        for(var p:footprint) {
            var col=Objects.requireNonNull(map.get(p));
            int depth=Math.max(0,col.bed-sea+2);
            max=Math.max(max,depth);
            for(int k=1;k<=5;k++) {
                char b=col.mask.charAt(k);
                if(b=='S') cut++;
                if(b=='?') unknown++;
                if(k>2 && b=='W') blocked++;
            }
            for(int k=1;k<=2;k++) {
                if(col.mask.charAt(k)=='W') continue;
                added++;
                for(int dir=0;dir<=4;dir++) {
                    if(dir==4 && k==2) continue;
                    var q=dir==4?p:new Pos(p.x()+d[dir],p.z()+d[dir+1]);
                    if(dir!=4 && footprint.contains(q)) continue;
                    var side=map.get(q);
                    if(side==null) {unknown++;continue;}
                    char f=side.mask.charAt(dir==4?0:k);
                    if(f=='A') exposed++;
                    if(f=='?') unknown++;
                }
            }
        }
        return new Metrics(footprint.size(),cut,max,added,exposed,unknown,blocked);
    }
}
