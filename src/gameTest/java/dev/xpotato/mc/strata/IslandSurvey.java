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
    }
}
