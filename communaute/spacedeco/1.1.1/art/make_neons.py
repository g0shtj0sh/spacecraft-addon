"""Les icônes, les lueurs, les textes et les petits fichiers des néons. Mêmes formes que NeonShape.java et NeonMesh.java.
À lancer depuis Code/spacedeco, après make_trap_assets.py : python -W ignore art/make_neons.py"""
import json, math, os
from concurrent.futures import ProcessPoolExecutor
import numpy as np
from PIL import Image, ImageDraw
A, D, P = 'src/main/resources/assets/spacedeco/', 'src/main/resources/data/', 32
H = lambda a, b, v: lambda x, y: np.maximum(abs(y - v), np.maximum(a - x, x - b))
V = lambda a, b, u: lambda x, y: np.maximum(abs(x - u), np.maximum(a - y, y - b))
R = lambda u, v, r: lambda x, y: abs(np.hypot(x - u, y - v) - r)
O = lambda u, v, r: lambda x, y: np.maximum(0, np.hypot(x - u, y - v) - r)
def S(a, b, c, d):
    l = math.hypot(c - a, d - b); e, f = (c - a) / l, (d - b) / l
    def g(x, y): t = (x - a) * e + (y - b) * f; return np.where((t < -.01) | (t > l + .01), 99, abs((x - a) * f - (y - b) * e))
    return g
def onde(x, y): return np.min([np.hypot(x - t, y - 16 - 7.5 * math.sin(t / 16 * math.pi)) for t in np.arange(-2, 34.5, .5)], axis=0)
def F(t, c, w=1, h=1, bouts=(), over=0, gros=0): return dict(t=t, c=c, w=w, h=h, bouts=bouts, over=over, gros=gros, coin=None)
def C(coin, rond=False): return dict(coin=coin, rond=rond, w=1, h=1)
M = [(16, 16)]
FORMES = {
    'line': F([H(0, 32, 16)], M), 'end': F([H(0, 16, 16)], [(6, 16)], bouts=[(16, 16, 0)]), 'short': F([H(9, 23, 16)], M, bouts=[(23, 16, 0), (9, 16, 1)]),
    'double': F([H(0, 32, 9), H(0, 32, 23)], [(16, 9), (16, 23)]), 'edge': F([H(0, 32, 4)], [(16, 4)]), 'diagonal': F([S(0, 0, 32, 32)], M, over=3), 'dot': F([O(16, 16, 4)], M, gros=4),
    'corner': F([H(0, 16, 16), V(0, 16, 16)], M), 'half_corner': F([V(0, 16, 16), S(16, 16, 32, 32), O(16, 16, 0)], M, over=3), 'tip': F([S(0, 0, 16, 16), S(16, 16, 32, 0), O(16, 16, 0)], M, over=3),
    'edge_corner': F([H(4, 32, 4), V(4, 32, 4)], [(4, 4)]), 'square': F([H(6, 26, 6), H(6, 26, 26), V(6, 26, 6), V(6, 26, 26)], [(6, 6), (26, 6), (6, 26), (26, 26)]),
    'curve': F([R(0, 0, 16)], [(11.31, 11.31)]), 'curve_2': F([R(0, 0, 48)], [(34, 34), (46, 14), (14, 46)], 2, 2), 'curve_3': F([R(0, 0, 80)], [(56.5, 56.5), (77, 21), (21, 77)], 3, 3),
    'u_turn': F([R(32, 0, 16)], [(20.7, 11.3), (43.3, 11.3)], 2), 'wave': F([onde], M), 'ring': F([R(16, 16, 10.5)], [(8.6, 8.6), (23.4, 8.6), (8.6, 23.4), (23.4, 23.4)]),
    'ring_2': F([R(32, 32, 24)], [(15, 15), (49, 15), (15, 49), (49, 49)], 2, 2),
    'tee': F([H(0, 32, 16), V(0, 16, 16)], M), 'cross': F([H(0, 32, 16), V(0, 32, 16)], M), 'tee_round': F([H(0, 32, 16), R(0, 0, 16), R(32, 0, 16)], M),
    'cross_round': F([R(0, 0, 16), R(32, 0, 16), R(0, 32, 16), R(32, 32, 16)], [(11.31, 11.31), (20.69, 20.69)]), 'x': F([S(0, 0, 32, 32), S(32, 0, 0, 32)], M, over=3),
    'star': F([H(0, 32, 16), V(0, 32, 16), S(0, 0, 32, 32), S(32, 0, 0, 32)], M, over=3),
    'roundabout': F([R(16, 16, 9), H(0, 7, 16), H(25, 32, 16), V(0, 7, 16), V(25, 32, 16)], [(9.6, 9.6), (22.4, 22.4)]),
    'inner': C('in'), 'inner_round': C('in', True), 'outer': C('out'), 'outer_round': C('out', True), 'plug': C('trou')}


