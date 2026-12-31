"""Pack complet : pack.py <assets/minecraft 26.2 extraits> <index des assets> <objects> <dossier du pack>
Des ressources du jeu on ne lit que les noms, tailles et réglages (découpe, animation) : aucun pixel copié."""
import json, os, sys, glob, shutil
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from base import *
import ecrans as E, affichage, elements as L, conteneurs as K

RES, INDEX, OBJ, P = sys.argv[1:5]
GUI = RES + '/textures/gui/'
VERSION = '1.0.1'
shutil.rmtree(P, ignore_errors=True)
faits = {}

GARDES = {  # laissé d'origine, avec la raison
    'title/': 'logos Minecraft / Mojang : marque, on ne la redessine pas', 'realms/': 'photos publicitaires de Realms',
    'presets/': 'photo d\'exemple d\'un type de monde'}


def pose(im, chemin, ns='minecraft'):
    f = f'{P}/assets/{ns}/textures/{chemin}.png'
    os.makedirs(os.path.dirname(f), exist_ok=True)
    im.save(f, optimize=True)
    if chemin.startswith('gui/'):
        faits[chemin[4:]] = im.size
        nom = chemin.replace('gui/sprites/', '')
        m = L.META.get(nom) if chemin.startswith('gui/sprites/') else None
        if not m and os.path.exists(GUI + chemin[4:] + '.png.mcmeta'):
            m = json.load(open(GUI + chemin[4:] + '.png.mcmeta'))
        if m:
            json.dump(m, open(f + '.mcmeta', 'w'))


def ecrit(o, chemin):
    f = f'{P}/{chemin}'
    os.makedirs(os.path.dirname(f), exist_ok=True)
    json.dump(o, open(f, 'w'), ensure_ascii=True, separators=(',', ':'))


ecrit({'pack': {'description': f'SpaceCraft Interfaces {VERSION}\nToutes les interfaces, façon poste de pilotage', 'min_format': 88, 'max_format': 88}}, 'pack.mcmeta')
import subprocess, tempfile, shutil
with tempfile.TemporaryDirectory() as d:
    subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'logo.py'), d], check=True)
    shutil.copy(d + '/logo.png', P + '/pack.png')
C, S = 'gui/container/', 'gui/sprites/container/'
for n, f in (('furnace', E.four), ('crafting_table', E.craft), ('anvil', E.enclume), ('enchanting_table', E.enchantement), ('creative_inventory/tab_items', E.creatif)):
    pose(f(), C + n)
for n, im in L.fonds().items():
    pose(im, 'gui/' + n)
for n, im in L.sprites().items():
    pose(im, 'gui/sprites/' + n)
for n, im in affichage.sprites().items():
    pose(im, 'gui/sprites/hud/' + n)
fl, feu = E.four_vivant()
pose(fl, S + 'furnace/burn_progress'); pose(feu, S + 'furnace/lit_progress')
pose(E.champ_nom(), S + 'anvil/text_field'); pose(E.champ_nom(False), S + 'anvil/text_field_disabled')
for nom, e in (('', 'on'), ('_disabled', 'off'), ('_highlighted', 'survol')):
    pose(E.ligne_signal(e), S + 'enchanting_table/enchantment_slot' + nom)
for n in (1, 2, 3):
    pose(E.niveau(n), S + f'enchanting_table/level_{n}'); pose(E.niveau(n, False), S + f'enchanting_table/level_{n}_disabled')
for haut in (True, False):
    for choisi in (True, False):
        for i in range(1, 8):
            pose(E.onglet(haut, choisi), S + f"creative_inventory/tab_{'top' if haut else 'bottom'}_{'' if choisi else 'un'}selected_{i}")
pose(E.ascenseur(), S + 'creative_inventory/scroller'); pose(L.eteint(E.ascenseur()), S + 'creative_inventory/scroller_disabled')
b = Toile(256, 256)
for x, y in ((0, 0), (20, 0), (0, 12)):
    b.im.paste(E.boutons_pages(), (x, y))
pose(b.im, 'gui/creative_buttons', 'fabric')
for i, im in enumerate(L.panorama()):
    pose(im, f'gui/title/background/panorama_{i}')
pose(Image.new('RGBA', (16, 128), (0, 0, 0, 0)), 'gui/title/background/panorama_overlay')

# Écrans entiers portés par le titre traduit (police) : le nom normal suit, toujours lisible
M = E.MARGE
ECRANS = {'container.enderchest': ('ecran_ender', E.ender, 'Ender Chest', '\uf5b0'), 'container.barrel': ('ecran_tonneau', K.tonneau, 'Barrel', '\uf5b1'),
          'container.chestDouble': ('ecran_grand_coffre', K.grand_coffre, 'Large Chest', '\uf5b2')}
