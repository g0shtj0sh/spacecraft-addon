"""Aperçus de l'enseigne néon : les lettres sont des tubes, 32 pixels par bloc, comme les autres néons."""
import math, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont
P = 32
# Une lettre : ses tracés sur une grille de 4 de large et 6 de haut. Un point suivi de 0 est un angle vif, les autres s'arrondissent.
O = [(0, 0), (0, 6), (4, 6), (4, 0), 'z']
L = {
    'A': [[(0, 0), (0, 6), (4, 6), (4, 0)], [(0, 2.4), (4, 2.4)]], 'B': [[(0, 3, 0), (0, 6, 0), (3.7, 6), (3.7, 3.1), (0, 3.1, 0)], [(0, 3.1, 0), (4, 3.1), (4, 0), (0, 0, 0), (0, 3.1, 0)]],
    'C': [[(4, 6), (0, 6), (0, 0), (4, 0)]], 'D': [[(0, 0, 0), (0, 6, 0), (4, 6), (4, 0), 'z']], 'E': [[(3.8, 6), (0, 6, 0), (0, 0, 0), (3.8, 0)], [(0, 3), (3.2, 3)]],
    'F': [[(3.8, 6), (0, 6, 0), (0, 0)], [(0, 3), (3.2, 3)]], 'G': [[(4, 6), (0, 6), (0, 0), (4, 0), (4, 2.8, 0), (2.2, 2.8)]], 'H': [[(0, 0), (0, 6)], [(4, 0), (4, 6)], [(0, 3), (4, 3)]],
    'I': [[(0, 0), (0, 6)]], 'J': [[(3.4, 6), (3.4, 0), (0, 0), (0, 1.8)]], 'K': [[(0, 0), (0, 6)], [(3.9, 6), (0, 2.5)], [(1.4, 3.8), (4, 0)]], 'L': [[(0, 6), (0, 0, 0), (3.6, 0)]],
    'M': [[(0, 0), (0, 6, 0), (2.5, 2.4, 0), (5, 6, 0), (5, 0)]], 'N': [[(0, 0), (0, 6, 0), (4, 0, 0), (4, 6)]], 'O': [O], 'P': [[(0, 0), (0, 6, 0), (4, 6), (4, 2.6), (0, 2.6)]],
    'Q': [O, [(2.4, 1.8), (4.3, -.2)]], 'R': [[(0, 0), (0, 6, 0), (4, 6), (4, 2.6), (0, 2.6)], [(1.8, 2.6), (4, 0)]], 'S': [[(3.9, 6), (0, 6), (0, 3), (4, 3), (4, 0), (.1, 0)]],
    'T': [[(0, 6), (4.2, 6)], [(2.1, 6), (2.1, 0)]], 'U': [[(0, 6), (0, 0), (4, 0), (4, 6)]], 'V': [[(0, 6), (2.1, 0, 0), (4.2, 6)]], 'W': [[(0, 6), (1.4, 0, 0), (2.8, 4.4, 0), (4.2, 0, 0), (5.6, 6)]],
    'X': [[(0, 0), (4, 6)], [(0, 6), (4, 0)]], 'Y': [[(0, 6), (2.1, 2.8, 0), (4.2, 6)], [(2.1, 2.8), (2.1, 0)]], 'Z': [[(0, 6), (4, 6, 0), (0, 0, 0), (4, 0)]],
    '0': [O], '1': [[(0, 4.6), (1.6, 6, 0), (1.6, 0)]], '2': [[(0, 6), (4, 6), (4, 3), (0, 3), (0, 0, 0), (4, 0)]], '7': [[(0, 6), (4, 6, 0), (1.4, 0)]], ' ': []}
