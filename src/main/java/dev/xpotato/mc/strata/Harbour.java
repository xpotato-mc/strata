package dev.xpotato.mc.strata;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Harbour extends Structure {
    static final MapCodec<Harbour> FORMAT=simpleCodec(Harbour::new);
    private static final DeferredRegister<StructureType<?>> TYPES=DeferredRegister.create(Registries.STRUCTURE_TYPE,"strata");
    private static final DeferredRegister<StructurePieceType> PIECES=DeferredRegister.create(Registries.STRUCTURE_PIECE,"strata");
    private static final Supplier<StructureType<Harbour>> TYPE=TYPES.register("harbour",()->()->FORMAT);
    static final Supplier<StructurePieceType> PIECE=PIECES.register("quay",()->Quay::new);
    static void register(IEventBus bus) { TYPES.register(bus); PIECES.register(bus); }
    Harbour(StructureSettings settings) { super(settings); }
    @Override public StructureType<?> type() { return TYPE.get(); }

    interface Survey { int bed(int across,int out); }
    // Heights relative to the top water block. No region access or chunk tickets.
    static boolean fits(Survey s) {
        if(s.bed(0,15)>-3 || s.bed(0,24)>-4) return false;
        for(int u:new int[]{-5,5}) if(s.bed(u,15)>-2 || s.bed(u,24)>-3) return false;
        for(int v:new int[]{-4,-10,-16}) for(int u:new int[]{-10,-5,0,5,10}) {
            int h=s.bed(u,v);
            if(h<0 || h>4) return false;
        }
        for(int v=0;v<=12;v+=3) {
            int h=s.bed(0,v);
            if(h>2 || h< -16 || v>=9 && h> -1) return false;
        }
        return true;
    }

    @Override public Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        if(!(c.chunkGenerator() instanceof Continents gen) || !(gen.getBiomeSource() instanceof TropicalShelf)) return Optional.empty();
        int sea=gen.getSeaLevel()-1;
        var center=c.chunkPos().getMiddleBlockPosition(sea+2);
        var sampler=c.randomState().sampler();
        double coast=Landform.single(sampler,center.getX(),center.getZ()).coast();
        if(coast<-.38 || coast>-.05) return Optional.empty();
        for(var dir:Direction.Plane.HORIZONTAL) {
            var end=center.relative(dir,24);
            var ocean=gen.getBiomeSource().getNoiseBiome(end.getX()>>2,sea>>2,end.getZ()>>2,sampler);
            if(!ocean.is(net.minecraft.tags.BiomeTags.IS_OCEAN) || ocean.equals(((TropicalShelf)gen.getBiomeSource()).reef)
                    || ocean.is(Waters.COLD.tag) && ocean.value().getBaseTemperature()<.15f) continue;
            if(!fits((u,v)->{
                var p=center.relative(dir,v).relative(dir.getClockWise(),u);
                return gen.getBaseHeight(p.getX(),p.getZ(),Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState())-1-sea;
            })) continue;
            return Optional.of(new GenerationStub(center,b->b.addPiece(new Quay(center,dir))));
        }
        return Optional.empty();
    }
}
