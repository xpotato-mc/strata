package dev.xpotato.mc.strata;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.gametest.*;
import static dev.xpotato.mc.strata.TraceMarks.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class TraceTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void traces(GameTestHelper h) {
        var w=h.getLevel();
        var p=h.absolutePos(new BlockPos(5,48,5));
        var soil=Blocks.DIRT.defaultBlockState();
        var marks=new TraceMarks();
        var a=new Key(p,Direction.UP);
        var first=new Mark(Sign.HOOF,soil,1,0,0,100,false);
        marks.put(a,first,2);
        marks.put(a,new Mark(Sign.TRAIL,soil,1,0,1,101,false),2);
        h.assertTrue(marks.entries.get(a)==first,"live track has priority");
        h.assertTrue(first.alpha(0)==225 && first.alpha(90)==90 && first.alpha(100)==0,"fade");
        for(int n=1;n<=1000;n++) marks.put(new Key(p.east(n),Direction.UP),first,2);
        h.assertTrue(marks.entries.size()==2 && !marks.entries.containsKey(a),"bounded ledger");
        marks.trim(0);
        h.assertTrue(marks.entries.isEmpty(),"disabled");
        h.assertTrue(angle(0,-1)==0 && angle(1,0)==2 && angle(-1,1)==5,"track heading");
        h.assertTrue(SpawnSettings.trailSpecies.get("minecraft:savanna").contains("zebra")
                && SpawnSettings.trailSpecies.get("minecraft:taiga").contains("moose"),"biome mapping");
        h.assertTrue(TraceMarks.print(GrasslandAnimal.Species.ZEBRA.type.get().create(w))==Sign.HOOF
                && TraceMarks.print(GrasslandAnimal.Species.EUROPEAN_HARE.type.get().create(w))==Sign.HARE
                && TraceMarks.print(LargeAnimal.Species.BROWN_BEAR.type.get().create(w))==Sign.PAW,"print anatomy");
        var before=w.getBlockState(p);
        var above=w.getBlockState(p.above());
        try {
            w.setBlock(p,soil,2);
            h.assertTrue(surface(w,p,Direction.UP)==1,"soil");
            w.setBlock(p.above(),Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,3),2);
            h.assertTrue(surface(w,p,Direction.UP)<0 && surface(w,p.above(),Direction.UP)==.375f,"snow depth");
            w.setBlock(p.above(),Blocks.WATER.defaultBlockState(),2);
            h.assertTrue(surface(w,p,Direction.UP)<0,"underwater");
            w.setBlock(p.above(),Blocks.AIR.defaultBlockState(),2);
            w.setBlock(p,Blocks.MUD.defaultBlockState(),2);
            h.assertTrue(surface(w,p,Direction.UP)==1,"mud texture is full height");
            w.setBlock(p,Blocks.OAK_LOG.defaultBlockState(),2);
            h.assertTrue(surface(w,p,Direction.EAST)==1 && surface(w,p,Direction.UP)<0,"bark only");
            w.setBlock(p,Blocks.OAK_PLANKS.defaultBlockState(),2);
            h.assertTrue(surface(w,p,Direction.EAST)<0 && surface(w,p,Direction.UP)<0,"no plank prints");
        } finally {
            w.setBlock(p,before,2);
            w.setBlock(p.above(),above,2);
        }
        h.succeed();
    }
}