# L'écriture attachée : des points reliés par une courbe douce. La ligne est à 0, les petites lettres montent à 3.
C = {'s': ([[(0, 0), (1.5, 2.2), (2, 3.2), (2.6, 2), (2.5, .5), (1.4, 0), (.7, .5)], [(1.4, 0), (2.4, 0), (3.6, .5)]], 3.4), 'p': ([[(-.2, .3), (.9, 2.4), (1, 3)], [(1, 3), (1, -2.4)], [(1, 1.8), (1.8, 2.9), (3, 2.8), (3.5, 1.5), (2.8, .1), (1.7, .1), (1, .9)], [(2.6, .05), (3.6, .1), (4.4, .6)]], 4.2),
     'a': ([[(3.2, 2.4), (2.2, 3.05), (.9, 2.6), (.5, 1.4), (1, .2), (2.1, .1), (3, 1.2), (3.2, 3)], [(3.2, 3), (3.2, .9), (3.7, .05), (4.6, .5)]], 4.3), 'c': ([[(2.9, 2.4), (2, 3.05), (.9, 2.6), (.4, 1.4), (.9, .2), (2.2, 0), (3.6, .6)]], 3.3),
     'e': ([[(-.2, .5), (1.4, 1.3), (2.8, 2.2), (2.4, 3.05), (1.2, 2.9), (.5, 1.5), (1, .2), (2.2, 0), (3.6, .6)]], 3.4), 'b': ([[(-.2, .5), (1.4, 3), (1.9, 5.4), (1.3, 6), (.8, 4.8), (.8, 1.4), (1.3, .1), (2.6, .2), (3.1, 1.6), (2.5, 2.7), (3.4, 2.6), (4.3, 2.4)]], 4.1),
     'r': ([[(-.2, 2.2), (.5, 2.7), (.9, 3.2), (1.5, 2.6), (2.5, 2.7), (2.4, 1), (2.9, .05), (3.8, .5)]], 3.5)}


FUTUR = {'A': [[(0, 0), (0, 6), (4, 6), (4, 0)]], 'E': [[(0, 6), (4, 6)], [(0, 3), (4, 3)], [(0, 0), (4, 0)]], 'R': [[(0, 0), (0, 6, 0), (4, 6), (4, 2.6), (1.2, 2.6)], [(2, 2.6), (4, 0)]], 'P': [[(0, 0), (0, 6, 0), (4, 6), (4, 2.6), (1.2, 2.6)]], 'H': [[(0, 0), (0, 6)], [(4, 0), (4, 6)], [(1.4, 3), (4, 3)]]}


def rond(pts, r, dur, coupe):
    """Un tracé en petits segments, en pixels : angles arrondis ou coupés."""
    clos = pts[-1] == 'z'; pts = pts[:-1] if clos else pts; n = len(pts); out = []
    for i, p in enumerate(pts):
        a = np.array(p[:2], float)
        if not clos and i in (0, n - 1): out.append(a); continue
        q, s = np.array(pts[i - 1][:2], float), np.array(pts[(i + 1) % n][:2], float); lq, ls = np.linalg.norm(q - a), np.linalg.norm(s - a)
        k = min(dur if len(p) > 2 else r, lq / 2, ls / 2)
        if k < .05: out.append(a); continue
        b, c = a + (q - a) / lq * k, a + (s - a) / ls * k
        out += [b, c] if coupe else [(1 - t) ** 2 * b + 2 * t * (1 - t) * (a * .82 + (b + c) * .09) + t * t * c for t in np.linspace(0, 1, 9)]
    return out + [out[0]] if clos else out


def courbe(pts):
    p = [np.array(q, float) for q in pts]
    if len(p) < 3: return p
    p = [2 * p[0] - p[1]] + p + [2 * p[-1] - p[-2]]; out = []
    for a, b, c, d in zip(p, p[1:], p[2:], p[3:]): out += [.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3) for t in np.linspace(0, 1, 9)]
    return out


