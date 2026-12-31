package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Sections along the dominant axis. The two end planes are ports where
 * adjacent reaches must continue all three lanes at exactly the same level. */
final class GradeReach {
    interface Terrain { char at(Pos p,int y); int floor(Pos p); }
    record Section(int left,int right,int stage) {
        boolean contains(int offset) {return left<=offset && offset<=right;}
    }
    record Plan(List<Section> sections,int volume,int maxCut) {}
    private record Label(Section section,int since,int volume,int cost,Label prev) {}
    private record Key(Section section,int since) {}
    private final Pos from;
    private final int dx,dz,length,upper,lower;
    private final Terrain field;
    GradeReach(Pos a,Pos b,int upper,int lower,Terrain field) {
        this.field=field;from=a;this.upper=upper;this.lower=lower;
        length=a.distance(b);
        dx=Integer.signum(b.x()-a.x()); dz=Integer.signum(b.z()-a.z());
        if(length==0 || dx*dz!=0 || upper<lower) throw new IllegalArgumentException("ports");
    }
    Pos at(int i,int lateral) {
        return new Pos(from.x()+dx*i+dz*lateral,from.z()+dz*i-dx*lateral);
    }
    private boolean wall(Pos p,int y) {
        return field.at(p,y)=='S' && field.at(p,y-1)=='S';
    }
    private int volume(int i,Section s) {
        int y=s.stage,cut=0;
        if(!wall(at(i,s.left-1),y) || !wall(at(i,s.right+1),y)) return -1;
        for(int j=s.left;j<=s.right;j++) {
            var p=at(i,j);
            int d=field.floor(p)-y+2;
            if(d<0 || d>4 || field.at(p,y-2)!='S') return -1;
            for(int h=y-1;h<=y+3;h++) {
                char block=field.at(p,h);
                if(block=='S') cut++;
                else if(block!='A') return -1;
            }
        }
        return cut;
    }
    private boolean fits(int i,Section a,Section b) {
        if(Math.min(a.right,b.right)-Math.max(a.left,b.left)<2) return false;
        for(int k=a.left;k<=a.right;k++) if(!b.contains(k) && !wall(at(i,k),a.stage)) return false;
        for(int k=b.left;k<=b.right;k++) if(!a.contains(k) && !wall(at(i-1,k),b.stage)) return false;
        return true;
    }
    Optional<Plan> solve(boolean adaptive,int gap,int limit) {
        if(gap<1 || limit<1 || limit>4) throw new IllegalArgumentException("budget");
        var labels=new LinkedHashMap<Key,Label>();
        for(int i=0;i<=length;i++) {
            var next=new LinkedHashMap<Key,Label>();
            for(int y=lower;y<=upper;y++) for(int l=-2;l<=0;l++) for(int r=l+2;r<=2;r++) {
                if(i==0 && y!=upper || i==length && y!=lower) continue;
                if((i==0 || i==length || !adaptive) && (l!=-1 || r!=1)) continue;
                var s=new Section(l,r,y);
                int volume=volume(i,s);
                if(volume<0 || deepest(i,s)>limit) continue;
                int cost=volume+2*(r-l-2)+Math.abs(l+r);
                if(i==0) {
                    next.put(new Key(s,0),new Label(s,0,volume,cost,null));
                    continue;
                }
                for(var prior:labels.values()) {
                    int drop=prior.section.stage-y;
                    if(drop<0 || drop>1 || drop==1 && (prior.since+1<gap || length-i+1<gap)) continue;
                    if(!fits(i,prior.section,s)) continue;
                    int since=drop>0?0:Math.min(gap,prior.since+1);
                    var key=new Key(s,since);
                    int value=cost+prior.cost+Math.abs(l-prior.section.left)+Math.abs(r-prior.section.right);
                    var old=next.get(key);
                    if(old==null || old.cost>value) next.put(key,new Label(s,since,volume+prior.volume,value,prior));
                }
            }
            if(next.isEmpty()) return Optional.empty();
            labels=next;
        }
        var best=Collections.min(labels.values(),Comparator.comparingInt(Label::cost));
        var list=new ArrayList<Section>();
        for(var v=best;v!=null;v=v.prev) list.add(v.section);
        Collections.reverse(list);
        int depth=0;
        for(int i=0;i<list.size();i++) depth=Math.max(depth,deepest(i,list.get(i)));
        return Optional.of(new Plan(List.copyOf(list),best.volume,depth));
    }
    private int deepest(int i,Section s) {
        int max=0;
        for(int k=s.left;k<=s.right;k++) max=Math.max(max,field.floor(at(i,k))-s.stage+2);
        return max;
    }
}
