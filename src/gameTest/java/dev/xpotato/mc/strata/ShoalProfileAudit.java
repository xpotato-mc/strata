package dev.xpotato.mc.strata;

import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Compare centreline and bank behaviour independently of visual materials. */
final class ShoalProfileAudit {
    static void run(String seed,RegionalAtlas.Window w) {
        var t=w.terrain();
        long total=0,steps=0,shelves=0,cliffs=0,samples=0,flat=0;
        for(var line:t.axis.values()) {
            int last=-1,run=0;
            for(var p:line) {
                var c=t.cell(p);
                if(!w.box().contains(p) || c==null || c.kind()==RiverScale.Kind.STREAM) {
                    last=-1;run=0;continue;
                }
                var col=t.column(p.x(),p.z());
                int depth=col.top()-col.bed();
                if(last>=0) {
                    total++;
                    if(Math.abs(depth-last)>=2)steps++;
                }
                run=depth==last?run+1:1;
                if(run>=16)flat++;
                samples++;last=depth;
            }
        }
        var arms=new java.util.HashSet<Pos>();
        for(var split:t.braid.splits)arms.addAll(split.branch());
        long lowered=0,baseline=0;
        for(var p:t.positions()) {
            if(w.box().contains(p) && t.lowered(p)) {
                var centre=t.cell(p);var col=t.column(p.x(),p.z());
                int raw=t.rawDepth(p,centre);
                if(centre.form()!=RiverScale.Form.WIDE || t.protectedBed(p) || arms.contains(p)
                    || col.top()!=centre.y() || col.bed()!=centre.y()-raw-1)
                    throw new AssertionError("shelf changed a protected column "+p);
                boolean needed=false;
                for(int k=0;k<4;k++) {
                    var q=AtlasTerrain.side(p,k);var b=t.cell(q);
                    if(b==null || b.y()!=centre.y() || b.kind()==RiverScale.Kind.STREAM ||
                            b.form()==RiverScale.Form.OUTER || arms.contains(q) || t.protectedBed(q))
                        throw new AssertionError("sensitive shelf edge "+p);
                    if(b.form()!=RiverScale.Form.WIDE && t.rawDepth(q,b)-raw>=3)needed=true;
                }
                if(!needed)throw new AssertionError("unnecessary cut "+p);
                lowered++;
            }
            var c=t.cell(p);
            if(!w.box().contains(p) || c.kind()==RiverScale.Kind.STREAM || c.form()==RiverScale.Form.WIDE)continue;
            for(int i=0;i<4;i++) {
                Pos q=AtlasTerrain.side(p,i);
                var other=t.cell(q);
                if(other==null || other.form()!=RiverScale.Form.WIDE || other.y()!=c.y())continue;
                shelves++;
                if(t.column(q.x(),q.z()).bed()+(t.lowered(q)?1:0)-t.column(p.x(),p.z()).bed()>=3)baseline++;
                if(t.column(q.x(),q.z()).bed()-t.column(p.x(),p.z()).bed()>=3)cliffs++;
            }
        }
        if(cliffs>baseline)
            throw new AssertionError("shelf steps "+seed);
        System.out.printf("SLOPE,%s,%d,%d,%d%n",seed,lowered,baseline,cliffs);
        System.out.printf("PROFILE,%s,%d,%d,%d,%d,%d,%d%n",seed,total,steps,samples,flat,shelves,cliffs);
        for(var split:t.braid.splits) {
            var p=split.island();
            if(!w.box().contains(p))continue;
            var a=split.inlet();var b=split.outlet();
            int x=Math.floorDiv(a.x()+b.x()+64,128)*64,z=Math.floorDiv(a.z()+b.z()+64,128)*64;
            int offset=Math.abs(a.x()-b.x())>=Math.abs(a.z()-b.z())?
                    a.x()+b.x()-2*x:a.z()+b.z()-2*z;
            System.out.printf("BARPOS,%s,%d,%d,%d,%d,%d,%d%n",seed,x,z,p.x(),p.z(),t.braid.dimensions.get(p).width(),offset);
        }
    }
}
