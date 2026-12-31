package dev.xpotato.mc.strata;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureStart;

final class MarineSites {
    enum Kind { WRECK, BEACH, WARM, COLD }
    static Kind kind(ResourceLocation id) {
        if(id==null || !id.getNamespace().equals("minecraft")) return null;
        return switch(id.getPath()) {
            case "shipwreck" -> Kind.WRECK;
            case "shipwreck_beached" -> Kind.BEACH;
            case "ocean_ruin_warm" -> Kind.WARM;
            case "ocean_ruin_cold" -> Kind.COLD;
            default -> null;
        };
    }

    // Positive depths are submerged. Retain some deep wrecks and cold ruins.
    static boolean fits(Kind site,int center,int low,int high) {
        return switch(site) {
            case BEACH -> center>=-4 && center<=3 && low>=-6 && high>=1 && high-low<=12;
            case WRECK -> center>=3 && center<=96 && low>=0 && high-low<=16;
            case WARM -> center>=3 && center<=32 && low>=1 && high-low<=9;
            case COLD -> center>=4 && center<=96 && low>=1 && high-low<=12;
        };
    }

    // Before references are assembled. Never remove pieces during decoration.
    static void filter(Continents g,RegistryAccess access,RandomState state,ChunkAccess chunk) {
        if(chunk.getAllStarts().isEmpty()) return;
        var registry=access.registryOrThrow(Registries.STRUCTURE);
        for(var start:java.util.List.copyOf(chunk.getAllStarts().values())) {
            if(!start.isValid()) continue;
            var site=kind(registry.getKey(start.getStructure()));
            if(site==null) continue;
            var center=start.getPieces().getFirst().getBoundingBox().getCenter();
            int x=center.getX(),z=center.getZ();
            int depth=depth(g,state,chunk,x,z),lo=depth,hi=depth;
            for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                int v=depth(g,state,chunk,x+d.getStepX()*6,z+d.getStepZ()*6);
                lo=Math.min(lo,v);
                hi=Math.max(hi,v);
            }
            if(g.layout>=36) for(var part:start.getPieces()) {
                var q=part.getBoundingBox();
                for(int a:new int[]{q.minX(),q.maxX()}) for(int b:new int[]{q.minZ(),q.maxZ()}) {
                    int v=depth(g,state,chunk,a,b);
                    lo=Math.min(lo,v); hi=Math.max(hi,v);
                }
            }
            if(!fits(site,depth,lo,hi))
                chunk.setStartForStructure(start.getStructure(),StructureStart.INVALID_START);
        }
    }
    private static int depth(Continents g,RandomState state,ChunkAccess chunk,int x,int z) {
        return g.getSeaLevel()-g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,chunk,state);
    }
}
