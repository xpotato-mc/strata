package dev.xpotato.mc.strata;

/** Local block plan, downstream along +X. Each column owns its bed,
 * two source layers and rock shoulders up to the incoming crest. */
final class StreamSection {
    enum Material { AIR, ROCK, SOURCE }
    static Material block(int y,int offset,int stage,int upstream,boolean spring) {
        int side=Math.abs(offset);
        if(side>1) return Material.AIR;
        if(side==1) return y<=Math.max(stage,upstream)+(spring?1:0)?Material.ROCK:Material.AIR;
        if(y<=stage-2 || spring && y==stage+1) return Material.ROCK;
        if(y<=stage) return Material.SOURCE;
        return Material.AIR;
    }
}
