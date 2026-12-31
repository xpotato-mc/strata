package dev.xpotato.mc.strata;

import java.util.List;

/** Continuous centre lines for the inner survey. Shared knots and tangents
 * on ordinary reaches. A junction, shore or mesh transition remains fixed. */
final class ChannelCurve {
    record Point(double x,double z) {
        Point add(Point b) { return new Point(x+b.x,z+b.z); }
        Point minus(Point b) { return new Point(x-b.x,z-b.z); }
        Point scale(double s) { return new Point(x*s,z*s); }
        double length() { return Math.hypot(x,z); }
    }
    record Arc(Point start,Point a,Point b,Point end,int upper,int lower) {
        Point at(double t) {
            double u=1-t;
            return start.scale(u*u*u).add(a.scale(3*u*u*t)).add(b.scale(3*u*t*t)).add(end.scale(t*t*t));
        }
        double stage(double t) { return upper+(lower-upper)*t; }
    }
    private final List<DrainagePlan.Cell> cells;
    private final int[] parent;
    private final Point[] knots;
    private final DrainageMesh mesh;
    private final List<ChannelProfile.Surface> surface;

    ChannelCurve(DrainageMesh mesh,DrainagePlan.Result result,long seed,int sea) {
        surface=ChannelProfile.solve(mesh,result,sea);
        this.mesh=mesh;
        cells=result.cells();
        int n=mesh.size();
        parent=new int[n];
        java.util.Arrays.fill(parent,-1);
        knots=new Point[n];
        for(int i=0;i<n;i++) {
            var p=mesh.at(i);
            knots[i]=new Point(p.x(),p.z());
            var c=cells.get(i);
            if(c.river() || c.lake()==i) {
                int j=c.next();
                if(j>=0) parent[j]=parent[j]==-1?i:-2;
            }
        }
        // Per-knot displacement, perpendicular to the local valley direction.
        // Small near a large fall, wider on gentle floodplains. Never move a confluence.
        for(int i=0;i<n;i++) if(ordinary(i)) {
            var p=mesh.at(i);
            var a=mesh.at(parent[i]);
            var b=mesh.at(cells.get(i).next());
            var normal=new Point(a.z()-b.z(),b.x()-a.x());
            int drop=cells.get(parent[i]).stage()-cells.get(cells.get(i).next()).stage();
            double offset=p.step()*(drop<=1?.115:.045);
            long salt=seed ^ ((long)p.x()*0x92d78269L) ^ ((long)p.z()*0x6d42e53bL);
            double shift=new java.util.SplittableRandom(salt).nextDouble(-offset,offset);
            knots[i]=knots[i].add(normal.scale(shift/normal.length()));
        }
    }
    private boolean ordinary(int i) {
        if(parent[i]<0 || !cells.get(i).river() || !cells.get(parent[i]).river()) return false;
        int j=cells.get(i).next();
        return mesh.route(parent[i],i)==null && mesh.route(i,j)==null && mesh.area(i)==1 && mesh.area(j)==1 && mesh.area(parent[i])==1
                && cells.get(j).river();
    }
    private Point tangent(int i,Point fallback) {
        if(!ordinary(i)) return fallback;
        var v=knots[cells.get(i).next()].minus(knots[parent[i]]);
        return v.scale(mesh.at(i).step()*.30/v.length());
    }
    Arc arc(int i) {
        var c=cells.get(i);
        int j=c.next();
        if(!c.river() || mesh.route(i,j)!=null || !surface.get(i).allowed() || mesh.area(i)!=1 || mesh.area(j)!=1) return null;
        Point p=knots[i],q=knots[j],along=q.minus(p).scale(1./3);
        return new Arc(p,p.add(tangent(i,along)),q.minus(tangent(j,along)),q,surface.get(i).y(),surface.get(j).y());
    }
}
