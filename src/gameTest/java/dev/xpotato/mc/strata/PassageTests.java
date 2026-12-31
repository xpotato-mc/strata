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
    private static Mainstem.Point at(Mainstem river,double distance) {
        for(var s:river.line) if(s.from()+s.length()>=distance)
            return s.a().mix(s.b(),(distance-s.from())/s.length());
        return river.line.getLast().b();
    }

    private record Stats(int straight,int windows,double sharp,int clear,int paired) {}
    private static Stats survey(Mainstem river) {
        int straight=0,windows=0,clear=0,paired=0;
        double sharp=0;
        for(double d=0;d+96<=river.length;d+=16) {
            var a=at(river,d);
            var b=at(river,d+96);
            double drift=0;
            for(int k=1;k<12;k++) drift=Math.max(drift,at(river,d+k*8).distance(a.mix(b,k/12.0)));
            if(drift<=1) straight++;
            windows++;
            var m=at(river,d+32);
            var e=at(river,d+64);
            double u=a.distance(m),v=m.distance(e),w=a.distance(e);
            sharp=Math.max(sharp,Math.toDegrees(Math.acos(Math.clamp((w*w-u*u-v*v)/(2*u*v),-1,1))));
            if(d>=32 && d+192<river.length) {
                var q=at(river,d+192);
                var upstream=river.cross((int)Math.round(a.x()),(int)Math.round(a.z()));
                var downstream=river.cross((int)Math.round(q.x()),(int)Math.round(q.z()));
                if(downstream.depth()>upstream.depth() || downstream.radius()-upstream.radius()>=.5) clear++;
                paired++;
            }
        }
        System.out.println("BENDS "+river.graded+" "+straight+" "+windows+" "+Math.round(sharp)+" "+clear+" "+paired);
        return new Stats(straight,windows,sharp,clear,paired);
    }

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
        var normal=reg.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.parse("minecraft:normal")).overworld().orElseThrow().generator();
        h.assertTrue(normal instanceof RiverOverworld,"normal preset missing");
        int arms=0,seams=0;
        int rivers=0,checks=0,continental=0;
        for(long seed:new long[]{42,-7401689137358634793L,-3798231996145433414L}) {
            var state=RandomState.create(((RiverOverworld)normal).generatorSettings().value(),noise,seed);
            var vanilla=state.sampler();
            var world=net.minecraft.world.level.LevelHeightAccessor.create(-64,384);
            var sampler=RandomState.create(gen.generatorSettings().value(),noise,seed).sampler();
            for(int a=-1;a<=0;a++) for(int b=-1;b<=0;b++) {
                var network=Mainstem.basin(vanilla,a*4096,b*4096);
                arms+=verify(h,network);
                for(var seg:java.util.stream.Stream.concat(network.line.stream(),network.arms.stream()).toList()) {
                    if(Math.floor(seg.a().x()/4096)==Math.floor(seg.b().x()/4096)
                            && Math.floor(seg.a().z()/4096)==Math.floor(seg.b().z()/4096)) continue;
                    seams++;
                    int last=-1;
                    for(int t=0;t<=100;t++) {
                        var point=seg.a().mix(seg.b(),t*.01);
                        int u=(int)Math.round(point.x()),v=(int)Math.round(point.z());
                        var c=Mainstem.window(vanilla,u,v,true).cross(u,v);
                        h.assertTrue(c!=null && c.offset()<c.radius() && (last<0 || Math.abs(last-c.stage())<=1),
                                "tile seam "+seed+" "+u+" "+v);
                        last=c.stage();
                    }
                }
                for(var seg:network.arms) {
                    int x=(int)Math.round(seg.a().x()),z=(int)Math.round(seg.a().z());
                    var col=normal.getBaseColumn(x,z,world,state);
                    int y=normal.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,world,state)-1;
                    int bed=normal.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,world,state)-1;
                    h.assertTrue(col.getBlock(y).is(net.minecraft.world.level.block.Blocks.WATER)
                            && col.getBlock(y+1).isAir() && col.getBlock(bed).blocksMotion() && bed<y,
                            "tributary column "+seed+" "+x+" "+z);
                }
                var basin=Mainstem.basin(sampler,a*4096,b*4096);
                if(!basin.arms.isEmpty()) {
                    var pt=basin.arms.getFirst().a();
                    int x=(int)Math.round(pt.x()),z=(int)Math.round(pt.z());
                    var grid=new Landform(sampler,x&~15,z&~15,gen.layout);
                    var span=grid.crossing(x&15,z&15);
                    var cut=grid.column(x&15,z&15,110,62);
                    h.assertTrue(span!=null && cut.wet() && cut.water()==span.stage(),"continental tributary");
                    var site=new Quay(new net.minecraft.core.BlockPos(x,span.stage(),z),
                            net.minecraft.core.Direction.NORTH,Quay.Plan.FARM,true);
                    h.assertTrue(site.obstructs(sampler,gen.layout>=43),"farm across channel");
                    continental++;
                }
                var baseline=Mainstem.at(sampler,a*4096,b*4096);
                var r=Mainstem.at(sampler,a*4096,b*4096,true);
                h.assertTrue(r.line.isEmpty()==baseline.line.isEmpty(),"lost catchment");
                if(r.line.isEmpty()) continue;
                var before=survey(baseline);
                var after=survey(r);
                h.assertTrue(after.sharp<45 && after.straight*before.windows<before.straight*after.windows,"unnatural bend");
                if(seed==ReachTests.REPORT && a==0 && b==-1) {
                    h.assertTrue(after.clear==after.paired,"ambiguous trial");
                    h.assertTrue(r.cross(2752,-1408).stage()==74,"launch height");
                }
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
                        var shape=Mainstem.at(sampler,u,v,true).cross(u,v).cut(new Landform.Shape(Landform.Kind.BASE,120,120));
                        h.assertTrue(shape.water()-shape.floor()>=2 && Math.abs(y-shape.water())<=1,"shoal "+u+" "+v);
                        checks++;
                    }
                }
                h.assertTrue(prev==62,"sea");
                System.out.println("BOAT_PATH "+seed+" "+a+" "+b+" "+(int)r.length+" "+r.line.getFirst()+" "+r.line.getLast().b());
            }
        }
        h.assertTrue(continental>0,"missing continental tributaries");
        System.out.println("CONTINENTAL_RIVERS_OK "+continental);
        h.assertTrue(seams>0,"no boundary crossing");
        System.out.println("BASIN_CROSSINGS "+seams);
        // Force a vanilla plains village onto a known tributary. Keep the start
        // indexed at the original chunk even when the new pieces are off-centre.
        var generator=(RiverOverworld)normal;
        var fixed=RandomState.create(generator.generatorSettings().value(),noise,0L);
        var village=reg.registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.parse("minecraft:village_plains"));
        var templates=h.getLevel().getServer().getStructureManager();
        var bounds=net.minecraft.world.level.LevelHeightAccessor.create(-64,384);
        java.util.function.Function<net.minecraft.world.level.ChunkPos,net.minecraft.world.level.levelgen.structure.StructureStart> place=
                pos->village.generate(reg,generator,generator.getBiomeSource(),fixed,templates,0L,pos,0,bounds,village.biomes()::contains);
        var origin=new net.minecraft.world.level.ChunkPos(-186,-143);
        var conflict=place.apply(origin);
        h.assertTrue(conflict.isValid() && RiverOverworld.blocksRoute(conflict,fixed),"missing village fixture");
        var safe=RiverOverworld.relocate(generator,conflict,place,fixed);
        h.assertTrue(safe.isValid() && safe.getChunkPos().equals(origin) && !RiverOverworld.blocksRoute(safe,fixed),
                "village still obstructs tributary");
        System.out.println("RIVER_VILLAGE_OK pieces="+safe.getPieces().size());
        // Seed 20261231: the apron of an elevated taiga road blocked a lower stream.
        var road=new net.minecraft.world.level.levelgen.structure.BoundingBox(3610,68,-455,3625,83,-440);
        var stream=new Landform.Shape(Landform.Kind.RIVER,60,62);
        h.assertTrue(RiverOverworld.guard(stream,72,3607,-438,road,true)==stream,"road blocks adjacent water");
        h.assertTrue(!RiverOverworld.guard(stream,72,3609,-439,road,true).wet(),"missing shoulder");
        h.assertTrue(!RiverOverworld.guard(stream,72,3607,-438,road,false).wet(),"rigid foundation exposed");
        h.assertTrue(RiverOverworld.compactVillage(reg,village)!=null,"compact village codec");
        h.assertTrue(arms>0,"no tributaries");
        System.out.println("NORMAL_RIVER_OK segments="+arms);
        h.assertTrue(rivers==5,"too few routes");
        System.out.println("BOAT_CHECK "+rivers+" "+checks);
        h.succeed();
    }

    private static int verify(GameTestHelper h,Mainstem river) {
        var connected=new HashMap<Mainstem.Point,Double>();
        for(var s:river.line.reversed()) {
            h.assertTrue(s.head()>=s.tail() && s.tail()==connected.getOrDefault(s.b(),62.0),"broken trunk");
            connected.put(s.a(),s.head());
        }
        for(int i=0;i<river.arms.size();i+=2) {
            for(int j=i+1;j>=i;j--) {
                var s=river.arms.get(j);
                h.assertTrue(s.head()>=s.tail() && s.tail()==connected.getOrDefault(s.b(),-1.0),"disconnected tributary");
                connected.put(s.a(),s.head());
                for(int k=0;k<=100;k++) {
                    var p=s.a().mix(s.b(),k*.01);
                    int x=(int)Math.round(p.x()),z=(int)Math.round(p.z());
                    var shape=RiverOverworld.profile(river,x,z,110);
                    h.assertTrue(shape!=null && shape.wet(),"dry tributary "+x+" "+z);
                    var box=new net.minecraft.world.level.levelgen.structure.BoundingBox(x,shape.floor(),z,x+4,120,z+4);
                    h.assertTrue(Continents.protect(shape,110,x,z,box).kind()==Landform.Kind.BASE,"exposed structure");
                }
            }
        }
        return river.arms.size();
    }
}
