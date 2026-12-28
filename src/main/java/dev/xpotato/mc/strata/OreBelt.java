package dev.xpotato.mc.strata;

// Coordinate contract with Core 0.1.12 DepositPattern.rich. No registries or chunk lookups.
final class OreBelt {
    static boolean rich(long seed,int x,int z) {
        long bits=seed ^ ((long)(x>>3)<<32) ^ Integer.toUnsignedLong(z>>3) ^ 0x3c79ac492ba7b653L;
        bits=(bits^(bits>>>30))*0xbf58476d1ce4e5b9L;
        bits=(bits^(bits>>>27))*0x94d049bb133111ebL;
        bits^=bits>>>31;
        int u=(bits&1)==0?x&7:z&7,v=(bits&1)==0?z&7:x&7;
        int start=2+(int)((bits>>>2)%3)+((bits&2)==0?1:-1)*(v/2-2);
        return u==start || u==start+1;
    }
}
