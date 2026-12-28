"""Le générateur de camouflage : un socle aux coins coupés, quatre griffes, et un cube vert de vingt-sept morceaux qui flotte au milieu."""
import math, random
from PIL import Image
import cadre, planche, stockage
from stockage import LIGHT, LIGHT_H, LIGHT_S, G, G_H, G_S, NIGHT

M = 'spaceshield:block/'
RAMP = ((8, 74, 58), (18, 128, 98), (46, 200, 146), (142, 246, 204), (228, 255, 245))
SLEEP = ((18, 38, 34), (26, 56, 48), (36, 76, 64), (50, 98, 82), (70, 124, 104))
GREEN = ('cube', 'glow', 'lens', 'claw')
SEAM = (112, 114, 113)

def paint(kind, w, h, ramp=RAMP):
    """Une face de w x h pixels, deux par seizième de bloc."""
    im = Image.new('RGB', (w, h)); px = im.load(); rnd = random.Random(f'{kind}{w}x{h}')
    base, hi, lo = (G, G_H, G_S) if kind == 'graph' else (LIGHT, LIGHT_H, LIGHT_S)
    for y in range(h):
        for x in range(w):
            if kind == 'cube':
                i, j = x * 3 // w, y * 3 // h; x0, y0 = -(-i * w // 3), -(-j * h // 3); u, v = x - x0, y - y0
                gap = (i and u == 0) or (j and v == 0); k = 3 if (u == (1 if i else 0) or v == (1 if j else 0)) else 2 if (i + j + x + y) % 5 else 1
                c = ramp[0] if gap else ramp[k]
            elif kind == 'glow': c = ramp[3] if (x + y) % 4 else ramp[4]
            elif kind == 'lens':
                d = max(abs(x - (w - 1) / 2) / (w / 2), abs(y - (h - 1) / 2) / (h / 2)); c = ramp[4 - min(4, int(d * 4.9))] if int(d * w / 2 + .5) % 2 else ramp[max(0, 3 - min(3, int(d * 4)))]
            else:
                c = hi if y == 0 or x == 0 else lo if y == h - 1 or x == w - 1 else base
                n = rnd.choice((-3, -1, 0, 0, 0, 1, 3)); c = tuple(max(0, min(255, a + n)) for a in c)
            px[x, y] = c
    if kind == 'claw':
        # Une fente graphite au milieu de la griffe, avec un filet vert dedans.
        m = w // 2
        for y in range(2, h - 2):
            for x in range(m - 2, m + 2): px[x, y] = G_S if x in (m - 2, m + 1) or y in (2, h - 3) else ramp[2 if y % 4 else 3]
    if kind == 'plate':
        for k in range(3, w - 3):
            if h >= 12: px[k, 3] = px[k, h - 4] = SEAM
        for x, y in ((2, 2), (w - 3, 2), (2, h - 3), (w - 3, h - 3)):
            if h >= 5: px[x, y] = (104, 107, 108)
    if kind == 'rim' and w >= 16:
        # Le flanc du socle : deux joints, et des ouïes sombres au milieu.
        for y in range(h):
            for x in (w // 5, w - 1 - w // 5): px[x, y] = SEAM
        for x in range(w // 2 - 5, w // 2 + 5):
            for y in range(1, h - 1): px[x, y] = NIGHT if x % 3 else G
    if kind == 'graph' and w >= 8 and h >= 6:
        for x, y in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)): px[x, y] = NIGHT
    return im

def effects():
    """64 x 4, ce que le client anime : un morceau de cube éteint, puis allumé, et du blanc."""
    im = Image.new('RGBA', (64, 4), (255, 255, 255, 255)); px = im.load()
    for sheet, ramp in enumerate((SLEEP, RAMP)):
        for b in range(4):
            for a in range(4):
                edge = a in (0, 3) or b in (0, 3); px[sheet * 4 + a, b] = ramp[4 if (a, b) == (0, 0) else 3 if edge and (a == 0 or b == 0) else 1 if edge else 2] + (255,)
    return im

def light(im, colors=64):
    """Le même dessin, avec moins de couleurs : le fichier est deux fois plus léger."""
    return im.quantize(colors, Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE) if len(im.getcolors(99999)) > colors else im.convert('P', palette=Image.Palette.ADAPTIVE, colors=colors)

ATLAS = planche.Atlas(paint, GREEN, (RAMP, SLEEP), 64, 32)
def save(assets):
    for on in (True, False): elements(on, True)  # demande toutes les faces
    ATLAS.pack(); t = assets + 'textures/block/'
    light(ATLAS.im).save(t + 'cloak_generator.png', optimize=True); light(stockage.scorched(ATLAS.im)).save(t + 'cloak_generator_damaged.png', optimize=True)
    effects().save(assets + 'textures/effect/cloak.png', optimize=True)
    cadre.partial(stockage.port()).save(t + 'cloak_generator_partial.png', optimize=True)

