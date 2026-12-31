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
    private final int bankLift;
    private final Pos from;
    private final int dx,dz,length,upper,lower;
    private final Terrain field;
    GradeReach(Pos a,Pos b,int upper,int lower,Terrain field) {
        this(a,b,upper,lower,field,0);
    }
    private GradeReach(Pos a,Pos b,int upper,int lower,Terrain field,int bankLift) {
        this.bankLift=bankLift;
        this.field=field;from=a;this.upper=upper;this.lower=lower;
        length=a.distance(b);
        dx=Integer.signum(b.x()-a.x()); dz=Integer.signum(b.z()-a.z());
        if(length==0 || dx*dz!=0 || upper<lower) throw new IllegalArgumentException("ports");
    }
    Pos at(int i,int lateral) {
        return new Pos(from.x()+dx*i+dz*lateral,from.z()+dz*i-dx*lateral);
    }
    private boolean wall(Pos p,int y) {
        if(field.at(p,y)=='S' && field.at(p,y-1)=='S') return true;
        if(bankLift==0) return false;
        int h=field.floor(p);
        if(h>=y || h<y-bankLift || field.at(p,h)!='S') return false;
        for(int k=h+1;k<=y;k++) if(field.at(p,k)!='A') return false;
        return true;
    }
    GradeReach trialBanks(int lift) {
        if(lift<1 || lift>2) throw new IllegalArgumentException();
        return new GradeReach(from,at(length,0),upper,lower,field,lift);
    }
    private int volume(int i,Section s,int limit) {
        int y=s.stage,cut=0;
        if(!wall(at(i,s.left-1),y) || !wall(at(i,s.right+1),y)) return -1;
        for(int j=s.left;j<=s.right;j++) {
            var p=at(i,j);
            int d=field.floor(p)-y+2;
            if(d<0 || d>limit || field.at(p,y-2)!='S') return -1;
            for(int h=y-1;h<=Math.max(y+3,field.floor(p));h++) {
                char block=field.at(p,h);
                if(block=='S') cut++;
                else if(block!='A') return -1;
            }
        }
        return cut;
    }
    private boolean fits(int i,Section a,Section b,int lanes) {
        if(Math.min(a.right,b.right)-Math.max(a.left,b.left)<lanes-1) return false;
        for(int k=a.left;k<=a.right;k++) if(!b.contains(k) && !wall(at(i,k),a.stage)) return false;
        for(int k=b.left;k<=b.right;k++) if(!a.contains(k) && !wall(at(i-1,k),b.stage)) return false;
        return true;
    }
    Optional<Plan> solve(boolean adaptive,int gap,int limit) {
        return solve(adaptive?2:1,gap,limit,false);
    }
    GradeReach levels(int start,int end) {
        return new GradeReach(from,at(length,0),start,end,field);
    }
    // Floating ports are a feasibility bound only. Neighbours must agree
    // on one physical cross-section before any preview can use them.
    Optional<Plan> solve(int radius,int gap,int limit,boolean floating) {
        return solve(radius,gap,limit,floating,3);
    }
    Optional<Plan> solve(int radius,int gap,int limit,boolean floating,int lanes) {
        if(lanes<1 || lanes>3) throw new IllegalArgumentException("lanes");
        if(radius<1 || radius>11 || gap<1 || limit<1 || limit>7) throw new IllegalArgumentException("budget");
        var labels=new LinkedHashMap<Key,Label>();
        for(int i=0;i<=length;i++) {
            var next=new LinkedHashMap<Key,Label>();
            for(int y=lower;y<=upper;y++) for(int l=-radius;l<=radius-lanes+1;l++) for(int r=l+lanes-1;r<=Math.min(radius,l+4);r++) {
                if(i==0 && y!=upper || i==length && y!=lower) continue;
                if((i==0 || i==length) && (floating?r-l!=2:l!=-1 || r!=1)) continue;
                var s=new Section(l,r,y);
                int volume=volume(i,s,limit);
                if(volume<0) continue;
                int cost=volume+2*(r-l+1-lanes)+Math.abs(l+r);
                // Minimise lateral bank additions before excavation and drift.
                // At 64 steps all secondary costs together stay below 10000.
                if(bankLift>0) cost+=10000*(Math.max(0,y-field.floor(at(i,l-1)))+
                        Math.max(0,y-field.floor(at(i,r+1))));
                if(i==0) {
                    next.put(new Key(s,0),new Label(s,0,volume,cost,null));
                    continue;
                }
                for(var prior:labels.values()) {
                    int drop=prior.section.stage-y;
                    if(drop<0 || drop>1 || drop==1 && (prior.since+1<gap || length-i+1<gap)) continue;
                    if(!fits(i,prior.section,s,lanes)) continue;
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