def lettres(mot, w):
    """Le mot d'exemple sur l'icône d'une enseigne : A, B et C en traits de néon."""
    T, pas = [], 28; x = (w * P - pas * len(mot) + 8) / 2
    for l in mot:
        a, b = x, x + 20
        T += {'A': [V(5, 21, a), V(5, 21, b), S(a, 21, a + 6, 27), S(b - 6, 27, b, 21), H(a + 6, b - 6, 27), H(a, b, 14)],
            'B': [V(5, 27, a), H(a, b - 5, 27), H(a, b - 4, 16), H(a, b - 5, 5), S(b - 5, 27, b - 1, 23), V(20, 23, b - 1), S(b - 5, 16, b - 1, 20), S(b - 4, 16, b, 12), V(9, 12, b), S(b - 5, 5, b, 9)],
            'C': [S(a, 21, a + 6, 27), H(a + 6, b, 27), V(11, 21, a), S(a, 11, a + 6, 5), H(a + 6, b, 5)]}[l]
        x += pas
    return dict(F(T, (), w), texte=True)


FORMES |= {'sign_2': lettres('AB', 2), 'sign_3': lettres('ABC', 3)}
ORDRE = ['auto', 'auto_round', *FORMES]
COULEURS = {0: (45, 224, 255), 1: (198, 246, 255), 2: (58, 85, 97), 3: (168, 212, 219), 4: (111, 149, 163)}


def distance(f, x, y): return np.min([t(x, y) for t in f['t']], axis=0)


