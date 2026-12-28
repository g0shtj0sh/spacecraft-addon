"""Le stockage central : tôles claires, trappes de convoyeur graphite, écran bleu nuit encastré."""
import json, os, random
from PIL import Image
import cadre

M = 'spacestorage:block/'
AMBER, AMBER_DARK = (238, 158, 34), (158, 92, 16)
DARK, GRAPH, GRAPH_L = (24, 26, 31), (62, 64, 70), (98, 102, 110)

def plate():
    """La tôle, sans le rail du cadre de champ de force."""
    rnd = random.Random(31); im = Image.new('RGB', (16, 16)); px = im.load()
    for y in range(16):
        for x in range(16):
            d = min(x, y, 15 - x, 15 - y); top = min(x, y) <= min(15 - x, 15 - y)
            c = (146, 149, 150) if d == 0 else ((228, 230, 225) if top else (184, 187, 185)) if d == 1 else (207, 209, 205)
            n = rnd.choice((-4, -2, 0, 0, 0, 2, 4)); px[x, y] = tuple(p + n for p in c)
    return im

def port():
    """Une face où se branche un tube."""
    im = plate(); px = im.load()
    for y in range(3, 13):
        for x in range(3, 13):
            d = min(x - 3, y - 3, 12 - x, 12 - y)
            if (x in (3, 12)) and (y in (3, 12)): continue
            c = GRAPH_L if d == 0 and (x == 3 or y == 3) else GRAPH if d == 0 else (44, 46, 52) if d == 1 else DARK
            if d >= 2 and (y % 2 == 0): c = (40, 43, 50)
            px[x, y] = c
    for x, y in ((7, 3), (8, 3), (7, 12), (8, 12), (3, 7), (3, 8), (12, 7), (12, 8)): px[x, y] = AMBER if x < 9 and y < 9 else AMBER_DARK
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)): px[x, y] = (128, 142, 168)
    return im

def front():
    """Le tour de l'écran : boutons et voyant en bas."""
    im = plate(); px = im.load()
    for y in range(2, 13):
        for x in range(1, 15): px[x, y] = GRAPH if x in (1, 14) or y in (2, 12) else DARK
    for x in (3, 5, 7): px[x, 14] = GRAPH
    for x in (10, 11): px[x, 14] = AMBER
    px[12, 14] = AMBER_DARK
    px[13, 14] = (74, 214, 216)
    return im

# ---- Le bloc fini : deux pixels par seizième de bloc, comme les grosses machines.
LIGHT, LIGHT_H, LIGHT_S, JOINT = (207, 209, 203), (234, 236, 230), (158, 161, 157), (99, 101, 101)
WALL, WALL_H, WALL_S = (178, 181, 177), (200, 203, 198), (132, 135, 133)
G, G_H, G_S, NIGHT = (58, 59, 66), (92, 94, 103), (36, 37, 42), (23, 25, 30)
RIVET = (222, 224, 220)
ORANGE, ORANGE_S = (236, 140, 34), (150, 80, 18)
YELLOW, YELLOW_S = (218, 162, 22), (168, 120, 14)
GREEN = (34, 170, 122)
CYAN = (72, 200, 234)
NAVY, NAVY_L, FRAME = (11, 30, 50), (20, 47, 78), (24, 62, 104)
LIME = (140, 214, 62)
R = {}  # où chaque pièce est dessinée dans la planche

def shade(c, k): return tuple(max(0, min(255, round(v * k))) for v in c)

