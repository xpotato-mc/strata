package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Independently flood-fill actual surface blocks across all chunk boundaries. */
final class IslandSurvey {
    static int[] count(long[] input,int n) {
        long[] map=input.clone();
        int[] queue=new int[n*n*64],steps={1,-1,64,-64,n*64,-n*64};
        int small=0,large=0,first=-1;
        for(int col=0;col<map.length;col++) while(map[col]!=0) {
            int y=Long.numberOfTrailingZeros(map[col]);
            map[col]&=~(1L<<y);
            queue[0]=col*64+y;
            int end=1;
            boolean clipped=false;
            for(int i=0;i<end;i++) {
                int a=queue[i],x=(a>>6)%n,z=(a>>6)/n,k=a&63;
                if(x==0 || x==n-1 || z==0 || z==n-1 || k==0 || k==63) clipped=true;
                for(int d:steps) {
                    if((k==0 && d==-1) || (k==63 && d==1) || (x==0 && d==-64)
                            || (x==n-1 && d==64)) continue;
                    int b=a+d;
                    if(b<0 || b>=queue.length || (map[b>>6]&(1L<<(b&63)))==0) continue;
                    map[b>>6]&=~(1L<<(b&63));
                    queue[end++]=b;
                }
            }
            if(!clipped) {
                if(end<=SmallIslands.LIMIT) { small++; if(first<0) first=queue[0]; }
                else large++;
            }
        }
        return new int[]{small,large,first};
    }

