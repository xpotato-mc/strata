package dev.xpotato.mc.strata;

import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.*;
import java.util.List;

final class SeabedSurvey {
    static void check(GameTestHelper h,Continents gen,RandomState state) {
        var level=h.getLevel();
        int y=Seabed.survey(gen,state,level,new BoundingBox(-317,39,-893,-260,61,-836));
        System.out.println("MONUMENT_FIELD y="+y);
        h.assertTrue(y==Integer.MIN_VALUE,"reject original escarpment");
        long seed=1331092576155797310L;
        var placement=new net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement(
                32,5,net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType.TRIANGULAR,10387313);
        int count=0;
        outer:for(int radius=1;radius<=13;radius++) for(int i=-radius;i<=radius;i++) for(int j=-radius;j<=radius;j++) {
            if(Math.max(Math.abs(i),Math.abs(j))!=radius) continue;
            var cp=placement.getPotentialStructureChunk(seed,i*32,j*32);
            int a=cp.getMinBlockX(),b=cp.getMinBlockZ();
            var source=gen.getBiomeSource();
            var biome=source.getNoiseBiome((a+8)>>2,15,(b+8)>>2,state.sampler());
            if(!biome.is(net.minecraft.tags.BiomeTags.HAS_OCEAN_MONUMENT)) continue;
            if(!source.getBiomesWithin(a+9,63,b+9,29,state.sampler()).stream()
                .allMatch(v->v.is(net.minecraft.tags.BiomeTags.REQUIRED_OCEAN_MONUMENT_SURROUNDING))) continue;
            int base=Seabed.survey(gen,state,level,new BoundingBox(a-29,39,b-29,a+28,61,b+28));
            if(base==Integer.MIN_VALUE) continue;
            System.out.println("SEABED_SITE x="+a+" z="+b+" y="+base);
            if(++count==3) break outer;
        }
        h.assertTrue(count>0,"no eligible monument");
        h.assertTrue(Seabed.level(new int[]{-13,-12,-11,-10,-9},62,-64)==-12,"marine gradient");
        h.assertTrue(Seabed.level(new int[]{-30,12,12,12,13},62,-64)==Integer.MIN_VALUE,"trench");
        h.assertTrue(Seabed.level(new int[]{51,52,53},62,-64)==Integer.MIN_VALUE,"exposed roof");
        var building=new OceanMonumentPieces.MonumentBuilding(RandomSource.create(74),-317,-893,Direction.NORTH);
        var rooms=((Seabed.Rooms)building).strata$rooms();
        int floor=rooms.getFirst().getBoundingBox().minY();
        Seabed.align(building,-10);
        h.assertTrue(rooms.getFirst().getBoundingBox().minY()==floor-49,"interior alignment");
        var restored=OceanMonumentStructure.regeneratePiecesAfterLoad(new ChunkPos(-18,-54),1331092576155797310L,
                new PiecesContainer(List.of(building))).pieces().getFirst();
        h.assertTrue(restored.getBoundingBox().minY()==-10,"monument reload");
        // Compare against the same regenerated room layout. The saved
        // building may have been generated using a different random stream.
        var original=((Seabed.Rooms)restored).strata$rooms();
        for(int deep:new int[]{-52,-53,-96,-155}) {
            int base=Seabed.level(new int[]{deep-1,deep-1,deep-1},62,-1024);
            h.assertTrue(base==deep,"deep monument survey");
            Seabed.align(building,base);
            var loaded=OceanMonumentStructure.regeneratePiecesAfterLoad(new ChunkPos(-18,-54),1331092576155797310L,
                    new PiecesContainer(List.of(building))).pieces().getFirst();
            h.assertTrue(loaded.getBoundingBox().minY()==deep,"deep monument reload "+deep);
            var moved=((Seabed.Rooms)loaded).strata$rooms();
            h.assertTrue(moved.size()==original.size(),"room count");
            for(int k=0;k<moved.size();k++)
                h.assertTrue(moved.get(k).getBoundingBox().minY()-deep==original.get(k).getBoundingBox().minY()+10,
                        "deep interior "+deep+" room "+k);
        }
        System.out.println("DEEP_RELOAD31 rooms="+original.size());
        System.out.println("SEABED_OK rooms="+rooms.size());
    }
}
