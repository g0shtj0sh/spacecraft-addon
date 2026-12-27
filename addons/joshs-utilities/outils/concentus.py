#!/usr/bin/env python3
"""Refabrique concentus-1.0.2.jar, la bibliothèque (décodeur Opus, licence BSD) embarquée dans Josh's Utilities.

    python3 outils/concentus.py [autre dossier où le copier, par exemple libs]

Le jar public est téléchargé depuis Maven Central et son empreinte vérifiée. Ses classes ne sont pas modifiées : on y
ajoute seulement sa licence et la fiche que Fabric demande (dossier concentus/, à côté). Résultat dans res/META-INF/jars/.
"""
import hashlib
import io
import sys
import urllib.request
import zipfile
from pathlib import Path

ADRESSE = "https://repo1.maven.org/maven2/io/github/jaredmdobson/concentus/1.0.2/concentus-1.0.2.jar"
SHA_PUBLIC = "3584da8a1ac7e0814a03ce3c1b1e70250bf7b07668bc39eea1048796d6471ce3"
SHA_EMBARQUE = "5c38b96d923a17de9d6a3f6a043c673f2ef8b3cfa0b2dc9584183b9a54bdf442"
ICI = Path(__file__).resolve().parent


def entree(nom):
    info = zipfile.ZipInfo(nom, (2024, 5, 21, 0, 0, 0))  # date fixe : même jar à chaque fois
    info.compress_type = zipfile.ZIP_DEFLATED
    info.create_system = 3
    info.external_attr = 0o600 << 16
    return info


with urllib.request.urlopen(ADRESSE, timeout=60) as reponse:
    public = reponse.read()
if hashlib.sha256(public).hexdigest() != SHA_PUBLIC:
    sys.exit("Le concentus téléchargé n'a pas l'empreinte attendue : rien n'est écrit.")

tampon = io.BytesIO()
with zipfile.ZipFile(io.BytesIO(public)) as source, zipfile.ZipFile(tampon, "w") as jar:
    for nom in source.namelist():
        if not nom.endswith("/"):
            jar.writestr(entree(nom), source.read(nom))
    jar.writestr(entree("LICENSE-concentus.txt"), (ICI / "concentus/LICENSE-concentus.txt").read_bytes())
    jar.writestr(entree("fabric.mod.json"), (ICI / "concentus/fiche-fabric.json").read_bytes())

for dossier in [ICI.parent / "res/META-INF/jars", *map(Path, sys.argv[1:])]:
    dossier.mkdir(parents=True, exist_ok=True)
    (dossier / "concentus-1.0.2.jar").write_bytes(tampon.getvalue())
    print(dossier / "concentus-1.0.2.jar")
if hashlib.sha256(tampon.getvalue()).hexdigest() != SHA_EMBARQUE:
    print("Même contenu, mais compressé autrement par ta version de Python : l'empreinte diffère de celle du jar publié.")