SIDES = ('north', 'south', 'east', 'west')
# La place et la taille du cube servent aussi au client : voir CloakCube.
def elements(on, whole):
    els = []; dim = {'north': (0, 1), 'south': (0, 1), 'east': (2, 1), 'west': (2, 1), 'up': (0, 2), 'down': (0, 2)}
    def box(lo, hi, side, hide=(), half=(), turn=(), **kinds):
        edge = {'north': lo[2] == 0, 'south': hi[2] == 16, 'west': lo[0] == 0, 'east': hi[0] == 16, 'up': hi[1] == 16, 'down': lo[1] == 0}; faces = {}
        for d in SIDES + ('up', 'down'):
            if d in hide: continue  # collée à une autre pièce : jamais vue
            # half : une grande face sombre qu'on devine à peine, deux fois moins fine. turn : la même bande, dans l'autre sens.
            kind = kinds.get(d, side); w, h = (max(1, min(32, round((1 if d in half else 2) * (hi[k] - lo[k])))) for k in dim[d]); key = ATLAS.want(kind, *((h, w) if d in turn else (w, h)), on)
            faces[d] = {'texture': '#all', 'uv': ATLAS.uv(key) if ATLAS.at else [0, 0, 1, 1]}
            if d in turn: faces[d]['rotation'] = 90
            if edge[d]: faces[d]['cullface'] = d
        e = {'from': [round(v, 3) for v in lo], 'to': [round(v, 3) for v in hi], 'faces': faces}
        if on and side in ('cube', 'glow', 'lens'): e.update(shade=False, light_emission=15)
        els.append(e)
    # Le socle, coins coupés : quatre bandes qui partagent la même texture, et un fond graphite au milieu.
    box([2, 0, 0], [14, 2.6, 2], 'rim', hide=('south',), up='plate', down='plate'); box([2, 0, 14], [14, 2.6, 16], 'rim', hide=('north',), up='plate', down='plate')
    box([0, 0, 2], [2, 2.6, 14], 'rim', hide=('east',), turn=('up', 'down'), up='plate', down='plate'); box([14, 0, 2], [16, 2.6, 14], 'rim', hide=('west',), turn=('up', 'down'), up='plate', down='plate')
    box([2, 0, 2], [14, 3.4, 14], 'graph', hide=SIDES, half=('up', 'down'))
    box([2, 2.6, 2], [14, 3.4, 14], 'graph', hide=('up', 'down')); box([5, 3.4, 5], [11, 3.8, 11], 'lens', hide=('down',))
    # Quatre bornes, dans les coins.
    for x in (2.9, 11.3):
        for z in (2.9, 11.3):
            box([x, 3.4, z], [x + 1.8, 5.6, z + 1.8], 'graph', hide=('down',)); box([x + .3, 5.6, z + .3], [x + 1.5, 6, z + 1.5], 'glow', hide=('down',))
    # Les griffes : un pied, un coude qui rentre, et le bout penché sur le cube. a : le long du côté ; d : vers le milieu.
    for n, out in enumerate(('north', 'east', 'south', 'west')):
        back = ('south', 'west', 'north', 'east')[n]
        def claw(a0, y0, d0, a1, y1, d1, side, **more):
            lo, hi = {'north': ((a0, y0, d0), (a1, y1, d1)), 'south': ((a0, y0, 16 - d1), (a1, y1, 16 - d0)),
                      'west': ((d0, y0, a0), (d1, y1, a1)), 'east': ((16 - d1, y0, a0), (16 - d0, y1, a1))}[out]
            kinds = {k: v for k, v in more.items() if k in ('up', 'down')}
            if 'out' in more: kinds[out] = more['out']
            if 'back' in more: kinds[back] = more['back']
            box(lo, hi, side, hide=more.get('hide', ()), **kinds)
        claw(5.4, 2.6, .4, 10.6, 9.6, 2.6, 'plate', out='claw', back='claw', hide=('down',))
        claw(6, 9.6, 1, 10, 12.4, 3.2, 'graph')
        claw(6.4, 12.4, 1.6, 9.6, 14.4, 5.4, 'plate')
        claw(7, 12, 3.8, 9, 12.4, 5, 'glow', hide=('up',))
    if whole: box([4.9, 5.9, 4.9], [11.1, 12.1, 11.1], 'cube')
    return els

