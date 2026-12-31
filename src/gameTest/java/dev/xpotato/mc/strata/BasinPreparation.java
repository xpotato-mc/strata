package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;

/** Counterfactual terrain before the world's first water placement.
 * A surveyed water surface is immutable by default. New inland basins
 * have to pass shoreline, budget and outlet checks as a whole. */
final class BasinPreparation {
    enum Mode { KEEP, REDIRECT, CUT, FILL, SPILL, COMBINED }
    record Trial(DrainageMesh terrain,Result plan,int cuts,int fills,int basins,int wet,int dry,int maxRise) {}

    static Trial evaluate(DrainageMesh original,int sea,Result base,Mode mode,int riseLimit) {
        if(mode==Mode.KEEP) return new Trial(original,base,0,0,0,0,0,0);
        if(mode==Mode.REDIRECT) return new Trial(original,integrated(original,sea,true),0,0,0,0,0,0);
        var old=ChannelProfile.solve(original,base,sea);
        var edits=new HashMap<Integer,Sample>();
        int cuts=0,fills=0,basins=0,wet=0,dry=0,maxRise=0;
        if(mode==Mode.CUT || mode==Mode.COMBINED) {
            // Only shorten an already low, dry rim draining directly to
            // a lower, connected receiver. Never follow a ridge inland.
            for(var lake:base.lakes()) {
                int p=lake.outlet();
                if(p<0 || lake.stage()<=sea || lake.stage()>sea+4 ||
                        lake.cells().stream().noneMatch(i->original.at(i).sample().wet())) continue;
                for(int steps=0;steps<2 && p>=0;steps++) {
                    var v=original.at(p);
                    var c=base.cells().get(p);
                    var s=v.sample();
                    if(original.area(p)!=1 || s.wet() || s.marine() || c.lake()>=0 || !c.river()
                            || s.ground()<sea || s.ground()>sea+4 || old.get(p).allowed()) break;
                    edits.put(p,new Sample(sea,s.runoff(),false,false));
                    p=c.next();
                }
            }
            cuts=edits.size();
        }
        if(mode==Mode.FILL) {
            // Remove shallow, landlocked depressions before routing.
            for(var lake:base.lakes()) {
                if(lake.stage()<=sea || lake.stage()>sea+riseLimit || lake.cells().size()>64 ||
                        lake.cells().stream().noneMatch(i->original.at(i).sample().wet())) continue;
                if(lake.cells().stream().anyMatch(i->original.area(i)!=1 || original.at(i).sample().marine()
                        || lake.stage()-original.at(i).sample().ground()>8)) continue;
                for(int i:lake.cells()) edits.put(i,new Sample(lake.stage(),original.at(i).sample().runoff(),false,false));
            }
            fills=edits.size();
        }
        if(mode==Mode.SPILL || mode==Mode.COMBINED) {
            for(var lake:base.lakes()) {
                int rise=lake.stage()-sea;
                if(rise<=0 || rise>riseLimit || lake.outlet()<0 || lake.cells().size()>64 ||
                        base.cells().get(lake.id()).end()!=End.SEA) continue;
                int water=0;
                boolean valid=true;
                for(int i:lake.cells()) {
                    var p=original.at(i).sample();
                    if(original.area(i)!=1 || p.marine() || p.ground()>=lake.stage() || original.edge(i)) valid=false;
                    if(p.wet()) water++;
                    for(int j:original.neighbours(i)) {
                        if(base.cells().get(j).lake()==lake.id()) continue;
                        var q=original.at(j).sample();
                        if(original.area(j)!=1 || q.wet() || q.ground()<lake.stage() || edits.containsKey(j)) valid=false;
                    }
                }
                if(!valid || water==0 || water*4<lake.cells().size()) continue;
                basins++;wet+=water;dry+=lake.cells().size()-water;
                maxRise=Math.max(maxRise,rise);
                for(int i:lake.cells()) {
                    var s=original.at(i).sample();
                    if(s.wet()) edits.put(i,new Sample(s.ground(),s.runoff(),false,false));
                }
            }
        }
        var mesh=original.withSamples(edits);
        var result=mode==Mode.SPILL?base:integrated(mesh,sea);
        return new Trial(mesh,result,cuts,fills,basins,wet,dry,maxRise);
    }
}
