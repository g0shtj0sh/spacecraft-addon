#!/bin/bash
# Compile le mod (SpaceCraft 0.3.0 facultatif en jeu) : ./build.sh -> sc-upscaler-<version>.jar
set -e
cd "$(dirname "$0")"
V=$(grep -o '"version": "[^"]*"' res/fabric.mod.json | cut -d'"' -f4)
rm -rf out && mkdir out
javac -proc:none --release 25 -nowarn -cp "libs/*" -d out $(find src -name "*.java")
cp -r res/* out/
cp LICENSE out/LICENSE
mkdir -p out/licences && cp licences/{CC0-1.0-PureScale,MIT-AMD-FidelityFX-FSR1,MIT}.txt licences/CREDITS.md out/licences/
# Dates figées et ordre trié : mêmes sources, même empreinte.
find out -exec touch -d '2026-12-25 00:00:00 UTC' {} +
(cd out && rm -f ../sc-upscaler-$V.jar && find . -type f | LC_ALL=C sort | TZ=UTC zip -qX -@ ../sc-upscaler-$V.jar)
rm -rf out
echo "sc-upscaler-$V.jar"
