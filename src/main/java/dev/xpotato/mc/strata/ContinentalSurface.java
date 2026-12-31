package dev.xpotato.mc.strata;

import net.minecraft.world.level.biome.Climate;
import static dev.xpotato.mc.strata.Landform.*;

/** Pre-channel terrain for the continents preset. No legacy valleys,
 * river stages, bank painting or long-river overlays are consulted. */
final class ContinentalSurface {
    static Shape at(Climate.Sampler climate,int x,int z,int floor,int sea) {
        return trace(climate,x,z,floor,sea).surface();
    }
    record Trace(int relief,int ridge,int coast,Shape surface) {}
    static Trace trace(Climate.Sampler climate,int x,int z,int floor,int sea) {
        var p=single(climate,x,z);
        int ground=Watershed.relief(p,x,z,floor,sea,climate);
        // Landform.shape also contains legacy river routing. Only enter
        // its ocean and mountain domains, which are disjoint from channels.
        var s=p.coast()<-.22 || Math.abs(p.valley())>.32
                ?shape(p,ground,sea,true,true,true):new Shape(Kind.BASE,ground,ground);
        if(s.kind()==Kind.RIDGE) {
            int top=ground+(int)Math.round((s.floor()-ground)*.22);
            s=new Shape(Kind.RIDGE,top,top);
        } else if(s.kind()==Kind.BASE && ground!=floor) s=new Shape(Kind.RIDGE,ground,ground);
        var coast=Coasts.profile(p,s,sea,x,z,true);
        if(coast.kind()!=Kind.RIDGE) coast=transition(p,coast,ground,sea);
        var result=Abyss.shape(p,Region.inlet(p,coast,sea),sea,x,z);
        var fjord=Fjord.at(climate,x,z);
        if(fjord!=null) result=fjord.apply(x,z,p,result,sea);
        result=Coasts.finish(p,s,coast,result,sea,x,z);
        result=Cove.merge(climate,p,coast,result,sea,x,z);
        return new Trace(ground,s.floor(),coast.floor(),reef(p,result,ground,sea));
    }
}
