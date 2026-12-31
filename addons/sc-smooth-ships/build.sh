#!/bin/bash
# Compile le mod : ./build.sh -> sc-smooth-render-<version>.jar (voir « Compiler » dans README.md pour le dossier libs/)
set -e
cd "$(dirname "$0")"
V=$(grep -o '"version": "[^"]*"' res/fabric.mod.json | cut -d'"' -f4)
rm -rf out && mkdir out
javac -proc:none --release 25 -cp "libs/*" -d out $(find src -name "*.java")
cp -r res/* out/
cp LICENSE out/LICENSE_sc_smooth_ships
# Dates figées et ordre trié : mêmes sources, même fichier.
find out -exec touch -d '2026-12-28 00:00:00 UTC' {} +
(cd out && rm -f ../sc-smooth-render-$V.jar && find . -type f | LC_ALL=C sort | TZ=UTC zip -qX -@ ../sc-smooth-render-$V.jar)
rm -rf out
echo "sc-smooth-render-$V.jar"
