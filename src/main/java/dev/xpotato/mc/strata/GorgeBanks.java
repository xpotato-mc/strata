package dev.xpotato.mc.strata;

import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Sparse, world-coordinate overlay planned on completed canyon cross sections.
 * No random stream or access to live chunks. */
final class GorgeBanks {
    final Map<Pos,NavigableMap<Integer,BlockState>> cover=new HashMap<>();
    record Face(Geology stone,int depth,int shift) {
        BlockState layer(int y,int k) {
            return (Math.floorMod(y+shift,11)<2?Blocks.ANDESITE:stone.layer(k)).defaultBlockState();
        }
    }
    final Map<Pos,Face> faces=new HashMap<>();
    private final AtlasTerrain t;
    private final long seed;
    int trees,logs,stones,moss;
    GorgeBanks(AtlasTerrain terrain,long seed) {
        t=terrain;this.seed=seed;
        for(var r:t.gorges)plan(r);
        for(var s:t.springs) {
            var p=s.source();
            // The back and both shoulders of the source are solid rock.
            if(s.drop()==0)put(p,s.stage()+1,Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        }
    }
    private int roll(Pos p,int salt,int bound) {
        long h=seed+341873128712L*p.x()+132897987541L*p.z()+salt*747796405L;
        h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;
        h=(h^(h>>>27))*0x94d049bb133111ebL;
        return Math.floorMod(h^(h>>>31),bound);
    }
    private void put(Pos p,int y,BlockState b) {
        cover.computeIfAbsent(p,k->new TreeMap<>()).put(y,b);
    }
    private AtlasTerrain.Column ground(Pos p){return t.column(p.x(),p.z());}
    private boolean free(Pos p) {
        var c=ground(p);
        return !faces.containsKey(p) && !c.river() && c.top()==c.bed() && !t.rocks.containsKey(p) && !cover.containsKey(p);
    }
    private void plan(Highlands.Ridge r) {
        var stone=switch(r.valley()) {
            case SLOT -> Geology.VOLCANIC;
            case SPUR -> Geology.CONTACT;
            case TROUGH -> Geology.KARST;
        };
        for(int u=r.lip()-6;u<=r.footLip()+110;u++) {
            var axis=r.at(u,0);
            int line=ground(axis).top();
            for(int v=-40;v<=40;v++) {
                var p=r.at(u,v);
                var c=ground(p);int y=c.bed();
                boolean rock=t.rocks.containsKey(p);
                if(!rock && (c.river() || y!=c.top()))continue;
                int rise=r.raising(p.x(),p.z(),true);
                if(rock || rise>4 && y>line+3) {
                    int layer=(int)Math.round(2*Math.sin(u*.08+v*.13+r.phase()));
                    int depth=rock?5:Math.min(40,rise);
                    faces.put(p,new Face(stone,depth,layer));
                    if(rock && roll(p,1,100)<55) {
                        put(p,y,Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                        if(roll(p,8,3)==0)put(p,y+1,Blocks.MOSS_CARPET.defaultBlockState());
                        moss++;
                    }
                }
            }
        }
        for(int u=r.footLip()+4;u<r.footLip()+104;u++)for(int sign:new int[]{1,-1}) {
            int edge=0;
            for(int j=1;j<=7;j++)if(t.cell(r.at(u,j*sign))!=null)edge=j;
            var bank=r.at(u,edge*sign);
            if(t.cell(bank)==null)continue;
            int level=ground(bank).top();
            for(int v=edge+1;v<=edge+13;v++) {
                var p=r.at(u,v*sign);
                if(!free(p))continue;
                int y=ground(p).bed();
                if(y<level || y>level+5)continue;
                if(v-edge<=3 && y<=level+3 && roll(p,4,100)<23) {
                    put(p,y,Blocks.GRAVEL.defaultBlockState());
                    put(p,y+1,Strata.PEBBLES.get().defaultBlockState());stones++;
                } else if(roll(p,2,100)<5) {
                    if(roll(p,7,5)==0)log(r,u,v*sign,y);
                    else tree(p,y);
                }
            }
        }
    }
    private void log(Highlands.Ridge r,int u,int v,int y) {
        int length=3+roll(r.at(u,v),43,4);
        for(int k=0;k<length;k++) {
            var p=r.at(u+k,v);
            if(!free(p) || ground(p).bed()!=y)return;
        }
        var log=Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,
                r.dx()==0?Direction.Axis.Z:Direction.Axis.X);
        for(int k=0;k<length;k++)put(r.at(u+k,v),y+1,log);
        logs++;
    }
    private void tree(Pos p,int y) {
        int height=5+roll(p,3,5);
        var type=roll(p,9,4)==0?RegionalTrees.Tree.EUROPEAN_BEECH:RegionalTrees.Tree.ALDER;
        var wood=RegionalTrees.WOODS.get(type);
        var trunk=wood.log().get().defaultBlockState();
        var leaf=wood.leaves().get().defaultBlockState();
        for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++) {
            if(i*i+j*j>5)continue;
            var q=new Pos(p.x()+i,p.z()+j);
            if(ground(q).bed()>=y+height-2 || t.cell(q)!=null ||
                    cover.containsKey(q) && cover.get(q).lastKey()>y+height-3)return;
        }
        put(p,y,Blocks.DIRT.defaultBlockState());
        for(int k=1;k<=height;k++)put(p,y+k,trunk);
        for(int k=-2;k<=1;k++)for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++) {
            int d=Math.abs(i)+Math.abs(j);
            if(d==0 && k<=0 || i*i+j*j>(k==1?1:k==0?4:5))continue;
            var q=new Pos(p.x()+i,p.z()+j);
            put(q,y+height+k,leaf.setValue(LeavesBlock.DISTANCE,d+Math.max(0,k)));
        }
        trees++;
    }
}
