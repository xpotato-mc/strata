package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Local scarps and depositional benches beside the existing lowland channel.
 * All samples read the completed terrain, never the partially painted banks. */
final class BankRelief {
    enum Kind { CLIFF,TALUS,LEVEE,MARSH }
    final Map<Pos,AtlasTerrain.Column> columns=new HashMap<>();
    final Map<Pos,Kind> kinds=new HashMap<>();

    BankRelief(AtlasTerrain t) {
        if(!t.curved())return;
        for(var e:t.axis.entrySet()) {
            var n=t.plan.network().points().get(e.getKey());
            if(n.distance()<128)continue;
            var line=e.getValue();
            // Pick local maxima of curvature and bank texture, including across
            // overlapping neighbourhoods. No constant sampling stride.
            double[] scores=new double[line.size()];
            for(int i=12;i+12<line.size();i++) {
                var a=line.get(i-12);var b=line.get(i+12);var p=line.get(i);
                double dx=b.x()-a.x(),dz=b.z()-a.z();
                double bend=Math.abs(dx*(p.z()-a.z())-dz*(p.x()-a.x()))/Math.max(1,Math.hypot(dx,dz));
                scores[i]=2+Math.min(3,bend)+RiverNoise.sample(p.x(),p.z(),9,802);
            }
            peaks: for(int i=12;i+12<line.size();i++) {
                for(int j=i-12;j<=i+12;j++)
                    if(scores[j]>scores[i] || j<i && scores[j]==scores[i])continue peaks;
                var m=line.get(i);var c=t.cell(m);
                if(c==null || c.kind()==RiverScale.Kind.STREAM)continue;
                var a=line.get(i-12);var b=line.get(i+12);
                var ca=t.cell(a);var cb=t.cell(b);
                if(ca==null || cb==null || ca.kind()==RiverScale.Kind.STREAM ||
                        cb.kind()==RiverScale.Kind.STREAM)continue;
                double dx=b.x()-a.x(),dz=b.z()-a.z(),len=Math.hypot(dx,dz);
                if(len<18)continue;
                dx/=len;dz/=len;
                double bend=dx*(m.z()-a.z())-dz*(m.x()-a.x());
                boolean plain=c.y()<=t.plan.sea()+20 && ca.y()-cb.y()<=1;
                for(int side:new int[]{-1,1}) {
                    boolean cut=side*bend>.85;
                    double patch=RiverNoise.sample(m.x(),m.z(),31,231+side);
                    if(cut ? patch<-.34 : !plain || patch<.32)continue;
                    int length=6+(int)Math.round(4*RiverNoise.sample(m.x(),m.z(),19,774+side));
                    for(int j=-length;j<=length;j++) {
                        var p=line.get(i+j);
                        var cell=t.cell(p);
                        if(cell==null || cell.kind()==RiverScale.Kind.STREAM)continue;
                        double weight=1.0-Math.abs((double)j/(length+1));
                        transect(t,p,cell.y(),-dz*side,dx*side,cut,weight);
                        // A diagonal step along the lane and a diagonal step
                        // across it cover only one parity of the block grid.
                        if(t.lowland && j<length) {
                            var next=line.get(i+j+1);
                            if(p.x()!=next.x() && p.z()!=next.z()) {
                                var elbow=new Pos(p.x(),next.z());
                                var join=t.cell(elbow);
                                if(join!=null && join.y()==cell.y())
                                    transect(t,elbow,cell.y(),-dz*side,dx*side,cut,weight);
                            }
                        }
                    }
                }
            }
        }
        if(t.lowland) {
            var single=new ArrayList<Pos>();
            for(var p:columns.keySet()) {
                boolean joined=false;
                for(int k=0;k<4;k++)if(columns.containsKey(AtlasTerrain.side(p,k)))joined=true;
                if(!joined)single.add(p);
            }
            for(var p:single) {columns.remove(p);kinds.remove(p);}
        }
    }

    private void transect(AtlasTerrain t,Pos p,int y,double nx,double nz,boolean cut,double weight) {
        int bank=0;
        Pos prev=p;
        for(int i=1;i<=19;i++) {
            var q=new Pos(p.x()+(int)Math.round(i*nx),p.z()+(int)Math.round(i*nz));
            if(q.equals(prev))continue;
            prev=q;
            var water=t.cell(q);
            if(water!=null) {
                if(bank!=0 || water.kind()==RiverScale.Kind.STREAM || water.y()!=y)return;
                continue;
            }
            if(bank==0)bank=i;
            int d=i-bank;
            if(d>(cut?3:6+6*weight))return;
            if(!t.plan.surface().contains(q.x(),q.z()) || t.floodplain.columns.containsKey(q) ||
                    t.braid.bars.containsKey(q) || t.rocks.containsKey(q) ||
                    t.fans.material(q)!=null || t.fans.level(q)!=null)return;
            var ground=t.column(q.x(),q.z());
            int h=ground.bed();
            if(h!=ground.top() || h<y || h>y+(cut?12:3))return;
            // Do not disturb the seal of other reaches or lake margins.
            int support=y;
            for(int k=0;k<4;k++) {
                var near=AtlasTerrain.side(q,k);
                if(t.floodplain.columns.containsKey(near) || t.braid.bars.containsKey(near))return;
                var adjacent=t.cell(near);
                if(adjacent==null)continue;
                if(adjacent.kind()==RiverScale.Kind.STREAM || d>=5)return;
                support=Math.max(support,adjacent.y());
            }
            double grit=RiverNoise.sample(q.x(),q.z(),4,791);
            if(cut) {
                // Remove part of a high outside bank and retain rubble at its toe.
                if(d==0) {
                    if(h<y+2)return;
                    int slip=Math.min(h-y-1,(int)Math.round(weight*(2+grit)));
                    paint(q,Math.max(support,h-slip),slip>0?Kind.TALUS:Kind.CLIFF);
                } else if(h>=y+2 && d<=1+weight+grit)paint(q,h,Kind.CLIFF);
            } else if(d<=2+weight+grit) {
                int rise=(int)Math.round(weight*(1.6+.5*grit)-.35*Math.abs(d-1));
                if(h>y+2)return;
                paint(q,Math.max(h,y+Math.max(1,rise)),Kind.LEVEE);
            } else if(d>=5 && h<=y+2 && weight>.22 &&
                    RiverNoise.sample(q.x(),q.z(),10,382)+.34*grit>-.25) {
                paint(q,Math.max(y,h-1),Kind.MARSH);
            }
        }
    }
    private void paint(Pos p,int h,Kind kind) {
        if(kinds.putIfAbsent(p,kind)==null)columns.put(p,new AtlasTerrain.Column(h,h,false));
    }
}
