"""Le rayon tracteur : tôles claires et graphite, et une parabole à gradins qui s'allume en violet."""
import json, math, random
from PIL import Image
import cadre, stockage
from stockage import LIGHT, LIGHT_H, LIGHT_S, G, G_H, G_S, NIGHT, ORANGE, ORANGE_S, YELLOW, shade

M = 'spacetractor:block/'
R = {}

def sheet():
    """La planche du bloc ; les branchements dorés viennent de celle du stockage."""
    kept = dict(stockage.R); base = stockage.sheet(); stockage.R.clear()
    s = stockage.Sheet()
    s.im.paste(base.crop((38, 0, 64, 32)), (38, 0))
    for name, box in (('port', (38, 0, 14, 14)), ('rim', (38, 14, 14, 4)), ('rimv', (52, 14, 4, 14)), ('dark', (52, 0, 12, 12))): stockage.R[name] = box
    seam, dot = (112, 114, 113), (104, 107, 108)
    # Le tour de la bouche : quatre grosses tôles, un onglet orange au milieu, une bande de sécurité en bas.
    for name, y in (('lip', 0), ('hazard', 6), ('edge', 12)):
        s.piece(name, 0, y, 32, 6, LIGHT); s.put(name, [(u, 0) for u in range(32)], LIGHT_H); s.put(name, [(u, 5) for u in range(32)], LIGHT_S)
        s.put(name, [(2, 2), (29, 2)], dot)
        if name != 'hazard': s.put(name, [(u, v) for u in (7, 24) for v in range(6)], seam); s.put(name, [(u, v) for u in (8, 25) for v in range(6)], LIGHT_H)
    s.put('lip', [(u, v) for u in range(12, 20) for v in range(2, 5)], G_S); s.put('lip', [(u, 3) for u in range(13, 19)], ORANGE); s.put('lip', [(u, 4) for u in range(13, 19)], ORANGE_S)
    s.put('hazard', [(u, v) for u in range(8, 24) for v in range(1, 5)], [NIGHT][0]); s.put('hazard', [(u, v) for u in range(8, 24) for v in range(1, 5) if (u + v) % 4 < 2], YELLOW)
    for name, x in (('post', 0), ('jamb', 6)):
        s.piece(name, x, 18, 6, 20, LIGHT); s.put(name, [(0, v) for v in range(20)], LIGHT_H); s.put(name, [(5, v) for v in range(20)], LIGHT_S)
        s.put(name, [(u, 9) for u in range(6)], seam); s.put(name, [(u, 10) for u in range(6)], LIGHT_H)
    s.put('jamb', [(u, v) for u in range(2, 5) for v in range(6, 14)], G_S); s.put('jamb', [(3, v) for v in range(7, 13)], ORANGE); s.put('jamb', [(4, v) for v in range(7, 13)], ORANGE_S)
    # Graphite : le cœur à persiennes et les gradins de la parabole.
    s.piece('core', 12, 18, 24, 20, G); s.put('core', [(u, v) for u in (*range(3, 5), *range(19, 21)) for v in range(3, 17, 2)], NIGHT); s.put('core', [(u, 0) for u in range(24)], G_S)
    s.piece('step', 0, 40, 28, 6, G); s.put('step', [(u, 0) for u in range(28)], G_H); s.put('step', [(u, 5) for u in range(28)], G_S); s.put('step', [(u, 3) for u in range(3, 28, 7)], G_H)
    s.piece('stepv', 0, 46, 6, 18, G); s.put('stepv', [(0, v) for v in range(18)], G_H); s.put('stepv', [(5, v) for v in range(18)], G_S)
    s.piece('well', 8, 46, 14, 14, G_S)
    # Dessus : tôle à joint.
    s.piece('top', 32, 40, 32, 24, LIGHT); s.put('top', [(u, 0) for u in range(32)], LIGHT_H); s.put('top', [(u, 23) for u in range(32)], LIGHT_S)
    s.put('top', [(15, v) for v in range(24)], seam); s.put('top', [(16, v) for v in range(24)], LIGHT_H); s.put('top', [(3, 3), (28, 3), (3, 20), (28, 20)], dot)
    R.clear(); R.update(stockage.R); stockage.R.clear(); stockage.R.update(kept)
    return s.im