def traits(texte, blocs, style):
    """Les tracés du texte, calés au pixel près : tout au centre, aussi grand que la place le permet."""
    W, cadre, T = blocs * P, style == 'cadre', []
    if style == 'attache':
        x = 0
        for l in texte:
            g, w = C[l]; T += [[q + (x, 0) for q in courbe(t)] for t in g]; x += w - .3
        tout = np.concatenate(T); x0, y0 = tout.min(0); x1, y1 = tout.max(0); k = min((W - 8) / (x1 - x0), (P - 6) / (y1 - y0), 4.6); ox, oy = W / 2 - (x0 + x1) / 2 * k, P / 2 - (y0 + y1) / 2 * k
        return [[(ox + q[0] * k, oy + q[1] * k) for q in t] for t in T]
    bord, haut = (9, 14) if cadre else (4, 23); lettres = [({**L, **FUTUR} if style == 'futur' else L)[l] for l in texte]; larges = [max([q[0] for t in g for q in t if q != 'z'], default=0) for g in lettres]
    for w in range(20, 3, -1):
        jeu = max(5, round(w * .5)); px = [round(g / 4 * w) for g in larges]; x = sum(px) + jeu * (len(px) - 1)
        if x <= W - 2 * bord: break
    h = min(haut, round(w * (2.6 if style != 'futur' else 2.0))); h = max(h, 14 if cadre else 16); x, y = (W - x) // 2, (P - h) // 2
    for g, l, large in zip(lettres, larges, px):
        for t in g: T.append(rond([q if q == 'z' else (x + round(q[0] / 4 * w) + .5, y + round(q[1] / 6 * h) + .5) + tuple(q[2:]) for q in t], *((min(w / 2, 7), 1, False) if style != 'futur' else (min(w / 2.6, 4), 0, True))))
        x += large + jeu
    if cadre: T.append(rond([(2.5, 2.5), (2.5, P - 2.5), (W - 2.5, P - 2.5), (W - 2.5, 2.5), 'z'], 6, 0, False))
    return T


def distance(T, X, Y):
    d = np.full(X.shape, 99.)
    for t in T:
        for (a, b), (c, e) in zip(t, t[1:]):
            l = max((c - a) ** 2 + (e - b) ** 2, 1e-6); s = np.clip(((X - a) * (c - a) + (Y - b) * (e - b)) / l, 0, 1); d = np.minimum(d, np.hypot(X - a - s * (c - a), Y - b - s * (e - b)))
    return d


def mur(w, h):
    r = np.random.default_rng(4); m = np.full((h * P, w * P, 3), (74, 80, 90), float) + r.normal(0, 1.6, (h * P // 2, w * P // 2, 1)).repeat(2, 0).repeat(2, 1); y, x = np.mgrid[0:h * P, 0:w * P] % P
    m[(x == 0) | (y == 0)] = (92, 99, 110); m[(x == P - 1) | (y == P - 1)] = (50, 55, 63); return m


def pose(m, texte, blocs, style, bx, by, col):
    H, W = m.shape[:2]; Y, X = np.mgrid[0:H, 0:W] + .5; X, Y = X - bx * P, (by + 1) * P - Y; d = distance(traits(texte, blocs, style), X, Y); col = np.array(col, float)
    a = .6 * (.55 * np.exp(-(d / 3.2) ** 2) + .45 * np.exp(-(d / 8.5) ** 2)); a = np.where(a < .01, 0, a); m += (col * 1.0 - m * .35) * a[..., None]
    m[(d < 2.6) & (d >= 1.6)] = np.array((58, 62, 70)) * .8 + col * .12; m[d < 1.6] = col; m[d < .75] = col + (255 - col) * .72


if __name__ == '__main__':
    Z = 5; T = '../../Essais/Néons/'; f = ImageFont.truetype('C:/Windows/Fonts/segoeuib.ttf', 30); im = Image.new('RGB', (8 * P * Z, 4 * (2 * P * Z + 46)), (24, 27, 31)); d = ImageDraw.Draw(im)
    for k, (nom, style, a, b, c1, c2) in enumerate((('1. Rond', 'rond', 'HANGAR 7', 'SPACE', (45, 224, 255), (255, 60, 150)), ('2. Futuriste', 'futur', 'HANGAR 7', 'SPACE', (255, 150, 30), (120, 255, 90)),
            ('3. Écriture attachée (mots courts)', 'attache', 'space', 'bar', (255, 60, 150), (45, 224, 255)), ('4. Rond, avec un cadre', 'cadre', 'HANGAR 7', 'SPACE', (170, 90, 255), (255, 210, 60)))):
        m = np.roll(mur(8, 2), 16, 0); pose(m, a, 3, style, 1, .5, c1); pose(m, b, 2, style, 5, .5, c2)
        i = Image.fromarray(np.clip(m, 0, 255).astype(np.uint8)).resize((8 * P * Z, 2 * P * Z), Image.NEAREST); y0 = k * (2 * P * Z + 46); im.paste(i, (0, y0 + 46)); d.text((14, y0 + 3), nom, font=f, fill=(255, 176, 0))
    im.save(T + 'enseigne-styles.png'); print(im.size)
