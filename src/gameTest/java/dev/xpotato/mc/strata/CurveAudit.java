package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

final class CurveAudit {
    private int straight,total,openStraight,openTotal,sharp,turns;
    private double length;
    private void sample(List<Pos> path,ContinentalRelief relief) {
        double[] dist=new double[path.size()];
        for(int i=1;i<path.size();i++) {
            var a=path.get(i-1);var b=path.get(i);
            double step=Math.hypot(b.x()-a.x(),b.z()-a.z());
            if(step>1.42)throw new AssertionError("gap "+a+b);
            dist[i]=dist[i-1]+step;
        }
        length+=dist[dist.length-1];
        for(double s=32;s+32<=dist[dist.length-1];s+=8) {
            var a=path.get(lower(dist,s-32));var b=path.get(lower(dist,s));var c=path.get(lower(dist,s+32));
            double dx=b.x()-a.x(),dz=b.z()-a.z(),ex=c.x()-b.x(),ez=c.z()-b.z();
            if(dx*ex+dz*ez<.5*Math.hypot(dx,dz)*Math.hypot(ex,ez))sharp++;
            turns++;
        }
        for(double start=0;start+256<=dist[dist.length-1];start+=16) {
            int i=lower(dist,start),j=lower(dist,start+256);
            var a=path.get(i);var b=path.get(j);
            double dx=b.x()-a.x(),dz=b.z()-a.z(),limit=4*Math.hypot(dx,dz);
            total++;
            boolean flat=limit>0;
            for(int k=i+1;flat && k<j;k++) {
                var p=path.get(k);
                flat=Math.abs((p.x()-a.x())*dz-(p.z()-a.z())*dx)<=limit;
            }
            if(flat)straight++;
            var mid=path.get(lower(dist,start+128));
            int lo=999,hi=-999;
            for(int x=-48;x<=48;x+=48)for(int z=-48;z<=48;z+=48) {
                int h=relief.height(mid.x()+x,mid.z()+z);
                lo=Math.min(lo,h);hi=Math.max(hi,h);
            }
            if(hi-lo<=6){openTotal++;if(flat)openStraight++;}
        }
    }
    private int lower(double[] d,double s) {
        int k=Arrays.binarySearch(d,s);
        return k<0?-1-k:k;
    }
    static void run(String seed,RegionalAtlas.Window w) {
        var before=new CurveAudit();var after=new CurveAudit();
        var t=w.terrain();var nodes=t.plan.network().points();
        var incoming=new HashMap<Integer,Integer>();var active=new TreeSet<Integer>();
        for(int i:t.axis.keySet()) {
            var a=nodes.get(i);var b=nodes.get(a.next());
            if(w.box().contains(new Pos(a.x(),a.z())) && w.box().contains(new Pos(b.x(),b.z()))) {
                active.add(i);incoming.merge(a.next(),1,Integer::sum);
            }
        }
        int count=0;
        for(int i:active)if(incoming.getOrDefault(i,0)!=1) {
            var old=new ArrayList<Pos>();var now=new ArrayList<Pos>();
            int j=i;
            do {
                var a=nodes.get(j);var b=nodes.get(a.next());
                for(int k=0;k<64;k++)old.add(ValleyGrade.at(a,b,k));
                now.addAll(t.axis.get(j));count++;j=a.next();
            }while(active.contains(j) && incoming.get(j)==1);
            var end=new Pos(nodes.get(j).x(),nodes.get(j).z());
            old.add(end);now.add(t.axis.containsKey(j)?t.axis.get(j).getFirst():end);
            before.sample(old,t.plan.surface());after.sample(now,t.plan.surface());
        }
        if(count!=active.size())throw new AssertionError("cycle");
        long shelves=t.positions().stream().filter(p->t.cell(p).form()==RiverScale.Form.WIDE).count();
        System.out.println("CURVE,"+seed+","+t.full+","+t.half+","+t.fallback+","+shelves+","+Math.round(before.length)+","+Math.round(after.length)+","+before.straight+","+before.total+","+after.straight+","+after.total+","+before.openStraight+","+before.openTotal+","+after.openStraight+","+after.openTotal+","+before.sharp+","+before.turns+","+after.sharp+","+after.turns);
    }
}