prov, larg = [], None
for cle, (f, dessin, en, car) in ECRANS.items():
    im = dessin(); larg = im.width
    pose(im, 'font/' + f)
    prov.append({'type': 'bitmap', 'file': f'minecraft:font/{f}.png', 'height': im.height, 'ascent': 13, 'chars': [car]})
ecrit({'providers': [{'type': 'space', 'advances': {'\uf5a0': -(8 + M), '\uf5a1': 8 + M - larg - 1}}] + prov}, 'assets/minecraft/font/default.json')
# 1.0.1 : menus dont un autre pack placé plus bas remplace le nom par un dessin ; on remet le vrai nom du jeu
BATEAUX = ['acacia', 'birch', 'cherry', 'dark_oak', 'jungle', 'mangrove', 'oak', 'pale_oak', 'spruce']
TITRES = ['container.' + n for n in ('dropper', 'dispenser', 'enchant', 'repair', 'cartography_table', 'stonecutter', 'upgrade')] \
    + ['entity.minecraft.chest_minecart', 'entity.minecraft.bamboo_chest_raft'] + [f'entity.minecraft.{b}_chest_boat' for b in BATEAUX]
CLES = [*ECRANS, *TITRES]
en = json.load(open(RES + '/lang/en_us.json'))
langues = {'en_us': {c: en[c] for c in CLES} | {k: v[2] for k, v in ECRANS.items()}}
for k, v in json.load(open(INDEX))['objects'].items():
    if k.startswith('minecraft/lang/') and k.endswith('.json'):
        f = f"{OBJ}/{v['hash'][:2]}/{v['hash']}"
        d = json.load(open(f)) if os.path.exists(f) else {}
        d = {c: d[c] for c in CLES if c in d}
        if d:
            langues[os.path.basename(k)[:-5]] = d
for l, d in langues.items():
    ecrit({c: '\u00a7f\uf5a0' + ECRANS[c][3] + '\uf5a1\u00a7r' + nom if c in ECRANS else nom for c, nom in d.items()}, f'assets/minecraft/lang/{l}.json')

# 1.0.1 : texte du jeu dessiné normalement, même si un pack placé plus bas remplace ce programme (lettres envoyées dans le coin de l'écran)
os.makedirs(P + '/assets/minecraft/shaders/core', exist_ok=True)
for e in ('vsh', 'fsh'):
    shutil.copy(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'texte.' + e), f'{P}/assets/minecraft/shaders/core/text.{e}')

# ---------------------------------------------- contrôles
err = []
tous = {f[len(GUI):-4]: Image.open(f).size for f in glob.glob(GUI + '**/*.png', recursive=True)}
manque = [n for n in tous if n not in faits and not any(n.startswith(g) for g in GARDES)]
for n in sorted(manque):
    err.append('OUBLIÉ ' + n)
for n, t in faits.items():
    if n in tous and tous[n] != t and 'panorama' not in n:
        err.append(f'TAILLE {n} {t} au lieu de {tous[n]}')
    if n not in tous and n != 'creative_buttons':
        err.append('INCONNU ' + n)
cases = json.load(open(os.path.dirname(os.path.abspath(__file__)) + '/cases.json'))
nb = 0
lum = lambda c: c[0] * .3 + c[1] * .59 + c[2] * .11
for n, l in cases.items():
    im = Image.open(f'{P}/assets/minecraft/textures/gui/container/{n}.png').convert('RGBA')
    for x, y, k in l:
        nb += 1
        g = lambda a, b: im.getpixel((x + a, y + b))
        milieu, coin = g(k // 2, 1), g(k // 2, 0)
        plein = all(g(a, b)[3] == 255 for a in (1, k // 2, k - 2) for b in (1, k // 2, k - 2))
        if not (plein and lum(coin) < lum(milieu) - 12 and lum(g(k // 2, k - 1)) > lum(g(k // 2, k - 2)) + 12):
            err.append(f'CASE {n} {x},{y}')
print(len(faits), 'images,', len(langues), 'langues,', nb, 'cases contrôlées,', sum(1 for n in tous if any(n.startswith(g) for g in GARDES)), "laissées d'origine")
print('\n'.join(err) or 'CONTRÔLE OK')
json.dump({'faits': sorted(faits), 'gardes': GARDES}, open(P + '/../pack-liste.json', 'w'))
sys.exit(bool(err))
