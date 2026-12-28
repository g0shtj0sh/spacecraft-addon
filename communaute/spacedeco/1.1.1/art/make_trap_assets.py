"""Les icônes, les vignettes animées du menu, les textes et les petits fichiers des trappes et de l'outil de décoration.
À lancer depuis Code/spacedeco, après make_traps.py : python -W ignore art/make_trap_assets.py, puis art/make_neons.py"""
import json, os, sys
from concurrent.futures import ProcessPoolExecutor
from PIL import Image
sys.path.insert(0, 'art')
import trappes as T
from apercu import scene
A, D = 'src/main/resources/assets/spacedeco/', 'src/main/resources/data/'
IMAGES, LARGE, HAUT = 10, 96, 72
"""Vignettes du menu : une trappe 2x2 qui s'ouvre, en 5 colonnes et 2 lignes."""
NOMS = {
    'lens': ('Trappe objectif photo', 'Camera Lens Trapdoor', "Neuf lames sombres qui tournent et s'écartent comme dans un appareil photo.", 'Nine dark blades that swirl open like a camera lens.'),
    'iris': ('Trappe iris blanc', 'White Iris Trapdoor', "Six grandes lames blanches à repères orange, qui s'ouvrent en tournant.", 'Six large white blades with orange marks that swirl open.'),
    'shutter': ('Trappe obturateur', 'Shutter Trapdoor', 'Cinq lames bordées d\'orange, comme un obturateur.', 'Five orange-edged blades, like a shutter.'),
    'vortex': ('Trappe tourbillon', 'Vortex Trapdoor', "Des lames courbes en métal clair qui s'enroulent en s'ouvrant.", 'Curved bright metal blades that spiral open.'),
    'hatch': ('Écoutille', 'Submarine Hatch', "Le volant tourne pour déverrouiller, puis l'écoutille s'efface.", 'The wheel spins to unlock, then the hatch slides away.'),
    'conning': ('Trappe kiosque', 'Conning Tower Hatch', "Volant rouge et verrous orange : le volant tourne, puis les deux moitiés s'écartent.", 'Red wheel and orange latches: the wheel spins, then both halves part.'),
    'bathyscaphe': ('Trappe bathyscaphe', 'Bathyscaphe Hatch', 'Un lourd couvercle à hublot, tenu par des boulons.', 'A heavy bolted lid with a porthole.'),
    'torpedo': ('Tube lance-torpilles', 'Torpedo Tube Hatch', "Huit verrous en étoile : le centre tourne, puis la porte s'ouvre en deux.", 'Eight latches in a star: the centre turns, then the door splits in two.'),
    'airlock': ('Trappe de sas', 'Airlock Trapdoor', 'Deux panneaux blancs et une bande de danger au milieu.', 'Two white panels with a hazard strip in the middle.'),
    'corners': ('Trappe quatre coins', 'Four Corners Trapdoor', "Quatre panneaux qui partent chacun dans leur coin.", 'Four panels, each sliding into its own corner.'),
    'fangs': ('Trappe à crocs', 'Interlocking Trapdoor', "Deux panneaux aux dents emboîtées, qui se séparent.", 'Two panels with interlocking teeth that pull apart.'),
    'blinds': ('Trappe rideau', 'Roller Trapdoor', "Des lattes qui glissent toutes du même côté.", 'Slats that all slide to one side.'),
    'porthole': ('Trappe hublot', 'Porthole Trapdoor', "Un grand hublot bleu coupé en deux.", 'A large blue porthole split in two.'),
    'armored': ('Trappe blindée', 'Armored Trapdoor', "D'épaisses plaques boulonnées, pour les endroits qui prennent des coups.", 'Thick bolted plates, for places that take a beating.'),
    'cross': ('Trappe croix', 'Cross Trapdoor', "Quatre triangles qui s'ouvrent en croix, avec des lignes de lumière.", 'Four triangles that open in a cross, with light strips.'),
    'neon': ('Trappe néon', 'Neon Trapdoor', "Panneaux sombres et trait de lumière turquoise.", 'Dark panels with a turquoise line of light.')}
COMMUN = ("Clic : ouvrir ou fermer. Fermée, elle garde l'air.", 'Click to open or close. Keeps the air in when closed.')


