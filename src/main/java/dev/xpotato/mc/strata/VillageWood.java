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
    static void decorate(WorldGenLevel w,ChunkAccess chunk,StructureManager manager) {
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
    static void replace(WorldGenLevel w,net.minecraft.core.BlockPos p,Block b,RegionalTrees.Wood palette) {
        var old=w.getBlockState(p);
        if(!old.is(b)) return;
        var replacement=b instanceof RotatedPillarBlock?palette.log().get().defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS,old.getValue(RotatedPillarBlock.AXIS))
                :palette.planks().get().defaultBlockState();
        w.setBlock(p,replacement,2);
    }
}