FRAMES = 16
def violet(k, base):
    """Du violet éteint au blanc lilas."""
    k = max(0, min(1, k)); a, b, c = base
    return tuple(round(x + (y - x) * min(1, k * 1.6)) if k < .625 else round(y + (z - y) * (k - .625) / .375) for x, y, z in zip(a, b, c))

def lens(frame, state, push=False):
    """16 x 16 : à gauche la lentille (ondes qui rentrent vers le centre), en bas à droite la barre des gradins."""
    im = Image.new('RGB', (16, 16)); px = im.load(); t = frame / FRAMES
    base = {'active': ((62, 14, 120), (170, 70, 255), (246, 226, 255)), 'idle': ((34, 14, 62), (92, 42, 150), (150, 100, 205)), 'off': ((22, 20, 30), (40, 36, 52), (52, 48, 64))}[state]
    if push and state != 'off':
        base = {'active': ((14, 40, 124), (62, 146, 255), (226, 244, 255)), 'idle': ((12, 28, 66), (40, 88, 156), (98, 150, 210))}[state]; t = -t
    for y in range(16):
        for x in range(16):
            if y < 8 and x < 8:
                d = math.hypot(x - 3.5, y - 3.5); k = .5 + .5 * math.cos((d / 3.2 + t) * 2 * math.pi)
                k = .3 + .7 * k * k if d > 1 else 1
                if state == 'off': k = .75 if d < 1 else .35 + .3 * ((x + y) % 2)
            else:
                k = .45 + .55 * (.5 + .5 * math.cos((y / 8 + t) * 2 * math.pi)) if state != 'off' else .4
            px[x, y] = violet(k, base)
    return im

def save(textures):
    im = sheet(); im.save(textures + 'tractor_beam.png'); stockage.scorched(im).save(textures + 'tractor_beam_damaged.png')
    for state, push in (('active', False), ('idle', False), ('active', True), ('idle', True)):
        name = f'tractor_beam_glow_{state}' + ('_push' if push else '')
        film = Image.new('RGB', (16, 16 * FRAMES))
        for i in range(FRAMES): film.paste(lens(i, state, push), (0, 16 * i))
        film.save(textures + name + '.png')
        json.dump({'animation': {'frametime': 1 if state == 'active' else 4, 'interpolate': True}}, open(textures + name + '.png.mcmeta', 'w'))
    lens(0, 'off').save(textures + 'tractor_beam_glow_off.png')
    front = stockage.plate(); px = front.load()
    for y in range(3, 13):
        for x in range(3, 13):
            d = min(x - 3, y - 3, 12 - x, 12 - y); px[x, y] = (G, NIGHT, G_S, NIGHT, (60, 44, 84))[d]
    cadre.partial(front).save(textures + 'tractor_beam_front_partial.png'); cadre.partial(stockage.port()).save(textures + 'tractor_beam_side_partial.png')

