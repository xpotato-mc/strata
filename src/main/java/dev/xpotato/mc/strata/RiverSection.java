package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;
import static dev.xpotato.mc.strata.AtlasTerrain.side;
import static dev.xpotato.mc.strata.RiverScale.*;

/** Final cross sections for integrated lowland rivers. All passes read a
 * complete snapshot. A changed depth must never feed the next section. */
final class RiverSection {
    private final AtlasTerrain t;
    private final Set<Pos> outlets=new HashSet<>();
    private final Set<Pos> branches=new HashSet<>();
    private final Map<Pos,Integer> depths=new HashMap<>(),slopes=new HashMap<>();
    private final Map<Pos,Integer> notches=new HashMap<>();

    private final boolean tall;
    RiverSection(AtlasTerrain terrain) {this(terrain,false);}
    RiverSection(AtlasTerrain terrain,boolean tall) {
        this.tall=tall;
        t=terrain;
        // Keep the original terminal reach under Estuary ownership. The
        // frame extends one survey edge inland of every active mouth tile.
        for(var sand:t.oases.tidalSand)outlets.add(new Pos(sand.x()>>6,sand.z()>>6));
        for(var split:t.braid.splits)branches.addAll(split.branch());
        closeGaps(false);
        closeGaps(true);
        t.taperBanks(t.oases.banks.keySet());
        for(var p:t.positions())if(ordinary(p))profile(p);
        if(tall)LowBanks.grade(t,slopes,notches);
        t.finishSection(depths,slopes,notches);
    }
    private void closeGaps(boolean isolated) {
        var fill=new HashMap<Pos,Cell>();
        for(var p:t.positions()) {
            var c=t.cell(p);
            if((!isolated && c.form()!=Form.WIDE && !(tall && c.form()==Form.CHANNEL && c.y()<=t.plan.sea()+14)) || c.y()<=t.plan.sea() || !ordinary(p))continue;
            for(int k=0;k<4;k++) {
                Pos q=side(p,k);
                if(t.cell(q)!=null || t.protectedBed(q))continue;
                if(isolated) {
                    if(t.oases.banks.containsKey(q) || t.braid.bars.containsKey(q)
                            || t.floodplain.columns.containsKey(q) || t.gravelFlat.columns.containsKey(q))continue;
                    if(t.cell(side(q,(k+1)%4))==null || t.cell(side(q,(k+3)%4))==null)continue;
                } else if(!dry(q) && !(tall && c.y()<=t.plan.sea()+14
                        && t.plan.surface().contains(q.x(),q.z()) && !t.oases.banks.containsKey(q)
                        && !t.braid.bars.containsKey(q) && !t.floodplain.columns.containsKey(q)
                        && !t.gravelFlat.columns.containsKey(q)))continue;
                Pos end=side(q,k);
                if(!ordinary(end) || Math.abs(t.cell(end).y()-c.y())>1)continue;
                // Only close a one-column seam between already connected
                // shelves. Do not cut across a divide or join another stream.
                if(!localPath(p,end,c.y()))continue;
                int low=Math.min(c.y(),t.cell(end).y());
                if(isolated)for(int j=0;j<4;j++)low=Math.min(low,t.cell(side(q,j)).y());
                if(low<=t.plan.sea())continue;
                var land=t.column(q.x(),q.z());
                if(land.top()!=land.bed() || land.bed()<low || land.bed()>low+5)continue;
                boolean safe=true;
                for(int j=0;j<4;j++) {
                    Pos a=side(q,j);
                    if(t.cell(a)==null) {
                        if(!t.plan.surface().contains(a.x(),a.z()) || t.plan.surface().height(a.x(),a.z())<low)safe=false;
                    } else if(!ordinary(a) || t.cell(a).y()<low || t.cell(a).y()>low+1 || !localPath(p,a,c.y()))safe=false;
                }
                if(safe)fill.put(q,new Cell(low,c.kind(),Form.WIDE));
            }
        }
        var snapshot=Map.copyOf(fill);
        fill.entrySet().removeIf(e->{
            for(int k=0;k<4;k++) {
                var other=snapshot.get(side(e.getKey(),k));
                if(other!=null && other.y()!=e.getValue().y())return true;
            }
            return false;
        });
        for(var p:fill.keySet()) {
            t.bankRelief.columns.remove(p);
            t.bankRelief.kinds.remove(p);
        }
        t.addShelves(fill);
    }

