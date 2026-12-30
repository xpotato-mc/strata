package dev.xpotato.mc.strata;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

final class TraceMarks {
    static ModConfigSpec.BooleanValue live,regional;
    static ModConfigSpec.IntValue limit,range,duration;
    static void register(ModContainer mod) {
        var b=new ModConfigSpec.Builder();
        live=b.define("observedSigns",true);
        regional=b.define("habitatTrails",true);
        limit=b.defineInRange("maxMarks",192,0,512);
        range=b.defineInRange("viewDistance",32,8,48);
        duration=b.defineInRange("lifetimeTicks",1800,100,12000);
        mod.registerConfig(ModConfig.Type.CLIENT,b.build(),"strata-traces.toml");
    }
    // Atlas order is shared with tools/traces.mjs.
    enum Sign { HOOF, PAW, HARE, ROUND, BIRD, TRAIL, BROWSE, FUR, FEATHER, CLAW, BONES }
    record Key(BlockPos pos,Direction face) {}
    record Mark(Sign sign,BlockState state,float height,int rotation,long born,long end,boolean small) {
        int alpha(long now) {
            int peak=sign==Sign.TRAIL?145:225;
            return (int)Math.clamp((end-now)*peak*4/(end-born),0L,(long)peak);
        }
    }
    final LinkedHashMap<Key,Mark> entries=new LinkedHashMap<>();
    void trim(int max) {
        while(entries.size()>max) entries.pollFirstEntry();
    }
    void put(Key key,Mark mark,int max) {
        var old=entries.get(key);
        if(old!=null && old.end>mark.born) {
            if(mark.sign==Sign.TRAIL) return;
            if(old.sign.ordinal()>Sign.TRAIL.ordinal() && mark.sign.ordinal()<Sign.TRAIL.ordinal()) return;
            if(old.sign==mark.sign && mark.born-old.born<20) return;
        }
        if(mark.sign==Sign.TRAIL && old==null && entries.size()>=max/2) return;
        entries.putLast(key,mark);
        trim(max);
    }
    static Sign print(LandAnimal a) {
        if(a instanceof GrasslandAnimal g) return switch(g.kind) {
            case EUROPEAN_HARE -> Sign.HARE;
            case AFRICAN_ELEPHANT -> Sign.ROUND;
            default -> g.kind.predator()?Sign.PAW:Sign.HOOF;
        };
        if(!(a instanceof LargeAnimal large)) return Sign.PAW;
        var k=large.kind;
        return k.predator() || k==LargeAnimal.Species.BROWN_BEAR?Sign.PAW:Sign.HOOF;
    }
    static boolean soil(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(Blocks.MUD)
                || s.is(Blocks.SNOW) || s.is(Blocks.SNOW_BLOCK) || s.is(Strata.PEAT.get());
    }
    // Never read an unloaded neighbour, including when testing a bark face at a chunk edge.
    static boolean loaded(Level level,BlockPos p) {
        return level.getChunkSource().getChunk(p.getX()>>4,p.getZ()>>4,
                net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)!=null;
    }
    static float surface(Level level,BlockPos p,Direction face) {
        var out=p.relative(face);
        if(!loaded(level,p) || !loaded(level,out)) return -1;
        var state=level.getBlockState(p);
        var cover=level.getBlockState(out);
        if(!cover.getFluidState().isEmpty() || !cover.getCollisionShape(level,out).isEmpty() || cover.is(Blocks.SNOW)) return -1;
        if(face!=Direction.UP) return state.is(BlockTags.LOGS) && state.isFaceSturdy(level,p,face)?1:-1;
        if(!soil(state) || !state.getFluidState().isEmpty()) return -1;
        if(state.is(Blocks.SNOW)) return state.getValue(SnowLayerBlock.LAYERS)/8f;
        if(state.is(Blocks.MUD)) return 1f;
        return state.isFaceSturdy(level,p,Direction.UP)?1:-1;
    }
    static int angle(double dx,double dz) {
        return Math.floorMod((int)Math.round(Math.atan2(dx,-dz)*4/Math.PI),8);
    }
    static int trailHash(int x,int z) {
        int h=x*73428767 ^ z*912931;
        h=(h^(h>>>16))*0x45d9f3b;
        return h^(h>>>16);
    }
}
