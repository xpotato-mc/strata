package dev.xpotato.mc.strata;

import net.minecraft.core.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import java.util.*;

final class AtlasBlockAudit {
    static long generate(AtlasBlocks writer,AtlasTerrain terrain,ChunkPos at,LevelHeightAccessor bounds,Registry<Biome> biomes) {
        var chunk=new ProtoChunk(at,UpgradeData.EMPTY,bounds,biomes,null);
        writer.fill(chunk);
        long hash=1;
        var pos=new BlockPos.MutableBlockPos();
        for(int i=0;i<256;i++) {
            int x=at.getMinBlockX()+(i&15),z=at.getMinBlockZ()+(i>>4);
            var c=terrain.column(x,z);
            int high=Math.max(c.top(),terrain.fallingTop(x,z));
            var column=writer.column(x,z,bounds);
            var layer=terrain.fans.material(new OutletSurvey.Pos(x,z));
            if(layer!=null && layer.aquifer()) {
                int bed=c.bed()-bounds.getMinBuildHeight();
                if(!column[bed-layer.depth()+1].is(net.minecraft.world.level.block.Blocks.PACKED_MUD)
                    || layer.outlet() && !column[bed].is(net.minecraft.world.level.block.Blocks.CLAY))
                    throw new AssertionError("fan sediment "+x+","+z);
            }
            if(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z)+1!=writer.height(x,z,Heightmap.Types.OCEAN_FLOOR_WG) ||
               chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z)+1!=writer.height(x,z,Heightmap.Types.WORLD_SURFACE_WG)) throw new AssertionError("height "+at);
            for(int y=bounds.getMinBuildHeight();y<=Math.max(high+1,writer.height(x,z,Heightmap.Types.WORLD_SURFACE_WG));y++) {
                var state=chunk.getBlockState(pos.set(x,y,z));
                if(state!=column[y-bounds.getMinBuildHeight()])throw new AssertionError("column "+pos);
                if(y>c.top() && y<=high && (!state.getFluidState().is(net.minecraft.tags.FluidTags.WATER) || state.getFluidState().isSource()))
                    throw new AssertionError("water curtain "+pos+" "+state);
                if(y>c.bed() && y<=c.top() && !state.getFluidState().is(net.minecraft.tags.FluidTags.WATER))
                    throw new AssertionError("water "+pos);
                if(y<=c.bed() && y>c.bed()-12 && !state.blocksMotion()) throw new AssertionError("roof "+pos);
                hash=31*hash+net.minecraft.world.level.block.Block.getId(state);
            }
        }
        return hash;
    }
    static void run(long seed,WaterAtlas.Plan plan,LevelHeightAccessor bounds,Registry<Biome> biomes) {
        var terrain=new AtlasTerrain(plan);
        var writer=new AtlasBlocks(terrain,seed);
        var chunks=new LinkedHashSet<ChunkPos>();
        int rivers=0;
        for(var p:terrain.positions()) {
            if(Math.max(Math.abs(p.x()),Math.abs(p.z()))>4096) continue;
            if(chunks.add(new ChunkPos(p.x()>>4,p.z()>>4)) && ++rivers>=3) break;
        }
        for(int x=-24;x<=-23;x++) for(int z=54;z<=55;z++) chunks.add(new ChunkPos(x,z));
        for(var kind:List.of(WaterAtlas.Basin.OCEAN,WaterAtlas.Basin.LAKE)) {
            for(int i=0;i<plan.basins().length;i++) if(plan.basins()[i]==kind) {
                int x=i%plan.width()-plan.width()/2,z=i/plan.width()-plan.width()/2;
                if(Math.max(Math.abs(x),Math.abs(z))>=plan.width()/2) continue;
                chunks.add(new ChunkPos(x*4,z*4));break;
            }
        }
        var seen=new HashMap<ChunkPos,Long>();
        for(var at:chunks) seen.put(at,generate(writer,terrain,at,bounds,biomes));
        for(var at:chunks.reversed()) if(seen.get(at)!=generate(writer,terrain,at,bounds,biomes))
            throw new AssertionError("generation order "+at);
        var c=terrain.column(-372,884);
        System.out.printf("BLOCK14,%d,%d,%d,%d,%d,%d,%d%n",seed,chunks.size(),rivers,c.bed(),c.top(),
                terrain.stats.admitted(),terrain.stats.wet());
    }

    static void regional(long seed,RegionalAtlas.ClimateSource source,int sea,LevelHeightAccessor bounds,Registry<Biome> biomes) {
        // Pick real river crossings on the two tile boundaries closest to spawn.
        boolean curves="1".equals(System.getenv("STRATA_CURVES"));
        boolean mountains=curves || "1".equals(System.getenv("STRATA_GORGES"));
        var atlas=new RegionalAtlas(source,sea,mountains,curves);
        var reference=atlas.window(new RegionalAtlas.Box(0,0,mountains?8192:4608));
        var crossings=new TreeMap<String,ChunkPos>();
        for(var p:reference.terrain().positions()) {
            if(Math.max(Math.abs(p.x()),Math.abs(p.z()))>=4480) continue;
            if(Math.abs(p.x())==4096 && reference.terrain().cell(new OutletSurvey.Pos(p.x()-1,p.z()))!=null) crossings.putIfAbsent("x"+p.x(),new ChunkPos(p.x()>>4,p.z()>>4));
            if(Math.abs(p.z())==4096 && reference.terrain().cell(new OutletSurvey.Pos(p.x(),p.z()-1))!=null) crossings.putIfAbsent("z"+p.z(),new ChunkPos(p.x()>>4,p.z()>>4));
        }
        var writer=new AtlasBlocks(reference.terrain(),seed);
        var hashes=new LinkedHashMap<ChunkPos,Long>();
        for(var e:crossings.entrySet()) {
            var at=e.getValue();
            boolean x=e.getKey().startsWith("x");
            for(int i=-1;i<=0;i++) {
                var q=new ChunkPos(at.x+(x?i:0),at.z+(x?0:i));
                hashes.put(q,generate(writer,reference.terrain(),q,bounds,biomes));
            }
        }
        int walls=0;
        for(var p:reference.terrain().drops()) {
            if(!reference.box().contains(p)) continue;
            walls++;
            var ridge=new Highlands(source,sea).at(p.x(),p.z());
            if(ridge.v(p.x(),p.z())==0) FallTest.capture(seed,ridge,reference.terrain());
            for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) {
                var q=new ChunkPos((p.x()+i)>>4,(p.z()+j)>>4);
                hashes.computeIfAbsent(q,c->generate(writer,reference.terrain(),c,bounds,biomes));
            }
        }
        for(var split:reference.terrain().splits) {
            var p=split.center();
            if(!reference.box().contains(p))continue;
            var q=new ChunkPos(p.x()>>4,p.z()>>4);
            hashes.computeIfAbsent(q,c->generate(writer,reference.terrain(),c,bounds,biomes));
        }
        if(curves) {
            var fans=new LinkedHashSet<ChunkPos>();
            // Cover a real edited shoreline and the neighbouring tile on either
            // side of the edit. The small-window replay below reverses the order.
            var coast=new LinkedHashSet<ChunkPos>();
            var terrain=reference.terrain();
            search: for(int z=-3584;z<=3584;z+=512)for(int x=-3584;x<=3584;x+=512) {
                if(Math.abs(terrain.plan.surface().height(x,z)-sea)>9)continue;
                for(int j=z-64;j<z+64;j+=2)for(int i=x-64;i<x+64;i+=2) {
                    if(terrain.column(i,j).equals(terrain.baseColumn(i,j)))continue;
                    coast.add(new ChunkPos(i>>4,j>>4));
                    coast.add(new ChunkPos((i>>4)^1,j>>4));
                    coast.add(new ChunkPos(((i>>4)&~1)-1,j>>4));
                    coast.add(new ChunkPos(((i>>4)&~1)+2,j>>4));
                    break search;
                }
            }
            for(var q:coast)hashes.computeIfAbsent(q,c->generate(writer,terrain,c,bounds,biomes));
            System.out.printf("SHORECHUNKS,%d,%d%n",seed,coast.size());
            for(var l:reference.terrain().fans.links)for(var p:l.path()) {
                if(reference.box().distance(p.x(),p.z())>reference.box().radius()-16)continue;
                fans.add(new ChunkPos(p.x()>>4,p.z()>>4));
            }
            for(var q:fans)hashes.computeIfAbsent(q,c->generate(writer,reference.terrain(),c,bounds,biomes));
            System.out.printf("FANCHUNKS,%d,%d%n",seed,fans.size());
            for(var p:reference.terrain().braid.triples) {
                if(reference.box().distance(p.x(),p.z())>reference.box().radius()-48)continue;
                for(int dx:new int[]{-10,10})for(int dz:new int[]{-10,10}) {
                    var q=new ChunkPos((p.x()+dx)>>4,(p.z()+dz)>>4);
                    hashes.computeIfAbsent(q,c->generate(writer,reference.terrain(),c,bounds,biomes));
                }
                break;
            }
            int flats=0,groups=0;
            for(var p:reference.terrain().braid.trains) {
                if(reference.box().distance(p.x(),p.z())>reference.box().radius()-48)continue;
                for(int dx=-16;dx<=16;dx+=16)for(int dz=-16;dz<=16;dz+=16) {
                    var q=new ChunkPos((p.x()+dx)>>4,(p.z()+dz)>>4);
                    hashes.computeIfAbsent(q,c->generate(writer,reference.terrain(),c,bounds,biomes));
                }
                groups++;
                break;
            }
            for(var p:reference.terrain().gravelFlat.columns.keySet()) {
                if(reference.box().distance(p.x(),p.z())>reference.box().radius()-24)continue;
                var q=new ChunkPos(p.x()>>4,p.z()>>4);
                hashes.computeIfAbsent(q,c->generate(writer,reference.terrain(),c,bounds,biomes));
                if(++flats==2)break;
            }
            System.out.printf("SHOALPROBE,%d,%d,%d%n",seed,groups,flats);
            int islands=0;
            for(var split:reference.terrain().braid.splits) {
                var p=split.island();
                if(reference.box().distance(p.x(),p.z())>reference.box().radius()-48)continue;
                for(var a:java.util.List.of(p,split.inlet(),split.outlet())) {
                    var q=new ChunkPos(a.x()>>4,a.z()>>4);
                    hashes.computeIfAbsent(q,c->generate(writer,reference.terrain(),c,bounds,biomes));
                }
                if(++islands==2)break;
            }
            var types=java.util.EnumSet.noneOf(BankRelief.Kind.class);
            for(var e:reference.terrain().bankRelief.kinds.entrySet()) {
                var p=e.getKey();
                if(reference.box().distance(p.x(),p.z())>reference.box().radius()-24 || !types.add(e.getValue()))continue;
                var q=new ChunkPos(p.x()>>4,p.z()>>4);
                hashes.computeIfAbsent(q,c->generate(writer,reference.terrain(),c,bounds,biomes));
                if(types.size()==4)break;
            }
            System.out.printf("BANKPROBE,%d,%d,%d%n",seed,islands,types.size());
            int tested=0;
            for(var p:reference.terrain().floodplain.lakes) {
                if(reference.box().distance(p.x(),p.z())>reference.box().radius()-24)continue;
                var q=new ChunkPos(p.x()>>4,p.z()>>4);
                hashes.computeIfAbsent(q,c->generate(writer,reference.terrain(),c,bounds,biomes));
                if(++tested==3)break;
            }
            System.out.printf("OXBOWCHUNKS,%d,%d%n",seed,tested);
            var banks=writer.banks;
            FallTest.sideSample(seed,reference.terrain());
            if(seed==3153243115628326228L || seed==-3846172975890130645L) {
                if(banks.stones==0 || banks.trees==0 || banks.moss==0)throw new AssertionError("missing bank cover");
                var r=reference.terrain().gorges.stream().filter(v->v.valley()!=Highlands.Valley.TROUGH).findFirst().orElseThrow();
                BankView.draw(writer,reference.terrain(),bounds,r,seed);
            }
            System.out.printf("BANKS,%d,%d,%d,%d,%d,%d%n",seed,banks.trees,banks.logs,banks.stones,banks.moss,banks.faces.size());
            var kinds=new HashSet<net.minecraft.world.level.block.Block>();
            for(var e:banks.cover.entrySet()) {
                var p=e.getKey();
                if(!reference.box().contains(p))continue;
                for(var b:e.getValue().values())if(kinds.add(b.getBlock())) {
                    var q=new ChunkPos(p.x()>>4,p.z()>>4);
                    hashes.computeIfAbsent(q,c->generate(writer,reference.terrain(),c,bounds,biomes));
                }
            }
            for(var s:reference.terrain().springs) {
                var p=s.source();
                if(!reference.box().contains(p))continue;
                var q=new ChunkPos(p.x()>>4,p.z()>>4);
                hashes.computeIfAbsent(q,c->generate(writer,reference.terrain(),c,bounds,biomes));
            }
        }
        if(hashes.isEmpty()) {
            var q=new ChunkPos(-24,55);
            hashes.put(q,generate(writer,reference.terrain(),q,bounds,biomes));
        }
        var independent=new RegionalAtlas(source,sea,mountains,curves);
        for(var q:hashes.reversed().keySet()) {
            int x=Math.floorDiv(q.getMinBlockX(),512)*512+256;
            int z=Math.floorDiv(q.getMinBlockZ(),512)*512+256;
            var local=independent.window(new RegionalAtlas.Box(x,z,256));
            var actual=generate(new AtlasBlocks(local.terrain(),seed),local.terrain(),q,bounds,biomes);
            if(hashes.get(q)!=actual) throw new AssertionError("regional seam "+q);
        }
        if(mountains) {
            System.out.printf("BLOCK16,%d,%d,%d,%d%n",seed,crossings.size(),hashes.size(),walls);
            return;
        }
        System.out.printf("BLOCK15,%d,%d,%d%n",seed,crossings.size(),hashes.size());
    }
}
