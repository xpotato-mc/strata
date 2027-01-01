package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** A short rock-fed tributary with exactly one contact with a graded stream. */
record SideSpring(Pos source,Pos foot,Pos join,int stage,int drop,List<Pos> path) {
    static SideSpring find(AtlasTerrain t,Highlands.Ridge r,boolean high) {
        int sign=(r.phase()&1)==0?1:-1;
        if(!high)sign=-sign;
        SideSpring best=null;
        int score=Integer.MIN_VALUE;
        for(int u=72;u<=r.footLip()+99;u++) {
            int edge=7;
            while(edge>=-6 && t.cell(r.at(u,edge*sign))==null)edge--;
            var join=r.at(u,edge*sign);
            var c=t.cell(join);
            if(c==null || c.kind()!=RiverScale.Kind.STREAM || c.form()!=RiverScale.Form.RAPID)continue;
            var path=new ArrayList<Pos>();
            int cost=0;
            for(int v=edge+1;v<=44;v++) {
                var p=r.at(u,v*sign);
                if(t.cell(p)!=null || t.rocks.containsKey(p))break;
                int ground=t.column(p.x(),p.z()).bed();
                if(ground<c.y())break;
                int side=Integer.MAX_VALUE;
                for(int d:new int[]{-1,1}) {
                    var q=r.at(u+d,v*sign);
                    if(t.cell(q)!=null || t.rocks.containsKey(q)){side=-999;break;}
                    side=Math.min(side,t.column(q.x(),q.z()).bed());
                }
                if(side<c.y())break;
                var back=r.at(u,(v+1)*sign);
                int support=Math.min(side,Math.min(ground,t.column(back.x(),back.z()).bed()));
                int drop=high?Math.min(26,support-c.y()):0;
                if(path.size()>=3 && v>=9 && t.cell(back)==null && !t.rocks.containsKey(back)
                        && (high?drop>=16 && ground-c.y()<=drop+4:ground>=c.y()+2 && support>=c.y()+2 && cost<=1)) {
                    int merit=3*drop-cost+Math.min(12,path.size())-Math.floorMod(u+r.phase(),7);
                    if(merit>score) {
                        var flow=new ArrayList<>(path);flow.add(p);Collections.reverse(flow);
                        best=new SideSpring(p,path.getLast(),join,c.y(),drop,List.copyOf(flow));
                        score=merit;
                    }
                }
                if(ground>c.y()+(high?12:3))break;
                cost+=Math.max(0,ground-c.y()-2);
                path.add(p);
            }
        }
        return best;
    }
}
