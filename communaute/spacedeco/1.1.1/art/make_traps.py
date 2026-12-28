"""Fabrique tout ce que le jeu lit pour les trappes. À lancer depuis Code/spacedeco : python art/make_traps.py [style]

Pour chaque style et chaque taille : une texture, les faces du bloc fermé et du cadre seul (découpées par case), et les faces des panneaux
à chaque image de l'ouverture. Rien n'est calculé en jeu : il n'y a plus qu'à les lire.
"""
import io, os, struct, sys
from concurrent.futures import ProcessPoolExecutor
import numpy as np
from PIL import Image
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import trappes as T
from vue import rendu

A, P = 'src/main/resources/assets/spacedeco/', T.P
IMAGES = {1: 10, 2: 12, 3: 14}
"""Images de l'ouverture, la fermée et l'ouverte non comprises."""
TROU = -99
HAUT, NORD, SUD, OUEST, EST, BAGUE, _, AME = range(8)
"""Une face : son genre, x, y, largeur, hauteur (pixels), bas et haut (demi-seizièmes), matière. +8 : elle traverse toute l'épaisseur.
Une face du dessus a son rang dans sa hauteur à la place du bas : la couche 1 est dessinée un rien plus haut que la couche 0.
BAGUE : l'anneau des trappes rondes, avec sa propre texture.
AME : une plaque sombre à mi-épaisseur, qui bouche tout sauf les vitres."""


def etat(style, n, t):
    """Couleur, relief (en demi-seizièmes) et matière de chaque pixel."""
    s = dict(zip(T.IDS, T.STYLES))[style][2](n); c, h, p = s.at(t); f = ~s.trou
    lampe = f & (s.d >= (1 if n == 1 else 2)) & (s.d <= (1 if n == 1 else 3)) & ((np.abs(s.dx) < 2.1) | (np.abs(s.dy) < 2.1))
    m = T.matieres(c, p, lampe); hole = h < -20
    brut = c; h = np.where(f, h - 1, np.where(s.iris is not None, 14, h - (1 if s.baisse else 0))); z = np.round(h * 2).astype(int); z[hole] = TROU
    o = T.texture(c, m, style); return s, T.verre(brut, o, m), z, m


def couvre(voulu, permis, x0=0, y0=0):
    """Couvre les pixels voulus avec peu de rectangles, qui peuvent déborder sur les pixels permis (cachés par une couche plus haute)."""
    H, W = voulu.shape; reste = voulu.copy(); libre = permis | voulu; out = []
    while True:
        k = reste.argmax()
        if not reste.flat[k]: return out
        y, x = divmod(int(k), W); mieux = None
        for ordre in ('lignes', 'colonnes'):
            a, b, c, d = x, x + 1, y, y + 1
            for sens in (('g', 'd', 'h', 'b') if ordre == 'lignes' else ('h', 'b', 'g', 'd')):
                if sens == 'g':
                    while a > 0 and libre[c:d, a - 1].all(): a -= 1
                elif sens == 'd':
                    while b < W and libre[c:d, b].all(): b += 1
                elif sens == 'h':
                    while c > 0 and libre[c - 1, a:b].all(): c -= 1
                else:
                    while d < H and libre[d, a:b].all(): d += 1
            n = int(reste[c:d, a:b].sum())
            if mieux is None or n > mieux[0]: mieux = n, a, b, c, d
        _, a, b, c, d = mieux; z = reste[c:d, a:b]; q = np.argwhere(z)  # au plus juste autour de ce qui reste à couvrir
        c, d, a, b = c + q[:, 0].min(), c + q[:, 0].max() + 1, a + q[:, 1].min(), a + q[:, 1].max() + 1; reste[c:d, a:b] = False; out.append((int(a) + x0, int(c) + y0, int(b - a), int(d - c)))


def murs(z, cle, plein, x0, y0, x1, y1, bord=None):
    """Les murs du relief : partout où un pixel dépasse son voisin. Au bord du bloc, le voisin est le haut du flanc."""
    H, W = z.shape; out = []
    for genre, dx, dy in ((NORD, 0, -1), (SUD, 0, 1), (OUEST, -1, 0), (EST, 1, 0)):
        lignes = range(y0, y1) if dy else range(x0, x1); fil = (x0, x1) if dy else (y0, y1)
        for l in lignes:
            run = None
            for q in range(fil[0], fil[1] + 1):
                k = None
                if q < fil[1]:
                    x, y = (q, l) if dy else (l, q); u, v = x + dx, y + dy
                    if plein[y, x]:
                        b = z[v, u] if 0 <= u < W and 0 <= v < H else bord
                        if b is not None and z[y, x] > b: k = (int(b), int(z[y, x]), int(cle[y, x]))
                if run and k != run[1]:
                    a, (bas, haut, c) = run; e = q - a; x, y = (a, l) if dy else (l, a); out.append((genre, x, y, e, bas, haut, c)); run = None
                if k is not None and run is None: run = (q, k)
    return out


