#!/usr/bin/env python3
"""Ressources des 12 vitres en formes, pour SpaceCraft Glass et pour Painter seul (mêmes fichiers, autre espace de noms).

La rotation de chaque orientation (x, y ET z) est lue dans le blockstate de l'armure du jar SpaceCraft : on lit la table, on ne copie pas le fichier.
Usage : python3 -I outils/formes.py <espace de noms> <dossier res> <jar SpaceCraft>
        python3 -I outils/formes.py --controle <jar d'un addon> <espace de noms> <jar SpaceCraft>
"""
import json
import sys
import zipfile
from pathlib import Path

COULEURS = "white|orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red|black"
NOMS = {  # forme : français, anglais
    "slope_1x1": ("Vitre en pente", "Window slope"),
    "corner": ("Vitre en coin", "Window corner"),
    "inv_corner": ("Vitre en coin inversé", "Window inverted corner"),
    "half_block": ("Demi-vitre", "Window half block"),
    "slope_2x1_base": ("Vitre en pente 2×1 (base)", "Window slope 2x1 (base)"),
    "slope_2x1_tip": ("Vitre en pente 2×1 (pointe)", "Window slope 2x1 (tip)"),
    "corner_2x1_base": ("Vitre en coin 2×1 (base)", "Window corner 2x1 (base)"),
    "corner_2x1_tip": ("Vitre en coin 2×1 (pointe)", "Window corner 2x1 (tip)"),
    "inv_corner_2x1_base": ("Vitre en coin inversé 2×1 (base)", "Window inverted corner 2x1 (base)"),
    "inv_corner_2x1_tip": ("Vitre en coin inversé 2×1 (pointe)", "Window inverted corner 2x1 (tip)"),
    "sloped_corner": ("Vitre en coin pentu", "Window sloped corner"),
    "inv_sloped_corner": ("Vitre en coin pentu inversé", "Window inverted sloped corner"),
}


def armure(sc: zipfile.ZipFile, forme: str):
    """(orientation, étape, variante) de l'armure légère de même forme."""
    for cle, var in json.loads(sc.read(f"assets/spacecraft/blockstates/light_armor_{forme}.json"))["variants"].items():
        etats = dict(p.split("=") for p in cle.split(","))
        yield etats["orientation"], etats["build_stage"], var


def rotation(var: dict) -> dict:
    return {k: v for k, v in var.items() if k != "model"}


def etats(sc: zipfile.ZipFile, ns: str, forme: str) -> dict:
    parts = []
    for o, etape, var in armure(sc, forme):
        if etape == "frame":
            parts.append({"when": {"build_stage": "frame", "orientation": o}, "apply": var})
        elif etape == "complete":
            for peinte, couleurs in (("", "none"), ("_tinted", COULEURS)):
                parts.append({"when": {"build_stage": "complete|partial|damaged", "orientation": o, "paint": couleurs},
                              "apply": {"model": f"{ns}:block/glass_{forme}{peinte}", **rotation(var)}})
    return {"multipart": parts}


def ecrire(chemin: Path, data) -> None:
    chemin.parent.mkdir(parents=True, exist_ok=True)
    chemin.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def controler(jar: str, ns: str, sc: zipfile.ZipFile) -> int:
    """Chaque orientation d'un addon doit tourner comme l'armure de SpaceCraft : c'est l'oubli de « z » qui perçait les verrières."""
    faux = total = 0
    with zipfile.ZipFile(jar) as j:
        for forme in NOMS:
            juste = {o: rotation(v) for o, etape, v in armure(sc, forme) if etape == "complete"}
            for p in json.loads(j.read(f"assets/{ns}/blockstates/glass_{forme}.json"))["multipart"]:
                if "complete" in p["when"]["build_stage"]:
                    total += 1
                    faux += rotation(p["apply"]) != juste[p["when"]["orientation"]]
    print(f"{jar} : {faux} rotation(s) fausse(s) sur {total}")
    return 1 if faux or total != 12 * 24 * 2 else 0


def main() -> int:
    if sys.argv[1] == "--controle":
        return controler(sys.argv[2], sys.argv[3], zipfile.ZipFile(sys.argv[4]))
    ns, res = sys.argv[1], Path(sys.argv[2])
    a, sc = res / "assets" / ns, zipfile.ZipFile(sys.argv[3])
    for forme in NOMS:
        ecrire(a / "blockstates" / f"glass_{forme}.json", etats(sc, ns, forme))
        for peinte, image in (("", "spacecraft:block/window_block"), ("_tinted", f"{ns}:block/window_tinted")):
            tex = {"sprite": image, "force_translucent": True}
            ecrire(a / "models" / "block" / f"glass_{forme}{peinte}.json",
                   {"parent": f"spacecraft:block/template_armor_{forme}", "textures": {"all": tex, "particle": tex}})
        ecrire(a / "items" / f"glass_{forme}.json", {"model": {"type": "minecraft:model", "model": f"{ns}:block/glass_{forme}"}})
    for i, langue in enumerate(("fr_fr", "en_us")):
        p = a / "lang" / f"{langue}.json"
        d = json.loads(p.read_text(encoding="utf-8")) if p.exists() else {}
        ecrire(p, d | {f"block.{ns}.glass_{f}": n[i] for f, n in NOMS.items()})
    return 0


if __name__ == "__main__":
    sys.exit(main())
