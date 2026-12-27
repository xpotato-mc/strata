package dev.xpotato.mc.strata;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/** Optional survey, one character per world-aligned 64 m cell. No work at chunk load. */
record RiverMap(long seed,int x0,int z0,int width,String cells) implements FeatureConfiguration {
    static final RiverMap EMPTY=new RiverMap(0,0,0,0,"");
    static final Codec<RiverMap> CODEC=RecordCodecBuilder.<RiverMap>create(b->b.group(
            Codec.LONG.optionalFieldOf("seed",0L).forGetter(RiverMap::seed),
            Codec.INT.optionalFieldOf("x",0).forGetter(RiverMap::x0),
            Codec.INT.optionalFieldOf("z",0).forGetter(RiverMap::z0),
            Codec.intRange(0,1024).optionalFieldOf("width",0).forGetter(RiverMap::width),
            Codec.STRING.optionalFieldOf("cells","").forGetter(RiverMap::cells)
    ).apply(b,RiverMap::new)).validate(m->m.valid()?DataResult.success(m):
            DataResult.error(()->"Invalid Strata river survey grid"));
    private boolean valid() {
        if(cells.length()!=width*width || (x0|z0)%64!=0
                || Math.abs((long)x0)>30_000_000 || Math.abs((long)z0)>30_000_000) return false;
        for(int i=0;i<cells.length();i++) if(".01234567".indexOf(cells.charAt(i))<0) return false;
        return true;
    }
    int hint(long worldSeed,int x,int z) {
        if(width==0 || seed!=worldSeed) return -1;
        int i=Math.floorDiv(x-x0+32,64),j=Math.floorDiv(z-z0+32,64);
        if(i<0 || i>=width || j<0 || j>=width) return -1;
        char c=cells.charAt(j*width+i);
        return c=='.'?-1:c-'0';
    }
}
