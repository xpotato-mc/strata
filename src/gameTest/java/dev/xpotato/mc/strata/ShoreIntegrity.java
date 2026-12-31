package dev.xpotato.mc.strata;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import static dev.xpotato.mc.strata.Landform.*;

/** Independent neighbouring protochunks, before structure starts, carvers and decoration. */
final class ShoreIntegrity {
    private static final int N=96;
    private static final int[][] WATER={{-24189,-3768},{-24189,-3767},{-24188,-3768},{-24188,-3767},
            {-24188,-3766},{-24187,-3766},{-24187,-3765},{-9606,-2963},{-9605,-2964},{-9605,-2963},
            {-9604,-2965},{-9604,-2964},{-9603,-2966}};

    // Six blocks of consistent signed relief for eight adjacent boundary pairs.
    static int wall(int[] height,int n) {
        for(int step:new int[]{1,n}) for(int edge=16;edge<n;edge+=16) {
            int run=0,sign=0;
            for(int k=0;k<n;k++) {
                int i=edge*step+k*(n/step);
                int delta=height[i]-height[i-step];
                int side=Integer.signum(delta);
                run=Math.abs(delta)<6?0:side==sign?run+1:1;
                sign=side;
                if(run>=8) return i;
            }
        }
        return -1;
    }

    // Scan across chunk edges. The outermost ring has no complete neighbourhood.
    // A low ceiling over a cave is allowed if any horizontal neighbour supports it.
    static int floating(long[] solid,int n) {
        for(int i=n+1;i<solid.length-n-1;i++) {
            if(i%n==0 || i%n==n-1) continue;
            long support=(solid[i]<<1)|(solid[i]>>>1)|solid[i-1]|solid[i+1]|solid[i-n]|solid[i+n];
            long isolated=solid[i]&~support&0x7ffffffffffffffeL;
            if(isolated!=0) return i*64+Long.numberOfTrailingZeros(isolated);
        }
        return -1;
    }

    private static void foundation(GameTestHelper h) {
        var level=h.getLevel();
        var reg=level.registryAccess().registryOrThrow(Registries.BIOME);
        var piece=new net.minecraft.world.level.levelgen.structure.BoundingBox(-16,62,1,-9,70,14);
        int prev=47;
        for(int x0:new int[]{-32,-16}) {
            var chunk=new net.minecraft.world.level.chunk.ProtoChunk(new net.minecraft.world.level.ChunkPos(x0>>4,0),
                    net.minecraft.world.level.chunk.UpgradeData.EMPTY,level,reg,null);
            chunk.setPersistedStatus(net.minecraft.world.level.chunk.status.ChunkStatus.NOISE);
            var shapes=new Shape[256];
            java.util.Arrays.fill(shapes,new Shape(Kind.BASE,47,47));
            for(int x=x0;x<x0+16;x++) for(int z=5;z<=7;z++) {
                if(z==6) shapes[(x&15)+16*z]=new Shape(Kind.RIVER,47,62);
                chunk.setBlockState(new BlockPos(x,47,z),Blocks.STONE.defaultBlockState(),false);
                for(int y=48;y<=62;y++) {
                    if(z==7 && y==53) continue;
                    var block=x>=-16 && y>=58 && y<62 && z==5?Blocks.SANDSTONE:Blocks.WATER;
                    chunk.setBlockState(new BlockPos(x,y,z),block.defaultBlockState(),false);
                }
            }
            TerrainIntegrity.support(chunk,java.util.List.of(piece),shapes,62);
            for(int x=x0;x<x0+16;x++) {
                int y=61;
                while(y>47 && chunk.getBlockState(new BlockPos(x,y,5)).is(Blocks.WATER)) y--;
                h.assertTrue(Math.abs(y-prev)<=3,"abrupt submerged foundation "+x);
                prev=y;
                h.assertTrue(chunk.getBlockState(new BlockPos(x,62,5)).is(Blocks.WATER),"waterline buried");
                if(x==-16) h.assertTrue(chunk.getBlockState(new BlockPos(x,57,5)).is(Blocks.STONE),"unsupported footing");
                h.assertTrue(chunk.getBlockState(new BlockPos(x,57,6)).is(Blocks.WATER),"channel filled");
                h.assertTrue(chunk.getBlockState(new BlockPos(x,53,7)).isAir(),"cave filled");
            }
        }
    }

