package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class WorkingsTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void workings(GameTestHelper h) {
        var w=h.getLevel();
        var biomes=w.registryAccess().registryOrThrow(Registries.BIOME);
        var pos=new ChunkPos(-3,4);
        for(var kind:Workings.Kind.values()) for(var dir:Direction.Plane.HORIZONTAL) {
            var c=new ProtoChunk(pos,UpgradeData.EMPTY,w,biomes,null);
            c.setPersistedStatus(ChunkStatus.NOISE);
            var p=pos.getMiddleBlockPosition(-12).relative(dir.getOpposite(),4);
            var side=dir.getClockWise();
            for(var a:BlockPos.betweenClosed(p.relative(side,-3).below(2),p.relative(dir,7).relative(side,3).above(3)))
                c.setBlockState(a,Blocks.STONE.defaultBlockState(),false);
            for(int y=0;y<3;y++) c.setBlockState(p.above(y),Blocks.CAVE_AIR.defaultBlockState(),false);
            int length=kind==Workings.Kind.CAMP || kind==Workings.Kind.RUIN?6:4;
            var end=p.relative(dir,length);
            var face=end.relative(dir);
            c.setBlockState(face,Blocks.IRON_ORE.defaultBlockState(),false);
            for(var obstacle:java.util.List.of(Blocks.LAVA,Blocks.WATER,Blocks.CHEST,Blocks.GRAVEL,Blocks.COPPER_ORE,Blocks.CAVE_AIR)) {
                c.setBlockState(end.above(),obstacle.defaultBlockState(),false);
                h.assertTrue(!Workings.place(c,p,dir,kind,true) && c.getBlockState(p.relative(dir)).is(Blocks.STONE)
                        && c.getBlockState(end.above()).is(obstacle),"no partial write "+obstacle);
            }
            c.setBlockState(end.above(),Blocks.STONE.defaultBlockState(),false);
            h.assertTrue(!Workings.place(c,p,dir.getOpposite(),kind,true),"edge");
            h.assertTrue(Workings.place(c,p,dir,kind,true) && c.getBlockState(face).is(Blocks.IRON_ORE),"preserve face "+kind);
            switch(kind) {
                case CAMP -> {
                    h.assertTrue(c.getBlockState(end.relative(side).below()).is(Blocks.CAULDRON)
                            && c.getBlockState(p.relative(dir,5).relative(side,-1)).is(Blocks.CRAFTING_TABLE),"camp");
                    for(int v=1;v<=6;v++) h.assertTrue(c.getBlockState(p.relative(dir,v)).is(Blocks.RAIL)
                            && c.getBlockState(p.relative(dir,v).above()).isAir(),"clear line");
                }
                case TRIAL -> h.assertTrue(c.getBlockState(p.relative(dir).above(2)).is(Blocks.STRIPPED_SPRUCE_LOG)
                        && c.getBlockState(end).isAir(),"prospect");
                case RUIN -> h.assertTrue(c.getBlockState(end).is(Blocks.CHISELED_DEEPSLATE),"shrine");
                case COLLAPSE -> h.assertTrue(c.getBlockState(end.above()).is(Blocks.GRAVEL)
                        && c.getBlockState(end).is(Blocks.COBBLED_DEEPSLATE),"supported debris");
            }
            if(dir==Direction.EAST && "1".equals(System.getenv("STRATA_WORKINGS_MAP"))) {
                var cells=new java.util.ArrayList<String>();
                for(int y=-1;y<=3;y++) for(int u=-3;u<=3;u++) for(int v=0;v<=7;v++) {
                    var state=c.getBlockState(p.relative(dir,v).relative(side,u).above(y));
                    cells.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
                }
                System.out.println("WORKINGS_MAP "+kind+" "+String.join(",",cells));
            }
        }
        var beam=new ChunkPos(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(w.getMaxBuildHeight()-54);
        var box=BoundingBox.fromCorners(beam.west().below(2),beam.east().south(3));
        try {
            for(int a=-1;a<=1;a++) {
                w.setBlock(beam.east(a),Blocks.DARK_OAK_PLANKS.defaultBlockState(),2);
                if(a!=0) w.setBlock(beam.east(a).below(),Blocks.DARK_OAK_FENCE.defaultBlockState(),2);
            }
            int x=beam.getX()&~15,z=beam.getZ()&~15;
            h.assertTrue(!MineTimbers.inspect(w,box,x,z,false,true,true,true,true),"no false marker");
            w.setBlock(beam.east(3),Blocks.GOLD_ORE.defaultBlockState(),2);
            h.assertTrue(MineTimbers.inspect(w,box,x,z,false,true,true,true,true)
                    && w.getBlockState(beam).is(Blocks.STRIPPED_BIRCH_LOG),"badlands gold");
            h.assertTrue(MineTimbers.marker(Blocks.DEEPSLATE_COPPER_ORE,false)==Blocks.STRIPPED_ACACIA_LOG,"copper");
        } finally {
            for(int a=-1;a<=1;a++) {
                w.setBlock(beam.east(a),Blocks.AIR.defaultBlockState(),2);
                if(a!=0) w.setBlock(beam.east(a).below(),Blocks.AIR.defaultBlockState(),2);
            }
            w.setBlock(beam.east(3),Blocks.AIR.defaultBlockState(),2);
        }
        System.out.println("STRATA_WORKINGS_OK orientations=4 variants=4");
        h.succeed();
    }
}
