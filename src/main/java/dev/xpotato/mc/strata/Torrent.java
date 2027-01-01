package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.RiverScale.*;

/** Local rock diversions inside an already graded mountain stream. Each
 * row keeps its solved elevation. No new outlets, water grades or sources. */
final class Torrent {
    record Split(Pos center,int u,int v,int radius) {}
    final Map<Pos,Integer> rock=new HashMap<>();
    final List<Split> splits=new ArrayList<>();
    private final ContinentalRelief ground;
    private final Map<Pos,Cell> wet;
    private final Highlands.Ridge r;
    private record Row(int u,int y,int mid,int left,int right) {}
    private Pos at(int u,int v){return r.at(u,v);}
    private int grade(int u,int v){
        var p=at(u,v);
        return ground.height(p.x(),p.z())+r.raising(p.x(),p.z(),true);
    }
    private boolean fits(int u,int v,int y) {
        int h=grade(u,v);
        return h>=y-1 && h<=y+4 && grade(u,v-1)>=y-1 && grade(u,v+1)>=y-1;
    }
    Torrent(Highlands.Ridge ridge,ContinentalRelief ground,Map<Pos,Cell> wet) {
        this.r=ridge;this.ground=ground;this.wet=wet;
    }
    boolean carve() {
        int first=Math.max(61,r.footLip()+r.poolLength()+3);
        int end=r.footLip()+104;
        if(!ground.contains(at(end+1,10).x(),at(end+1,10).z()) ||
           !ground.contains(at(end+1,-10).x(),at(end+1,-10).z()))return false;
        // Stop before the first change of class or neighbouring tributary.
        int prev=Integer.MAX_VALUE;
        scan:for(int u=first-1;u<=end+1;u++) {
            var c=wet.get(at(u,0));
            if(c==null || c.y()>prev){end=u-2;break;}
            prev=c.y();
            for(int v=-9;v<=9;v++) {
                var b=wet.get(at(u,v));
                if(b==null?Math.abs(v)<=1:b.kind()!=Kind.STREAM || Math.abs(v)>7 ||
                        b.form()!=Form.CHANNEL && b.form()!=Form.RAPID) {
                    end=u-2;break scan;
                }
            }
        }
        if(end-first<26)return false;
        // Back-propagate feasible offsets from the fixed downstream join.
        // A pinched row narrows only its own neighbourhood, not the reach.
        int[] low=new int[end+2],high=new int[end+2];
        for(int u=end;u>=first;u--) {
            int y=wet.get(at(u,0)).y();
            int limit=Math.min(4,Math.min(u-first,end-u));
            while(low[u]>Math.max(-limit,low[u+1]-1) && fits(u,low[u]-2,y))low[u]--;
            while(high[u]<Math.min(limit,high[u+1]+1) && fits(u,high[u]+2,y))high[u]++;
        }
        var rows=new ArrayList<Row>();
        int mid=0;
        for(int u=first;u<=end;u++) {
            int y=wet.get(at(u,0)).y();
            int margin=Math.min(u-first,end-u);
            double bend=4.1*Math.sin((.083+.004*Math.floorMod(r.phase(),10))*u+r.phase())+1.4*Math.cos(.184*u-r.phase());
            double target=bend*Math.min(1,margin/9.0);
            double best=Double.POSITIVE_INFINITY;
            int pick=0;
            for(int v=mid-1;v<=mid+1;v++) {
                if(v<low[u] || v>high[u])continue;
                double cost=Math.pow(target-v,2)+.6*Math.abs(v-mid);
                for(int j=v-1;j<=v+1;j++) {
                    int h=grade(u,j);
                    cost+=2*Math.pow(Math.max(0,y-h),2)+.22*Math.pow(Math.max(0,h-y-1),2);
                }
                if(cost<best){best=cost;pick=v;}
            }
            mid=pick;
            for(int j=mid-1;j<=mid+1;j++)if(Math.abs(j)>1 && !fits(u,j,y))return false;
            int left=mid-1,right=mid+1;
            double swell=Math.sin(u*.28+r.phase());
            int width=r.valley()==Highlands.Valley.TROUGH?3:2;
            int a=Math.clamp(width+(int)Math.round(swell+target*.31),1,Math.min(4,margin+1));
            int b=Math.clamp(width+(int)Math.round(swell-target*.31),1,Math.min(4,margin+1));
            while(left>Math.max(-7,mid-a) && fits(u,left-1,y))left--;
            while(right<Math.min(7,mid+b) && fits(u,right+1,y))right++;
            rows.add(new Row(u,y,mid,left,right));
        }
        for(var row:rows) {
            for(int j=-7;j<=7;j++)wet.remove(at(row.u,j));
            for(int j=row.left;j<=row.right;j++)
                wet.put(at(row.u,j),new Cell(row.y,Kind.STREAM,Form.RAPID));
        }
        // Keep a continuous bypass on each side for the whole length of
        // each boulder. Both lanes meet again in the first unobstructed row.
        int next=5+Math.floorMod(r.phase(),9);
        for(int i=next;i<rows.size()-5;i++) {
            var row=rows.get(i);
            int size=row.right-row.left>=6?2:1;
            int lo=-7,hi=7;
            for(int j=i-size-1;j<=i+size+1;j++) {
                var q=rows.get(j);
                lo=Math.max(lo,q.left+1);hi=Math.min(hi,q.right-1);
            }
            if(hi-lo<2)continue;
            int v=(lo+hi)>>1;
            for(int du=-size;du<=size;du++) {
                int span=Math.abs(du)==size?0:1;
                for(int dv=-span;dv<=span;dv++) {
                    var p=at(row.u+du,v+dv);
                    wet.remove(p);
                    rock.put(p,row.y+size+2-Math.abs(du)-Math.abs(dv));
                }
            }
            splits.add(new Split(at(row.u,v),row.u,v,size));
            i+=15+Math.floorMod(r.phase()*7+row.u*13,23);
        }
        // Outcrops project into the channel from the outside of a bend.
        for(int i=4;i<rows.size()-4;i+=14+Math.floorMod(r.phase()+i,7)) {
            var row=rows.get(i);
            int sign=row.mid>0?1:-1;
            for(int j=-3;j<=3;j++) {
                var q=rows.get(i+j);
                int edge=sign>0?q.right:q.left;
                for(int k=1;k<=4-Math.abs(j)/2;k++) {
                    int v=edge+sign*k;
                    var p=at(q.u,v);
                    if(!wet.containsKey(p) && grade(q.u,v)<=q.y+5)
                        rock.put(p,q.y+Math.max(1,5-Math.abs(j)-Math.abs(k-2)));
                }
            }
        }
        return true;
    }
}
