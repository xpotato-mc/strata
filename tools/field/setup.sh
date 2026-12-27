#!/usr/bin/env bash
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && ! -e run && ! -e src/main/java/dev/xpotato/mc/strata/FieldCamera.java ]] || exit 1
mkdir -p run/{config,mods,shaderpacks}
cp tools/field/FieldCamera.java src/main/java/dev/xpotato/mc/strata/
cd run
curl -fsSL --retry 3 'https://cdn.modrinth.com/data/YL57xq9U/versions/t3ruzodq/iris-neoforge-1.8.12%2Bmc1.21.1.jar' -o mods/iris.jar
curl -fsSL --retry 3 'https://cdn.modrinth.com/data/AANobbMI/versions/Pb3OXVqC/sodium-neoforge-0.6.13%2Bmc1.21.1.jar' -o mods/sodium.jar
sha512sum -c <<'HASH'
57b8026a3c3c433cf6123d63dc6ce7e11f6d480a72926370db1fc7f2b06059bc16a753ecd7e7af659c19e90b592103196b0e89585ce4f0744a4ca433f59bcf1a  mods/iris.jar
ce58f34d05d96c0a109a5cea23c741f6bdb2e6be31fc087c5989274cefca5f10ba0c08c62083cf554a51f2c7667bf46e4164383f675c844e77633aef2659996b  mods/sodium.jar
HASH
pack=Vesper-Shaders-v0.1.0-mc1.21.1.zip
curl -fsSL --retry 3 "https://github.com/xpotato-mc/vesper-shaders/releases/download/v0.1.0/$pack" -o "shaderpacks/$pack"
echo "33ee35379bb975337f378f316d8ce4dd278bf45bf6ddfb32d504a47966e13a19  shaderpacks/$pack"|sha256sum -c
printf 'shaderPack=%s\nenableShaders=%s\n' "$pack" "$VESPER" >config/iris.properties
cat >options.txt <<'OPTIONS'
version:3955
onboardAccessibility:false
renderDistance:12
simulationDistance:5
maxFps:30
enableVsync:false
pauseOnLostFocus:false
overrideWidth:960
overrideHeight:540
showAutosaveIndicator:false
soundCategory_master:0.0
OPTIONS
