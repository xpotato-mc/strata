package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import static dev.xpotato.mc.strata.Landform.*;

// Search separately from the prevalence survey. Only confirmed sites reach the terrain generator.
final class CascadeSites {
    static void check(GameTestHelper h,Continents g,RandomState state) {
        boolean rapid=false,fall=false,lake=false;
        var rng=new java.util.Random(16023);
        for(int n=0;n<200000 && !(rapid && fall && lake);n++) {
            int x=4*rng.nextInt(-32768,32768),z=4*rng.nextInt(-32768,32768);
            var pt=network(Point.sample(state.sampler(),x,z));
            if(pt.coast()<.08 || Math.abs(pt.valley())>.11) continue;
            var start=shape(pt,75,62,true,true);
            if(!start.channel()) continue;
            if(start.kind()==Kind.LAKE) {
                if(!lake && start.water()-start.floor()>=11) {
                    TerrainProbe.run(h,g,state,x,z,Kind.LAKE);
                    log("lake",x,z,start.water(),start.floor());
                    lake=true;
                }
                continue;
            }
            if(pt.erosion()>-.16 || rapid && fall) continue;
            for(int axis=0;axis<2;axis++) {
                int dx=axis==0?1:0,dz=1-dx;
                var prev=start;
                for(int i=1;i<=4;i++) {
                    int a=x+i*dx,b=z+i*dz;
                    var point=network(single(state.sampler(),a,b));
                    var next=shape(point,75,62,true,true);
                    if(!next.channel()) break;
                    int delta=prev.water()-next.water();
                    int step=Math.abs(delta);
                    prev=next;
                    if(step<2 || (step==2?rapid:fall)) continue;
                    int u=delta>0?a-dx:a,v=delta>0?b-dz:b;
                    int r=delta>0?a:a-dx,t=delta>0?b:b-dz;
                    var top=g.profile(state,u,v,75,network(single(state.sampler(),u,v)));
                    var base=g.profile(state,r,t,75,network(single(state.sampler(),r,t)));
                    if(step>=3 && base.form()!=Erosion.Form.POOL) continue;
                    var chunk=TerrainProbe.run(h,g,state,u,v,top.kind());
                    var lower=TerrainProbe.run(h,g,state,r,t,base.kind());
                    var pos=new BlockPos(u,top.floor(),v);
                    var bed=chunk.getBlockState(pos);
                    h.assertTrue(bed.is(Strata.BED.get()) && bed.getValue(Riverbed.FLOW)==(step>=3?4:3),"cascade bed "+bed);
                    if(step>=3) {
                        var bottom=lower.getBlockState(new BlockPos(r,base.floor(),t));
                        h.assertTrue(bottom.is(Strata.BED.get()) && bottom.getValue(Riverbed.FLOW)==4,"lower bed");
                        fall=true;
                    } else rapid=true;
                    log(step>=3?"fall":"rapid",u,v,top.water(),base.water());
                }
            }
        }
        h.assertTrue(rapid && fall && lake,"natural sites "+rapid+" "+fall+" "+lake);
    }
    private static void log(String type,int x,int z,int surface,int lower) {
        com.mojang.logging.LogUtils.getLogger().info("CASCADE_SITE seed=42 {} x={} z={} surface={} lower={}",type,x,z,surface,lower);
    }
}