def voxels(f, pose):
    """{(u, v, n): matière}, comme dans NeonMesh."""
    M = {}; loin = pose == 'spaced'; h = 8 if loin else 2
    def boite(a, b, c, d, e, g, m):
        for u in range(a, d):
            for v in range(b, e):
                for n in range(c, g): M.setdefault((u, v, n), m)
    def patte(u, v, g=0): u, v = int(u + .5), int(v + .5); boite(u - 3, v - 3, 0, u + 3, v + 3, 1, 3); boite(u - 1, v - 1, 1, u + 1, v + 1, 5, 4); boite(u - 3 - g, v - 3 - g, 5, u + 3 + g, v + 3 + g, 6, 3)
    if not f['coin']:
        e = f['over']; us, vs = np.arange(-e, f['w'] * P + e), np.arange(-e, f['h'] * P + e); X, Y = np.meshgrid(us + .5, vs + .5); d = distance(f, X, Y)
        for j, i in zip(*np.nonzero(d < 3.1)):
            u, v, k = int(us[i]), int(vs[j]), d[j, i]
            if not loin: M.setdefault((u, v, 0), 2)
            if k < 2.1: M.setdefault((u, v, h - 1), 0); M.setdefault((u, v, h), 0)
            if k < 1.1: M.setdefault((u, v, h + 1), 1); loin and M.setdefault((u, v, h - 2), 0)
        for u, v, inv in f['bouts']: a = u - 4 if inv else u; boite(a, v - 3, 5 if loin else 0, a + 4, v + 3, 11 if loin else 5, 3)
        if loin: [patte(u, v, f['gros']) for u, v in f['c']]
        return M
    r, inn, out = 11, f['coin'] == 'in', f['coin'] == 'out'
    if inn: T = [H(0, 32 - h - r, h), V(h + r, 32, 32 - h), lambda x, y: np.where((x > 32 - h - r) & (y < h + r), abs(np.hypot(x - 32 + h + r, y - h - r) - r), 99)] if f['rond'] else [H(0, 32 - h, h), V(h, 32, 32 - h)]
    elif out: T = [H(0, 32, h), lambda x, y: np.where((x > 32) & (y >= 0), abs(np.hypot(x - 32, y) - h), 99)] if f['rond'] else [H(0, 32 + h, h), V(0, h, 32 + h)]
    else: T = [H(0, 16, h), V(0, h, 16)]
    if not loin:
        boite(0, 13, 0, 19 if f['coin'] == 'trou' else 32, 19, 1, 2)
        if inn: boite(31, 13, 1, 32, 19, 32, 2)
        if out: boite(32, 13, 0, 33, 19, 1, 2)
    for u in range(44 if out else 32):
        for n in range(32 if inn else 12):
            d = min(float(t(np.float64(u + .5), np.float64(n + .5))) for t in T); dehors = min(n + .5, 31.5 - u) > h if inn else max(u - 31.5, n + .5) > h if out else n + .5 > h or u > 15
            for v in range(14, 18):
                m = v in (15, 16)
                if d < (2.1 if m else 1.1): M.setdefault((u, v, n), 1 if m and d >= 1.1 and dehors else 0)
    if loin: patte(6 if f['coin'] == 'trou' else 10, 16)
    if f['coin'] == 'trou': boite(12, 12, 0, 20, 20, 2 if loin else 1, 3)
    return M


def icone(nom, pose):
    auto = nom.startswith('auto'); f = FORMES[{'auto': 'cross', 'auto_round': 'cross_round'}.get(nom, nom)]; M = voxels(f, pose); Z = 6; coin = f['coin']
    # À plat : de face, à peine de biais. Dans un coin : de trois quarts, avec les murs.
    a, b = (math.radians(32 if coin == 'in' else -32), math.radians(28)) if coin else (math.radians(-9), math.radians(12))
    ca, sa, cb, sb = math.cos(a), math.sin(a), math.cos(b), math.sin(b)
    def proj(u, v, n): x = u * ca + n * sa; z = -u * sa + n * ca; return x, v * cb - z * sb, v * sb + z * cb
    faces = []
    def face(pts, col): q = [proj(*p) for p in pts]; faces.append((sum(p[2] for p in q) / 4, [(p[0], -p[1]) for p in q], col))
    if coin == 'in': face([(0, 0, 0), (32, 0, 0), (32, 32, 0), (0, 32, 0)], (70, 78, 90)); face([(32, 0, 0), (32, 0, 32), (32, 32, 32), (32, 32, 0)], (52, 59, 69))
    if coin == 'out': face([(0, 0, 0), (32, 0, 0), (32, 32, 0), (0, 32, 0)], (70, 78, 90)); face([(32, 0, 0), (32, 0, -22), (32, 32, -22), (32, 32, 0)], (52, 59, 69))
    if coin == 'trou': face([(0, 0, 0), (32, 0, 0), (32, 32, 0), (0, 32, 0)], (70, 78, 90))
    murs, faces2 = faces[:], []; faces = faces2
    for (u, v, n), m in M.items():
        c = np.array(COULEURS[m])
        for (x, y, z), k, q in (((1, 0, 0), .8, [(1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1)]), ((-1, 0, 0), .8, [(0, 0, 0), (0, 1, 0), (0, 1, 1), (0, 0, 1)]), ((0, 1, 0), 1, [(0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1)]),
                ((0, -1, 0), .62, [(0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)]), ((0, 0, 1), .92, [(0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1)])):
            if (u + x, v + y, n + z) not in M and proj(x, y, z)[2] > 1e-6: face([(u + i, v + j, n + l) for i, j, l in q], tuple(int(t) for t in c * (1 if m < 2 else k)))
    tout = murs + sorted(faces2, key=lambda t: t[0]); xs = [p[0] for t in tout for p in t[1]]; ys = [p[1] for t in tout for p in t[1]]
    if not coin: # toutes les formes à plat à la même échelle : on voit leur vraie place dans la case
        cx, cy, _ = proj(f['w'] * 16, f['h'] * 16, 4); demi = max(f['w'], f['h']) * 16 + 1.5; x0, y0, k = cx - demi, -cy - demi, 256 / (2 * demi)
    else: k = 256 / max(max(xs) - min(xs), max(ys) - min(ys)); x0 = (min(xs) + max(xs)) / 2 - 128 / k; y0 = (min(ys) + max(ys)) / 2 - 128 / k
    im = Image.new('RGBA', (256, 256)); d = ImageDraw.Draw(im)
    for _, q, c in tout: d.polygon([((x - x0) * k, (y - y0) * k) for x, y in q], fill=c + (255,))
    im = im.resize((32, 32), Image.BOX); s = np.asarray(im).astype(float); al = s[..., 3:]; s[..., :3] = np.where(al > 0, s[..., :3] * 255 / np.maximum(al, 1) * (al / 255), 0) if False else s[..., :3]
    s[..., 3] = np.where(s[..., 3] > 96, 255, 0); s[s[..., 3] == 0] = 0
    if auto: # la marque des automatiques : un petit éclair ambre dans le coin
        for y, l in enumerate(('.###.', '#...#', '#####', '#...#', '#...#')):
            for x, c in enumerate(l): s[1 + y, 1 + x] = (255, 176, 0, 255) if c == '#' else (24, 27, 31, 255)
    Image.fromarray(s.astype(np.uint8), 'RGBA').save(A + f'textures/item/neon/{pose}_{nom}.png', optimize=True)


