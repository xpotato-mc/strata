package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;

/** Rerun drainage after each independent, measured shortcut. An obsolete
 * high sill may disappear only on the replaced segment, never a source. */
final class OutletRepair {
    static final int LIMIT=4200;
    record Choice(DrainageMesh mesh,Result plan,List<OutletSurvey.Route> accepted) {}

    static Choice select(DrainageMesh mesh,int sea,Result base,List<OutletSurvey.Route> proposals) {
        var picked=new ArrayList<OutletSurvey.Route>();
        var before=ChannelProfile.solve(mesh,base,sea);
        for(var link:proposals) {
            if(link.ocean() || mesh.route(link.from(),link.to())!=null) continue;
            var copy=new DrainageMesh(mesh,Map.of());
            copy.connect(List.of(link),true,false);
            var next=integrated(copy,sea);
            var after=ChannelProfile.solve(copy,next,sea);
            var c=next.cells().get(link.from());
            if(!c.river() || !after.get(link.from()).allowed() || c.next()!=link.to() || c.end()!=End.SEA) continue;
            int gains=0,heldDelta=0;
            // A blocked tributary can previously have supplied a fictitious
            // reach on top of a divide. Only that dry last step is replaceable.
            int sill=link.from();
            for(int k=0;k<4 && sill>=0 && base.cells().get(sill).next()!=link.to();k++)
                sill=base.cells().get(sill).next();
            if(sill<0 || sill==link.from() || base.cells().get(sill).next()!=link.to()
                    || mesh.at(sill).sample().wet() || mesh.at(sill).sample().ground()<=sea+4) sill=-1;
            boolean supplied=false;
            if(sill>=0) for(int j:mesh.neighbours(sill)) {
                var incoming=base.cells().get(j);
                if(incoming.next()!=sill || (!incoming.river() && incoming.lake()<0)) continue;
                supplied=true;
                if(before.get(j).allowed()) {sill=-1;break;}
            }
            if(!supplied) sill=-1;
            boolean valid=true;
            for(int i=0;i<mesh.size();i++) {
                var a=base.cells().get(i);
                var b=next.cells().get(i);
                boolean oldOk=a.river() && before.get(i).allowed();
                boolean newOk=b.river() && after.get(i).allowed();
                if((oldOk && i!=sill && (!newOk || a.end()!=b.end() || a.basin()!=b.basin()))
                    || (a.end()!=End.UNKNOWN && b.end()==End.UNKNOWN)
                    || (a.lake()>=0 && before.get(i).allowed() && (b.lake()<0 || !after.get(i).allowed()))
                    || (a.ocean()!=b.ocean())) { valid=false; break; }
                if(mesh.area(i)!=1) continue;
                if(a.river() && !oldOk && newOk) gains++;
                if(b.river() && !newOk) heldDelta++;
                if(a.river() && !oldOk) heldDelta--;
            }
            if(!valid || gains==0 || heldDelta>=0) continue;
            if(picked.stream().anyMatch(r->next.cells().get(r.from()).next()!=r.to())) continue;
            picked.add(link);
            mesh=copy; base=next; before=after;
        }
        return new Choice(mesh,base,List.copyOf(picked));
    }
}
