package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

final class HarbourTests {
    static void check(GameTestHelper h,Continents gen,RandomState state) {
        h.assertTrue(Harbour.fits((u,v)->v<0?1:-v/3),"natural port");
        h.assertTrue(!Harbour.fits((u,v)->v<0?8:-5) && !Harbour.fits((u,v)->v<0?1:-1)
                && !Harbour.fits((u,v)->v<0?1:u==5?-1:-5),"cliff, flat or narrow inlet");
        var w=h.getLevel();
        var reg=w.registryAccess();
        var ctx=StructurePieceSerializationContext.fromLevel(w);
        for(var d:Direction.Plane.HORIZONTAL) {
            var q=new Quay(new BlockPos(-8,64,8),d);
            var copy=new Quay(ctx,q.createTag(ctx));
            for(int u:new int[]{-12,12}) for(int v:new int[]{-20,14}) {
                var p=q.at(u,8,v);
                h.assertTrue(copy.getBoundingBox().isInside(p) && copy.at(u,8,v).equals(p),"rotated footprint");
            }
        }
        var structure=reg.registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.parse("strata:harbour"));
        var src=(TropicalShelf)gen.getBiomeSource();
        var waters=src.inland.orElseThrow();
        var sampler=state.sampler();
        var rng=new java.util.Random(781);
        int mask=0,ports=0,tried=0;
        for(int i=0;i<160000 && (mask!=7 || ports==0);i++) {
            int x=rng.nextInt(-8192,8192)*16+8,z=rng.nextInt(-8192,8192)*16+8;
            var pt=Landform.network(Landform.single(sampler,x,z));
            var s=Landform.shape(pt,62,62,true);
            if(s.channel()) {
                var biome=src.getNoiseBiome(x>>2,s.water()>>2,z>>2,sampler);
                if(biome.equals(waters.lake())) { h.assertTrue(s.kind()==Landform.Kind.LAKE,"lake"); mask|=1; }
                if(biome.equals(waters.stream())) { h.assertTrue(s.kind()==Landform.Kind.GORGE,"stream"); mask|=2; }
                if(biome.equals(waters.delta())) { h.assertTrue(pt.coast()<=-.10,"delta"); mask|=4; }
            }
            if(ports>0) continue;
            x=37064; z=15656; // Seed 42 regression site, independent of random spread placement.
            tried++;
            h.assertTrue(tried==1,"regression site rejected");
            var start=structure.generate(reg,gen,src,state,w.getStructureManager(),42L,
                    new ChunkPos(x>>4,z>>4),0,w,b->b.is(net.minecraft.tags.BiomeTags.IS_OVERWORLD));
            if(start.isValid()) {
                h.assertTrue(start.getPieces().size()==1 && start.getPieces().getFirst() instanceof Quay,"harbour start");
                ports++;
                com.mojang.logging.LogUtils.getLogger().info("STRATA_HARBOUR_SITE x={} z={}",x,z);
            }
        }
        h.assertTrue(mask==7 && ports>0,"waters="+mask+" ports="+ports+" tried="+tried);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_HARBOUR_OK waters={} candidates={}",mask,tried);
    }
}
