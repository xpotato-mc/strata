package dev.xpotato.mc.strata;
import net.minecraft.gametest.framework.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class PassageTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void passage(GameTestHelper h) {
        var reg=h.getLevel().registryAccess();
        var gen=(Continents)reg.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.parse("strata:continents")).overworld().orElseThrow().generator();
        var noise=reg.registryOrThrow(Registries.NOISE).asLookup();
        // High lateral water must not meet the boat lane at a vertical water face.
        var lake=new Landform.Shape(Landform.Kind.LAKE,60,65);
        for(int i=0;i<16;i++) {
            var bank=new Mainstem.Cross(5+i,5,62,3,net.minecraft.core.Direction.NORTH).cut(lake);
            h.assertTrue(!bank.wet() && bank.floor()>62,"unsealed bank "+i);
            if(i>=10) h.assertTrue(bank.floor()>lake.water(),"no divide");
        }
        int rivers=0,checks=0;
        for(long seed:new long[]{42,-7401689137358634793L,-3798231996145433414L}) {
            var sampler=RandomState.create(gen.generatorSettings().value(),noise,seed).sampler();
            for(int a=-1;a<=0;a++) for(int b=-1;b<=0;b++) {
                var r=Mainstem.at(sampler,a*4096,b*4096);
                if(r.line.isEmpty()) continue;
                int prev=999;
                rivers++;
                for(var s:r.line) for(int i=0;i<=Math.ceil(s.length());i++) {
                    var p=s.a().mix(s.b(),i/Math.ceil(s.length()));
                    int x=(int)Math.round(p.x()),z=(int)Math.round(p.z());
                    var cross=r.cross(x,z);
                    int y=cross.stage();
                    h.assertTrue(y<=prev && (prev==999 || prev-y<=1),"river step "+x+" "+z);
                    prev=y;
                    for(int u=x-1;u<=x+1;u++) for(int v=z-1;v<=z+1;v++) {
                        var shape=Mainstem.at(sampler,u,v).cross(u,v).cut(new Landform.Shape(Landform.Kind.BASE,120,120));
                        h.assertTrue(shape.water()-shape.floor()>=2 && Math.abs(y-shape.water())<=1,"shoal "+u+" "+v);
                        checks++;
                    }
                }
                h.assertTrue(prev==62,"sea");
                System.out.println("BOAT_PATH "+seed+" "+a+" "+b+" "+(int)r.length+" "+r.line.getFirst()+" "+r.line.getLast().b());
            }
        }
        h.assertTrue(rivers>=3,"too few routes");
        System.out.println("BOAT_CHECK "+rivers+" "+checks);
        h.succeed();
    }
}
