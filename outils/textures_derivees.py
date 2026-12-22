"""Fabrique les textures DÉRIVÉES de celles de SpaceCraft, à partir de TON jar SpaceCraft.

Les textures de SpaceCraft appartiennent à son auteur (Oxilac, tous droits réservés) : ce dépôt
n'en contient aucune, ni aucune image dérivée. Ce script les recolore sur ta machine, au moment
de compiler :

- Creatif SpaceCraft : versions violettes des blocs créatifs (liste : textures-violettes.txt)
  et icône du « Blueprint créatif » ;
- SpaceCraft Painter : vitre au verre gris neutre, que la teinte de peinture colore proprement,
  et ses versions à textures connectées (un seul cadre autour de plusieurs vitres) ;
- SpaceCraft Glass : la même vitre neutre, pour ses formes peintes.

Usage (depuis la racine du dépôt) :
    uv run --with pillow python -I outils/textures_derivees.py libs/spacecraft-0.2.0.jar
"""
import colorsys
import sys
import zipfile
from io import BytesIO
from pathlib import Path

from PIL import Image

RACINE = Path(__file__).resolve().parent.parent
LISTE_VIOLETTES = RACINE / "outils" / "textures-violettes.txt"
RES_CREATIF = RACINE / "addons/creatif-spacecraft/res/assets/sc_creatif/textures"
RES_PEINTURE = RACINE / "addons/spacecraft-painter/res/assets/sc_painter/textures"
RES_GLASS = RACINE / "addons/spacecraft-glass/res/assets/sc_glass/textures"
BLOCS_SPACECRAFT = "assets/spacecraft/textures/block/"

TEINTE_VIOLETTE = 274 / 360  # teinte du Blueprint créatif (#7A2AB8)

# Icône du Blueprint créatif : couleur d'origine (RVBA) -> violet
COULEURS_PLAN = {
    0x163A74FF: 0x4A1A74FF,
    0x4688D2FF: 0x9B46D8FF,
    0x245CA8FF: 0x7A2AB8FF,
    0x5E87BEFF: 0xA27BC8FF,
    0xB2F0FFFF: 0xE8B8FFFF,
}

# Vitre peignable : verre cyan -> gris neutre, un peu plus opaque (le cadre ne change pas)
COULEURS_VITRE = {
    0x62CEE2: (0xD2D6DA, 0x80),  # verre
    0xCEF8FF: (0xFFFFFF, 0xB0),  # reflets
    0x2C7E9C: (0x7C838C, 0x98),  # bord du verre
}


def rvb(valeur: int) -> tuple[int, int, int]:
    return (valeur >> 16) & 0xFF, (valeur >> 8) & 0xFF, valeur & 0xFF


def pixel_violet(r: int, g: int, b: int) -> tuple[int, int, int]:
    """Métal neutre -> violet en gardant la luminosité ; voyants très saturés gardés tels quels."""
    h, l, s = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)
    voyant = s > 0.55 and 0.25 < l < 0.85 and abs(((h - TEINTE_VIOLETTE + 0.5) % 1) - 0.5) > 0.08
    if not voyant:
        s = min(1.0, 0.50 + s * 0.6) * (0.70 + 0.30 * (1 - abs(l - 0.5) * 2))
        l = l * 0.86  # reflets un peu assombris : sinon le blanc reste blanc
        h = TEINTE_VIOLETTE
    r2, g2, b2 = colorsys.hls_to_rgb(h, l, s)
    return round(r2 * 255), round(g2 * 255), round(b2 * 255)


def recolorer(image: Image.Image, fonction) -> Image.Image:
    sortie = Image.new("RGBA", image.size)
    sortie.putdata([fonction(p) for p in image.convert("RGBA").get_flattened_data()])
    return sortie


def violet(p):
    r, g, b, a = p
    return (*pixel_violet(r, g, b), a) if a else p


def plan(p):
    cle = (p[0] << 24) | (p[1] << 16) | (p[2] << 8) | p[3]
    nouvelle = COULEURS_PLAN.get(cle)
    return p if nouvelle is None else (*rvb(nouvelle >> 8), nouvelle & 0xFF)


def vitre(p):
    cle = (p[0] << 16) | (p[1] << 8) | p[2]
    if cle not in COULEURS_VITRE:
        return p
    gris, alpha = COULEURS_VITRE[cle]
    return (*rvb(gris), alpha)


