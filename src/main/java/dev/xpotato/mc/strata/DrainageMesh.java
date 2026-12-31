package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.Sample;

/** The first w*h vertices remain row-major. Outer rings are samples, not
 * interpolated copies. Every contact across a resolution change is symmetric. */
final class DrainageMesh {
    record Vertex(int x,int z,int step,Sample sample) {
        int radius() { return Math.max(Math.abs(x),Math.abs(z)); }
    }
    private final List<Vertex> points=new ArrayList<>();
    private final List<List<Integer>> links=new ArrayList<>();
    private final Map<Long,Integer> byPosition=new HashMap<>();
    private final Map<Long,OutletSurvey.Route> shortcuts=new HashMap<>();
    private final Set<Integer> confirmed=new HashSet<>();
    private int radius,step;

    // Only add measured corridors, never an interpolated straight crossing.
    void connect(List<OutletSurvey.Route> routes,boolean lakes,boolean marine) {
        for(var route:routes) {
            int i=route.from(),j=route.to();
            if(route.ocean()) {
                if(marine) confirmed.add(i);
            } else if(lakes) {
                if(!links.get(i).contains(j)) {
                    links.get(i).add(j);
                    links.get(j).add(i);
                }
                shortcuts.put(key(i,j),route);
                shortcuts.put(key(j,i),route);
            }
        }
    }
    boolean confirmed(int i) { return confirmed.contains(i); }
    OutletSurvey.Route route(int i,int j) { return shortcuts.get(key(i,j)); }
    private final int base;
    private static long key(int x,int z) { return (long)x<<32 | (z&0xffffffffL); }
    private void add(Vertex p) {
        if(p.sample==null || byPosition.putIfAbsent(key(p.x,p.z),points.size())!=null)
            throw new IllegalArgumentException("missing or overlapping sample");
        points.add(p);
        links.add(new ArrayList<>(5));
    }
    private void link(int i,int x,int z) {
        var j=byPosition.get(key(x,z));
        if(j==null) throw new IllegalArgumentException("missing neighbour");
        links.get(i).add(j);
        links.get(j).add(i);
    }
    DrainageMesh(int width,int spacing,Sample[] grid) {
        if(width<3 || width%2==0 || grid.length!=Math.multiplyExact(width,width) || spacing<=0)
            throw new IllegalArgumentException("square odd grid required");
        step=base=spacing;
        radius=width/2*step;
        for(int i=0;i<grid.length;i++) {
            int x=i%width*step-radius,z=i/width*step-radius;
            add(new Vertex(x,z,step,grid[i]));
            if(x>-radius) link(i,x-step,z);
            if(z>-radius) link(i,x,z-step);
        }
    }
    void surround(int width,int spacing,Sample[] samples) {
        int outer=width/2*spacing,first=size();
        if(width<3 || width%2==0 || samples.length!=Math.multiplyExact(width,width)
                || spacing<=step || spacing%step!=0 || radius%spacing!=0 || outer<=radius)
            throw new IllegalArgumentException("unaligned ring");
        for(int i=0;i<samples.length;i++) {
            int x=i%width*spacing-outer,z=i/width*spacing-outer;
            var p=new Vertex(x,z,spacing,samples[i]);
            if(p.radius()<=radius) continue;
            int id=size();
            add(p);
            if(x>-outer && Math.max(Math.abs(x-spacing),Math.abs(z))>radius) link(id,x-spacing,z);
            if(z>-outer && Math.max(Math.abs(x),Math.abs(z-spacing))>radius) link(id,x,z-spacing);
        }
        for(int i=0;i<first;i++) {
            var p=points.get(i);
            if(p.radius()!=radius) continue;
            int x=Math.floorDiv(p.x+spacing/2,spacing)*spacing;
            int z=Math.floorDiv(p.z+spacing/2,spacing)*spacing;
            if(Math.abs(p.x)==radius) link(i,p.x+Integer.signum(p.x)*spacing,z);
            if(Math.abs(p.z)==radius) link(i,x,p.z+Integer.signum(p.z)*spacing);
        }
        step=spacing;
        radius=outer;
    }
    DrainageMesh(DrainageMesh source,Map<Integer,Sample> changes) {
        radius=source.radius; step=source.step; base=source.base;
        for(int i=0;i<source.size();i++) {
            var p=source.at(i);
            points.add(changes.containsKey(i)?new Vertex(p.x,p.z,p.step,changes.get(i)):p);
            links.add(new ArrayList<>(source.links.get(i)));
        }
        byPosition.putAll(source.byPosition);
        confirmed.addAll(source.confirmed);
        shortcuts.putAll(source.shortcuts);
    }
    DrainageMesh withSamples(Map<Integer,Sample> changes) {
        return changes.isEmpty()?this:new DrainageMesh(this,changes);
    }
    int size() { return points.size(); }
    Vertex at(int i) { return points.get(i); }
    int[] neighbours(int i) { return links.get(i).stream().mapToInt(Integer::intValue).toArray(); }
    boolean edge(int i) { return at(i).radius()==radius; }
    int area(int i) { int r=at(i).step/base; return Math.multiplyExact(r,r); }
    int length(int i,int j) {
        var route=route(i,j);
        if(route!=null) return route.path().size()-1;
        return (int)Math.round(Math.hypot(at(i).x-at(j).x,at(i).z-at(j).z));
    }
}