    static void fixture(GameTestHelper h,Continents g) {
        var level=h.getLevel();
        var reg=level.registryAccess().registryOrThrow(Registries.BIOME);
        var chunk=new ProtoChunk(new net.minecraft.world.level.ChunkPos(0,0),UpgradeData.EMPTY,level,reg,null);
        chunk.setPersistedStatus(ChunkStatus.NOISE);
        for(int x=2;x<6;x++) for(int z=2;z<6;z++) {
            chunk.setBlockState(new BlockPos(x,67,z),Blocks.STONE.defaultBlockState(),false);
            chunk.setBlockState(new BlockPos(x,61,z),Blocks.SANDSTONE.defaultBlockState(),false);
            chunk.setBlockState(new BlockPos(x,62,z),Blocks.WATER.defaultBlockState(),false);
            chunk.setBlockState(new BlockPos(x,74,z),Blocks.STONE.defaultBlockState(),false);
        }
        chunk.setBlockState(new BlockPos(6,74,5),Blocks.STONE.defaultBlockState(),false);
        chunk.setBlockState(new BlockPos(9,68,9),Blocks.STONE.defaultBlockState(),false);
        chunk.setBlockState(new BlockPos(10,68,9),Blocks.OAK_LOG.defaultBlockState(),false);
        SmallIslands.clean(chunk,g,level.getChunkSource().randomState());
        for(int x=2;x<6;x++) for(int z=2;z<6;z++) {
            h.assertTrue(chunk.getBlockState(new BlockPos(x,67,z)).isAir(),"air pocket");
            h.assertTrue(chunk.getBlockState(new BlockPos(x,61,z)).is(Blocks.WATER),"water pocket");
            h.assertTrue(chunk.getBlockState(new BlockPos(x,74,z)).is(Blocks.STONE),"large formation");
        }
        h.assertTrue(chunk.getBlockState(new BlockPos(9,68,9)).is(Blocks.STONE),"non-rock support");
        var map=new long[32*32];
        map[32*10+15]=map[32*10+16]=3L<<17;
        h.assertTrue(count(map,32)[0]==1,"multi-chunk island");
        map[32*10+16]|=(1L<<17)-1;
        h.assertTrue(count(map,32)[0]==0,"supported ledge");
        // Probe a vertical sliver, a retained overhang, a cross-border group,
        // and a 65-block mass above the old Y=94 limit. Each pass owns one chunk.
        var east=new ProtoChunk(new net.minecraft.world.level.ChunkPos(1,0),UpgradeData.EMPTY,level,reg,null);
        east.setPersistedStatus(ChunkStatus.NOISE);
        for(int y=122;y<=124;y++) chunk.setBlockState(new BlockPos(6,y,6),Blocks.STONE.defaultBlockState(),false);
        for(int y=104;y<=168;y++) chunk.setBlockState(new BlockPos(10,y,7),Blocks.STONE.defaultBlockState(),false);
        for(int y=63;y<=127;y++) east.setBlockState(new BlockPos(16,y,9),Blocks.STONE.defaultBlockState(),false);
        var supported=new BlockPos(15,127,9);
        var loose=new BlockPos(15,137,9);
        chunk.setBlockState(supported,Blocks.STONE.defaultBlockState(),false);
        chunk.setBlockState(loose,Blocks.DIRT.defaultBlockState(),false);
        east.setBlockState(loose.east(),Blocks.STONE.defaultBlockState(),false);
        var submerged=new BlockPos(15,59,2);
        chunk.setBlockState(submerged,Blocks.STONE.defaultBlockState(),false);
        chunk.setBlockState(submerged.above(),Blocks.WATER.defaultBlockState(),false);
        var grass=new BlockPos(2,63,2);
        chunk.setBlockState(grass.below(),Blocks.WATER.defaultBlockState(),false);
        chunk.setBlockState(grass,Blocks.GRASS_BLOCK.defaultBlockState(),false);
        LooseRock.clean(east,chunk);
        h.assertTrue(chunk.getBlockState(submerged).is(Blocks.WATER) && chunk.getBlockState(grass).isAir(),"waterline fragments");
        h.assertTrue(chunk.getBlockState(loose).isAir() && east.getBlockState(loose.east()).is(Blocks.STONE),"edge ownership");
        LooseRock.clean(chunk,east);
        h.assertTrue(east.getBlockState(loose.east()).isAir() && chunk.getBlockState(supported).is(Blocks.STONE),"edge support");
        for(int y=122;y<=124;y++) h.assertTrue(chunk.getBlockState(new BlockPos(6,y,6)).isAir(),"high stone sliver");
        h.assertTrue(chunk.getBlockState(new BlockPos(10,104,7)).is(Blocks.STONE),"mass limit");
        h.assertTrue(chunk.getBlockState(new BlockPos(9,68,9)).is(Blocks.STONE),"preserve log contact");
        var cap=new BlockPos(11,63,3);
        chunk.setBlockState(cap.below(3),Blocks.STONE.defaultBlockState(),false);
        chunk.setBlockState(cap.below(2),Blocks.WATER.defaultBlockState(),false);
        chunk.setBlockState(cap.below(),Blocks.WATER.defaultBlockState(),false);
        chunk.setBlockState(cap,Blocks.GRASS_BLOCK.defaultBlockState(),false);
        var lip=new BlockPos(13,64,4);
        chunk.setBlockState(lip,Blocks.GRASS_BLOCK.defaultBlockState(),false);
        for(int k=2;k<=12;k++) chunk.setBlockState(lip.below(k),Blocks.WATER.defaultBlockState(),false);
        var sandLip=new BlockPos(12,67,12);
        chunk.setBlockState(sandLip,Blocks.SAND.defaultBlockState(),false);
        chunk.setBlockState(sandLip.below(5),Blocks.SANDSTONE.defaultBlockState(),false);
        TerrainIntegrity.anchorShallows(chunk,62);
        h.assertTrue(chunk.getBlockState(sandLip.below()).is(Blocks.STONE),"sand over dry gap");
        h.assertTrue(chunk.getBlockState(lip).isAir() && chunk.getBlockState(lip.below(2)).is(Blocks.WATER),"deep lip");
        h.assertTrue(chunk.getBlockState(cap.below()).is(Blocks.STONE) && chunk.getBlockState(cap.below(2)).is(Blocks.STONE),"water beneath bank");
        System.out.println("HIGH_ROCK_OK");
    }
}
