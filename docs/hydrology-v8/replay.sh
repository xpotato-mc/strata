#!/usr/bin/env bash
# Run from the repository root with JDK 21 and the V7 survey files.
set -euo pipefail
m=src/main/java/dev/xpotato/mc/strata
t=src/gameTest/java/dev/xpotato/mc/strata
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# Remove exactly one guard in an isolated class. Never put this on the mod classpath.
test "$(grep -Fc 'if(lake.stage()!=sea &&' "$m/ChannelProfile.java")" = 1
sed -e 's/class ChannelProfile/class FreeLake/' -e 's/if(lake.stage()!=sea/if(false \&\& lake.stage()!=sea/' "$m/ChannelProfile.java" > "$work/FreeLake.java"
javac -d "$work" "$m"/{OutletRepair,ChannelCurve,ChannelProfile,DrainageMesh,DrainagePlan,ReachProfile,DrainageSnapshot,OutletSurvey}.java \
 "$t"/{BasinPreparation,BasinChecks,DrainageAtlas,DrainageChecks,ValleyRelief,ReliefAudit}.java \
 "$work/FreeLake.java" docs/hydrology-v8/StageAudit.java
cd build/hydro-survey/hydrology
java -Xmx1g -cp "$work" dev.xpotato.mc.strata.StageAudit ./*.grid | grep '^STAGE,' | cut -d, -f2-
