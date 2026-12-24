"""Le générateur de bouclier : deux plaques et quatre montants, un gyroscope bleu au milieu ; et la coque d'énergie avec ses craquelures."""
import json, math, random
from PIL import Image
import cadre, stockage
from stockage import LIGHT, LIGHT_H, LIGHT_S, G, G_H, G_S, NIGHT, ORANGE, ORANGE_S

M = 'spaceshield:block/'
SEAM, DOT = (112, 114, 113), (104, 107, 108)
RAMP = ((18, 60, 168), (34, 104, 224), (74, 162, 255), (150, 214, 255), (228, 248, 255))
SLEEP = ((20, 30, 56), (26, 42, 78), (34, 56, 100), (44, 70, 120), (60, 90, 146))
BLUE = ('core', 'blade', 'pale', 'deep', 'glow')

def paint(kind, w, h, ramp=RAMP):
    """Une face de w x h pixels, deux par seizième de bloc."""
    im = Image.new('RGB', (w, h)); px = im.load(); rnd = random.Random(f'{kind}{w}x{h}')
    base, hi, lo = (G, G_H, G_S) if kind == 'graph' else (LIGHT, LIGHT_H, LIGHT_S)
    for y in range(h):
        for x in range(w):
            if kind == 'glow': c = tuple(round(a + (b - a) * (.5 + .5 * math.cos(x / w * 2 * math.pi))) for a, b in zip(ramp[1], ramp[3]))
            elif kind == 'pale': c = ramp[3] if (x // 2) % 3 else ramp[4]
            elif kind == 'deep': c = ramp[1] if (x + y) % 5 else ramp[2]
            elif kind == 'blade': c = ramp[4 if x in (0, w - 1) or y in (0, h - 1) else 2 if (x + y) % 6 else 3]
            elif kind == 'core':
                d = max(abs(x - (w - 1) / 2) / (w / 2), abs(y - (h - 1) / 2) / (h / 2)); k = 4 - min(4, int(d * 4.6))
                c = ramp[max(0, min(4, k + rnd.choice((-1, 1)))) if rnd.random() < .14 else k]
            else:
                c = hi if y == 0 or x == 0 else lo if y == h - 1 or x == w - 1 else base
                n = rnd.choice((-3, -1, 0, 0, 0, 1, 3)); c = tuple(max(0, min(255, a + n)) for a in c)
            px[x, y] = c
    if kind in ('light', 'tag', 'hatch') and w >= 20 and h >= 5:
        for y in range(h):
            for x in (w // 4, w - 1 - w // 4): px[x, y] = SEAM
            for x in (w // 4 + 1, w - w // 4): px[x, y] = LIGHT_H
    if kind not in BLUE and w >= 10 and h >= 5:
        for x, y in ((2, 2), (w - 3, 2), (2, h - 3), (w - 3, h - 3)): px[x, y] = NIGHT if kind == 'graph' else DOT
    if kind == 'tag':
        for x in range(w // 2 - 4, w // 2 + 4): px[x, h // 2 - 1] = ORANGE; px[x, h // 2] = ORANGE_S
    if kind == 'hatch':
        # Une bouche d'aération ronde, avec un voyant bleu au milieu.
        for y in range(h):
            for x in range(w):
                r = math.hypot(x - (w - 1) / 2, y - (h - 1) / 2)
                if r < w * .27: px[x, y] = G_H if r > w * .23 else NIGHT if y % 3 == 0 else G
                if r < w * .09: px[x, y] = RAMP[2] if r > w * .05 else RAMP[3]
    if kind == 'graph' and w >= 16 and h >= 16:
        for k in range(4, w - 4): px[k, 4] = px[k, h - 5] = px[4, k] = px[w - 5, k] = NIGHT
    return im

class Atlas:
    """Une seule planche de 64 x 64 pour tout le bloc : les pièces bleues y sont deux fois, allumées et éteintes."""
    def __init__(self, paint=None, glowing=None, ramps=None, w=64, h=64):
        self.w = w; self.h = h; self.faces = {}; self.at = {}; self.paint = paint or globals()['paint']; self.glowing = glowing or BLUE; self.ramps = ramps or (RAMP, SLEEP)
    def want(self, kind, w, h, on):
        key = (kind, w, h, on or kind not in self.glowing); self.faces[key] = None; return key
    def pack(self):
        """Les plus grandes d'abord, chacune dans le plus petit trou qui lui va."""
        self.im = Image.new('RGB', (self.w, self.h), G_S); free = [(0, 0, self.w, self.h)]
        for key in sorted(self.faces, key=lambda k: (-max(k[1], k[2]), -k[1] * k[2], k[0])):
            kind, w, h, on = key; x, y, fw, fh = min((f for f in free if f[2] >= w and f[3] >= h), key=lambda f: min(f[2] - w, f[3] - h))
            free.remove((x, y, fw, fh)); self.at[key] = (x, y); self.im.paste(self.paint(kind, w, h, self.ramps[0 if on else 1]), (x, y))
            free += [(x + w, y, fw - w, h), (x, y + h, fw, fh - h)] if fw - w < fh - h else [(x + w, y, fw - w, fh), (x, y + h, w, fh - h)]
    def uv(self, key): x, y = self.at[key]; k, l = 16 / self.w, 16 / self.h; return [x * k, y * l, (x + key[1]) * k, (y + key[2]) * l]

def core():
    """64 x 16, ce que le client fait tourner : l'anneau debout, l'anneau couché (un côté clair, un côté sombre), le cœur."""
    im = Image.new('RGBA', (64, 16))
    for i, kind in enumerate(('blade', 'pale', 'deep', 'core')): im.paste(paint(kind, 16, 16), (16 * i, 0))
    # Le liseré de l'anneau reste fin une fois étiré sur chaque côté.
    px = im.load()
    for y in range(16):
        for x in range(32, 48): px[x, y] = RAMP[2 if x % 8 < 2 else 1 if y > 1 else 2] + (255,)
    for y in range(16):
        for x in range(16): px[x, y] = (RAMP[4] if y in (0, 1, 14, 15) or x in (0, 15) else RAMP[2] if (x // 2 + y // 4) % 4 else RAMP[3]) + (255,)
    return im

def shell():
    """64 x 320 : la trame du bouclier, puis quatre étages de craquelures. Une image couvre 4 x 4 blocs et se répète."""
    im = Image.new('RGBA', (64, 320), (0, 0, 0, 0)); px = im.load(); line = set()
    for row in range(8):
        for col in range(4):
            x0, y0 = col * 16 + (row % 2) * 8, row * 8
            for v in range(4, 8): line.add((x0 % 64, (y0 + v) % 64))
            for u in range(16): line.add(((x0 + u) % 64, (y0 + (4 - (u + 1) // 2 if u < 8 else (u - 7) // 2)) % 64))
    for y in range(64):
        for x in range(64):
            near = any(((x + a) % 64, (y + b) % 64) in line for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            px[x, y] = (255, 255, 255, 215) if (x, y) in line else (235, 240, 255, 96) if near else (205, 220, 255, 52)
    # Chaque étage garde les fentes du précédent et en ajoute.
    rnd = random.Random(8); hard, soft = set(), set()
    def crack(x, y, way, length, branches):
        """Une fente : des bouts droits de quelques pixels, qui tournent un peu à chaque fois."""
        while length > 0:
            step = rnd.randrange(3, 7)
            for _ in range(step):
                p = (round(x) % 64, round(y) % 64); hard.add(p); soft.add((p[0], (p[1] + 1) % 64))
                x += math.cos(way); y += math.sin(way)
            length -= step; way += rnd.choice((-1, 1)) * rnd.uniform(.35, .9)
            if branches and rnd.random() < .45: crack(x, y, way + rnd.choice((-1, 1)) * rnd.uniform(.8, 1.4), rnd.randrange(4, 9), 0)
    # Les étoiles naissent loin les unes des autres ; les derniers étages les relient.
    stars = [(14, 18), (46, 44), (50, 12), (16, 50), (32, 30), (62, 30), (32, 62), (2, 34)]
    for stage, (some, arms, length) in enumerate(((stars[:2], 3, 9), (stars[2:4], 4, 13), (stars[4:6], 4, 17), (stars[6:], 5, 20)), 1):
        for x, y in some:
            way = rnd.uniform(0, 2 * math.pi)
            for arm in range(arms): crack(x, y, way + arm * 2 * math.pi / arms + rnd.uniform(-.3, .3), length, 1)
        for x, y in soft - hard: px[x, y + 64 * stage] = (255, 255, 255, 70)
        for x, y in hard: px[x, y + 64 * stage] = (255, 255, 255, 255)
    return im

ATLAS = Atlas()
def save(assets):
    for on in (True, False): elements(on, True)  # demande toutes les faces
    ATLAS.pack(); t = assets + 'textures/block/'
    ATLAS.im.save(t + 'shield_generator.png', optimize=True); stockage.scorched(ATLAS.im).save(t + 'shield_generator_damaged.png', optimize=True)
    cadre.partial(stockage.port()).save(t + 'shield_generator_partial.png', optimize=True)
    shell().save(assets + 'textures/effect/shield.png', optimize=True)

SIDES = ('north', 'south', 'east', 'west')
# Les mêmes mesures servent au client, qui dessine les anneaux quand ils tournent : voir Shields.rings.
def elements(on, moving):
    """Deux plaques et quatre montants ; dedans, si {moving}, les anneaux et le cœur à l'arrêt."""
    els = []; dim = {'north': (0, 1), 'south': (0, 1), 'east': (2, 1), 'west': (2, 1), 'up': (0, 2), 'down': (0, 2)}
    def box(lo, hi, side, up=None, down=None, turn=None, hide=()):
        edge = {'north': lo[2] == 0, 'south': hi[2] == 16, 'west': lo[0] == 0, 'east': hi[0] == 16, 'up': hi[1] == 16, 'down': lo[1] == 0}; faces = {}
        for d in SIDES + ('up', 'down'):
            if d in hide: continue  # collée à une autre pièce : jamais vue
            kind = side if d in SIDES else (up or side) if d == 'up' else (down or up or side)
            size = [1, 2][kind != 'glow']; w, h = (max(1, min(32, round(size * (hi[k] - lo[k])))) for k in dim[d]); key = ATLAS.want(kind, w, h, on)
            faces[d] = {'texture': '#all', 'uv': ATLAS.uv(key) if ATLAS.at else [0, 0, 1, 1]}
            if edge[d] and not turn: faces[d]['cullface'] = d
        e = {'from': [round(v, 3) for v in lo], 'to': [round(v, 3) for v in hi], 'faces': faces}
        if turn: e['rotation'] = {'origin': [8, 8, 8], 'axis': turn, 'angle': 45}
        if on and side in BLUE: e.update(shade=False, light_emission=15)
        els.append(e)
    def both(lo, hi, side):
        box(lo, hi, side, hide=('down',)); box([lo[0], 16 - hi[1], lo[2]], [hi[0], 16 - lo[1], hi[2]], side, hide=('up',))
    box([0, 0, 0], [16, 2.6, 16], 'tag', 'light'); box([0, 13.4, 0], [16, 16, 16], 'tag', 'hatch', 'light')
    both([1.2, 2.6, 1.2], [14.8, 3.3, 14.8], 'graph'); both([4.6, 3.3, 4.6], [11.4, 3.7, 11.4], 'glow')
    for x in (.6, 12.8):
        for z in (.6, 12.8):
            box([x, 2.6, z], [x + 2.6, 13.4, z + 2.6], 'graph', hide=('up', 'down'))
            box([x - .15 if x < 8 else x + .15, 6.6, z - .15 if z < 8 else z + .15], [x + 2.45 if x < 8 else x + 2.75, 9.4, z + 2.45 if z < 8 else z + 2.75], 'light')
    if moving:
        for r, thick, a, b, kinds, up in ((4.2, .8, 7.4, 8.6, ('blade', 'blade'), True), (5.6, .8, 7.3, 8.7, ('pale', 'deep'), False)):
            half = r * math.tan(math.pi / 8)
            for diag in (0, 1):
                turn = ('z' if up else 'y') if diag else None
                ends = ('west', 'east'), (('down', 'up') if up else ('north', 'south'))
                for n, (lo, hi) in enumerate((((8 - half, 8 - r), (8 + half, 8 - r + thick)), ((8 - half, 8 + r - thick), (8 + half, 8 + r)), ((8 + r - thick, 8 - half), (8 + r, 8 + half)), ((8 - r, 8 - half), (8 - r + thick, 8 + half)))):
                    box([lo[0], lo[1], a] if up else [lo[0], a, lo[1]], [hi[0], hi[1], b] if up else [hi[0], b, hi[1]], kinds[diag], turn=turn, hide=ends[n // 2])
        box([6.2, 6.2, 6.2], [9.8, 9.8, 9.8], 'core', turn='y')
    return els

def models(dump, A):
    parts = [{'when': {'build_stage': 'frame'}, 'apply': {'model': 'spacecraft:block/construction_frame'}}]
    def tex(dirty): return {'all': M + 'shield_generator' + dirty, 'particle': M + 'shield_generator' + dirty}
    dump(A + 'models/block/shield_generator_partial.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': M + 'shield_generator_partial'}})
    parts.append({'when': {'build_stage': 'partial'}, 'apply': {'model': M + 'shield_generator_partial'}})
    # Allumé, les anneaux du modèle s'effacent : le client dessine ceux qui tournent.
    for stage, dirty in (('complete', ''), ('damaged', '_damaged')):
        for lit in (True, False):
            state = 'on' if lit else 'off'; name = f'shield_generator{dirty}_{state}'
            dump(A + f'models/block/{name}.json', {'parent': 'minecraft:block/block', 'textures': tex(dirty), 'elements': elements(lit, not lit)})
            parts.append({'when': {'build_stage': stage, 'lit': str(lit).lower()}, 'apply': {'model': M + name}})
    dump(A + 'models/block/shield_generator_item.json', {'parent': 'minecraft:block/block', 'textures': tex(''), 'elements': elements(True, True)})
    dump(A + 'blockstates/shield_generator.json', {'multipart': parts})
    dump(A + 'items/shield_generator.json', {'model': {'type': 'minecraft:model', 'model': M + 'shield_generator_item'}})

G_ = 'gui.spaceshield.'
FR = {
 'block.spaceshield.shield_generator': 'Générateur de bouclier',
 'block.spaceshield.shield_generator.desc': "Enveloppe tout le vaisseau d'un bouclier qui encaisse tirs, explosions et collisions. Plus le vaisseau est grand, plus il consomme.",
 G_ + 'status.ground': 'À poser sur un vaisseau', G_ + 'status.other': 'Ce vaisseau a déjà un bouclier', G_ + 'status.broken': 'Bouclier rompu',
 G_ + 'status.power': "Pas assez d'électricité", G_ + 'status.up': 'Bouclier prêt', G_ + 'status.charging': 'Première charge', G_ + 'status.recharging': 'Se recharge',
 G_ + 'off': 'Bouclier coupé', G_ + 'unbuilt': 'Bloc pas fini ou abîmé', G_ + 'integrity': 'Intégrité', G_ + 'points': 'Réserve', G_ + 'power': 'Consommation', G_ + 'half': "Au-dessus de ce repère, il arrête tous les coups", G_ + 'blocks': '%s blocs',
 G_ + 'share': 'Coups arrêtés', G_ + 'full': 'Plein dans %s s', G_ + 'restart': 'Repart dans %s s', G_ + 'switch.on': 'Allumé', G_ + 'switch.off': 'Éteint',
 G_ + 'hud.cloaked': 'En pause : camouflage', G_ + 'hud': 'BOUCLIER', G_ + 'hud.off': 'Éteint', G_ + 'hud.up': 'Prêt', G_ + 'hud.charging': 'Se charge', G_ + 'hud.broken': 'Rompu : %s s', G_ + 'hud.power': "Pas assez d'électricité"}
EN = {
 'block.spaceshield.shield_generator': 'Shield Generator',
 'block.spaceshield.shield_generator.desc': 'Wraps the whole ship in a shield that takes shots, explosions and collisions. The bigger the ship, the more power it needs.',
 G_ + 'status.ground': 'Must be placed on a ship', G_ + 'status.other': 'This ship already has a shield', G_ + 'status.broken': 'Shield broken',
 G_ + 'status.power': 'Not enough power', G_ + 'status.up': 'Shield ready', G_ + 'status.charging': 'First charge', G_ + 'status.recharging': 'Recharging',
 G_ + 'off': 'Shield off', G_ + 'unbuilt': 'Block unfinished or damaged', G_ + 'integrity': 'Integrity', G_ + 'points': 'Reserve', G_ + 'power': 'Power use', G_ + 'half': 'Above this mark, it stops every hit', G_ + 'blocks': '%s blocks',
 G_ + 'share': 'Damage stopped', G_ + 'full': 'Full in %s s', G_ + 'restart': 'Back in %s s', G_ + 'switch.on': 'On', G_ + 'switch.off': 'Off',
 G_ + 'hud.cloaked': 'Paused: cloaked', G_ + 'hud': 'SHIELD', G_ + 'hud.off': 'Off', G_ + 'hud.up': 'Ready', G_ + 'hud.charging': 'Charging', G_ + 'hud.broken': 'Broken: %s s', G_ + 'hud.power': 'Not enough power'}
