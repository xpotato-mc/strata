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
            var farm=new Quay(new BlockPos(-8,64,8),d,Quay.Plan.FARM,true);
            h.assertTrue(new Quay(ctx,farm.createTag(ctx)).improved,"persist upgraded yard");
            var big=new Quay(new BlockPos(-8,64,8),d,Quay.Plan.CAPITAL);
            var restored=new Quay(ctx,big.createTag(ctx));
            h.assertTrue(restored.plan==Quay.Plan.CAPITAL && restored.getBoundingBox().isInside(big.at(-32,8,-47))
                    && restored.getBoundingBox().isInside(big.at(32,-18,24)),"saved capital");
            var q=new Quay(new BlockPos(-8,64,8),d);
            var copy=new Quay(ctx,q.createTag(ctx));
            for(int u:new int[]{-12,12}) for(int v:new int[]{-20,14}) {
                var p=q.at(u,8,v);
                h.assertTrue(copy.getBoundingBox().isInside(p) && copy.at(u,8,v).equals(p),"rotated footprint");
            }
        }
        var plains=reg.registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.parse("minecraft:village_plains"));
        boolean house=false;
        for(int i=0;i<8 && !house;i++) {
            var generated=plains.generate(reg,gen,gen.getBiomeSource(),state,w.getStructureManager(),42L,
                    new ChunkPos(i*41,i*37),0,w,b->true);
            if(!generated.isValid()) continue;
            for(var part:generated.getPieces()) {
                if(part instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pool
                        && VillageWood.house(VillageWood.template(ctx,pool))) {
                    house=true;
                    break;
                }
            }
        }
        h.assertTrue(house && !VillageWood.house(ResourceLocation.parse("other:village/plains/houses/home"))
                && !VillageWood.house(ResourceLocation.parse("minecraft:village/plains/streets/road")),"vanilla houses");
        com.mojang.logging.LogUtils.getLogger().info("STRATA_LOCAL_HOUSE_OK");
        var hamlet=reg.registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.parse("strata:hamlet"));
        boolean found=false;
        for(int i=0;i<512 && !found;i++) {
            var pos=new ChunkPos((i*113%1021)-512,(i*83%1021)-512);
            var village=hamlet.generate(reg,gen,gen.getBiomeSource(),state,w.getStructureManager(),42L,
                    pos,0,w,b->hamlet.biomes().contains(b));
            if(village.isValid()) {
                var q=(Quay)village.getPieces().getFirst();
                var p=q.origin;
                h.assertTrue(q.plan==Quay.Plan.MINING?p.getY()>=80:q.plan==(p.getY()>=92?Quay.Plan.HIGHLAND:Quay.Plan.FARM),"settlement altitude");
                h.assertTrue(hamlet.biomes().contains(gen.getBiomeSource().getNoiseBiome(
                        p.getX()>>2,p.getY()>>2,p.getZ()>>2,state.sampler())),"site biome");
                found=true;
            }
        }
        h.assertTrue(found,"inland village site");
        var structure=reg.registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.parse("strata:harbour"));
        var src=(TropicalShelf)gen.getBiomeSource();
        var waters=src.inland.orElseThrow();
        var sampler=state.sampler();
        var rng=new java.util.Random(781);
        int mask=0;
        for(int i=0;i<160000 && mask!=7;i++) {
            int x=rng.nextInt(-8192,8192)*16+8,z=rng.nextInt(-8192,8192)*16+8;
            var pt=Landform.network(Landform.single(sampler,x,z));
            var s=Landform.shape(pt,62,62,true);
            if(s.channel()) {
                var biome=src.getNoiseBiome(x>>2,s.water()>>2,z>>2,sampler);
                if(biome.equals(waters.lake())) { h.assertTrue(s.kind()==Landform.Kind.LAKE,"lake"); mask|=1; }
                if(biome.equals(waters.stream())) { h.assertTrue(s.kind()==Landform.Kind.GORGE,"stream"); mask|=2; }
                if(biome.equals(waters.delta())) { h.assertTrue(pt.coast()<=-.10,"delta"); mask|=4; }
            }
        }
        h.assertTrue(mask==7,"missing water biome "+mask);
        // Retain one reproducible example across changes to biome and placement policies.
        int x=37064,z=15656;
        var sets=reg.registryOrThrow(Registries.STRUCTURE_SET);
        var placement=sets.get(ResourceLocation.parse("strata:harbours")).placement();
        var distribution=gen.createState(sets.asLookup(),state,42L);
        h.assertTrue(placement.isStructureChunk(distribution,x>>4,z>>4),"spread or village exclusion");
        var start=structure.generate(reg,gen,src,state,w.getStructureManager(),42L,
                new ChunkPos(x>>4,z>>4),0,w,b->b.is(net.minecraft.tags.BiomeTags.IS_OVERWORLD));
        h.assertTrue(start.isValid() && start.getPieces().size()==1 && start.getPieces().getFirst() instanceof Quay,"harbour start");
        com.mojang.logging.LogUtils.getLogger().info("STRATA_HARBOUR_OK waters={} x={} z={}",mask,x,z);
    }
}
