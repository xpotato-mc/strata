package dev.xpotato.mc.strata;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;

final class Hamlet extends Structure {
    static final com.mojang.serialization.MapCodec<Hamlet> FORMAT=simpleCodec(Hamlet::new);
    Hamlet(StructureSettings settings) { super(settings); }
    static Quay.Plan plan(int layout,int y,boolean montane,double fault) {
        if(layout>=9 && y>=80 && (fault>.18 || montane && y>=100)) return Quay.Plan.MINING;
        return y>=92?Quay.Plan.HIGHLAND:Quay.Plan.FARM;
    }
    static Quay.Plan district(Quay.Plan base,int y,Geology zone,boolean rich) {
        if(y>=68 && zone!=null && rich) return Quay.Plan.MINING;
        return base;
    }
    private static boolean wingsFit(GenerationContext c,Continents g,BlockPos center,Direction d,int y) {
        for(int sign:new int[]{-1,1}) for(int u=12;u<=22;u+=5) for(int v=-22;v<=12;v+=4) {
            var pos=center.relative(d,v).relative(d.getClockWise(),sign*u);
            int bed=g.getBaseHeight(pos.getX(),pos.getZ(),Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState());
            if(Math.abs(bed-1-y)>3 || bed<=g.getSeaLevel() || bed!=g.getBaseHeight(pos.getX(),pos.getZ(),
                    Heightmap.Types.WORLD_SURFACE_WG,c.heightAccessor(),c.randomState())) return false;
        }
        return true;
    }
    @Override public StructureType<?> type() { return Harbour.HAMLET.get(); }
    @Override public Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        if(!(c.chunkGenerator() instanceof Continents g) || g.layout<7) return Optional.empty();
        var center=c.chunkPos().getMiddleBlockPosition(0);
        var point=Landform.single(c.randomState().sampler(),center.getX(),center.getZ());
        if(point.coast()<.015) return Optional.empty();
        int y=g.getBaseHeight(center.getX(),center.getZ(),Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState())-1;
        if(y<g.getSeaLevel()+2 || y>150) return Optional.empty();
        var biome=g.getBiomeSource().getNoiseBiome(center.getX()>>2,y>>2,center.getZ()>>2,c.randomState().sampler());
        if(!c.validBiome().test(biome) || y+1!=g.getBaseHeight(center.getX(),center.getZ(),
                Heightmap.Types.WORLD_SURFACE_WG,c.heightAccessor(),c.randomState())) return Optional.empty();
        var base=plan(g.layout,y,biome.is(Region.MONTANE),Landform.fault(point));
        var plan=g.layout<13?base:district(base,y,Geology.zone(point),
                OreBelt.rich(c.seed(),c.chunkPos().x,c.chunkPos().z));
        var d=Direction.from2DDataValue(c.random().nextInt(4));
        orientation: for(int turn=0;turn<(g.layout>=41?4:1);turn++,d=d.getClockWise()) {
            for(int v=-21;v<=14;v+=7) for(int u=-10;u<=10;u+=10) {
                var p=center.relative(d,v).relative(d.getClockWise(),u);
                int bed=g.getBaseHeight(p.getX(),p.getZ(),Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState());
                if(Math.abs(bed-1-y)>3 || bed<=g.getSeaLevel()) continue orientation;
                if(bed!=g.getBaseHeight(p.getX(),p.getZ(),Heightmap.Types.WORLD_SURFACE_WG,c.heightAccessor(),c.randomState()))
                    continue orientation;
            }
            boolean city=g.layout>=14 && plan==Quay.Plan.MINING && Geology.zone(point)!=null
                    && OreBelt.rich(c.seed(),c.chunkPos().x,c.chunkPos().z) && wingsFit(c,g,center,d,y);
            var origin=center.atY(y);
            var site=new Quay(origin,d,city?Quay.Plan.MINING_CITY:plan,g.layout>=11,g.layout>=41);
            if(g.layout==46 ? g.reservation(c.randomState()).overlaps(site.getBoundingBox())
                    : g.layout>=41 && site.obstructs(c.randomState().sampler(),g.layout)) continue;
            var chosen=g.layout>=42 && plan==Quay.Plan.FARM && g.nearRiver(c.randomState(),c.heightAccessor(),origin)
                    ?new Quay(origin,d,plan,true,true,true):site;
            return Optional.of(new GenerationStub(origin,b->b.addPiece(chosen)));
        }
        return Optional.empty();
    }
}