def elements(on):
    """Le relief du bloc, bouche au nord."""
    els = []
    def box(lo, hi, light=False, **faces):
        size = {'north': (0, 1), 'south': (0, 1), 'east': (2, 1), 'west': (2, 1), 'up': (0, 2), 'down': (0, 2)}
        edge = {'north': lo[2] == 0, 'south': hi[2] == 16, 'west': lo[0] == 0, 'east': hi[0] == 16, 'up': hi[1] == 16, 'down': lo[1] == 0}
        out = {}
        for d, name in faces.items():
            if name in ('lens', 'bar'): face = {'texture': '#glow', 'uv': [0, 0, 8, 8] if name == 'lens' else [8, 8, 16, 9]}
            else:
                x, y, pw, ph = R[name]; w, h = (min(p, 2 * (hi[k] - lo[k])) for p, k in zip((pw, ph), size[d]))
                face = {'texture': '#all', 'uv': [x / 4, y / 4, (x + w) / 4, (y + h) / 4]}
            if edge[d]: face['cullface'] = d
            out[d] = face
        e = {'from': lo, 'to': hi, 'faces': out}
        if light and on: e.update(shade=False, light_emission=15)
        els.append(e)
    around = ('north', 'south', 'east', 'west')
    # La bouche : un cadre épais.
    box([0, 13, 0], [16, 16, 4], north='lip', up='lip', down='lip', south='edge', east='post', west='post')
    box([0, 0, 0], [16, 3, 4], north='hazard', up='edge', down='edge', south='edge', east='post', west='post')
    box([0, 3, 0], [3, 13, 4], north='jamb', east='post', west='post', south='post')
    box([13, 3, 0], [16, 13, 4], north='jamb', east='post', west='post', south='post')
    # Les gradins : graphite, bordés d'une lumière.
    for a, t, z in ((3, 1.25, 1.5), (4.25, 1.25, 3)):
        b, c, e = 16 - a, a + t, 16 - a - t
        box([a, e, z], [b, b, 5.5], north='step', down='step'); box([a, a, z], [b, c, 5.5], north='step', up='step')
        box([a, c, z], [c, e, 5.5], north='stepv', east='stepv'); box([e, c, z], [b, e, 5.5], north='stepv', west='stepv')
        i, o = c - .35, e + .35
        box([i, e, z - .15], [o, o, z + .35], True, north='bar', down='bar', up='bar'); box([i, i, z - .15], [o, c, z + .35], True, north='bar', up='bar', down='bar')
        box([i, c, z - .15], [c, e, z + .35], True, north='bar', east='bar', west='bar'); box([e, c, z - .15], [o, e, z + .35], True, north='bar', east='bar', west='bar')
    box([6.1, 6.1, 4], [9.9, 9.9, 5.5], True, north='lens', up='lens', down='lens', east='lens', west='lens')
    # Le corps en retrait et la plaque du fond.
    box([2, 2, 5.5], [14, 14, 13], north='well', east='core', west='core', up='core', down='core')
    box([0, 0, 13], [16, 16, 15.5], north='top', south='top', up='edge', down='edge', east='post', west='post')
    for x in (0, 13):
        for y in (0, 13): box([x, y, 4], [x + 3, y + 3, 13], up='lip', down='lip', east='lip', west='lip')
    # Branchements dorés sur les cinq autres faces.
    side = {'up': 'rim', 'down': 'rim'}; rimmed = {'up': 'rimv', 'down': 'rimv'}
    box([4.5, 4.5, 15.5], [11.5, 11.5, 16], south='port', east='rimv', west='rimv', **side)
    box([0, 4.5, 4.5], [2, 11.5, 11.5], west='port', north='rimv', south='rimv', **rimmed)
    box([14, 4.5, 4.5], [16, 11.5, 11.5], east='port', north='rimv', south='rimv', **rimmed)
    box([4.5, 14, 4.5], [11.5, 16, 11.5], up='port', **{d: 'rim' for d in around})
    box([4.5, 0, 4.5], [11.5, 2, 11.5], down='port', **{d: 'rim' for d in around})
    return els

def models(dump, A):
    turn = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
    parts = [{'when': {'build_stage': 'frame'}, 'apply': {'model': 'spacecraft:block/construction_frame'}}]
    def model(name, model_, when):
        dump(A + f'models/block/{name}.json', dict({'parent': 'minecraft:block/block'}, **model_))
        for d, t in turn.items(): parts.append({'when': dict(when, facing=d), 'apply': dict({'model': M + name}, **t)})
    model('tractor_beam_partial', {'textures': {'side': M + 'tractor_beam_side_partial', 'front': M + 'tractor_beam_front_partial', 'particle': M + 'tractor_beam_side_partial'},
        'elements': [{'from': [0, 0, 0], 'to': [16, 16, 16], 'faces': {d: {'texture': '#front' if d == 'north' else '#side', 'uv': [0, 0, 16, 16], 'cullface': d} for d in turn}}]}, {'build_stage': 'partial'})
    for beam, push in (('active', ''), ('idle', ''), ('active', '_push'), ('idle', '_push'), ('off', '')):
        for stage, dirty in (('complete', ''), ('damaged', '_damaged')):
            model(f'tractor_beam{dirty}_{beam}{push}', {'textures': {'all': M + 'tractor_beam' + dirty, 'glow': M + 'tractor_beam_glow_' + beam + push, 'particle': M + 'tractor_beam' + dirty},
                'elements': elements(beam != 'off')}, dict({'build_stage': stage, 'beam': beam}, **({} if beam == 'off' else {'push': 'true' if push else 'false'})))
    dump(A + 'blockstates/tractor_beam.json', {'multipart': parts})
    dump(A + 'items/tractor_beam.json', {'model': {'type': 'minecraft:model', 'model': M + 'tractor_beam_active'}})

