#!/bin/bash
# Télécharge dans libs/ tout ce qu'il faut pour compiler les addons, SAUF le jar de SpaceCraft
# (tous droits réservés : copie-le toi-même depuis ton dossier mods/ dans libs/, 0.2.0 ou 0.3.0 selon l'addon).
#   bash outils/recuperer-libs.sh
# Sources officielles uniquement : Mojang (Minecraft 26.2 et ses bibliothèques), le dépôt Maven de Fabric et Modrinth (Distant Horizons).
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p libs

MC_VERSION="26.2"
FABRIC_LOADER="0.20.1"
SPONGE_MIXIN="0.17.5+mixin.0.8.7"
MIXIN_EXTRAS="0.5.4"
FABRIC_MAVEN="https://maven.fabricmc.net/net/fabricmc"
# Modules de Fabric API utilisés par les addons (nom:version)
FABRIC_API_MODULES=(
    "fabric-api-base:2.0.5+ece063239e"
    "fabric-command-api-v2:3.1.1+00cb03469e"
    "fabric-creative-tab-api-v1:5.0.16+6468574f9e"
    "fabric-data-attachment-api-v1:2.2.21+515ac5339e"
    "fabric-events-interaction-v0:5.2.10+515ac5339e"
    "fabric-item-api-v1:14.5.1+c68f6cbe9e"
    "fabric-key-mapping-api-v1:2.0.6+e2bdee789e"
    "fabric-lifecycle-events-v1:4.1.5+29b6eb019e"
    "fabric-model-loading-api-v1:8.0.18+c80601bb9e"
    "fabric-networking-api-v1:6.3.6+7c7bbfe49e"
    "fabric-object-builder-api-v1:24.1.2+6fcd5f039e"
    "fabric-registry-sync-v0:7.1.2+c7bd5b8e9e"
    "fabric-renderer-api-v1:14.1.5+2b0d8a229e"
    "fabric-rendering-v1:25.3.4+515ac5339e"
    "fabric-screen-api-v1:5.2.2+5087f8249e"
)
# Bibliothèques de Minecraft utilisées à la compilation (début du nom Maven)
MC_LIBS="authlib|brigadier|datafixerupper|fastutil|joml|jspecify|netty-buffer|netty-common|gson|slf4j-api|lwjgl-opengl"

telecharger() {  # url fichier
    [ -s "libs/$2" ] || curl -fsSL "$1" -o "libs/$2"
    echo "  $2"
}

echo "Minecraft $MC_VERSION et ses bibliothèques :"
manifeste=$(curl -fsSL https://piston-meta.mojang.com/mc/game/version_manifest_v2.json)
url_version=$(python3 -c 'import json,sys; v=sys.argv[1]; print(next(x["url"] for x in json.loads(sys.stdin.read())["versions"] if x["id"]==v))' "$MC_VERSION" <<<"$manifeste")
version=$(curl -fsSL "$url_version")
telecharger "$(python3 -c 'import json,sys; print(json.load(sys.stdin)["downloads"]["client"]["url"])' <<<"$version")" "minecraft-$MC_VERSION-client.jar"
python3 -c '
import json, re, sys
for lib in json.load(sys.stdin)["libraries"]:
    artefact = lib["name"].split(":")[1]
    if re.fullmatch(sys.argv[1], artefact) and "natives" not in lib["name"] and "artifact" in lib.get("downloads", {}):
        url = lib["downloads"]["artifact"]["url"]
        print(url, url.rsplit("/", 1)[1])
' "$MC_LIBS" <<<"$version" | while read -r url fichier; do telecharger "$url" "$fichier"; done

echo "Fabric :"
telecharger "$FABRIC_MAVEN/fabric-loader/$FABRIC_LOADER/fabric-loader-$FABRIC_LOADER.jar" "fabric-loader-$FABRIC_LOADER.jar"
telecharger "$FABRIC_MAVEN/sponge-mixin/$SPONGE_MIXIN/sponge-mixin-$SPONGE_MIXIN.jar" "sponge-mixin-$SPONGE_MIXIN.jar"
telecharger "https://maven.fabricmc.net/io/github/llamalad7/mixinextras-fabric/$MIXIN_EXTRAS/mixinextras-fabric-$MIXIN_EXTRAS.jar" "mixinextras-fabric-$MIXIN_EXTRAS.jar"
for module in "${FABRIC_API_MODULES[@]}"; do
    nom=${module%%:*}; v=${module#*:}
    telecharger "$FABRIC_MAVEN/fabric-api/$nom/$v/$nom-$v.jar" "$nom-$v.jar"
done

echo "Distant Horizons (SpaceCraft Horizon s'en sert s'il est installé) :"
telecharger "https://cdn.modrinth.com/data/uCdwusMi/versions/P7LAZZ88/DistantHorizons-3.4.1-26.2-fabric-neoforge.jar" "DistantHorizons-3.4.1-26.2-fabric-neoforge.jar"

echo "Josh's Utilities (Simple Voice Chat, OpenAL, et Concentus, embarqué dans son jar) :"
MAXHENKEL="https://maven.maxhenkel.de/repository/public/de/maxhenkel"
telecharger "$MAXHENKEL/voicechat/voicechat-api/2.6.0/voicechat-api-2.6.0.jar" "voicechat-api-2.6.0.jar"
telecharger "$MAXHENKEL/lame4j/lame4j/2.1.5/lame4j-2.1.5.jar" "lame4j-2.1.5.jar"
for nom in lwjgl lwjgl-openal; do
    telecharger "https://repo1.maven.org/maven2/org/lwjgl/$nom/3.4.1/$nom-3.4.1.jar" "$nom-3.4.1.jar"
done
# Aucun binaire dans le dépôt : ce script vérifie l'empreinte du jar public et le pose dans l'addon et dans libs/
python3 addons/joshs-utilities/outils/concentus.py libs

if ! ls libs/spacecraft-0.*.jar >/dev/null 2>&1; then
    echo
    echo "Il manque le jar de SpaceCraft (0.2.0 ou 0.3.0 selon l'addon, un seul à la fois) : copie-le dans libs/ depuis le dossier mods/ de ton instance SpaceCraft."
fi