def bord_du_cadre(pixel, a: int, b: int, vertical: bool):
    """Pixel du cadre d'origine, lu loin des angles ; None si (a, b) est dans le verre."""
    position = a if vertical else b
    if 2 <= position <= 12:
        return None
    return pixel(position, 8) if vertical else pixel(8, position)


def vitres_connectees(neutre: Image.Image) -> dict[str, Image.Image]:
    """Vitre de 2x2 blocs dont le cadre ne reste que sur les bords voulus.

    _c sans cadre, _cv cadre à gauche et à droite, _ch en haut et en bas, _cvh complet, _ci angles seuls ;
    _c<k> : bords k (1 gauche, 2 droite, 4 haut, 8 bas), recomposés quart de bloc par quart de bloc.
    """
    def pixel(x, y):
        return neutre.getpixel((x, y))

    verre, reflet = pixel(5, 10), pixel(4, 7)

    def couleur(nom: str, x: int, y: int):
        a, b = x % 16, y % 16
        diagonale = (x + y) % 32
        fond = reflet if 9 <= diagonale < 12 or diagonale == 14 else verre
        cote, plat = bord_du_cadre(pixel, a, b, True), bord_du_cadre(pixel, a, b, False)
        da, db = min(a, 15 - a), min(b, 15 - b)  # distance aux bords du bloc
        if nom == "_cv":
            return cote or fond
        if nom == "_ch":
            return plat or fond
        if nom == "_ci":
            return (cote if da >= db else plat) if cote and plat else fond
        if nom == "_cvh":
            if da in (2, 3) and db in (2, 3) and da + db <= 5 and pixel(a, b)[3] == 255:
                return pixel(a, b)
            if cote and (not plat or da <= db):
                return cote
            return plat or fond
        return fond

    def nom_du_quart(k: int, x: int, y: int) -> str:
        vertical = k & (1 if x % 16 < 8 else 2)
        horizontal = k & (4 if y % 16 < 8 else 8)
        return "_c" + ("v" if vertical else "") + ("h" if horizontal else "")

    def dessiner(choix) -> Image.Image:
        image = Image.new("RGBA", (32, 32))
        image.putdata([couleur(choix(x, y), x, y) for y in range(32) for x in range(32)])
        return image

    sortie = {nom: dessiner(lambda x, y, nom=nom: nom) for nom in ("_c", "_cv", "_ch", "_cvh", "_ci")}
    for k in range(16):
        if k not in (0, 3, 12, 15):  # déjà dessinées : _c, _cv, _ch, _cvh
            sortie[f"_c{k}"] = dessiner(lambda x, y, k=k: nom_du_quart(k, x, y))
    return sortie


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    with zipfile.ZipFile(sys.argv[1]) as jar:
        def lire(chemin: str) -> Image.Image:
            return Image.open(BytesIO(jar.read(chemin)))

        dossier_violet = RES_CREATIF / "block" / "violet"
        dossier_violet.mkdir(parents=True, exist_ok=True)
        noms = LISTE_VIOLETTES.read_text().split()
        for nom in noms:
            recolorer(lire(f"{BLOCS_SPACECRAFT}{nom}.png"), violet).save(dossier_violet / f"{nom}.png")

        (RES_CREATIF / "item").mkdir(parents=True, exist_ok=True)
        recolorer(lire("assets/spacecraft/textures/item/blueprint.png"), plan).save(
            RES_CREATIF / "item" / "plan_creatif.png")

        (RES_PEINTURE / "block").mkdir(parents=True, exist_ok=True)
        neutre = recolorer(lire(f"{BLOCS_SPACECRAFT}window_block.png"), vitre)
        neutre.save(RES_PEINTURE / "block" / "window_tinted.png")
        (RES_GLASS / "block").mkdir(parents=True, exist_ok=True)
        neutre.save(RES_GLASS / "block" / "window_tinted.png")
        for nom, image in vitres_connectees(neutre).items():
            image.save(RES_PEINTURE / "block" / f"window_tinted{nom}.png")

    print(f"{len(noms)} textures violettes, icône du Blueprint créatif et vitres neutres : prêtes.")


if __name__ == "__main__":
    main()