def dump(p, o):
    os.makedirs(os.path.dirname(p), exist_ok=True); json.dump(o, open(p, 'w', encoding='utf-8', newline='\n'), indent=1, ensure_ascii=False)


def icone(style, n):
    """32 x 32 : plus la trappe est grande, plus elle remplit sa case."""
    im = scene(style, n, 0, W0=128, H0=128, z=(4.7, 2.75, 2.0)[n - 1], yaw=-30, pitch=48); im = im.resize((32, 32), Image.BOX)
    r, g, b, a = im.split(); a = a.point(lambda v: 255 if v > 110 else 0); Image.merge('RGBA', (r, g, b, a)).save(A + f'textures/item/trap/{style}_{n}.png', optimize=True)


def vignettes(style):
    s = Image.new('RGBA', (LARGE * 5, HAUT * 2))
    for k in range(IMAGES):
        im = scene(style, 2, round(k * 12 / (IMAGES - 1)), W0=LARGE * 2, H0=HAUT * 2, z=4.0, yaw=-22, pitch=52).resize((LARGE, HAUT), Image.BOX); s.paste(im, (k % 5 * LARGE, k // 5 * HAUT))
    s.save(A + f'textures/gui/trap/{style}.png', optimize=True)


if __name__ == '__main__':
    for d in ('textures/item/trap', 'textures/gui/trap'): os.makedirs(A + d, exist_ok=True)
    with ProcessPoolExecutor(3) as pool:
        for f in [pool.submit(vignettes, i) for i in T.IDS] + [pool.submit(icone, i, n) for i in T.IDS for n in (1, 2, 3)]: f.result()
    Image.new('RGBA', (16, 16), (255, 255, 255, 255)).save(A + 'textures/block/trap/plain.png')
    ids = [f'trap_{i}_{n}' for n in (1, 2, 3) for i in T.IDS]
    for n in (1, 2, 3):
        for i in T.IDS:
            b = f'trap_{i}_{n}'
            dump(A + f'blockstates/{b}.json', {'variants': {'': {'fabric:type': 'spacedeco:trap'}}})
            dump(A + f'items/{b}.json', {'model': {'type': 'minecraft:model', 'model': f'spacedeco:item/{b}'}})
            dump(A + f'models/item/{b}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'spacedeco:item/trap/{i}_{n}'}})
    for t in ('minecraft/tags/block/mineable/pickaxe', 'spacecraft/tags/block/grid_member'): dump(D + t + '.json', {'values': ['spacedeco:' + b for b in ids]})
    for k, lang in enumerate(('fr_fr', 'en_us')):
        p = A + f'lang/{lang}.json'; L = {a: v for a, v in json.load(open(p, encoding='utf-8')).items() if '.trap' not in a and 'deco_tool' not in a and 'gui.spacedeco' not in a and 'category.decoration' not in a}
        for n in (1, 2, 3):
            for i in T.IDS: b = f'block.spacedeco.trap_{i}_{n}'; L[b] = f'{NOMS[i][k]} {n}x{n}'; L[b + '.desc'] = NOMS[i][k + 2] + ' ' + COMMUN[k]
        L.update({a: v[k] for a, v in {
            'gui.spacedeco.config.trap.auto': ("S'ouvre toute seule quand on approche", 'Opens by itself when someone comes close'),
            'gui.spacecraft.palette.category.decoration': ('Décoration', 'Decoration'),
            'gui.spacedeco.styles.title': ('TRAPPES %sx%s : LES STYLES', 'TRAPDOORS %sx%s: STYLES'),
            'gui.spacedeco.styles.open': ('Clic droit : voir les %s styles', 'Right click: see the %s styles'),
            'gui.spacedeco.styles.weld': ('Soudure : %s s', 'Welding: %s s'),
            'gui.spacedeco.styles.mass': ('Masse : %s', 'Mass: %s'),
            'gui.spacedeco.styles.bar': ('Ta barre', 'Your hotbar'),
            'gui.spacedeco.styles.hint': ('Clic : choisir · 1–9 : raccourci · Clic droit : retour', 'Click: choose · 1–9: shortcut · Right click: back'),
            'gui.spacedeco.styles.need': ("Garde l'outil sur toi pour créer des raccourcis", 'Keep the tool on you to make shortcuts')}.items()})
        dump(p, L)
    print(len(ids), 'blocs')