def ame(plein, x0, y0, x1, y1, pas=1):
    """La plaque qui bouche les fentes, par carrés de quelques pixels quand la trappe bouge."""
    H, W = (y1 - y0) // pas, (x1 - x0) // pas; m = plein[y0:y1, x0:x1].reshape(H, pas, W, pas).all((1, 3))
    return [(AME, x * pas + x0, y * pas + y0, w * pas, h * pas, 0, P // 2, T.METAL) for x, y, w, h in couvre(m, np.zeros_like(m))]


def faces(z, m, plein, x0, y0, x1, y1, cle=None, bague=None, verre=None, bord=None):
    """Toutes les faces d'une zone, couche par couche. {@code cle} : la couleur de chaque pixel quand il n'y a pas de texture."""
    c = m if cle is None else m + cle * 16; vitre = np.zeros_like(plein) if verre is None else verre & plein; zone = np.where(plein if bague is None else plein & ~bague, c * 256 + z + 64, -1)[y0:y1, x0:x1]; out = []
    k, nb = np.unique(zone[zone >= 0], return_counts=True); couches = sorted(zip(k.tolist(), nb.tolist()), key=lambda v: (v[0] % 256, -v[1]))
    rang = {}; dessus = zone >= 0
    if bague is not None: dessus = dessus | bague[y0:y1, x0:x1]
    for k, _ in couches:
        a = zone == k; dessus &= ~a; h = k % 256 - 64; r = rang[h] = rang.get(h, -1) + 1
        for x, y, w, e in couvre(a, dessus, x0, y0): out.append((HAUT, x, y, w, e, min(r, 7), h, k // 256))
    for g, x, y, e, bas, haut, k in murs(np.where(vitre, TROU, z), c, plein & ~vitre, x0, y0, x1, y1, bord):
        out.append((g + (8 if bas == TROU else 0), x, y, e, 1, 0 if bas == TROU else bas, haut, k))
    return out


def anneau(s): return ~s.trou & (s.r < s.R + (3 if s.n == 1 else 5))


def fixes(s, z, m, ferme):
    """Les faces du bloc immobile, case par case : fermé, ou le cadre seul."""
    n, w = s.n, s.w; zz = z if ferme else np.where(s.trou, TROU, z)
    # Le dessus de l'anneau est une seule image par case ; ses murs suivent les mêmes pixels qu'elle, sans rien laisser voir.
    bague = anneau(s) & (z == 34) & (m != T.VOYANT) if s.rond else None
    for y in range(n):
        for x in range(n):
            a, b = x * P, y * P; L = faces(zz, m, zz > TROU, a, b, a + P, b + P, None, bague, m == T.VITRE, 32)
            if s.rond and bague[b:b + P, a:a + P].any(): L.append((BAGUE, a, b, P, P, 0, 34, T.METAL))
            if ferme: L += ame(m != T.VITRE, a, b, a + P, b + P)
            yield L


def ecrire(o, L, decale=None):
    o.write(struct.pack('>H', len(L)))
    for f in L:
        g, x, y, w, h, bas, haut, k = f[:8]; o.write(struct.pack('>BBBBBbbB', g, x, y, w, h, bas, haut, k & 31 if not decale else k & 15))
        if decale: o.write(struct.pack('>Bbb', k >> 4 & 255, *decale[k >> 12]))


def fabrique(style, n):
    N = IMAGES[n]; s, c, z, m = etat(style, n, 0); w = n * P; b, k = T.fond(style); o = io.BytesIO(); compte = []
    g = np.random.default_rng(n * 7 + T.IDS.index(style)).choice([-2, 0, 0, 2], (w, w))[..., None]; v = m == T.VITRE; c[~v, :3] += np.broadcast_to(g, (w, w, 3))[~v]; q = np.clip(c, 0, 255).astype(np.uint8); Image.fromarray(q if v.any() else q[..., :3]).save(A + f'textures/block/trap/{style}_{n}.png', optimize=True)
    r = q.copy(); u = T.lisse(etat(style, n, 0)[1], m); r[..., 3] = np.where(((m == T.TOLE) | (m == T.PANNEAU)) & ~u, 255, 0); r[r[..., 3] == 0] = 0; Image.fromarray(r).save(A + f'textures/block/trap/{style}_{n}_relief.png', optimize=True)
    if style == 'lens': q = np.dstack([s.fc, np.where(anneau(s), 255, 0)]); Image.fromarray(np.clip(q, 0, 255).astype(np.uint8)).save(A + f'textures/block/trap/ring_{n}.png', optimize=True)
    o.write(struct.pack('>BBB3BB3B', n, N, s.rond, *(int(v) for v in np.round(b)), round(k * 255), *(int(v) for v in s.lamp)))
    peint = (m == T.TOLE) | (m == T.PANNEAU)
    def marque(f):
        """Une face peinte dit si elle a des pixels lisses (8), où se pose la finition, et des reliefs (16), qui restent par-dessus."""
        if f[0] != HAUT or f[7] not in (T.TOLE, T.PANNEAU): return f
        q = peint[f[2]:f[2] + f[4], f[1]:f[1] + f[3]]; a = u[f[2]:f[2] + f[4], f[1]:f[1] + f[3]]
        return (*f[:7], f[7] + (8 if a.any() else 0) + (16 if a.any() and (q & ~a).any() else 0))
    for ferme in (True, False):
        for L in fixes(s, z, m, ferme): ecrire(o, [marque(f) for f in L]); compte.append(len(L))
    images, palette, decales = [], {}, []
    for i in range(N):
        t = i / N; s, c, z, m = etat(style, n, t); u = T.lisse(c, m); v = m == T.VITRE; q = np.clip(np.round(c[..., :3] / 8) * 8, 0, 255).astype(int); idx = np.zeros((w, w), int)
        for e in np.unique(q[s.trou & (z > TROU)], axis=0): idx[(q == e).all(-1)] = palette.setdefault(tuple(int(a) for a in e), len(palette))
        plein = s.trou & (z > TROU)  # le relief du cadre compte : une plaque qui le dépasse en glissant a besoin de son côté
        L = faces(z, m + u * 8, plein, 0, 0, w, w, idx + s.qui * 256, None, v)
        images.append(L + ame(plein & ~v, 0, 0, w, w, 4)); decales.append(s.decale)
    assert len(palette) < 256, (style, n, len(palette)); o.write(struct.pack('>B', len(palette)))
    for v in palette: o.write(struct.pack('>3B', *v))
    for L, d in zip(images, decales): ecrire(o, L, d)
    open(A + f'trap/{style}_{n}.bin', 'wb').write(o.getvalue())
    return f'{style}_{n}', sum(compte[:n * n]), sum(compte[n * n:]), max(len(L) for L in images), len(palette), len(o.getvalue())


if __name__ == '__main__':
    for d in ('textures/block/trap', 'trap'): os.makedirs(A + d, exist_ok=True)
    # Le flanc du bloc (en gris, il prend la peinture) et l'intérieur du passage.
    y, x = np.mgrid[0:32, 0:32]; r = np.random.default_rng(3).choice([-2, 0, 0, 2], (32, 32)); v = np.full((32, 32), 196.) + r
    v[y < 2] = 232; v[y > 29] = 150; v[(y == 11) | (y == 20)] = 128; v[(y == 12) | (y == 21)] = 226; v[x == 0] = 222; v[x == 31] = 158
    for i in (5, 25):
        for j in (5, 25): v[j:j + 2, i:i + 2] = 110; v[j, i] = 240
    Image.fromarray(np.dstack([v] * 3).clip(0, 255).astype(np.uint8)).save(A + 'textures/block/trap/side.png', optimize=True)
    c = np.tile(T.A(58, 61, 68), (32, 32, 1)) + r[..., None]; c[(y < 3) | (y > 28)] = T.GR1; c[(y == 3) | (y == 28)] = T.GR0; c[(y % 6 == 4) & (y > 4) & (y < 28)] = T.GR0; c[(y % 6 == 5) & (y > 5) & (y < 27)] = (78, 82, 90); c[x == 0] = c[x == 0] * .8
    Image.fromarray(c.clip(0, 255).astype(np.uint8)).save(A + 'textures/block/trap/shaft.png', optimize=True)
    seuls = sys.argv[1:] or T.IDS
    with ProcessPoolExecutor(5) as pool:
        R = [f.result() for f in [pool.submit(fabrique, i, n) for i in seuls for n in (3, 2, 1)]]
    print('modèle               fermé  cadre  image  couleurs  octets')
    for r in sorted(R, key=lambda r: T.IDS.index(r[0][:-2]) * 4 + int(r[0][-1])): print(f'{r[0]:20s} {r[1]:5d} {r[2]:6d} {r[3]:6d} {r[4]:9d} {r[5]:7d}')
    print('total', sum(r[5] for r in R) // 1024, 'Ko')