    static void check(GameTestHelper h,Continents g) {
        foundation(h);
        IslandSurvey.fixture(h,g);
        for(int step:new int[]{1,32}) {
            int[] fixture=new int[1024];
            for(int k=0;k<8;k++) fixture[16*step+k*(32/step)]=6;
            h.assertTrue(wall(fixture,32)>=0,"undetected artificial wall");
            fixture[16*step]=0;
            h.assertTrue(wall(fixture,32)<0,"short step classified as wall");
        }
        long[] sample=new long[32*32];
        sample[16*32+15]=1L<<30;
        h.assertTrue(floating(sample,32)>=0,"undetected floating block");
        sample[16*32+16]=1L<<30;
        h.assertTrue(floating(sample,32)<0,"ignored cross-chunk support");
        var box=new net.minecraft.world.level.levelgen.structure.BoundingBox(-48,50,-48,48,90,48);
        var cut=new Shape(Kind.SEA,54,62,Erosion.Form.SHELF);
        int prev=54;
        for(int z=-49;z<=-36;z++) {
            var safe=Continents.protect(cut,70,0,z,box);
            var now=TerrainIntegrity.blend(cut,safe,70,62,0,z,box);
            h.assertTrue(now.floor()>=prev && now.floor()-prev<=3,"abrupt structure edge "+z);
            prev=now.floor();
        }
        h.assertTrue(prev==70,"foundation undercut");
        var noises=h.getLevel().registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        long reported=1331092576155797310L;
        var rs=RandomState.create(g.generatorSettings().value(),noises,reported);
        int mx=0,mz=0;
        var rng=new java.util.Random(34);
        for(int i=0;i<150000;i++) {
            int x=rng.nextInt(-4096,4096)*16,z=rng.nextInt(-4096,4096)*16;
            if(single(rs.sampler(),x,z).coast()>-1.06) continue;
            if(!g.getBiomeSource().getNoiseBiome(x>>2,16,z>>2,rs.sampler()).is(net.minecraft.world.level.biome.Biomes.MUSHROOM_FIELDS)) continue;
            mx=x;mz=z;break;
        }
        h.assertTrue(mx!=0 || mz!=0,"missing mushroom biome");
        var mushroom=network(single(rs.sampler(),mx,mz));
        for(int y=48;y<=82;y++) {
            var shape=g.profile(rs,mx,mz,y,mushroom);
            h.assertTrue(shape.floor()==y,"mushroom coastline "+shape);
        }
        System.out.println("MUSHROOM_OK x="+mx+" z="+mz);
        for(int b:new int[]{-864,-848}) TerrainSurvey.inspect(h,g,rs,-768,b,reported,(c,done)->{
            if(!done) return;
            for(int x=-768;x<-752;x++) for(int z=b;z<b+16;z++) {
                int bed=c.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z);
                h.assertTrue(bed<50,"isolated sea pillar "+x+","+z+" bed="+bed);
                for(int y=bed+1;y<=62;y++)
                    h.assertTrue(!c.getFluidState(new BlockPos(x,y,z)).isEmpty(),"broken water column "+x+","+y+","+z);
            }
        });
        var monument=new net.minecraft.world.level.levelgen.structure.BoundingBox(-317,39,-893,-260,61,-836);
        for(int z=-893;z<=-836;z++) {
            int y=MonumentShelf.bed(monument,-317,z);
            h.assertTrue(y==38,"monument support");
            for(int x=-318;x>=-414;x--) {
                int next=MonumentShelf.bed(monument,x,z);
                h.assertTrue(Math.abs(next-y)<=4,"monument cliff");
                y=next;
            }
            h.assertTrue(y< -60,"shelf seam");
        }
        TerrainSurvey.inspect(h,g,rs,-1712,-352,reported,(c,done)->{
            if(!done) return;
            int water=c.getHeight(Heightmap.Types.WORLD_SURFACE_WG,-1711,-350);
            h.assertTrue(water>=62 && water<66,"raised river "+water);
            System.out.println("FIELD_REGRESSION_OK stage="+water);
            var mask=c.getOrCreateCarvingMask(net.minecraft.world.level.levelgen.GenerationStep.Carving.AIR);
            for(int z=-350;z<=-342;z++) {
                h.assertTrue(mask.get(1,c.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,-1711,z),z&15) && !mask.get(1,45,z&15),"river roof "+z);
            }
        });
        for(int ground:new int[]{67,84}) {
            var lake=new Shape(Kind.LAKE,64,72);
            var base=new Shape(Kind.BASE,ground,ground);
            boolean rim=false;
            for(int i=0;i<=24;i++) {
                var a=TerrainIntegrity.apron(lake,base,ground,62,i*.5);
                if(!a.wet() && a.floor()>=72) rim=true;
                if(a.wet()) h.assertTrue(rim && a.water()==72,"lake against village "+i);
            }
        }
        System.out.println("VILLAGE_WATER_OK");
        for(int height:new int[]{48,82}) {
            var terrain=new Shape(Kind.BANK,height,height);
            var base=new Shape(Kind.BASE,65,65);
            int last=65;
            for(int d=0;d<=13;d++) {
                var graded=TerrainIntegrity.apron(terrain,base,65,62,d);
                h.assertTrue(Math.abs(graded.floor()-last)<=3 && !graded.wet(),"village apron "+d);
                last=graded.floor();
            }
            h.assertTrue(last==height,"outer apron");
        }
        int chunks=0,preserved=0,seams=0;
        for(int[] site:new int[][]{{42,-9712,-3024},{42,-24206,-3740},{42,-9616,-2956},{42,24197,20851},{42,5759,-30325},
                {42,-26400,-2912},{-731,-14816,5328},{20261227,-4784,21488},{20261229,-17312,-31040}}) {
            int seed=site[0],x0=(site[1]&~15)-48,z0=(site[2]&~15)-48;
            var state=RandomState.create(g.generatorSettings().value(),noises,seed);
            int[] tops=new int[N*N],beds=new int[N*N];
            long[] solid=new long[N*N];
            boolean[] wet=new boolean[N*N];
            for(int j=0;j<N;j+=16) for(int i=0;i<N;i+=16) {
                int a=x0+i,b=z0+j;
                var grid=new Landform(state.sampler(),a,b,g.layout);
                var pos=new BlockPos.MutableBlockPos();
                TerrainSurvey.inspect(h,g,state,a,b,seed,(chunk,done)->{
                    for(int z=b;z<b+16;z++) for(int x=a;x<a+16;x++) {
                        int idx=(z-z0)*N+x-x0;
                        int y=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z);
                        if(!done) {
                            if(x==a || z==b || x==a+15 || z==b+15) {
                                var p=network(single(state.sampler(),x,z));
                                h.assertTrue(grid.column(x-a,z-b,y,62).equals(g.profile(state,x,z,y,p)),
                                        "column mismatch "+seed+" "+x+","+z);
                            }
                            continue;
                        }
                        int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z);
                        for(int k=32;k<=Math.min(y,95);k++) {
                            if(chunk.getBlockState(pos.set(x,k,z)).blocksMotion()) solid[idx]|=1L<<(k-32);
                        }
                        beds[idx]=y;
                        tops[idx]=top;
                        wet[idx]=chunk.getBlockState(pos.set(x,62,z)).is(Blocks.WATER);
                        if(y<=chunk.getMinBuildHeight() || y>top || top>=chunk.getMaxBuildHeight()
                                || !chunk.getBlockState(pos.set(x,y,z)).blocksMotion()
                                || chunk.getBlockState(pos.set(x,top,z)).isAir())
                            h.fail("invalid height "+seed+" "+x+","+y+","+z);
                        for(int k=y+1;k<=top;k++) {
                            if(chunk.getBlockState(pos.set(x,k,z)).isAir())
                                h.fail("air in water column "+seed+" "+x+","+k+","+z);
                        }
                        for(int k=y;k>=y-4;k--) {
                            if(chunk.getBlockState(pos.set(x,k,z)).getBlock() instanceof FallingBlock
                                    && !chunk.getBlockState(pos.set(x,k-1,z)).blocksMotion())
                                h.fail("unsupported sediment "+seed+" "+x+","+k+","+z);
                        }
                    }
                });
                chunks++;
            }
            if(seed==42 && site[1]==-9712) {
                int idx=(-3024-z0)*N-9708-x0;
                h.assertTrue(Math.abs(beds[idx]-beds[idx-N])<=3 && tops[idx]==62 && tops[idx-N]==62,
                        "submerged river lip");
            }
            int[] islands=IslandSurvey.count(solid,N);
            System.out.println("ISLAND_AUDIT seed="+seed+" x="+x0+" z="+z0+" small="+islands[0]+" large="+islands[1]+" first="+islands[2]);
            int isolated=floating(solid,N);
            h.assertTrue(isolated<0,"isolated solid "+seed+" "+(x0+isolated/64%N)+","+
                    (32+isolated%64)+","+(z0+isolated/64/N));
            for(int[] map:new int[][]{tops,beds}) {
                int bad=wall(map,N);
                h.assertTrue(bad<0,"chunk wall "+seed+" "+(x0+bad%N)+","+(z0+bad/N));
            }
            seams+=2*N*(N/16-1);
            if(seed==42) for(int[] pair:WATER) {
                int x=pair[0]-x0,z=pair[1]-z0;
                if(x<0 || z<0 || x>=N || z>=N) continue;
                h.assertTrue(wet[x+z*N] && tops[x+z*N]==62,"covered water "+pair[0]+","+pair[1]);
                preserved++;
            }
        }
        h.assertTrue(preserved==WATER.length,"missing water fixture");
        System.out.println("STRATA_INTEGRITY_OK chunks="+chunks+" boundaryPairs="+seams+" water="+preserved);
    }
}