G_ = 'gui.spacetractor.'
FR = {
 'block.spacetractor.tractor_beam': 'Rayon tracteur',
 'block.spacetractor.tractor_beam.desc': "Attire les objets, les débris et les petits vaisseaux. Relié à des tubes, il range les objets dans tes conteneurs.",
 G_ + 'mode': 'Sens du rayon', G_ + 'mode.pull': 'Attirer (violet)', G_ + 'mode.push': 'Repousser (bleu)',
 G_ + 'range': 'Portée (blocs)', G_ + 'stop': "S'arrêter à (blocs)", G_ + 'ships': 'Vaisseaux et débris', G_ + 'items': 'Objets',
 G_ + 'status.idle': 'Cherche une cible', G_ + 'status.items': 'Déplace des objets', G_ + 'status.pulling': 'Attire un vaisseau', G_ + 'status.pushing': 'Repousse un vaisseau',
 G_ + 'status.power': "Pas assez d'électricité", G_ + 'status.heavy': 'Vaisseau trop lourd', G_ + 'status.parked': "Vaisseau garé ou ancré : libère-le d'abord",
 G_ + 'players': 'Joueurs', G_ + 'status.pullplayer': 'Attire un joueur', G_ + 'status.pushplayer': 'Repousse un joueur',
 G_ + 'pull': 'Attirer', G_ + 'push': 'Repousser', G_ + 'switch.on': 'Allumé', G_ + 'switch.off': 'Éteint', G_ + 'off': 'Rayon coupé', G_ + 'unbuilt': 'Bloc pas fini ou abîmé',
 G_ + 'mass': '%s t', G_ + 'blocks': '%s blocs', G_ + 'range.short': 'Portée', G_ + 'stop.short': "S'arrête à", G_ + 'ships.short': 'Vaisseaux',
 G_ + 'status.owned': 'Vaisseau d\'un autre joueur', G_ + 'status.blocked': 'Un mur cache le vaisseau'}
EN = {
 'block.spacetractor.tractor_beam': 'Tractor Beam',
 'block.spacetractor.tractor_beam.desc': 'Pulls in items, debris and small ships. Linked to tubes, it stores the items in your containers.',
 G_ + 'mode': 'Beam direction', G_ + 'mode.pull': 'Pull (purple)', G_ + 'mode.push': 'Push (blue)',
 G_ + 'range': 'Range (blocks)', G_ + 'stop': 'Stop at (blocks)', G_ + 'ships': 'Ships and debris', G_ + 'items': 'Items',
 G_ + 'status.idle': 'Looking for a target', G_ + 'status.items': 'Moving items', G_ + 'status.pulling': 'Pulling a ship', G_ + 'status.pushing': 'Pushing a ship',
 G_ + 'status.power': 'Not enough power', G_ + 'status.heavy': 'Ship too heavy', G_ + 'status.parked': 'Ship parked or anchored: release it first',
 G_ + 'players': 'Players', G_ + 'status.pullplayer': 'Pulling a player', G_ + 'status.pushplayer': 'Pushing a player',
 G_ + 'pull': 'Pull', G_ + 'push': 'Push', G_ + 'switch.on': 'On', G_ + 'switch.off': 'Off', G_ + 'off': 'Beam off', G_ + 'unbuilt': 'Block unfinished or damaged',
 G_ + 'mass': '%s t', G_ + 'blocks': '%s blocks', G_ + 'range.short': 'Range', G_ + 'stop.short': 'Stops at', G_ + 'ships.short': 'Ships',
 G_ + 'status.owned': "Another player's ship", G_ + 'status.blocked': 'A wall hides the ship'}
