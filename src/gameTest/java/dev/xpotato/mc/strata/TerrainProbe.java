package dev.xpotato.mc.strata;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

final class TerrainProbe {
    static void routing(GameTestHelper h,RandomState state) {
        var grid=new Landform(state.sampler(),0,0,true);
        var shapes=new Landform.Shape[256];
        var dry=new Landform.Shape(Landform.Kind.BANK,85,85);
        java.util.Arrays.fill(shapes,dry);
        int i=8+8*16;
        shapes[i]=new Landform.Shape(Landform.Kind.RIVER,77,80);
        shapes[i-1]=new Landform.Shape(Landform.Kind.RIVER,78,81);
        shapes[i-16]=new Landform.Shape(Landform.Kind.RIVER,78,81);
        h.assertTrue(Channels.route(grid,shapes,8,8,62)==null,"do not direct boats uphill or ashore");
        shapes[i+16]=new Landform.Shape(Landform.Kind.RIVER,76,79);
        for(int drop=1;drop<=5;drop++) {
            shapes[i+1]=new Landform.Shape(Landform.Kind.RIVER,77-drop,80-drop);
            var route=Channels.route(grid,shapes,8,8,62);
            h.assertTrue(route!=null && (route.downstream()==Direction.EAST ||
                    drop==1 && route.downstream()==Direction.SOUTH),"confluence outlet");
            h.assertTrue(route.flow()==(drop==1?1:drop==2?3:4) && route.spill()==(drop>=3),"stage "+drop);
        }
        // Actual preset samples, including negative coordinates and every chunk edge.
        int tested=0,seams=0;
        for(int k=0;k<2048;k++) {
            int a=(k*109%2048-1024)*16,b=(k*311%2048-1024)*16;
            grid=new Landform(state.sampler(),a,b,4);
            if(Math.abs(grid.at(8,8).valley())>.09) continue;
            for(int j=0;j<256;j++) shapes[j]=grid.column(j%16,j/16,75,62);
            for(int j=0;j<256;j++) {
                if(!shapes[j].channel()) continue;
                int x=j%16,z=j/16;
                var r=Channels.route(grid,shapes,x,z,62);
                if(r==null || r.flow()==4) continue;
                int nx=x+r.downstream().getStepX(),nz=z+r.downstream().getStepZ();
                var pt=Landform.network(Landform.single(state.sampler(),a+nx,b+nz));
                var next=Landform.shape(pt,75,62,true);
                h.assertTrue(next.channel() && (next.water()<shapes[j].water() ||
                        next.water()==shapes[j].water() && pt.coast()<grid.at(x,z).coast()),"uphill or bank");
                tested++;
                if(nx<0 || nx>=16 || nz<0 || nz>=16) seams++;
            }
        }
        h.assertTrue(tested>0 && seams>0,"missing natural routes");
        com.mojang.logging.LogUtils.getLogger().info("STRATA_ROUTE_OK routes={} seams={}",tested,seams);
    }

