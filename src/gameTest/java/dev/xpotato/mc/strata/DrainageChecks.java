package dev.xpotato.mc.strata;

import java.util.*;
import static dev.xpotato.mc.strata.DrainagePlan.*;

final class DrainageChecks {
    private static void check(boolean ok,String message) {
        if(!ok) throw new AssertionError(message);
    }

    static void verify(Result result,int width,int sea) {
        var cells=result.cells();
        var stations=ReachProfile.measure(result,64);
        for(int i=0;i<cells.size();i++) if(cells.get(i).river()) {
            int j=cells.get(i).next();
            check(stations.get(j).upstream()>=stations.get(i).upstream()+64,"lost upstream length");
            check(stations.get(i).remaining()==stations.get(j).remaining()+64,"downstream length");
        }
        var lakes=new HashSet<Integer>();
        for(var l:result.lakes()) {
            check(lakes.add(l.id()),"duplicate lake");
            check(l.stage()<=l.sill() && (l.outlet()<0)==(l.stage()<l.sill()),"spill height");
            for(int j:l.cells()) {
                Cell c=cells.get(j);
                check(c.lake()==l.id() && c.stage()==l.stage() && c.ground()<c.stage(),"lake surface");
            }
            for(int j:l.inlets()) check(cells.get(j).river() &&
                    cells.get(cells.get(j).next()).lake()==l.id(),"lake inlet");
            if(l.outlet()>=0) check(cells.get(l.outlet()).lake()!=l.id(),"lake outlet");
        }
        // Validate each edge once, including unresolved catchments.
        int[] status=new int[cells.size()];
        for(int i=0;i<cells.size();i++) {
            var c=cells.get(i);
            if(c.ocean()) check(c.stage()==sea && c.next()<0,"sea");
            if(c.end()!=End.UNKNOWN && c.lake()>=0) check(lakes.contains(c.lake()),"lake id");
            if(c.next()>=0) {
                var d=cells.get(c.next());
                check(d.stage()<=c.stage() && d.end()==c.end(),"uphill or inconsistent");
                if(!d.ocean()) check(c.basin()==d.basin(),"basin split");
                if(c.river()) check(d.river() || d.ocean() || d.lake()>=0,"broken stream");
                if(c.end()!=End.UNKNOWN && (c.lake()<0 || c.lake()==i)) check(Math.abs(i%width-c.next()%width)
                        +Math.abs(i/width-c.next()/width)==1,"nonlocal edge");
            } else check(c.end()==End.UNKNOWN || c.ocean() || c.end()==End.CLOSED && lakes.contains(i),"sink");
            int j=i;
            while(j>=0 && status[j]==0) { status[j]=1; j=cells.get(j).next(); }
            check(j<0 || status[j]==2,"cycle");
            for(j=i;j>=0 && status[j]==1;j=cells.get(j).next()) status[j]=2;
        }
    }

    static void fixtures() {
        var low=new ReachProfile.Station(1200,600,true);
        var high=new ReachProfile.Station(800,2000,true);
        var bend=new ReachProfile.Bend(12,60,24,100,64,1,4,true,false);
        check(bend.canCut(List.of(low,low)),"valid cutoff");
        check(!bend.canCut(List.of(low,high,low)),"upstream cutoff");
        check(!bend.canCut(List.of(new ReachProfile.Station(200,50,true))),"headwater cutoff");
        check(!new ReachProfile.Bend(12,60,24,100,64,1,4,true,true).canCut(List.of(low)),"reserved reach");
        // Two contiguous holes and a single sill opening east into the sea.
        var samples=new Sample[63];
        Arrays.fill(samples,new Sample(30,0,false,false));
        int u=3*9+3;
        samples[u]=samples[u+1]=new Sample(2,1,false,false);
        samples[u+2]=new Sample(10,0,false,false);
        samples[u+3]=new Sample(9,0,false,false);
        samples[u+4]=new Sample(7,0,false,false);
        samples[u+5]=new Sample(4,0,true,true);
        for(Type type:Type.values()) {
            boolean inflow=type==Type.THROUGH || type==Type.TERMINAL;
            boolean closed=type==Type.TERMINAL || type==Type.ISOLATED;
            samples[u-1]=new Sample(12,inflow?8:0,false,false);
            samples[u-9]=new Sample(13,inflow?8:0,false,false);
            samples[u]=new Sample(2,closed?(inflow?1:12):30,false,false);
            var r=solve(9,7,5,samples,5,10);
            verify(r,9,5);
            check(r.equals(solve(9,7,5,samples,5,10)),"determinism");
            check(r.lakes().size()==1 && r.lakes().getFirst().type()==type,"lake "+type);
            check(r.lakes().getFirst().inlets().size()==(inflow?2:0),"tributary count");
            check(r.cells().get(u).end()==(closed?End.CLOSED:End.SEA),"outlet");
        }
        Arrays.fill(samples,new Sample(15,10,false,false));
        var flat=solve(9,7,5,samples,1,10);
        verify(flat,9,5);
        check(flat.cells().stream().allMatch(c->c.end()==End.UNKNOWN && !c.river()),"fake sea");
        samples[u]=new Sample(3,0,true,true);
        check(solve(9,7,5,samples,1,10).cells().stream().noneMatch(Cell::ocean),"inland marine sample");
    }

    public static void main(String[] args) {
        fixtures();
        var rng=new Random(20270101);
        for(int trial=0;trial<500;trial++) {
            var a=new Sample[17*19];
            for(int i=0;i<a.length;i++) {
                int y=rng.nextInt(2,18);
                a[i]=new Sample(y,rng.nextInt(0,20),y<5,y<4);
            }
            verify(solve(17,19,5,a,10,17),17,5);
        }
        System.out.println("Drainage fixtures and 500 randomized grids passed");
    }
}