def lueur(nom, pose):
    """La lumière sur le mur, avec 16 pixels de débord tout autour. Dans la case, le tube est supposé continuer chez le voisin ; dehors, il s'arrête."""
    f = FORMES[nom]; m = 16; W, Hh = f['w'] * P, f['h'] * P; ax, ay = np.arange(-m, W + m) + .5, np.arange(-m, Hh + m) + .5; X, Y = np.meshgrid(ax, ay)
    dedans = (X > 0) & (X < W) & (Y > 0) & (Y < Hh); coeur = distance(f, X, Y) < 1.1
    CX, CY = np.clip(X, .5, W - .5), np.clip(Y, .5, Hh - .5); suite = (distance(f, CX, CY) < 1.1) & ((X != CX) ^ (Y != CY))
    for a, b, c, e in ((0, 0, 1, 1), (W, Hh, -1, -1), (W, 0, -1, 1), (0, Hh, 1, -1)): # les diagonales continuent en biais
        if f['over'] and distance(f, np.array([a + c * 2.]), np.array([b + e * 2.]))[0] < 1.1: suite |= (abs((X - a) * e - (Y - b) * c) < 1.1) & ((X - a) * c <= 0)
    def loin_de(t): q = np.stack([X[t], Y[t]], 1); return np.min(np.hypot(X[..., None] - q[:, 0], Y[..., None] - q[:, 1]), axis=2)
    seul = coeur & dedans if nom != 'dot' else coeur; d = np.where(dedans, loin_de(seul | (suite & ~dedans)), loin_de(seul))
    pres, loin, fort, large = (4.6, 9.5, .74, .42) if pose == 'spaced' else (2.6, 8.5, .56, .40)
    a = fort * ((1 - large) * np.exp(-(d / pres) ** 2) + large * np.exp(-(d / loin) ** 2)) * (.8 if nom == 'star' else 1)
    bord = np.clip(np.minimum(np.minimum(X + m, W + m - X), np.minimum(Y + m, Hh + m - Y)) / 7, 0, 1); a *= bord * bord * (3 - 2 * bord)
    # Le jeu efface tout ce qui est sous 10 % : sous ce seuil, la lueur finit en pixels de plus en plus espacés.
    b2 = np.array([[0, 2], [3, 1]]); b4 = np.block([[4 * b2, 4 * b2 + 2], [4 * b2 + 3, 4 * b2 + 1]]); trame = np.tile((b4 + .5) / 16, (a.shape[0] // 4 + 1, a.shape[1] // 4 + 1))[:a.shape[0], :a.shape[1]]
    mini = .108; a = np.where(a >= mini, a, np.where(a / mini > .12 + .88 * trame, mini, 0))
    im = np.full(X.shape + (4,), 255, np.uint8); im[..., 3] = np.round(a[::-1] * 255); Image.fromarray(im, 'RGBA').save(A + f'textures/block/neon/halo_{pose}_{nom}.png', optimize=True)


IMAGES = ['diagonal', 'dot', 'half_corner', 'tip', 'curve', 'curve_2', 'curve_3', 'u_turn', 'wave', 'ring', 'ring_2', 'tee_round', 'cross_round', 'x', 'star', 'roundabout']


def image(nom):
    """Une forme ronde ou en biais vue de face : le rail, le tube et le cœur côte à côte, en blanc à teinter. Mêmes épaisseurs que NeonMesh.java."""
    f = FORMES[nom]; m = 8 if f['over'] else 0; X, Y = np.meshgrid(np.arange(-m, f['w'] * P + m) + .5, np.arange(-m, f['h'] * P + m) + .5); d = distance(f, X, Y); e = f['over']
    d = np.where((X > -e) & (X < f['w'] * P + e) & (Y > -e) & (Y < f['h'] * P + e), d, 99)
    im = np.full((d.shape[0], d.shape[1] * 3, 4), 255, np.uint8); im[..., 3] = np.concatenate([d < t for t in (3.1, 2.1, 1.1)], 1)[::-1] * 255
    Image.fromarray(im, 'RGBA').save(A + f'textures/block/neon/tube_{nom}.png', optimize=True)


NOMS = {
    'auto': ('Automatique', 'Automatic', "Se raccorde tout seul aux néons d'à côté, même d'un mur à l'autre. Angles droits.", 'Joins the neons next to it by itself, even from wall to wall. Square corners.'),
    'auto_round': ('Automatique arrondi', 'Automatic, Round', "Se raccorde tout seul aux néons d'à côté, même d'un mur à l'autre. Angles arrondis.", 'Joins the neons next to it by itself, even from wall to wall. Round corners.'),
    'line': ('Trait', 'Line', 'Un trait droit qui traverse le bloc.', 'A straight line across the block.'), 'end': ('Bout de trait', 'Line End', 'Un trait qui finit au milieu, avec son embout.', 'A line that ends in the middle, with its cap.'),
    'short': ('Petit trait', 'Short Line', 'Un petit tube, un embout de chaque côté.', 'A short tube with a cap on each side.'), 'double': ('Double trait', 'Double Line', 'Deux traits côte à côte.', 'Two lines side by side.'),
    'edge': ('Trait au bord', 'Edge Line', 'Un trait au ras du bord : au pied ou en haut des murs.', 'A line along the edge, for the top or bottom of walls.'), 'diagonal': ('Diagonale', 'Diagonal', "D'un coin à l'autre du bloc.", 'From corner to corner.'),
    'dot': ('Point', 'Dot', 'Une petite pastille ronde.', 'A small round light.'), 'corner': ('Angle', 'Corner', 'Un angle droit.', 'A square corner.'), 'half_corner': ('Demi-angle', 'Half Corner', 'Passe du trait droit à la diagonale.', 'Turns a straight line into a diagonal.'),
    'tip': ('Pointe', 'Tip', 'Deux diagonales qui se rejoignent.', 'Two diagonals that meet.'), 'edge_corner': ('Angle au bord', 'Edge Corner', "L'angle du trait au bord.", 'The corner for the edge line.'), 'square': ('Carré', 'Square', 'Un petit carré fermé.', 'A small closed square.'),
    'curve': ('Arrondi', 'Curve', "Un quart de cercle d'un bloc.", 'A quarter circle, one block wide.'), 'curve_2': ('Grand arrondi 2x2', 'Large Curve 2x2', 'Un quart de cercle sur deux blocs.', 'A quarter circle over two blocks.'),
    'curve_3': ('Très grand arrondi 3x3', 'Huge Curve 3x3', 'Un quart de cercle sur trois blocs.', 'A quarter circle over three blocks.'), 'u_turn': ('Demi-tour', 'U-Turn', 'Un demi-cercle sur deux blocs.', 'A half circle over two blocks.'),
    'wave': ('Vague', 'Wave', 'Une ondulation qui se répète de bloc en bloc.', 'A ripple that repeats from block to block.'), 'ring': ('Rond', 'Ring', 'Un petit cercle.', 'A small circle.'), 'ring_2': ('Grand rond 2x2', 'Large Ring 2x2', 'Un grand cercle sur deux blocs.', 'A large circle over two blocks.'),
    'tee': ('Croisement en T', 'T-Junction', 'Trois traits qui se rejoignent.', 'Three lines that meet.'), 'cross': ('Croix', 'Cross', 'Quatre traits qui se croisent.', 'Four lines that cross.'), 'tee_round': ('T arrondi', 'Round T-Junction', 'Trois traits aux angles arrondis.', 'Three lines with round corners.'),
    'cross_round': ('Croix arrondie', 'Round Cross', 'Quatre arrondis dos à dos.', 'Four curves back to back.'), 'x': ('X', 'X', 'Deux diagonales qui se croisent.', 'Two crossing diagonals.'), 'star': ('Étoile', 'Star', 'Huit branches qui partent du milieu.', 'Eight arms from the middle.'),
    'roundabout': ('Rond-point', 'Roundabout', 'Un cercle avec un trait de chaque côté.', 'A circle with a line on each side.'), 'inner': ('Coin rentrant', 'Inner Corner', "Passe d'un mur à celui d'en face, dans un coin de pièce.", 'Goes from one wall to the next in the corner of a room.'),
    'inner_round': ('Coin rentrant arrondi', 'Round Inner Corner', "Passe d'un mur à l'autre en douceur, dans un coin de pièce.", 'Curves from one wall to the next in the corner of a room.'), 'outer': ('Coin sortant', 'Outer Corner', "Fait le tour d'un angle qui dépasse.", 'Goes around a corner that sticks out.'),
    'outer_round': ('Coin sortant arrondi', 'Round Outer Corner', "Fait le tour d'un angle qui dépasse, en douceur.", 'Curves around a corner that sticks out.'), 'plug': ('Prise murale', 'Wall Plug', 'Le tube entre dans le mur.', 'The tube goes into the wall.'),
    'sign_2': ('Enseigne 2 blocs', 'Sign, 2 Blocks', 'Écrit ce que tu veux, dans trois styles : clic droit dessus une fois posée.', 'Writes whatever you want, in three styles: right-click it once placed.'),
    'sign_3': ('Enseigne 3 blocs', 'Sign, 3 Blocks', 'Écrit ce que tu veux, dans trois styles : clic droit dessus une fois posée.', 'Writes whatever you want, in three styles: right-click it once placed.')}
ECRAN = {'text': ('Texte', 'Text'), 'style': ('Écriture', 'Lettering'), 'style.future': ('Futuriste', 'Futuristic'), 'style.script': ('Attachée', 'Joined up'), 'style.frame': ('Cadre', 'Framed'), 'done': ('Valider', 'Done'),
    'long': ('Trop long', 'Too long'), 'full': ("Il n'y a plus de place dans ce style.", 'No room left in this style.'), 'unknown': ('Ce signe ne peut pas être fait en néon.', "This character can't be made in neon."),
    'hint': ('La couleur se change au pistolet à peinture.', 'Use the paint gun to change the colour.')}
POSES = {'flush': ('Néon collé', 'Flush Neon'), 'spaced': ('Néon écarté', 'Raised Neon')}


def dump(p, o): os.makedirs(os.path.dirname(p), exist_ok=True); json.dump(o, open(p, 'w', encoding='utf-8', newline='\n'), indent=1, ensure_ascii=False)


if __name__ == '__main__':
    for d in ('textures/item/neon', 'textures/block/neon'): os.makedirs(A + d, exist_ok=True)
    with ProcessPoolExecutor(3) as pool:
        for f in [pool.submit(icone, i, p) for i in ORDRE for p in POSES] + [pool.submit(lueur, i, p) for i, f in FORMES.items() if not f['coin'] and 'texte' not in f for p in POSES] + [pool.submit(image, i) for i in IMAGES]: f.result()
    Image.new('RGBA', (16, 16), (255, 255, 255, 255)).save(A + 'textures/block/neon/plain.png')
    # La lueur des enseignes, du plus faible au plus fort ; sous ce que le jeu accepte de montrer, des pixels de plus en plus espacés.
    b2 = np.array([[0, 2], [3, 1]]); b4 = np.block([[4 * b2, 4 * b2 + 2], [4 * b2 + 3, 4 * b2 + 1]]); rampe = np.full((16, 64, 4), 255, np.uint8)
    for x in range(64): rampe[:, x, 3] = np.round(255 * (.108 + (x + .5 - 8) / 56 * (.62 - .108))) if x >= 8 else np.where((x + .5) / 8 > .45 + .55 * (b4[np.arange(16) % 4, x % 4] + .5) / 16, 28, 0)
    Image.fromarray(rampe, 'RGBA').save(A + 'textures/block/neon/ramp.png', optimize=True)
    ids = [f'neon_{p}_{i}' for p in POSES for i in ORDRE]
    for p in POSES:
        for i in ORDRE:
            b = f'neon_{p}_{i}'; dump(A + f'blockstates/{b}.json', {'variants': {'': {'fabric:type': 'spacedeco:neon'}}}); dump(A + f'items/{b}.json', {'model': {'type': 'minecraft:model', 'model': f'spacedeco:item/{b}'}})
            dump(A + f'models/item/{b}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'spacedeco:item/neon/{p}_{i}'}})
    for t in ('minecraft/tags/block/mineable/pickaxe', 'spacecraft/tags/block/grid_member'):
        v = [x for x in json.load(open(D + t + '.json', encoding='utf-8'))['values'] if ':neon_' not in x]; dump(D + t + '.json', {'values': v + ['spacedeco:' + b for b in ids]})
    for k, lang in enumerate(('fr_fr', 'en_us')):
        p = A + f'lang/{lang}.json'; L = {a: v for a, v in json.load(open(p, encoding='utf-8')).items() if '.neon' not in a and '.sign.' not in a}
        for q, pose in POSES.items():
            for i in ORDRE: b = f'block.spacedeco.neon_{q}_{i}'; L[b] = f'{pose[k]} : {NOMS[i][k]}' if k == 0 else f'{pose[k]}: {NOMS[i][k]}'; L[b + '.desc'] = NOMS[i][k + 2] + (' Sans courant ; sa couleur se change au pistolet à peinture.', ' No power needed; use the paint gun to change its colour.')[k]
        L.update({'gui.spacedeco.neon.' + i: NOMS[i][k] for i in ORDRE}); L.update({'gui.spacedeco.sign.' + i: t[k] for i, t in ECRAN.items()})
        L.update({a: v[k] for a, v in {'gui.spacedeco.neons.title.flush': ('NÉONS COLLÉS AU MUR : LES FORMES', 'FLUSH NEONS: SHAPES'), 'gui.spacedeco.neons.title.spaced': ('NÉONS ÉCARTÉS DU MUR : LES FORMES', 'RAISED NEONS: SHAPES'), 'gui.spacedeco.neons.open': ('Clic droit : voir les %s formes', 'Right click: see the %s shapes')}.items()}); dump(p, L)
    print(len(ids), 'néons')
