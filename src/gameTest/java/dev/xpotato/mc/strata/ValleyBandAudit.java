package dev.xpotato.mc.strata;

import java.util.*;
import java.nio.file.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Lower bound on terrain adjustment for a fixed, three-wide river.
 * This is a diagnostic, not a construction permit. No bank fill is placed. */
final class ValleyBandAudit {
    record Span(int high,int low,int bank) {}
    record Key(int y,int waitSteps) {}
    record Label(int y,int cost,Label next) {}
    static Label fit(List<Span> profile,int sea,int lift,int cut) {
        var states=new LinkedHashMap<Key,Label>();
        states.put(new Key(sea,0),new Label(sea,0,null));
        for(int i=profile.size()-1;i>=0;i--) {
            var s=profile.get(i);
            var next=new LinkedHashMap<Key,Label>();
            for(var e:states.entrySet()) for(int delta=0;delta<=1;delta++) {
                if(delta==1 && (e.getKey().waitSteps()<3 || i<3)) continue;
                int y=e.getKey().y()+delta;
                if(i==0 && y<sea+8) continue;
                int reduce=Math.max(0,s.high-y-2);
                int raise=Math.max(0,Math.max(y-s.bank,y-2-s.low));
                if(raise>lift || reduce>cut) continue;
                var key=new Key(y,delta==1?0:Math.min(3,e.getKey().waitSteps()+1));
                int cost=e.getValue().cost+reduce+raise;
                if(!next.containsKey(key) || next.get(key).cost>cost)
                    next.put(key,new Label(y,cost,e.getValue()));
            }
            if(next.isEmpty()) return null;
            states=next;
        }
        return Collections.min(states.values(),Comparator.comparingInt(Label::cost));
    }
    static void audit(Path file,String seed,int source,ValleyNetwork.Result network,int sea,ContinentalRelief surface) throws Exception {
        var map=surface==null?SlopeAudit.read(file):new HashMap<Pos,GradePreview.Column>();
        var line=new ArrayList<Pos>();
        int i=source;
        while(network.points().get(i).next()>=0) {
            var a=network.points().get(i);i=a.next();
            var b=network.points().get(i);
            for(int k=0;k<64;k++) line.add(ValleyGrade.at(a,b,k));
        }
        if(surface!=null) {
            for(var p:line) for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
                var q=new Pos(p.x()+x,p.z()+z);
                if(!surface.contains(q.x(),q.z())) {
                    System.out.printf("EDGE,%s,%d%n",seed,source);
                    return;
                }
                map.computeIfAbsent(q,r->new GradePreview.Column(surface.height(r.x(),r.z()),""));
            }
        }
        // Stop at the contiguous submerged suffix. This is an open
        // downstream port, not a claim that the final ocean link is safe.
        while(!line.isEmpty() && map.get(line.getLast()).floor()<sea) line.removeLast();
        if(line.isEmpty()) throw new AssertionError("no land");
        var owner=new LinkedHashMap<Pos,Integer>();
        for(int j=0;j<line.size();j++) owner.put(line.get(j),j);
        for(int j=0;j<line.size();j++) {
            var p=line.get(j);
            for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++)
                owner.putIfAbsent(new Pos(p.x()+x,p.z()+z),j);
        }
        int n=line.size();
        var profile=new ArrayList<Span>();
        for(int j=0;j<n;j++) profile.add(new Span(-1000,1000,1000));
        int jumps=0;
        for(var e:owner.entrySet()) {
            int j=e.getValue();
            int h=map.get(e.getKey()).floor();
            var s=profile.get(j);
            int bank=s.bank;
            for(int k=0;k<4;k++) {
                var q=SlopeAudit.side(e.getKey(),k);
                if(owner.containsKey(q)) {
                    if(Math.abs(owner.get(q)-j)>4) jumps++;
                } else if(j<n-2) bank=Math.min(bank,map.get(q).floor());
            }
            profile.set(j,new Span(Math.max(h,s.high),Math.min(h,s.low),bank));
        }
        int noLift=0,balanced=0;
        while(noLift<=8 && fit(profile,sea,0,noLift)==null) noLift++;
        while(balanced<=64 && fit(profile,sea,balanced,balanced)==null) balanced++;
        var label=fit(profile,sea,balanced,balanced);
        if(label==null) throw new AssertionError("over diagnostic range");
        int prev=1000,last=-4,up=0,down=0;
        var rows=new ArrayList<String>();
        rows.add("x,z,y,high,low,bank,raise,lower");
        for(int j=0;j<n;j++,label=label.next) {
            var p=line.get(j);var s=profile.get(j);
            int y=label.y;
            if(j>0 && prev!=y) {
                if(prev!=y+1 || j-last<4) throw new AssertionError("grade");
                last=j;
            }
            int u=Math.max(0,Math.max(y-s.bank,y-2-s.low)),d=Math.max(0,s.high-y-2);
            if(u>balanced || d>balanced) throw new AssertionError("budget");
            if(u>0) up++;
            if(d>0) down++;
            rows.add(p.x()+","+p.z()+","+y+","+s.high+","+s.low+","+s.bank+","+u+","+d);
            prev=y;
        }
        if(prev!=sea) throw new AssertionError("port");
        Files.write(file.resolveSibling(seed+"_"+source+(surface==null?".profile12.csv":".mesh12.csv")),rows);
        System.out.printf((surface==null?"BAND":"MESH")+",%s,%d,%d,%d,%d,%d,%d,%d,%d%n",seed,source,n,owner.size(),jumps,noLift,balanced,up,down);
    }
}
