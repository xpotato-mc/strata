package dev.xpotato.mc.strata;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import static dev.xpotato.mc.strata.RegionalTrees.Tree;

final class VillageWood {
    private static final Block[] DETAILS={
        Blocks.OAK_STAIRS,Blocks.SPRUCE_STAIRS,Blocks.ACACIA_STAIRS,
        Blocks.OAK_SLAB,Blocks.SPRUCE_SLAB,Blocks.ACACIA_SLAB,
        Blocks.OAK_FENCE,Blocks.SPRUCE_FENCE,Blocks.ACACIA_FENCE,
        Blocks.OAK_FENCE_GATE,Blocks.SPRUCE_FENCE_GATE,Blocks.ACACIA_FENCE_GATE,
        Blocks.OAK_DOOR,Blocks.SPRUCE_DOOR,Blocks.ACACIA_DOOR,
        Blocks.OAK_TRAPDOOR,Blocks.SPRUCE_TRAPDOOR,Blocks.ACACIA_TRAPDOOR,
        Blocks.OAK_WOOD,Blocks.SPRUCE_WOOD,Blocks.ACACIA_WOOD,
        Blocks.STRIPPED_OAK_WOOD,Blocks.STRIPPED_SPRUCE_WOOD,Blocks.STRIPPED_ACACIA_WOOD,
        Blocks.STRIPPED_OAK_LOG,Blocks.STRIPPED_SPRUCE_LOG,Blocks.STRIPPED_ACACIA_LOG,Blocks.COBBLESTONE};
    static Joinery.Shape shape(Block b) {
        if(b instanceof StairBlock) return Joinery.Shape.STAIRS;
        if(b instanceof SlabBlock) return Joinery.Shape.SLAB;
        if(b instanceof FenceBlock) return Joinery.Shape.FENCE;
        if(b instanceof FenceGateBlock) return Joinery.Shape.FENCE_GATE;
        if(b instanceof DoorBlock) return Joinery.Shape.DOOR;
        if(b instanceof TrapDoorBlock) return Joinery.Shape.TRAPDOOR;
        if(b==Blocks.OAK_WOOD || b==Blocks.SPRUCE_WOOD || b==Blocks.ACACIA_WOOD) return Joinery.Shape.WOOD;
        if(b==Blocks.STRIPPED_OAK_WOOD || b==Blocks.STRIPPED_SPRUCE_WOOD || b==Blocks.STRIPPED_ACACIA_WOOD)
            return Joinery.Shape.STRIPPED_WOOD;
        return Joinery.Shape.STRIPPED;
    }
    static Tree species(Holder<Biome> biome) {
        if(biome.is(Region.MONTANE)) return Tree.SILVER_FIR;
        if(biome.is(Region.WOODS)) return Tree.EUROPEAN_BEECH;
        if(biome.is(Biomes.TAIGA) || biome.is(Biomes.SNOWY_TAIGA)) return Tree.LARCH;
        if(biome.is(Biomes.SAVANNA) || biome.is(Biomes.SAVANNA_PLATEAU)) return Tree.UMBRELLA_THORN;
        if(biome.is(Biomes.MEADOW)) return Tree.RED_PINE;

        return null;
    }
    // The centre is identical for all decorating chunks. Sample potential stands,
    // never the current (order dependent) inventory of logs around the village.
    record Choice(Tree tree,String nativeName) {}
    static Choice timber(long seed,net.minecraft.core.BlockPos center,int sea,
                       java.util.function.BiFunction<Integer,Integer,Holder<Biome>> biomes) {
        double[] share=new double[Tree.values().length];
        var local=new java.util.TreeMap<String,Double>();
        Tree best=null;
        double most=0;
        int height=Math.max(0,center.getY()-sea);
        for(int a=-2;a<=2;a++) for(int b=-2;b<=2;b++) {
            int x=center.getX()+a*40,z=center.getZ()+b*40;
            var biome=biomes.apply(x,z);
            var t=RegionalTrees.choose(biome,height,false,ForestFloor.standRoll(seed,x,z,8));
            // Native features also produce trunks. Forest stands outweigh scattered field trees.
            double weight=1/(1+.25*(a*a+b*b));
            String name=biome.is(Biomes.BIRCH_FOREST) || biome.is(Biomes.OLD_GROWTH_BIRCH_FOREST)?"birch":
                    biome.is(Biomes.DARK_FOREST)?"dark_oak":
                    biome.is(Biomes.TAIGA) || biome.is(Biomes.SNOWY_TAIGA) || biome.is(Biomes.OLD_GROWTH_SPRUCE_TAIGA)
                    || biome.is(Biomes.OLD_GROWTH_PINE_TAIGA) || biome.is(Biomes.SNOWY_PLAINS)?"spruce":
                    biome.is(Biomes.SAVANNA) || biome.is(Biomes.SAVANNA_PLATEAU)?"acacia":
                    biome.is(Biomes.FOREST) || biome.is(Biomes.FLOWER_FOREST) || biome.is(Biomes.PLAINS)
                    || biome.is(Biomes.SUNFLOWER_PLAINS)?"oak":null;
            if(name!=null) {
                double density=biome.is(Biomes.PLAINS) || biome.is(Biomes.SUNFLOWER_PLAINS)?.18:
                        biome.is(Biomes.SNOWY_PLAINS)?.12:name.equals("acacia")?.38:1.1;
                local.merge(name,density*weight,Double::sum);
            }
            if(t==null) continue;
            double value=share[t.ordinal()]+=ForestFloor.density(seed,x,z)*Ecotones.canopyChance(biome,height)/(1+.25*(a*a+b*b));
            if(value>most) { most=value; best=t; }
        }
        String nativeName=null;
        for(var entry:local.entrySet()) if(entry.getValue()>most) {
            most=entry.getValue();
            nativeName=entry.getKey();
        }
        return nativeName!=null?new Choice(null,nativeName):new Choice(best,null);
    }
    static Block nativePart(Block b,String name) {
        var blocks=net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        String path=blocks.getKey(b).getPath().replaceFirst("^(stripped_)?(oak|spruce|acacia)_","$1"+name+"_");
        return blocks.getOptional(ResourceLocation.withDefaultNamespace(path)).orElse(b);
    }
    static void nativeParts(WorldGenLevel w,PoolElementStructurePiece piece,
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate model,
            StructurePlaceSettings settings,net.minecraft.world.level.ChunkPos pos,String name) {
        for(Block source:NATIVE) {
            if(source!=Blocks.JIGSAW && nativePart(source,name)==source) continue;
            for(var info:model.filterBlocks(piece.getPosition(),settings,source)) {
                var p=info.pos();
                if((p.getX()>>4)!=pos.x || (p.getZ()>>4)!=pos.z) continue;
                var old=w.getBlockState(p);
                if(source==Blocks.JIGSAW) {
                    if(info.nbt()==null || !NATIVE.contains(old.getBlock()) ||
                       !info.nbt().getString("final_state").split("\\[",2)[0].equals(
                       net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(old.getBlock()).toString())) continue;
                } else if(!old.is(source)) continue;
                var target=nativePart(old.getBlock(),name);
                if(target!=old.getBlock()) w.setBlock(p,target.withPropertiesOf(old),18);
            }
        }
    }
    private static final java.util.Set<Block> NATIVE=new java.util.LinkedHashSet<>(java.util.List.of(DETAILS));
    static {
        NATIVE.remove(Blocks.COBBLESTONE);
        java.util.Collections.addAll(NATIVE,Blocks.OAK_LOG,Blocks.SPRUCE_LOG,Blocks.ACACIA_LOG,
                Blocks.OAK_PLANKS,Blocks.SPRUCE_PLANKS,Blocks.ACACIA_PLANKS,Blocks.JIGSAW);
    }
    static boolean civic(ResourceLocation id) {
        return id!=null && id.getNamespace().equals("minecraft") &&
                id.getPath().matches("village/(plains|taiga|snowy|savanna|desert)/(town_centers/[^/]+|[^/]*lamp[^/]*|[^/]*stall[^/]*)");
    }
    static boolean house(ResourceLocation id) {
        if(id==null || !id.getNamespace().equals("minecraft")) return false;
        return id.getPath().matches("village/(plains|taiga|snowy|savanna)/houses/[^/]+");
    }
    static ResourceLocation template(StructurePieceSerializationContext ctx,PoolElementStructurePiece piece) {
        if(!(piece.getElement() instanceof net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement)) return null;
        var tag=piece.createTag(ctx).getCompound("pool_element");
        return ResourceLocation.tryParse(tag.getString("location"));
    }
    static void decorate(WorldGenLevel w,ChunkAccess chunk,StructureManager manager,boolean extended,boolean support) {
        boolean regional=RiverNavigation.LOCAL_WOOD.get();
        if(!regional && !support) return;
        var registry=w.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var pos=chunk.getPos();
        for(var structure:chunk.getAllReferences().keySet()) {
            var key=registry.getKey(structure);
            if(key==null || !key.getNamespace().equals("minecraft") || !key.getPath().startsWith("village_")) continue;
            var ctx=StructurePieceSerializationContext.fromLevel(w.getLevel());
            for(var start:manager.startsForStructure(pos,s->s==structure)) {
                var center=start.getPieces().getFirst().getBoundingBox().getCenter();
                var src=w.getLevel().getChunkSource();
                var choice=regional?timber(w.getSeed(),center,src.getGenerator().getSeaLevel(),
                        (x,z)->src.getGenerator().getBiomeSource().getNoiseBiome(x>>2,center.getY()>>2,z>>2,
                                src.randomState().sampler())):null;
                var wood=choice==null?null:choice.tree();
                if(choice==null && !support) continue;
                for(var part:start.getPieces()) {
                    if(!(part instanceof PoolElementStructurePiece piece) || !piece.getBoundingBox().intersects(
                            pos.getMinBlockX(),pos.getMinBlockZ(),pos.getMaxBlockX(),pos.getMaxBlockZ())) continue;
                    var id=template(ctx,piece);
                    boolean house=house(id);
                    if(!house && !civic(id) && !(support && id!=null && id.getNamespace().equals("minecraft")
                            && id.getPath().startsWith("village/desert/houses/"))) continue;
                    var model=w.getLevel().getStructureManager().get(id).orElse(null);
                    if(model==null) continue;
                    var settings=new StructurePlaceSettings().setRotation(piece.getRotation()).setBoundingBox(piece.getBoundingBox());
                    if(support && !civic(id)) {
                        boolean farm=id.getPath().contains("farm");
                        for(var material:BASES) for(var info:model.filterBlocks(piece.getPosition(),settings,material)) {
                            var p=info.pos();
                            if((p.getX()>>4)!=pos.x || (p.getZ()>>4)!=pos.z
                                    || p.getY()>piece.getBoundingBox().minY()+2) continue;
                            var placed=w.getBlockState(p);
                            if(placed.is(material) || material==Blocks.JIGSAW && placed.is(net.minecraft.tags.BlockTags.LOGS))
                                found(w,p,farm);
                        }
                    }
                    if(choice!=null && choice.nativeName()!=null) nativeParts(w,piece,model,settings,pos,choice.nativeName());
                    if(wood==null) continue;
                    var palette=RegionalTrees.WOODS.get(wood);
                    // A jigsaw connector becomes a real floor tile during placement.
                    for(var info:model.filterBlocks(piece.getPosition(),settings,Blocks.JIGSAW)) {
                        var p=info.pos();
                        if((p.getX()>>4)==pos.x && (p.getZ()>>4)==pos.z)
                            connector(w,p,info.nbt(),palette,extended?wood:null);
                    }
                    if(extended) {
                        var parts=Joinery.sets.get(wood.id);
                        var stone=center.getY()>=100?Blocks.POLISHED_GRANITE:wood==Tree.LARCH?Blocks.POLISHED_ANDESITE:Blocks.COBBLESTONE;
                        for(Block original:DETAILS) {
                            if(original==Blocks.COBBLESTONE && (!house || stone==original)) continue;
                            for(var info:model.filterBlocks(piece.getPosition(),settings,original)) {
                                var p=info.pos();
                                if((p.getX()>>4)!=pos.x || (p.getZ()>>4)!=pos.z) continue;
                                var old=w.getBlockState(p);
                                if(!old.is(original)) continue;
                                var target=original==Blocks.COBBLESTONE?stone:parts.get(shape(original)).get();
                                if(original instanceof DoorBlock) {
                                    if(old.getValue(DoorBlock.HALF)!=net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) continue;
                                    var upper=w.getBlockState(p.above());
                                    if(!upper.is(original) || upper.getValue(DoorBlock.HALF)!=net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) continue;
                                    w.setBlock(p.above(),target.withPropertiesOf(upper),18);
                                }
                                w.setBlock(p,target.withPropertiesOf(old),18);
                            }
                        }
                    }
                    for(Block b:new Block[]{Blocks.OAK_LOG,Blocks.SPRUCE_LOG,Blocks.ACACIA_LOG,
                            Blocks.OAK_PLANKS,Blocks.SPRUCE_PLANKS,Blocks.ACACIA_PLANKS}) {
                        for(var info:model.filterBlocks(piece.getPosition(),settings,b)) {
                            var p=info.pos();
                            if((p.getX()>>4)!=pos.x || (p.getZ()>>4)!=pos.z) continue;
                            replace(w,p,b,palette);
                        }
                    }
                }
            }
        }
    }
    private static final Block[] BASES={Blocks.OAK_LOG,Blocks.SPRUCE_LOG,Blocks.ACACIA_LOG,Blocks.JIGSAW,
            Blocks.OAK_PLANKS,Blocks.SPRUCE_PLANKS,Blocks.ACACIA_PLANKS,Blocks.COBBLESTONE,Blocks.MOSSY_COBBLESTONE,
            Blocks.FARMLAND,Blocks.DIRT,Blocks.GRASS_BLOCK,Blocks.SANDSTONE,Blocks.CUT_SANDSTONE,Blocks.STRIPPED_SPRUCE_WOOD};
    // Validate a short gap completely before filling it. No work under streets, bridges or deep caverns.
    static void found(WorldGenLevel w,net.minecraft.core.BlockPos p,boolean farm) {
        int depth=1;
        for(;depth<=7;depth++) {
            var q=p.below(depth);
            if(w.isOutsideBuildHeight(q)) return;
            var s=w.getBlockState(q);
            if(s.is(Blocks.DIRT_PATH) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.FARMLAND)) {
                if(!s.is(Blocks.FARMLAND)) w.setBlock(q,Blocks.DIRT.defaultBlockState(),2);
                break;
            }
            if(s.isFaceSturdy(w,q,net.minecraft.core.Direction.UP) && !s.is(net.minecraft.tags.BlockTags.LEAVES)) break;
            if(!s.isAir() && !s.is(Blocks.SHORT_GRASS) && !s.is(Blocks.TALL_GRASS) && !s.is(Blocks.SNOW)) return;
        }
        if(depth>7) return;
        for(int i=depth-1;i>0;i--) w.setBlock(p.below(i),(farm?Blocks.DIRT:Blocks.COBBLESTONE).defaultBlockState(),2);
    }
    static void connector(WorldGenLevel w,net.minecraft.core.BlockPos p,net.minecraft.nbt.CompoundTag tag,
                          RegionalTrees.Wood palette,Tree wood) {
        if(tag==null) return;
        var name=tag.getString("final_state").split("\\[",2)[0];
        var old=w.getBlockState(p);
        if(!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(old.getBlock()).toString().equals(name)) return;
        if(old.is(Blocks.OAK_LOG) || old.is(Blocks.SPRUCE_LOG) || old.is(Blocks.ACACIA_LOG)
                || old.is(Blocks.OAK_PLANKS) || old.is(Blocks.SPRUCE_PLANKS) || old.is(Blocks.ACACIA_PLANKS))
            replace(w,p,old.getBlock(),palette);
        else if(wood!=null) for(var b:DETAILS) if(old.is(b) && (b instanceof StairBlock || b instanceof FenceBlock || b instanceof SlabBlock || b instanceof RotatedPillarBlock)) {
            w.setBlock(p,Joinery.sets.get(wood.id).get(shape(b)).get().withPropertiesOf(old),18);
            break;
        }
    }
    static void replace(WorldGenLevel w,net.minecraft.core.BlockPos p,Block b,RegionalTrees.Wood palette) {
        var old=w.getBlockState(p);
        if(!old.is(b)) return;
        var replacement=b instanceof RotatedPillarBlock?palette.log().get().defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS,old.getValue(RotatedPillarBlock.AXIS))
                :palette.planks().get().defaultBlockState();
        w.setBlock(p,replacement,2);
    }
}
