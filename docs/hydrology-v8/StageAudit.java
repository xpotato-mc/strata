package dev.xpotato.mc.strata;

import java.nio.file.*;
import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;

class StageAudit {
    static boolean passes(Cell c, ChannelProfile.Surface surface) {
        return c.river() && c.end()==End.SEA && surface.allowed();
    }
    static void replay(Path file) throws Exception {
        var seed=file.getFileName().toString().replace(".grid","");
        var grid=DrainageAtlas.read(file);
        var m=grid.mesh();
        int sea=grid.sea();
        m.connect(DrainageAtlas.detail(file.resolveSibling(seed+".detail"),grid),true,true);
        var initial=integrated(m,sea);
        var incoming=new BitSet();
        for(var c:initial.cells()) if((c.river()||c.lake()>=0)&&c.next()>=0) incoming.set(c.next());
        var choice=BasinChecks.replay(file);
        var mesh=choice.mesh();
        var plan=choice.plan();
        var original=ChannelProfile.solve(mesh,plan,sea);
        var relaxed=FreeLake.solve(mesh,plan,sea);
        var edits=new TreeMap<Integer,Sample>();
        for(int i=0;i<mesh.size();i++) {
            var u=mesh.at(i).sample();
            if(u.wet()&&!plan.cells().get(i).ocean())
                edits.put(i,new Sample(u.ground(),u.runoff(),false,u.marine()));
        }
        var dry=mesh.withSamples(edits);
        var fixed=ChannelProfile.solve(dry,plan,sea);
        var rerouted=integrated(dry,sea);
        var revised=ChannelProfile.solve(dry,rerouted,sea);
        for(int i=0;i<grid.width()*grid.width();i++) {
            if(incoming.get(i)||!initial.cells().get(i).river()) continue;
            var c=plan.cells().get(i);
            boolean ok=passes(c,original.get(i));
            int j=i;
            while(!original.get(j).allowed() && plan.cells().get(j).next()>=0
                    && !original.get(plan.cells().get(j).next()).allowed()) j=plan.cells().get(j).next();
            var v=mesh.at(j);
            var b=plan.cells().get(j);
            System.out.printf("STAGE,%s,%d,%s,%s,%s,%s,%s,%s,%s,%s,%s%n",seed,i,c.end(),ok,
                    ok?"PASS":b.lake()>=0?"LAKE":"OTHER",ok?"":v.x(),ok?"":v.z(),ok?"":b.stage(),
                    c.river()&&c.end()==End.SEA&&relaxed.get(i).allowed(),passes(c,fixed.get(i)),
                    passes(rerouted.cells().get(i),revised.get(i)));
        }
    }
    public static void main(String[] args) throws Exception {
        System.out.println("STAGE,seed,index,end,baseline,last_rejected,x,z,stage,no_lake_veto,dry_fixed,dry_reroute");
        for(String f:args) replay(Path.of(f));
    }
}
