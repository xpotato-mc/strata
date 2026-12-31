package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class RegionTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void regions(GameTestHelper h) {

        var w=h.getLevel();
        var p=new ChunkPos(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(w.getMaxBuildHeight()-75).west(4);
        var volume=BlockPos.betweenClosed(p.offset(-3,-6,-5),p.offset(10,6,5));
        for(var at:volume) h.assertTrue(w.isEmptyBlock(at),"empty space");
        try {
            h.assertTrue(Hamlet.plan(9,103,true,0)==Quay.Plan.MINING && Hamlet.plan(9,84,false,.3)==Quay.Plan.MINING
                    && Hamlet.plan(8,103,true,.3)==Quay.Plan.HIGHLAND && Hamlet.plan(9,76,true,.5)==Quay.Plan.FARM,"mining sites");
            CarpentryTests.check(h,p);
            MasonryTests.check(h);
            h.assertTrue(Joinery.sets.size()==14,"building families");
            for(var set:Joinery.sets.values()) {
                h.assertTrue(set.size()==14,"building shapes");
                for(var e:set.entrySet()) h.assertTrue((e.getKey().ordinal()>Joinery.Shape.STRIPPED.ordinal() || VillageWood.shape(e.getValue().get())==e.getKey())
                        && e.getValue().get().asItem()!=net.minecraft.world.item.Items.AIR,"building item "+e.getKey());
            }
            for(var set:Joinery.sets.values()) {
                var axisKey=net.minecraft.world.level.block.RotatedPillarBlock.AXIS;
                var wood=set.get(Joinery.Shape.WOOD).get().defaultBlockState().setValue(axisKey,Direction.Axis.X);
                var bare=Joinery.strip(wood);
                h.assertTrue(bare.is(set.get(Joinery.Shape.STRIPPED_WOOD).get()) && bare.getValue(axisKey)==Direction.Axis.X,"wood strip");
                for(var part:set.values()) h.assertTrue(w.getRecipeManager().byKey(
                    net.minecraft.resources.ResourceLocation.parse("strata:"+
                     net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(part.get()).getPath()+
                     (part==set.get(Joinery.Shape.STRIPPED)?"_planks":""))).isPresent(),"recipe "+part.get());
            }
            var stairs=Blocks.OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING,Direction.WEST);
            var replacement=Joinery.sets.get("sugi").get(Joinery.Shape.STAIRS).get().withPropertiesOf(stairs);
            h.assertTrue(replacement.getValue(net.minecraft.world.level.block.StairBlock.FACING)==Direction.WEST,"stair direction");
            var plains=w.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                    .getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
            var seen=new java.util.HashSet<VillageWood.Choice>();
            for(int i=-8;i<8;i++) {
                var site=new BlockPos(i*384,74,128);
                var tree=VillageWood.timber(42,site,63,(x,z)->plains);
                h.assertTrue(tree!=null && tree.equals(VillageWood.timber(42,site,63,(x,z)->plains)),"stand selection");
                seen.add(tree);
            }
            h.assertTrue(seen.size()>=2,"uniform plains wood");
            var forest=w.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getHolderOrThrow(net.minecraft.world.level.biome.Biomes.FOREST);
            h.assertTrue("oak".equals(VillageWood.timber(42,p,63,(x,z)->forest).nativeName()),"oak forest");
            h.assertTrue(VillageWood.nativePart(Blocks.STRIPPED_SPRUCE_LOG,"oak")==Blocks.STRIPPED_OAK_LOG,"native stripped log");
            for(String key:new String[]{"plains_lamp_1","town_centers/plains_meeting_point_2"}) {
                var id=net.minecraft.resources.ResourceLocation.parse("minecraft:village/plains/"+key);
                var template=w.getStructureManager().get(id).orElseThrow();
                var settings=new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings();
                h.assertTrue(VillageWood.civic(id) && !template.filterBlocks(p,settings,Blocks.OAK_FENCE).isEmpty(),"civic "+id);
            }
            h.assertTrue(VillageWood.shape(Blocks.STRIPPED_OAK_WOOD)==Joinery.Shape.STRIPPED_WOOD,"lamp cap");
            System.out.println("VILLAGE_TIMBER_OK distinct="+seen.size());
            var local=RegionalTrees.WOODS.get(RegionalTrees.Tree.SUGI);
            var house=w.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(
                    "minecraft:village/plains/houses/plains_small_house_1")).orElseThrow();
            int tiles=0;
            for(var info:house.filterBlocks(p,new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),Blocks.JIGSAW)) {
                if(info.nbt()==null || !"minecraft:oak_planks".equals(info.nbt().getString("final_state"))) continue;
                w.setBlock(p,Blocks.OAK_PLANKS.defaultBlockState(),2);
                VillageWood.connector(w,p,info.nbt(),local,RegionalTrees.Tree.SUGI);
                h.assertTrue(w.getBlockState(p).is(local.planks().get()),"connector floor");
                tiles++;
            }
            h.assertTrue(tiles>0,"missing floor fixture");
            var axis=net.minecraft.world.level.block.RotatedPillarBlock.AXIS;
            w.setBlock(p,Blocks.OAK_LOG.defaultBlockState().setValue(axis,Direction.Axis.X),2);
            int frames=0;
            for(String size:new String[]{"small","large"}) {
                var farm=w.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(
                        "minecraft:village/plains/houses/plains_"+size+"_farm_1")).orElseThrow();
                for(var part:farm.filterBlocks(p,new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),Blocks.JIGSAW)) {
                    w.setBlock(p,Blocks.OAK_LOG.defaultBlockState().setValue(axis,Direction.Axis.X),2);
                    VillageWood.connector(w,p,part.nbt(),local,RegionalTrees.Tree.SUGI);
                    h.assertTrue(w.getBlockState(p).is(local.log().get()) && w.getBlockState(p).getValue(axis)==Direction.Axis.X,"farm frame");
                    frames++;
                }
            }
            h.assertTrue(frames>=2,"farm fixture");
            w.setBlock(p.below(4),Blocks.DIRT_PATH.defaultBlockState(),2);
            VillageWood.found(w,p,true);
            for(int i=1;i<=4;i++) {
                h.assertTrue(w.getBlockState(p.below(i)).is(Blocks.DIRT),"unsupported field");
                w.removeBlock(p.below(i),false);
            }
            VillageWood.found(w,p,false);
            h.assertTrue(w.isEmptyBlock(p.below()),"deep pier");
            System.out.println("FARM_FRAME_OK frames="+frames);
            w.setBlock(p,Blocks.OAK_LOG.defaultBlockState().setValue(axis,Direction.Axis.X),2);
            var peeled=Joinery.strip(local.log().get().defaultBlockState().setValue(axis,Direction.Axis.Z));
            h.assertTrue(peeled.is(Joinery.sets.get("sugi").get(Joinery.Shape.STRIPPED).get()) && peeled.getValue(axis)==Direction.Axis.Z,"strip");
            VillageWood.replace(w,p,Blocks.OAK_LOG,local);
            h.assertTrue(w.getBlockState(p).is(local.log().get()) && w.getBlockState(p).getValue(axis)==Direction.Axis.X,"local log axis");
            w.setBlock(p,Blocks.OAK_PLANKS.defaultBlockState(),2);
            VillageWood.replace(w,p,Blocks.OAK_PLANKS,local);
            h.assertTrue(w.getBlockState(p).is(local.planks().get()),"local planks");
            w.setBlock(p,Blocks.STONE.defaultBlockState(),2);
            VillageWood.replace(w,p,Blocks.OAK_PLANKS,local);
            h.assertTrue(w.getBlockState(p).is(Blocks.STONE),"preserve replacement");
            w.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            var beam=p.above(2);
            var box=net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(p.west(),beam.east().south(3));
            int x0=p.getX()&~15,z0=p.getZ()&~15;
            for(int a=-1;a<=1;a++) {
                w.setBlock(beam.east(a),Blocks.OAK_PLANKS.defaultBlockState(),2);
                if(a!=0) w.setBlock(beam.east(a).below(),Blocks.OAK_FENCE.defaultBlockState(),2);
            }
            h.assertTrue(!MineTimbers.mark(w,box,x0,z0),"no false marker");
            w.setBlock(p.east(2),Blocks.IRON_ORE.defaultBlockState(),2);
            h.assertTrue(MineTimbers.mark(w,box,x0,z0) && w.getBlockState(beam).is(Blocks.STRIPPED_DARK_OAK_LOG)
                    && w.getBlockState(p.east(2)).is(Blocks.IRON_ORE),"ore marker");
            h.assertTrue(!MineTimbers.mark(w,box,x0,z0),"already marked");
            h.assertTrue(MarineSites.fits(MarineSites.Kind.BEACH,-2,-4,3)
                    && !MarineSites.fits(MarineSites.Kind.BEACH,-2,-4,0)
                    && MarineSites.fits(MarineSites.Kind.WRECK,40,38,42)
                    && !MarineSites.fits(MarineSites.Kind.WRECK,40,20,42)
                    && !MarineSites.fits(MarineSites.Kind.WARM,40,38,42)
                    && MarineSites.fits(MarineSites.Kind.COLD,40,38,42)
                    && MarineSites.kind(net.minecraft.resources.ResourceLocation.parse("other:shipwreck"))==null,"marine sites");
            for(var at:volume) w.setBlock(at,Blocks.STONE.defaultBlockState(),2);
            for(int y=0;y<=1;y++) {
                w.setBlock(p.above(y),Blocks.CAVE_AIR.defaultBlockState(),2);
                w.setBlock(p.east(3).above(y),Blocks.IRON_ORE.defaultBlockState(),2);
            }
            for(var block:java.util.List.of(Blocks.WATER,Blocks.IRON_ORE,Blocks.OAK_PLANKS)) {
                w.setBlock(p.east(2),block.defaultBlockState(),2);
                h.assertTrue(!MineTimbers.drift(w,p,Direction.EAST) && w.getBlockState(p.east()).is(Blocks.STONE),"intact drift");
            }
            w.setBlock(p.east(2),Blocks.STONE.defaultBlockState(),2);
            h.assertTrue(MineTimbers.drift(w,p,Direction.EAST) && w.getBlockState(p.east(2).above()).isAir()
                    && w.getBlockState(p.east(3)).is(Blocks.IRON_ORE),"ore face");
            ProspectTests.check(h,p);
            for(var k:Wildlife.Species.values()) {
                var mob=k.type.get().create(w);
                h.assertTrue(mob!=null && mob.canBreatheUnderwater()==(k.marine() || k.shore()),"air "+k);
                mob.discard();
            }
            for(var f:Fittings.values()) {
                var state=f.face(Direction.EAST);
                h.assertTrue(!state.hasBlockEntity() && !state.isRandomlyTicking() && !state.isSignalSource(),"passive "+f);
            }
            for(boolean mine:new boolean[]{true,false}) {
                for(var at:volume) w.setBlock(at,Blocks.STONE.defaultBlockState(),2);
                w.setBlock(p.west(),Blocks.AIR.defaultBlockState(),2);
                w.setBlock(p.west().above(),Blocks.AIR.defaultBlockState(),2);
                for(var obstacle:java.util.List.of(Blocks.WATER,Blocks.IRON_ORE,Blocks.SPRUCE_PLANKS)) {
                    w.setBlock(p.east(2),obstacle.defaultBlockState(),2);
                    h.assertTrue(!Underground.carve(w,p,Direction.EAST,mine) && w.getBlockState(p).is(Blocks.STONE),"protected "+obstacle);
                }
                w.setBlock(p.east(2),Blocks.STONE.defaultBlockState(),2);
                var roof=p.east(10).south(5).above(6);
                for(var obstacle:java.util.List.of(Blocks.WATER,Blocks.IRON_ORE,Blocks.SPRUCE_PLANKS)) {
                    w.setBlock(roof,obstacle.defaultBlockState(),2);
                    h.assertTrue(!Underground.hall(w,p,Direction.EAST,mine) && w.getBlockState(p).is(Blocks.STONE),"shell "+obstacle);
                }
                w.setBlock(roof,Blocks.STONE.defaultBlockState(),2);
                h.assertTrue(Underground.hall(w,p,Direction.EAST,mine),"hall");
                var base=p.east(7);
                w.setBlock(base.below(2),Blocks.GOLD_ORE.defaultBlockState(),2);
                h.assertTrue(!Underground.annex(w,p,Direction.EAST,mine) && w.getBlockState(base.below(2)).is(Blocks.GOLD_ORE),"annex ore");
                w.setBlock(base.below(2),Blocks.STONE.defaultBlockState(),2);
                h.assertTrue(Underground.annex(w,p,Direction.EAST,mine),"annex");
                h.assertTrue(mine?w.getBlockState(base.south().below(5)).is(Blocks.LADDER)
                        :w.getBlockState(base.below()).is(Blocks.WATER),"landing or pool");
                if(mine) {
                    var stop=p.east(3).below(5);
                    w.setBlock(stop,Blocks.GOLD_ORE.defaultBlockState(),2);
                    h.assertTrue(!Underground.lowerLevel(w,p,Direction.EAST) && w.getBlockState(stop).is(Blocks.GOLD_ORE),"protected lower level");
                    w.setBlock(stop,Blocks.STONE.defaultBlockState(),2);
                    h.assertTrue(Underground.lowerLevel(w,p,Direction.EAST) && w.getBlockState(stop).is(Blocks.RAIL),"lower rail");
                } else {
                    var floor=p.east(3).below(2);
                    w.setBlock(floor,Blocks.AIR.defaultBlockState(),2);
                    h.assertTrue(!Springs.runnel(w,p,Direction.EAST) && w.getBlockState(floor.above()).is(Blocks.CALCITE),"dry breach");
                    w.setBlock(floor,Blocks.STONE.defaultBlockState(),2);
                    h.assertTrue(Springs.runnel(w,p,Direction.EAST) && w.getBlockState(floor.above()).is(Blocks.WATER),"karst stream");
                    var seal=base.below(4);
                    w.setBlock(seal,Blocks.AIR.defaultBlockState(),2);
                    h.assertTrue(!Springs.karst(w,p,Direction.EAST) && !w.getBlockState(base.below(2)).is(Blocks.WATER),"unsealed pool");
                    w.setBlock(seal,Blocks.STONE.defaultBlockState(),2);
                    h.assertTrue(Springs.karst(w,p,Direction.EAST) && w.getBlockState(base.below(3)).is(Blocks.WATER)
                            && w.getBlockState(p.east(9).below()).is(Blocks.WATER),"deep karst spring");
                    Underground.decorate(w,p,Direction.EAST,false);
                    h.assertTrue(w.getBlockState(p.east(4).south(3).above(3)).is(Blocks.POINTED_DRIPSTONE),"karst");
                    Underground.decorate(w,p,Direction.EAST,true);
                    h.assertTrue(w.getBlockState(p.east(6).north(3).above()).is(Blocks.BASALT),"volcanic");
                }
                h.assertTrue(w.getBlockState(p.east(5).above(4)).isAir() &&
                        w.getBlockState(p.east(6).south(4)).is(mine?Blocks.DARK_OAK_LOG:Blocks.CAVE_AIR),"vault");
                for(var at:volume) w.setBlock(at,Blocks.STONE.defaultBlockState(),2);
                w.setBlock(p.west(),Blocks.AIR.defaultBlockState(),2);
                w.setBlock(p.west().above(),Blocks.AIR.defaultBlockState(),2);
                h.assertTrue(Underground.carve(w,p,Direction.EAST,mine),"excavate");
                h.assertTrue(mine?w.getBlockState(p.east(2)).is(Blocks.RAIL):w.getBlockState(p.below()).is(Blocks.CALCITE),"lining");
            }
            var spring=p.east(4);
            for(var at:volume) w.setBlock(at,(at.getY()>p.getY()?Blocks.AIR:Blocks.STONE).defaultBlockState(),2);
            w.setBlock(spring.below(),Blocks.IRON_ORE.defaultBlockState(),2);
            h.assertTrue(!Springs.pool(w,spring) && w.getBlockState(spring).is(Blocks.STONE),"spring ore");
            w.setBlock(spring.below(),Blocks.STONE.defaultBlockState(),2);
            h.assertTrue(Springs.pool(w,spring) && w.getBlockState(spring.below()).is(Strata.SINTER.get())
                    && w.getBlockState(spring.east(2)).is(Blocks.WATER)
                    && w.getBlockState(spring.east(3)).is(Blocks.SMOOTH_BASALT),"thermal bowl");
            for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++) if(x*x+z*z<=10)
                h.assertTrue(!Prospect.bare(w,spring.offset(x,0,z)),"outcrop must preserve spring rim");
            for(int i=0;i<=4;i++) w.setBlock(p.above(i),Blocks.WATER.defaultBlockState(),2);
            w.setBlock(p.below(),Blocks.GRAVEL.defaultBlockState(),2);
            h.assertTrue(Underground.chimney(w,p) && w.getBlockState(p.above(4)).is(Blocks.WATER),"vent");
            h.assertTrue(Harbour.capital((u,v)->v<0?2:-8)
                    && !Harbour.capital((u,v)->v< -30?9:v<0?2:-8)
                    && !Harbour.capital((u,v)->v<0?2:-1),"backshore and breakwater");
            var s=new Landform.Shape(Landform.Kind.SEA,40,62);
            var ria=Region.inlet(new Landform.Point(-.32,0,0),s,62);
            var fjord=Region.inlet(new Landform.Point(-.32,-.8,0),s,62);
            h.assertTrue(fjord.floor()<ria.floor() && ria.floor()<40 && fjord.water()==62,"inlets");
            var hill=new Landform.Shape(Landform.Kind.BASE,76,76);
            var bay=Region.inlet(new Landform.Point(-.17,0,.49),hill,62);
            var valley=Region.inlet(new Landform.Point(-.17,-.6,.49),hill,62);
            h.assertTrue(bay.wet() && valley.floor()<bay.floor() && valley.water()==62,"flooded coastline");
            h.assertTrue(Region.inlet(new Landform.Point(-.17,-.6,.8),hill,62).equals(hill),"headland");
            h.assertTrue(Harbour.city((u,v)->v<0?2:-8) && !Harbour.city((u,v)->v<0?2:-3),"port basin");
        } finally {
            for(var at:volume) w.setBlock(at,Blocks.AIR.defaultBlockState(),2);
        }
        com.mojang.logging.LogUtils.getLogger().info("STRATA_REGIONS_OK");
        h.succeed();
    }
}