    private boolean ordinary(Pos p) {
        var c=t.cell(p);
        return c!=null && (c.kind()!=Kind.STREAM || c.form()==Form.WIDE || (tall && c.form()==Form.CHANNEL && c.y()<=t.plan.sea()+14))
                && !branches.contains(p) && !t.protectedBed(p)
                && c.form()!=Form.SPRING && c.form()!=Form.ROCK_SPRING;
    }
    private boolean dry(Pos p) {
        return t.plainBank(p,t.oases.banks.keySet());
    }
    private boolean localPath(Pos from,Pos to,int stage) {
        if(from.equals(to))return true;
        var queue=new ArrayDeque<Pos>();
        var seen=new HashSet<Pos>();
        queue.add(from);seen.add(from);
        while(!queue.isEmpty()) {
            var p=queue.remove();
            for(int i=0;i<4;i++) {
                var a=side(p,i);
                if(a.equals(to))return true;
                if(Math.abs(a.x()-from.x())<=9 && Math.abs(a.z()-from.z())<=9 &&
                        seen.add(a) && ordinary(a) && Math.abs(t.cell(a).y()-stage)<=1)queue.add(a);
            }
        }
        return false;
    }
    private int span(Pos p,int k) {
        int i=0;
        while(i<20 && t.cell(p=side(p,k))!=null)i++;
        return i;
    }
    private void profile(Pos p) {
        var c=t.cell(p);
        int x=p.x(),z=p.z(),stage=c.y();
        if(stage==t.plan.sea() && !outlets.isEmpty()) {
            for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++)
                if(outlets.contains(new Pos((x>>6)+i,(z>>6)+j)))return;
        }
        int east=span(p,0),south=span(p,1),west=span(p,2),north=span(p,3);
        boolean acrossX=east+west<=north+south;
        int left=acrossX?west:north,right=acrossX?east:south;
        int width=left+right+1;
        if(width<5 || width>26)return;
        // Track the deeper thread over several sections, with an eroding
        // outer face and a longer, gently graded opposite point bar.
        double offset=RiverNoise.sample(x,z,44,8101)+.38*RiverNoise.sample(x,z,19,8102);
        double skew=Math.clamp(offset*1.35,-.64,.64);
        double u=(left-right)/(double)width;
        double reach=Math.max(0,1-Math.abs(u-skew)/(u<skew?1+skew:1-skew));
        double maximum=(c.kind()==Kind.GREAT?5.5:c.kind()==Kind.RIVER?3.6:2.2)
                +RiverNoise.sample(x,z,24,8113);
        int depth=(int)Math.round(1+(maximum-1)*reach*reach*(3-2*reach)+.42*RiverNoise.sample(x,z,5,8121));
        int old=stage-t.column(x,z).bed();
        if(c.kind()!=Kind.STREAM)depths.put(p,Math.clamp(depth,Math.max(c.form()==Form.WIDE?1:2,old-3),old+3));
        if((tall && stage<=t.plan.sea()+14) || (left>0 && right>0))return;
        int dir=(acrossX?0:1)+(left==0?2:0);
        var edge=side(p,dir);
        if(!dry(edge))return;
        boolean outer=skew*u>.31;
        var bank=t.column(edge.x(),edge.z());
        if(bank.bed()!=bank.top() || bank.bed()<=stage || bank.bed()>stage+7)return;
        if(outer && bank.bed()>=stage+2 && bank.bed()<=stage+4 && width>=8
                && RiverNoise.sample(x,z,8,8133)>.12) {
            var back=side(edge,dir);
            if(dry(back) && t.column(back.x(),back.z()).bed()>stage)notches.merge(edge,stage+1,Math::max);
            return;
        }
        int target=stage+(outer?1:0);
        Pos a=edge;
        for(int i=0;i<8;i++,a=side(a,dir)) {
            if(!dry(a))break;
            var ground=t.column(a.x(),a.z());
            if(ground.bed()!=ground.top() || ground.bed()<stage || ground.bed()>stage+8)break;
            int y=target+(int)Math.floor(i*(outer?.94:.57)+.45+.4*RiverNoise.sample(a.x(),a.z(),6,8125));
            for(int j=0;j<4;j++) {
                var n=t.cell(side(a,j));
                if(n!=null)y=Math.max(y,n.y());
            }
            if(y>=ground.bed())break;
            slopes.merge(a,Math.max(ground.bed()-5,y),Math::min);
        }
    }
}
