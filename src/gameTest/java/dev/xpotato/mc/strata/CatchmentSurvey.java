package dev.xpotato.mc.strata;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import java.nio.file.*;

final class CatchmentSurvey {
    static void check(GameTestHelper h,RandomState state,long seed) {
        Catchment c=new Catchment(129,0,0);
        for(int row=0;row<c.n;row++) c.sample(state.sampler(),row);
        c.solve();
        int sinks=0,land=0,joins=0;
        for(int i=0;i<c.area.length;i++) {
            if(c.sea[i]) continue;
            land++;
            if(c.arms[i]>=2) joins++;
            int j=c.next[i];
            if(j<0 || c.sea[j]) sinks+=c.area[i];
            else h.assertTrue(c.area[j]>c.area[i] && c.spill[j]<=c.spill[i],"invalid drainage "+i);
        }
        System.out.println("FLOW_SAMPLE "+seed+" "+c.summary()+" joins="+joins);
        h.assertTrue(sinks==land && joins>0 && c.mouth>=0,"catchment accounting");
        if(c.mouth>=0) {
            int[] route=c.next.clone();
            c.solve();
            h.assertTrue(java.util.Arrays.equals(route,c.next),"repeat routing");
            try {
                Files.createDirectories(Path.of("survey"));
                try(var out=Files.newBufferedWriter(Path.of("survey","flow-"+seed+".csv"))) {
                    out.write("x,z,estimated_y,spill_y,area_m2,order,tributaries,ridge,edge,sea\n");
                    for(int i=c.origin[c.mouth];i>=0;i=c.next[i])
                        out.write(c.x(i)+","+c.z(i)+","+c.ground[i]+","+c.spill[i]+","+4096*c.area[i]+","+c.order[i]+","+c.arms[i]+","+c.ridge[i]+","+c.edge[i]+","+c.sea[i]+"\n");
                }
            } catch(java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        }
        System.out.println("CATCHMENT_OK seed="+seed+" cells="+land);
    }
    static void bark(GameTestHelper h) {
        for(var bark:TreeDetail.Bark.values()) for(boolean peeled:new boolean[]{false,true}) {
            var id=net.minecraft.resources.ResourceLocation.parse((bark.ordinal()<8?"minecraft:":"strata:")+
                    (peeled?"stripped_":"")+bark.getSerializedName()+"_log");
            var block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(id);
            h.assertTrue(block!=net.minecraft.world.level.block.Blocks.AIR,"missing "+id);
            for(var detail:java.util.List.of(Strata.TWIG,Strata.DEAD,Strata.HOLLOW)) {
                var s=detail.get().defaultBlockState();
                if(s.hasProperty(Hollow.BROOD)) s=s.setValue(Hollow.BROOD,14);
                var m=TreeDetail.match(s,block);
                h.assertTrue(m.getValue(TreeDetail.BARK)==bark && m.getValue(TreeDetail.PEELED)==peeled
                    && (!m.hasProperty(Hollow.BROOD) || m.getValue(Hollow.BROOD)==14),"bark "+id);
            }
        }
        System.out.println("BARK_OK types="+TreeDetail.Bark.values().length);
    }
}
