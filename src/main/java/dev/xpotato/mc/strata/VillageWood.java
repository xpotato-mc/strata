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
import net.minecraft.world.level.levelgen.structure.pools.LegacySinglePoolElement;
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
        Blocks.STRIPPED_OAK_LOG,Blocks.STRIPPED_SPRUCE_LOG,Blocks.STRIPPED_ACACIA_LOG,Blocks.COBBLESTONE};
    static Joinery.Shape shape(Block b) {
        if(b instanceof StairBlock) return Joinery.Shape.STAIRS;
        if(b instanceof SlabBlock) return Joinery.Shape.SLAB;
        if(b instanceof FenceBlock) return Joinery.Shape.FENCE;
        if(b instanceof FenceGateBlock) return Joinery.Shape.FENCE_GATE;
        if(b instanceof DoorBlock) return Joinery.Shape.DOOR;
        if(b instanceof TrapDoorBlock) return Joinery.Shape.TRAPDOOR;
        return Joinery.Shape.STRIPPED;
    }
    static Tree species(Holder<Biome> biome) {
        if(biome.is(Region.MONTANE)) return Tree.SILVER_FIR;
        if(biome.is(Region.WOODS)) return Tree.EUROPEAN_BEECH;
        if(biome.is(Biomes.TAIGA) || biome.is(Biomes.SNOWY_TAIGA)) return Tree.LARCH;
        if(biome.is(Biomes.SAVANNA) || biome.is(Biomes.SAVANNA_PLATEAU)) return Tree.UMBRELLA_THORN;
        if(biome.is(Biomes.MEADOW)) return Tree.RED_PINE;
        if(biome.is(Biomes.PLAINS) || biome.is(Biomes.SUNFLOWER_PLAINS)) return Tree.SUGI;
        return null;
    }
    static boolean house(ResourceLocation id) {
        if(id==null || !id.getNamespace().equals("minecraft")) return false;
        return id.getPath().matches("village/(plains|taiga|snowy|savanna)/houses/[^/]+");
    }
    static ResourceLocation template(StructurePieceSerializationContext ctx,PoolElementStructurePiece piece) {
        if(piece.getElement().getClass()!=LegacySinglePoolElement.class) return null;
        var tag=piece.createTag(ctx).getCompound("pool_element");
        return ResourceLocation.tryParse(tag.getString("location"));
    }
    static void decorate(WorldGenLevel w,ChunkAccess chunk,StructureManager manager,boolean extended) {
        var registry=w.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var pos=chunk.getPos();
        for(var structure:chunk.getAllReferences().keySet()) {
            var key=registry.getKey(structure);
            if(key==null || !key.getNamespace().equals("minecraft") || !key.getPath().startsWith("village_")) continue;
            var ctx=StructurePieceSerializationContext.fromLevel(w.getLevel());
            for(var start:manager.startsForStructure(pos,s->s==structure)) {
                var center=start.getPieces().getFirst().getBoundingBox().getCenter();
                var src=w.getLevel().getChunkSource();
                var wood=species(src.getGenerator().getBiomeSource().getNoiseBiome(center.getX()>>2,
                        center.getY()>>2,center.getZ()>>2,src.randomState().sampler()));
                if(wood==null) continue;
                for(var part:start.getPieces()) {
                    if(!(part instanceof PoolElementStructurePiece piece) || !piece.getBoundingBox().intersects(
                            pos.getMinBlockX(),pos.getMinBlockZ(),pos.getMaxBlockX(),pos.getMaxBlockZ())) continue;
                    var id=template(ctx,piece);
                    if(!house(id)) continue;
                    var model=w.getLevel().getStructureManager().get(id).orElse(null);
                    if(model==null) continue;
                    var settings=new StructurePlaceSettings().setRotation(piece.getRotation()).setBoundingBox(piece.getBoundingBox());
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
                            if(original==Blocks.COBBLESTONE && stone==original) continue;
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
    static void connector(WorldGenLevel w,net.minecraft.core.BlockPos p,net.minecraft.nbt.CompoundTag tag,
                          RegionalTrees.Wood palette,Tree wood) {
        if(tag==null) return;
        var name=tag.getString("final_state").split("\\[",2)[0];
        var old=w.getBlockState(p);
        if(!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(old.getBlock()).toString().equals(name)) return;
        if(old.is(Blocks.OAK_PLANKS) || old.is(Blocks.SPRUCE_PLANKS) || old.is(Blocks.ACACIA_PLANKS))
            replace(w,p,old.getBlock(),palette);
        else if(wood!=null) for(var b:DETAILS) if(old.is(b) && (b instanceof StairBlock || b instanceof FenceBlock || b instanceof SlabBlock)) {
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