def models(dump, A):
    parts = [{'when': {'build_stage': 'frame'}, 'apply': {'model': 'spacecraft:block/construction_frame'}}]
    def tex(dirty): return {'all': M + 'cloak_generator' + dirty, 'particle': M + 'cloak_generator' + dirty}
    parts.append({'when': {'build_stage': 'partial'}, 'apply': {'model': M + 'cloak_generator_partial'}})
    dump(A + 'models/block/cloak_generator_partial.json', PARTIAL)
    # En service, le cube du modèle s'efface : le client dessine ses morceaux.
    for stage, dirty in (('complete', ''), ('damaged', '_damaged')):
        for lit in (True, False):
            name = f'cloak_generator{dirty}_{"on" if lit else "off"}'
            dump(A + f'models/block/{name}.json', {'parent': 'minecraft:block/block', 'textures': tex(dirty), 'elements': elements(lit, not lit)})
            parts.append({'when': {'build_stage': stage, 'lit': str(lit).lower()}, 'apply': {'model': M + name}})
    dump(A + 'models/block/cloak_generator_item.json', {'parent': 'minecraft:block/block', 'textures': tex(''), 'elements': elements(True, True)})
    dump(A + 'blockstates/cloak_generator.json', {'multipart': parts})
    dump(A + 'items/cloak_generator.json', {'model': {'type': 'minecraft:model', 'model': M + 'cloak_generator_item'}})

PARTIAL = {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'spaceshield:block/cloak_generator_partial'}}
C = 'gui.spaceshield.cloak.'
FR = {
 'block.spaceshield.cloak_generator': 'Générateur de camouflage',
 'block.spaceshield.cloak_generator.desc': "Rend tout le vaisseau invisible pendant quelques secondes, puis se recharge. Tirer le coupe.",
 C + 'status.ground': 'À poser sur un vaisseau', C + 'status.unbuilt': 'Bloc pas fini ou abîmé', C + 'status.low': 'Pas encore assez chargé', C + 'status.other': 'Un autre camouflage marche déjà',
 C + 'status.fired': 'Coupé : le vaisseau a tiré', C + 'status.power': "Pas assez d'électricité", C + 'status.seen': 'Touché : on te voit !', C + 'status.cloaked': 'Vaisseau invisible',
 C + 'status.ready': 'Prêt à disparaître', C + 'status.recharging': 'Se recharge',
 C + 'left': 'Temps restant', C + 'ready': 'Temps disponible', C + 'full': 'Recharge', C + 'in': 'Plein dans %s s', C + 'whole': 'Pleine', C + 'stuck': 'Arrêtée', C + 'running': 'Après',
 C + 'power': 'Consommation', C + 'use': '%s kW pendant que le vaisseau est invisible', C + 'start': 'Il faut au moins ça pour disparaître',
 C + 'switch.on': 'Invisible', C + 'switch.off': 'Disparaître',
 C + 'hud': 'CAMOUFLAGE', C + 'hud.cloaked': 'Invisible', C + 'hud.seen': 'Touché : on te voit !', C + 'hud.power': "Pas assez d'électricité", C + 'hud.recharging': 'Plein dans %s s', C + 'hud.ready': 'Prêt', 'gui.spaceshield.blocks': '%s blocs', 'gui.spaceshield.unbuilt': 'Bloc pas fini ou abîmé'}
EN = {
 'block.spaceshield.cloak_generator': 'Cloak Generator',
 'block.spaceshield.cloak_generator.desc': 'Makes the whole ship invisible for a few seconds, then recharges. Firing turns it off.',
 C + 'status.ground': 'Must be placed on a ship', C + 'status.unbuilt': 'Block unfinished or damaged', C + 'status.low': 'Not charged enough yet', C + 'status.other': 'Another cloak is already running',
 C + 'status.fired': 'Off: the ship fired', C + 'status.power': 'Not enough power', C + 'status.seen': 'Hit: you can be seen!', C + 'status.cloaked': 'Ship invisible',
 C + 'status.ready': 'Ready to vanish', C + 'status.recharging': 'Recharging',
 C + 'left': 'Time left', C + 'ready': 'Time available', C + 'full': 'Recharge', C + 'in': 'Full in %s s', C + 'whole': 'Full', C + 'stuck': 'Stopped', C + 'running': 'Afterwards',
 C + 'power': 'Power use', C + 'use': '%s kW while the ship is invisible', C + 'start': 'It needs at least this much to vanish',
 C + 'switch.on': 'Invisible', C + 'switch.off': 'Vanish',
 C + 'hud': 'CLOAK', C + 'hud.cloaked': 'Invisible', C + 'hud.seen': 'Hit: you can be seen!', C + 'hud.power': 'Not enough power', C + 'hud.recharging': 'Full in %s s', C + 'hud.ready': 'Ready', 'gui.spaceshield.blocks': '%s blocks', 'gui.spaceshield.unbuilt': 'Block unfinished or damaged'}