class Sheet:
    """La planche de 64 x 64 où sont rangées toutes les pièces du bloc."""
    def __init__(self):
        self.im = Image.new('RGB', (64, 64), NIGHT); self.px = self.im.load(); self.rnd = random.Random(12)

    def piece(self, name, x, y, w, h, base, hi=None, lo=None, wear=True):
        R[name] = (x, y, w, h); px, rnd = self.px, self.rnd
        tone = [[rnd.choice((.975, .99, 1, 1, 1, 1.012)) for _ in range(w // 3 + 1)] for _ in range(h // 3 + 1)]
        for v in range(h):
            for u in range(w):
                c = shade(base, tone[v // 3][u // 3]) if wear else base
                if hi and (u == 0 or v == 0): c = hi
                if lo and (u == w - 1 or v == h - 1): c = lo
                px[x + u, y + v] = c
        if wear and w * h > 60:
            for _ in range(w * h // 70):
                u, v = rnd.randrange(1, w - 2), rnd.randrange(1, h - 1)
                for k in range(2): px[x + u + k, y + v] = shade(px[x + u + k, y + v], .9)

    def put(self, name, dots, c):
        x, y, w, h = R[name]
        for u, v in dots: self.px[x + u % w, y + v % h] = c

    def rivets(self, name, dots):
        x, y, w, h = R[name]
        for u, v in dots:
            u, v = u % w, v % h; self.px[x + u, y + v] = RIVET
            if v + 1 < h: self.px[x + u, y + v + 1] = shade(self.px[x + u, y + v + 1], .62)

    def panel(self, name, u0, v0, u1, v1, c, light):
        """Un joint de trappe aux coins coupés, avec son reflet."""
        x, y, w, h = R[name]
        for u in range(u0, u1 + 1):
            for v in range(v0, v1 + 1):
                a, b = min(u - u0, u1 - u), min(v - v0, v1 - v)
                if (a == 0 and b >= 2) or (b == 0 and a >= 2) or (a == 1 and b == 1): self.px[x + u, y + v] = c
                elif (v == v0 + 1 and a >= 2) or (u == u0 + 1 and b >= 2): self.px[x + u, y + v] = light

def sheet():
    s = Sheet(); px = s.px
    dot = (104, 107, 108)
    def seam(name, dots, light=True):
        """Un joint entre deux tôles, avec son reflet à droite."""
        s.put(name, dots, (112, 114, 113))
        if light: s.put(name, [(u + 1, v) for u, v in dots], LIGHT_H)
    # Socle et toit : grosses tôles claires, joint au milieu, un point de fixation à chaque bout.
    for name, y, h in (('base', 0, 6), ('front', 6, 6), ('roof', 12, 5)):
        s.piece(name, 0, y, 32, h, LIGHT, None, None)
        s.put(name, [(u, 0) for u in range(32)], LIGHT_H); s.put(name, [(u, h - 1) for u in range(32)], LIGHT_S)
        seam(name, [(15, v) for v in range(h)]); s.put(name, [(2, 2), (29, 2)], dot)
    # Sous l'écran : bande de sécurité, touches et voyant.
    s.put('front', [(u, v) for u in range(6, 26) for v in range(1, 5)], G_S)
    s.put('front', [(u, v) for u in range(6, 15) for v in range(1, 5) if (u + v) % 4 < 2], YELLOW); s.put('front', [(u, v) for u in range(6, 15) for v in range(1, 5) if (u + v) % 4 >= 2], NIGHT)
    s.put('front', [(16, 2), (18, 2), (20, 2), (16, 3), (18, 3), (20, 3)], (176, 178, 174)); s.put('front', [(22, 2), (22, 3)], ORANGE); s.put('front', [(24, 2), (24, 3)], (120, 240, 150))
    # Montants clairs ; contre l'écran, un onglet orange.
    s.piece('post', 0, 18, 6, 20, LIGHT); s.piece('left', 6, 18, 4, 20, LIGHT); s.piece('right', 10, 18, 4, 20, LIGHT)
    for name, w in (('post', 6), ('left', 4), ('right', 4)):
        s.put(name, [(0, v) for v in range(20)], LIGHT_H); s.put(name, [(w - 1, v) for v in range(20)], LIGHT_S)
        s.put(name, [(u, 10) for u in range(w)], (112, 114, 113)); s.put(name, [(u, 11) for u in range(w)], LIGHT_H)
    s.put('post', [(2, 3), (2, 16)], dot)
    for name, a, b in (('left', 2, 3), ('right', 1, 0)):
        s.put(name, [(u, v) for u in (a, b) for v in range(6, 16)], G_S); s.put(name, [(a, v) for v in range(7, 15)], ORANGE); s.put(name, [(b, v) for v in range(7, 15)], ORANGE_S)
    # Cœur de graphite en retrait, à persiennes.
    s.piece('core', 0, 40, 24, 20, G)
    x, y, w, h = R['core']
    for v in range(h):
        for u in range(w): px[x + u, y + v] = shade(px[x + u, y + v], (.72 if v < 2 else .86 if v < 4 else 1) * (.85 if v > 17 else 1))
    s.put('core', [(u, v) for u in (*range(3, 5), *range(19, 21)) for v in range(4, 17, 2)], NIGHT)
    # Branchement de convoyeur : cadre doré en relief, puits noir.
    s.piece('port', 38, 0, 14, 14, (232, 160, 40), None, None, wear=False)
    for u in range(14):
        for v in range(14):
            d = min(u, v, 13 - u, 13 - v); lit = u + v < 13
            c = ((250, 196, 84) if lit else (176, 110, 22)) if d == 0 else (226, 152, 36) if d == 1 else ((150, 92, 18) if lit else (238, 172, 60)) if d == 2 else ((44, 46, 52) if d == 3 else NIGHT)
            px[38 + u, v] = c
    s.piece('rim', 38, 14, 14, 4, (196, 128, 28), None, None, wear=False); s.put('rim', [(u, 0) for u in range(14)], (236, 168, 50)); s.put('rim', [(u, 3) for u in range(14)], (132, 82, 18))
    s.piece('rimv', 52, 14, 4, 14, (206, 136, 30), None, None, wear=False); s.put('rimv', [(u, 0) for u in range(4)], (236, 168, 50)); s.put('rimv', [(u, 13) for u in range(4)], (132, 82, 18))
    s.piece('dark', 52, 0, 12, 12, G_S, wear=False)
    # Dessus : quatre grandes tôles.
    s.piece('top', 32, 32, 32, 32, LIGHT)
    s.put('top', [(u, 0) for u in range(32)] + [(0, v) for v in range(32)], LIGHT_H); s.put('top', [(u, 31) for u in range(32)] + [(31, v) for v in range(32)], LIGHT_S)
    seam('top', [(15, v) for v in range(32)]); s.put('top', [(u, 15) for u in range(32)], (112, 114, 113)); s.put('top', [(u, 16) for u in range(32) if u != 15], LIGHT_H)
    s.put('top', [(3, 3), (28, 3), (3, 28), (28, 28)], dot); s.put('top', [(u, v) for u in range(7, 25) for v in range(7, 25)], G); s.put('top', [(u, 7) for u in range(7, 25)] + [(7, v) for v in range(7, 25)], G_S)
    return s.im

def scorched(im):
    """Brûlures, tôle à nu et fissures, sur toute la planche."""
    im = im.copy(); px = im.load(); rnd = random.Random(77); w, h = im.size
    for _ in range(w * h // 170):
        cx, cy, r = rnd.uniform(0, w), rnd.uniform(0, h), rnd.uniform(2.5, 6)
        for y in range(max(0, int(cy - r)), min(h, int(cy + r) + 1)):
            for x in range(max(0, int(cx - r)), min(w, int(cx + r) + 1)):
                t = 1 - ((x - cx) ** 2 + (y - cy) ** 2) ** .5 / r
                if t > 0: px[x, y] = cadre.mix(px[x, y], (46, 38, 34), min(.8, t * 1.3) * rnd.uniform(.7, 1))
    for _ in range(w * h // 260):
        x, y = rnd.randrange(w), rnd.randrange(h)
        for _ in range(rnd.randrange(4, 9)):
            if 0 <= x < w and 0 <= y < h: px[x, y] = (20, 20, 22)
            x += rnd.choice((0, 1)); y += rnd.choice((0, 1, 1))
    return im

def screen(frame=0, state=''):
    """L'écran, 24 x 20 points posés à partir de (4, 6). state : '' pour l'objet, '_live' sous les vrais chiffres, '_off' ou '_broken'."""
    im = Image.new('RGB', (32, 32), (13, 16, 20)); px = im.load(); on = state in ('', '_live', '_broken')
    def fill(x0, y0, x1, y1, c):
        for y in range(y0, y1):
            for x in range(x0, x1): px[x + 4, y + 6] = c
    # Le panneau bleu nuit, cerclé, avec son titre ambre.
    fill(0, 0, 24, 20, NIGHT); fill(1, 1, 23, 19, FRAME if on else (22, 28, 36)); fill(2, 2, 22, 18, NAVY if on else (14, 18, 23))
    if not on: return im
    if state != '_broken' and frame % 24 < 16: fill(2, 2 + frame % 24, 22, 3 + frame % 24, (14, 38, 62))
    fill(2, 2, 10, 3, (255, 178, 20)); fill(11, 2, 13, 3, (134, 92, 12))
    if state == '_live': return im
    # Sur l'objet : des cases de toutes les couleurs et la jauge.
    colours = [(214, 220, 228), ORANGE, LIME, CYAN, (196, 120, 90), (232, 92, 74), (150, 132, 224)]; rnd = random.Random(5)
    for y in range(3):
        for k in range(5): fill(3 + k * 4, 5 + y * 4, 5 + k * 4, 7 + y * 4, rnd.choice(colours) if rnd.random() < .85 else NAVY_L)
    for k in range(6): fill(3 + k * 3, 16, 5 + k * 3, 17, CYAN if k < 4 else NAVY_L)
    if state == '_broken':
        rnd = random.Random(3)
        for y in range(14, 25):
            for x in range(15, 27):
                if (x * 7 + y * 5) % 11 < 8: px[x, y] = cadre.mix(px[x, y], (12, 14, 18), .85)
        for dx, dy in ((-1, -1), (1, -1), (1, 0), (-1, 1), (1, 1)):
            x, y = 17, 14
            for _ in range(rnd.randrange(6, 11)):
                if 5 <= x < 27 and 7 <= y < 25: px[x, y] = (150, 178, 192)
                if rnd.random() < .75: x += dx
                if rnd.random() < .6: y += dy or rnd.choice((0, 1))
    return im

def save(textures):
    sheet_ = sheet(); sheet_.save(textures + 'central_storage.png'); scorched(sheet_).save(textures + 'central_storage_damaged.png')
    for name, im in (('side', port()), ('front', front())): cadre.partial(im).save(textures + 'central_storage_' + name + '_partial.png')
    film = Image.new('RGB', (32, 32 * 24))
    for i in range(24): film.paste(screen(i, '_live'), (0, 32 * i))
    film.save(textures + 'central_storage_screen_live.png')
    json.dump({'animation': {'frametime': 3}}, open(textures + 'central_storage_screen_live.png.mcmeta', 'w'))
    for state in ('', '_off', '_broken'): screen(0, state).save(textures + 'central_storage_screen' + state + '.png')
    for old in ('side', 'front', 'side_damaged', 'front_damaged', 'screen.png.mcmeta'):
        path = textures + 'central_storage_' + (old if '.' in old else old + '.png')
        if os.path.exists(path): os.remove(path)

def elements():
    """Le relief du bloc, écran au nord. Une face : (pièce, décalage en pixels) ou rien."""
    els = []
    def uv(name, u, v, w, h):
        x, y, _, _ = R[name]; return [(x + u) / 4, (y + v) / 4, (x + u + w) / 4, (y + v + h) / 4]
    def box(lo, hi, **faces):
        size = {'north': (0, 1), 'south': (0, 1), 'east': (2, 1), 'west': (2, 1), 'up': (0, 2), 'down': (0, 2)}
        edge = {'north': lo[2] == 0, 'south': hi[2] == 16, 'west': lo[0] == 0, 'east': hi[0] == 16, 'up': hi[1] == 16, 'down': lo[1] == 0}
        out = {}
        for d, f in faces.items():
            name, u, v = f if isinstance(f, tuple) else (f, 0, 0)
            w, h = (2 * (hi[k] - lo[k]) for k in size[d]) if name != 'dark' else (4, 4)
            face = {'texture': '#all', 'uv': uv(name, u, v, w, h)}
            if edge[d]: face['cullface'] = d
            out[d] = face
        els.append({'from': lo, 'to': hi, 'faces': out})
    around = ('north', 'south', 'east', 'west'); dark = {'up': 'dark', 'down': 'dark'}
    # Socle et toit épais, cœur en retrait.
    box([0, 0, 0], [16, 3, 16], up='top', down='top', north='front', south='base', east='base', west='base')
    box([0, 13, 0], [16, 15.5, 16], up='top', down='dark', **{d: 'roof' for d in around})
    box([2, 3, 2], [14, 13, 14], south='core', east='core', west='core')
    # Montants d'angle ; ceux de devant laissent la place à l'écran.
    box([0, 3, 0], [2, 13, 3], north='right', south='left', west='post', east='post')
    box([14, 3, 0], [16, 13, 3], north='left', south='right', west='post', east='post')
    for x in (0, 13): box([x, 3, 13], [x + 3, 13, 16], **{d: 'post' for d in around})
    # Branchements dorés, au ras du bloc.
    side = {'up': 'rim', 'down': 'rim'}; rimmed = {'up': 'rimv', 'down': 'rimv'}
    box([4.5, 4.5, 14], [11.5, 11.5, 16], south='port', east='rimv', west='rimv', **side)
    box([0, 4.5, 4.5], [2, 11.5, 11.5], west='port', north='rimv', south='rimv', **rimmed)
    box([14, 4.5, 4.5], [16, 11.5, 11.5], east='port', north='rimv', south='rimv', **rimmed)
    box([4.5, 15.5, 4.5], [11.5, 16, 11.5], up='port', **{d: 'rim' for d in around})
    return els

def models(dump, A):
    turn = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
    def glass(on):
        g = {'from': [2, 3, 1.4], 'to': [14, 13, 1.5], 'faces': {'north': {'texture': '#screen', 'uv': [2, 3, 14, 13]}}}
        if on: g.update(shade=False, light_emission=15)
        return g
    parts = [{'when': {'build_stage': 'frame'}, 'apply': {'model': 'spacecraft:block/construction_frame'}}]
    def model(name, model_, when):
        dump(A + f'models/block/{name}.json', dict({'parent': 'minecraft:block/block'}, **model_))
        for d, t in turn.items(): parts.append({'when': dict(when, facing=d), 'apply': dict({'model': M + name}, **t)})
    model('central_storage_partial', {'textures': {'side': M + 'central_storage_side_partial', 'front': M + 'central_storage_front_partial', 'particle': M + 'central_storage_side_partial'},
        'elements': [{'from': [0, 0, 0], 'to': [16, 16, 16], 'faces': {d: {'texture': '#front' if d == 'north' else '#side', 'uv': [0, 0, 16, 16], 'cullface': d} for d in turn}}]}, {'build_stage': 'partial'})
    shape = elements()
    for lit in (True, False):
        for stage, plate_, glass_ in (('complete', '', '_live'), ('damaged', '_damaged', '_broken')):
            model('central_storage' + plate_ + ('' if lit else '_off'), {'textures': {'all': M + 'central_storage' + plate_, 'screen': M + 'central_storage_screen' + (glass_ if lit else '_off'),
                'particle': M + 'central_storage' + plate_}, 'elements': shape + [glass(lit)]}, {'build_stage': stage, 'lit': str(lit).lower()})
    dump(A + 'blockstates/central_storage.json', {'multipart': parts})
    dump(A + 'models/block/central_storage_item.json', {'parent': M + 'central_storage', 'textures': {'screen': M + 'central_storage_screen'}})
    dump(A + 'items/central_storage.json', {'model': {'type': 'minecraft:model', 'model': M + 'central_storage_item'}})

FR = {
 'block.spacestorage.central_storage': 'Stockage central',
 'block.spacestorage.central_storage.desc': 'Relié par tubes à tes conteneurs, il montre tout leur contenu dans un seul écran, avec une recherche.',
 'gui.spacestorage.search': 'Rechercher...',
 'gui.spacestorage.sort.count': 'Quantité',
 'gui.spacestorage.sort.name': 'Nom',
 'gui.spacestorage.sort.type': 'Type',
 'gui.spacestorage.items': 'Objets',
 'gui.spacestorage.kind.ore': 'Minerais',
 'gui.spacestorage.kind.material': 'Lingots et matières',
 'gui.spacestorage.kind.component': 'Composants',
 'gui.spacestorage.kind.machine': 'Blocs de SpaceCraft',
 'gui.spacestorage.kind.block': 'Autres blocs',
 'gui.spacestorage.kind.tool': 'Outils et armes',
 'gui.spacestorage.kind.food': 'Nourriture',
 'gui.spacestorage.kind.other': 'Divers',
 'gui.spacestorage.sort.tip': "Ordre d'affichage",
 'gui.spacestorage.total': '%s objets',
 'gui.spacestorage.stock': 'En stock : %s',
 'gui.spacestorage.containers': 'Reliés',
 'gui.spacestorage.slots': '%s cases prises sur %s',
 'gui.spacestorage.full': 'Rempli',
 'gui.spacestorage.offline': "Pas d'électricité",
 'gui.spacestorage.offline.hint': 'Ce bloc demande un peu de courant',
 'gui.spacestorage.alone': 'Aucun conteneur relié',
 'gui.spacestorage.alone.hint': 'Relie tes conteneurs avec des tubes',
 'gui.spacestorage.empty': 'Les conteneurs sont vides',
 'gui.spacestorage.nomatch': 'Aucun objet à ce nom',
 'spacestorage.decimal': ','}
EN = {
 'block.spacestorage.central_storage': 'Central Storage',
 'block.spacestorage.central_storage.desc': 'Linked by tubes to your containers, it shows everything they hold on a single screen, with a search bar.',
 'gui.spacestorage.search': 'Search...',
 'gui.spacestorage.sort.count': 'Amount',
 'gui.spacestorage.sort.name': 'Name',
 'gui.spacestorage.sort.type': 'Type',
 'gui.spacestorage.items': 'Items',
 'gui.spacestorage.kind.ore': 'Ores',
 'gui.spacestorage.kind.material': 'Ingots and materials',
 'gui.spacestorage.kind.component': 'Components',
 'gui.spacestorage.kind.machine': 'SpaceCraft blocks',
 'gui.spacestorage.kind.block': 'Other blocks',
 'gui.spacestorage.kind.tool': 'Tools and weapons',
 'gui.spacestorage.kind.food': 'Food',
 'gui.spacestorage.kind.other': 'Other',
 'gui.spacestorage.sort.tip': 'Display order',
 'gui.spacestorage.total': '%s items',
 'gui.spacestorage.stock': 'In stock: %s',
 'gui.spacestorage.containers': 'Linked',
 'gui.spacestorage.slots': '%s slots used out of %s',
 'gui.spacestorage.full': 'Filled',
 'gui.spacestorage.offline': 'No power',
 'gui.spacestorage.offline.hint': 'This block needs a little power',
 'gui.spacestorage.alone': 'No container linked',
 'gui.spacestorage.alone.hint': 'Link your containers with tubes',
 'gui.spacestorage.empty': 'The containers are empty',
 'gui.spacestorage.nomatch': 'No item with that name',
 'spacestorage.decimal': '.'}