    // Generate real noise and surface passes in memory without requesting world chunks.
    static ProtoChunk run(GameTestHelper h,Continents generator,RandomState state,int x,int z,Landform.Kind kind) {
        var level=h.getLevel();
        var reg=level.registryAccess().registryOrThrow(Registries.BIOME);
        var chunk=new ProtoChunk(new ChunkPos(x>>4,z>>4),UpgradeData.EMPTY,level,reg,null);
        var outpost=level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("pillager_outpost"));
        var startPiece=kind==Landform.Kind.RIDGE?outpost.generate(level.registryAccess(),generator,
                generator.getBiomeSource(),state,level.getStructureManager(),42L,chunk.getPos(),0,level,b->true):null;
        if(startPiece!=null) {
            h.assertTrue(startPiece.isValid(),"outpost start");
            var box=startPiece.getBoundingBox();
            int base=box.minY()-6;
            var uplift=Continents.protect(new Landform.Shape(kind,base+24,base+24),base,box.minX(),box.minZ(),box);
            h.assertTrue(uplift.floor()<box.minY(),"outpost buried");
        }
        var structures=new StructureManager(level,level.getServer().getWorldData().worldGenOptions(),null) {
            @Override public List<StructureStart> startsForStructure(ChunkPos pos,Predicate<Structure> filter) {
                return startPiece!=null && filter.test(outpost)?List.of(startPiece):List.of();
            }
        };
        var blender=Blender.empty();
        generator.createBiomes(state,blender,structures,chunk).join();
        chunk.setPersistedStatus(ChunkStatus.BIOMES);
        generator.fillFromNoise(blender,state,structures,chunk).join();
        chunk.setPersistedStatus(ChunkStatus.NOISE);
        var biomes=new BiomeManager((a,b,c)->generator.getBiomeSource().getNoiseBiome(a,b,c,state.sampler()),42);
        long start=System.nanoTime();
        generator.buildSurface(chunk,new WorldGenerationContext(generator,level),state,structures,biomes,reg,blender);
        long micros=(System.nanoTime()-start)/1000;
        int floor=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z);
        int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z);
        com.mojang.logging.LogUtils.getLogger().info("STRATA_TERRAIN {} x={} z={} floor={} top={} surfaceMicros={}",kind,x,z,floor,top,micros);
        h.assertTrue(floor<=top && floor>level.getMinBuildHeight() && top<level.getMaxBuildHeight(),"surface range");
        if(kind==Landform.Kind.RIVER || kind==Landform.Kind.LAKE || kind==Landform.Kind.GORGE) {
            var expected=generator.profile(state,x,z,70,Landform.network(Landform.single(state.sampler(),x,z)));
            h.assertTrue(top==expected.water() && floor==expected.floor(),"water profile "+kind+" "+floor+" "+top+" "+expected+" block "+chunk.getBlockState(new BlockPos(x,expected.floor(),z)));
            h.assertTrue(!chunk.getBlockState(new BlockPos(x,top,z)).getFluidState().isEmpty(),"missing water");
        }
        return chunk;
    }

    static void checkSeal(GameTestHelper h,Continents g,RandomState state,int x,int z) {
        var level=h.getLevel();
        var tile=g.atlas(state).tile(x,z);
        var chunk=run(h,g,state,x,z,Landform.Kind.BASE);
        var structures=new StructureManager(level,level.getServer().getWorldData().worldGenOptions(),null) {
            @Override public List<StructureStart> startsForStructure(ChunkPos p,Predicate<Structure> f) {
                return List.of();
            }
        };
        BlockPos hole=null,ice=null;
        for(int i=0;i<256;i++) {
            int a=(x&~15)+(i&15),b=(z&~15)+(i>>4);
            var c=tile.w().column(a,b);
            if(!c.river())continue;
            var p=new BlockPos(a,c.top(),b);
            if(!chunk.getBlockState(p).is(Blocks.WATER))continue;
            if(hole==null)hole=p;
            else {ice=p;break;}
        }
        h.assertTrue(hole!=null && ice!=null,"missing samples near "+x+","+z);
        chunk.setBlockState(hole,Blocks.AIR.defaultBlockState(),false);
        chunk.setBlockState(ice,Blocks.ICE.defaultBlockState(),false);
        RiverSeal.restore(chunk,tile,structures);
        h.assertTrue(chunk.getBlockState(hole).is(Blocks.WATER) && chunk.getBlockState(ice).is(Blocks.ICE),
                "failed selective water restoration");
    }

    static void contacts(GameTestHelper h, RandomState state) {
        var level=h.getLevel();
        var reg=level.registryAccess().registryOrThrow(Registries.BIOME);
        var sampler=state.sampler();
        var sites=new java.util.Random(247);
        var zones=java.util.EnumSet.allOf(Geology.class);
        for(int n=0;n<80000 && !zones.isEmpty();n++) {
            int x=sites.nextInt(-8192,8192)*16,z=sites.nextInt(-8192,8192)*16;
            var point=Landform.network(Landform.Point.sample(sampler,x,z));
            var zone=Geology.zone(point);
            if(!zones.remove(zone)) continue;
            var grid=new Landform(sampler,x,z,12);
            var chunk=new ProtoChunk(new ChunkPos(x>>4,z>>4),UpgradeData.EMPTY,level,reg,null);
            chunk.setPersistedStatus(ChunkStatus.NOISE);
            var shapes=new Landform.Shape[256];
            java.util.Arrays.fill(shapes,new Landform.Shape(Landform.Kind.BASE,112,112));
            var p=new BlockPos(x,112,z);
            for(int i=0;i<=17;i++) chunk.setBlockState(p.below(i),Blocks.STONE.defaultBlockState(),false);
            chunk.setBlockState(p.below(8),Blocks.GOLD_ORE.defaultBlockState(),false);
            Geology.apply(chunk,shapes,grid,x,z);
            h.assertTrue(chunk.getBlockState(p.below(5)).is(zone.block.get())
                    && chunk.getBlockState(p).is(zone.block.get())
                    && chunk.getBlockState(p.below(8)).is(Blocks.GOLD_ORE)
                    && chunk.getBlockState(p.below(5)).is(net.minecraft.tags.BlockTags.STONE_ORE_REPLACEABLES),"geology "+zone);
            if(zone==Geology.CONTACT) h.assertTrue(chunk.getBlockState(p.below(7)).is(Geology.KARST.block.get())
                    && chunk.getBlockState(p.below(15)).is(Blocks.GRANITE),"intrusion");
        }
        h.assertTrue(zones.isEmpty(),"missing geology "+zones);
        var random=new java.util.Random(731);
        var missing=java.util.EnumSet.of(Belts.Kind.OCEAN,Belts.Kind.FAULT);
        for(int k=0;k<100000 && !missing.isEmpty();k++) {
            int x=(random.nextInt(8192)-4096)*16,z=(random.nextInt(8192)-4096)*16;
            var point=Landform.network(Landform.Point.sample(sampler,x,z));
            var shape=Landform.shape(point,point.coast()<-.22?40:125,62,true);
            var kind=Belts.kind(shape,point);
            if(!missing.remove(kind)) continue;
            var chunk=new ProtoChunk(new ChunkPos(x>>4,z>>4),UpgradeData.EMPTY,level,reg,null);
            chunk.setPersistedStatus(ChunkStatus.NOISE);
            var grid=new Landform(sampler,x,z,true);
            var shapes=new Landform.Shape[256];
            java.util.Arrays.fill(shapes,new Landform.Shape(Landform.Kind.BASE,75,75));
            shapes[0]=shape;
            for(int y=Math.max(level.getMinBuildHeight(),shape.floor()-16);y<=shape.water();y++)
                chunk.setBlockState(new BlockPos(x,y,z),(y<=shape.floor()?Blocks.STONE:Blocks.WATER).defaultBlockState(),false);
            Belts.apply(chunk,shapes,grid,x,z);
            var top=new BlockPos(x,chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z)+1,z);
            h.assertTrue(chunk.getBlockState(top.below(3)).is(kind==Belts.Kind.OCEAN?Blocks.TUFF:Blocks.GRANITE)
                    && chunk.getBlockState(top.below(4)).is(Blocks.ANDESITE),"rock contact "+kind);
            // Start the new pass on unaltered host rock, just as a fresh chunk does.
            for(int n:new int[]{3,4}) chunk.setBlockState(top.below(n),Blocks.STONE.defaultBlockState(),false);
            var protectedRock=top.below(6);
            chunk.setBlockState(protectedRock,Blocks.IRON_ORE.defaultBlockState(),false);
            Belts.apply(chunk,shapes,grid,x,z,true);
            h.assertTrue(chunk.getBlockState(protectedRock).is(Blocks.IRON_ORE)
                    && chunk.getBlockState(top.below(5)).is(kind==Belts.Kind.OCEAN?Blocks.TUFF:Blocks.ANDESITE)
                    && chunk.getBlockState(top.below(4)).is(Blocks.ANDESITE),"layered contact");
            chunk.setBlockState(top.below(3),Blocks.DIAMOND_ORE.defaultBlockState(),false);
            Belts.apply(chunk,shapes,grid,x,z);
            h.assertTrue(chunk.getBlockState(top.below(3)).is(Blocks.DIAMOND_ORE),"preserve ore");
        }
        h.assertTrue(missing.isEmpty(),"missing belt "+missing);
    }

    static void outlets(GameTestHelper h,RandomState state) {
        var level=h.getLevel();
        var reg=level.registryAccess().registryOrThrow(Registries.BIOME);
        int x=3;
        while(x<8192 && ((x&15)<2 || (x&15)>12 || !Channels.springCandidate(x,7))) x++;
        h.assertTrue(x<8192,"spring candidate");
        var chunk=new ProtoChunk(new ChunkPos(x>>4,0),UpgradeData.EMPTY,level,reg,null);
        chunk.setPersistedStatus(ChunkStatus.NOISE);
        var grid=new Landform(state.sampler(),x&~15,0);
        var shapes=new Landform.Shape[256];
        java.util.Arrays.fill(shapes,new Landform.Shape(Landform.Kind.BASE,80,80));
        int i=(x&15)+7*16;
        shapes[i]=new Landform.Shape(Landform.Kind.BANK,81,81);
        shapes[i+1]=new Landform.Shape(Landform.Kind.GORGE,78,80);
        shapes[i+2]=new Landform.Shape(Landform.Kind.GORGE,73,75);
        for(int k=0;k<3;k++) {
            var shape=shapes[i+k];
            for(int y=70;y<=shape.water();y++) chunk.setBlockState(new BlockPos(x+k,y,7),
                    (y>shape.floor()?Blocks.WATER:Blocks.STONE).defaultBlockState(),false);
        }
        var outlet=new BlockPos(x+1,80,7);
        var source=new BlockPos(x,81,7);
        chunk.setBlockState(outlet,Blocks.AIR.defaultBlockState(),false);
        Channels.finish(chunk,grid,shapes,x&~15,0,62);
        h.assertTrue(chunk.getBlockState(source).is(Blocks.STONE),"dry spring outlet");
        h.assertTrue(chunk.getBlockState(outlet.below(2)).is(Blocks.STONE),"dry waterfall lip");
        chunk.setBlockState(outlet,Blocks.WATER.defaultBlockState(),false);
        chunk.setBlockState(source.above(),Blocks.STONE.defaultBlockState(),false);
        Channels.finish(chunk,grid,shapes,x&~15,0,62);
        h.assertTrue(chunk.getBlockState(source).is(Blocks.STONE),"buried spring");
        chunk.setBlockState(source.above(),Blocks.AIR.defaultBlockState(),false);
        Channels.finish(chunk,grid,shapes,x&~15,0,62);
        h.assertTrue(chunk.getBlockState(new BlockPos(x,81,7)).is(Blocks.WATER),"bank spring");
        for(int k=1;k<=2;k++) {
            var bed=chunk.getBlockState(new BlockPos(x+k,shapes[i+k].floor(),7));
            h.assertTrue(bed.is(Strata.BED.get()) && bed.getValue(Riverbed.FLOW)==4,"fall marker");
            h.assertTrue(bed.getValue(Riverbed.DOWNSTREAM)==Direction.EAST,"fall orientation");
        }
    }
}
