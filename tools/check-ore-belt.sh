#!/usr/bin/env bash
# Compare the two implementations in sibling checkouts, without a runtime dependency.
set -eu
cd "$(dirname "$0")/.."
core="${1:-../principia-core}/neoforge/src/main/java/dev/xpotato/mc/neoforge"
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
sed 's/package dev.xpotato.mc.strata/package dev.xpotato.mc.neoforge/' \
    src/main/java/dev/xpotato/mc/strata/OreBelt.java > "$dir/OreBelt.java"
cat > "$dir/Probe.java" <<'JAVA'
package dev.xpotato.mc.neoforge;
class Probe {
    public static void main(String[] args) {
        int n=0,hash=1;
        for(long seed:new long[]{0,42,-731,Long.MAX_VALUE})
            for(int x=-256;x<256;x++) for(int z=-256;z<256;z++) {
                boolean hot=DepositPattern.rich(seed,x,z);
                if(hot!=OreBelt.rich(seed,x,z)) throw new AssertionError(seed+" "+x+","+z);
                if(hot)n++;
                if(x>=-16&&x<16&&z>=-16&&z<16) hash=31*hash+(hot?1:0);
            }
        System.out.println(n+" rich of 1048576, Core reference hash "+hash);
    }
}
JAVA
java -m jdk.compiler/com.sun.tools.javac.Main -d "$dir" "$dir"/*.java \
    "$core"/{MineralIndex,MineralBudget,DepositPattern}.java
java -cp "$dir" dev.xpotato.mc.neoforge.Probe
