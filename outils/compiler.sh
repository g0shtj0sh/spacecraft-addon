#!/bin/bash
# Compile un addon (ou tous) : bash outils/compiler.sh [spacecraft-custom-hud|spacecraft-painter|spacecraft-glass|creatif-spacecraft|spacecraft-horizon|robot-printer|spacecraft-camera|joshs-utilities]
# Jars produits dans dist/. Il faut Java 25 (javac), libs/ rempli (outils/recuperer-libs.sh)
# et, pour Painter, Glass et Creatif, les textures dérivées (outils/textures_derivees.py).
#
# SpaceCraft Addons Core (dossier socle/) n'est pas un mod à installer : il est compilé d'abord, puis
# EMBARQUÉ (jar-in-jar) dans chaque addon dont addon.json dit "socle": true. Chaque addon marche donc
# seul avec SpaceCraft ; si plusieurs l'embarquent, Fabric n'en charge qu'une copie (la plus récente).
set -euo pipefail
cd "$(dirname "$0")/.."
RACINE=$PWD
mkdir -p dist

lire() {  # fichier.json clé
    python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get(sys.argv[2], ""))' "$1" "$2"
}

compiler_socle() {
    local version travail
    version=$(lire socle/res/fabric.mod.json version)
    SOCLE="$RACINE/dist/interne/sc-addons-core-$version.jar"
    [ -s "$SOCLE" ] && return
    mkdir -p dist/interne
    travail=$(mktemp -d)
    javac -proc:none --release 25 -nowarn -encoding UTF-8 -cp "$RACINE/libs/*" -d "$travail" $(find socle/src -name '*.java')
    cp -r socle/res/. "$travail/"
    (cd "$travail" && zip -qrX "$SOCLE" .)
    rm -rf "$travail"
    echo "sc_addons_core $version -> dist/interne/$(basename "$SOCLE") (embarqué, pas publié seul)"
}

compiler() {
    local dossier="addons/$1"
    local id version travail classpath jar
    id=$(lire "$dossier/res/fabric.mod.json" id)
    version=$(lire "$dossier/res/fabric.mod.json" version)
    travail=$(mktemp -d)
    classpath="$RACINE/libs/*"
    if [ "$(lire "$dossier/addon.json" socle)" = "True" ]; then
        compiler_socle
        classpath="$classpath:$SOCLE"
    fi
    # "socle_facultatif" : compilé avec le Core (peinture de Painter), sans l'embarquer
    if [ "$(lire "$dossier/addon.json" socle_facultatif)" = "True" ]; then
        compiler_socle
        classpath="$classpath:$SOCLE"
    fi
    # "embarque" : mods d'autres auteurs livrés tels quels dans le jar ; l'empreinte prouve qu'ils n'ont pas changé
    local embarques=()
    while read -r empreinte fichier; do
        [ -n "$fichier" ] || continue
        echo "$empreinte  libs/$fichier" | sha256sum -c --quiet
        embarques+=("$RACINE/libs/$fichier")
    done < <(python3 -c 'import json,sys; [print(e["sha256"], e["fichier"]) for e in json.load(open(sys.argv[1])).get("embarque", [])]' "$dossier/addon.json")
    # "elargir" : copies plus ouvertes de classes de Minecraft, pour compiler seulement
    local elargir
    elargir=$(lire "$dossier/addon.json" elargir)
    if [ -n "$elargir" ]; then
        rm -rf dist/interne/elargi
        java "$dossier/$elargir" libs/minecraft-26.2-client.jar dist/interne/elargi
        classpath="$RACINE/dist/interne/elargi:$classpath"
    fi
    javac -proc:none --release 25 -nowarn -encoding UTF-8 -cp "$classpath" -d "$travail" $(find "$dossier/src" -name '*.java')
    cp -r "$dossier/res/." "$travail/"
    if [ "$(lire "$dossier/addon.json" socle)" = "True" ]; then
        mkdir -p "$travail/META-INF/jars" && cp "$SOCLE" ${embarques[@]+"${embarques[@]}"} "$travail/META-INF/jars/"
        python3 - "$travail/fabric.mod.json" "$(basename "$SOCLE")" ${embarques[@]+"${embarques[@]##*/}"} <<'PY'
import json, re, sys
fichier, socle = sys.argv[1:3]
d = json.load(open(fichier))
d["jars"] = [{"file": "META-INF/jars/" + jar} for jar in sys.argv[2:]]
d.setdefault("depends", {})["sc_addons_core"] = ">=" + re.search(r"sc-addons-core-(.*)\.jar", socle).group(1)
json.dump(d, open(fichier, "w"), indent=2, ensure_ascii=False)
PY
    fi
    jar="$RACINE/dist/$(lire "$dossier/addon.json" jar)-$version.jar"
    rm -f "$jar"
    (cd "$travail" && zip -qrX "$jar" .)
    rm -rf "$travail"
    echo "$id $version -> dist/$(basename "$jar")"
}

if [ $# -gt 0 ]; then
    compiler "$1"
else
    for dossier in addons/*/; do compiler "$(basename "$dossier")"; done
fi
