"""Cherche où on voit à travers les trappes : tire des rayons sous plusieurs angles et signale ceux qui tombent d'abord sur l'envers d'une face
(le jeu ne le dessine pas) ou qui traversent une trappe fermée sans rien toucher. python art/controle.py [style...] [--images dossier]"""
import sys, math; import numpy as np
sys.path.insert(0, 'art'); import trappes as T
from PIL import Image
from apercu import Mesh, quads, A
VUES = [(20, 66, 1), (110, 46, 1), (200, 28, 1), (290, 20, 1), (245, 52, -1), (65, 24, -1)]


def pieces(m, i, e=.22):
    n, w = m.n, m.n * 32; Q = []
    for L in (m.closed if i == 0 else m.open):
        for f in L: Q += [(q[0], q[3], f[0] % 8) for q in quads(f, n, e)]
    if 0 < i <= m.N:
        for f in m.im[i - 1]: Q += [(q[0], q[3], f[0] % 8 + 10) for q in quads(f[:8], n, e)]
    for k in range(n):
        for ax, az, bx, bz in ((k*32+32, 0, k*32, 0), (k*32, w, k*32+32, w), (0, k*32, 0, k*32+32), (w, k*32+32, w, k*32)): Q.append(([(ax, 32, az), (ax, 0, az), (bx, 0, bz), (bx, 32, bz)], 1, 9))
    return np.array([q[0] for q in Q], np.float32), np.array([q[1] for q in Q]), np.array([q[2] for q in Q])


def tire(C, mat, genre, anneau, w, vue, pas=1.7, nu=None):
    """{@code nu} : les mêmes faces sans leur petit rebord, dont l'envers ne compte pas."""
    if nu is not None:
        A1, A2 = tire(C, mat, genre, anneau, w, vue, pas), tire(nu, mat, genre, anneau, w, vue, pas); return A1[:3] + A2[3:5] + A1[5:]
    yaw, pitch, sens = vue; ya, pi = math.radians(yaw), math.radians(pitch); r = np.array((math.cos(ya), 0, math.sin(ya))); f = np.array((math.sin(ya) * math.cos(pi), -math.sin(pi) * sens, -math.cos(ya) * math.cos(pi))); u = np.cross(r, f); o = np.array((w / 2, 16, w / 2))
    q = np.random.default_rng(5); k = np.arange(-w * .75, w * .75, pas); X, Y = np.meshgrid(k, k); X = X + q.uniform(0, pas * .9, X.shape); Y = Y + q.uniform(0, pas * .9, Y.shape); forme = X.shape; X, Y = X.ravel(), Y.ravel()
    # Les rayons qui passent dans la boîte de la trappe.
    d = o + X[:, None] * r + Y[:, None] * u; lo, hi = np.full(len(X), -1e9), np.full(len(X), 1e9)
    for a, m in ((0, w), (1, 32), (2, w)):
        t0, t1 = (0 - d[:, a]) / f[a], (m - d[:, a]) / f[a]; lo, hi = np.maximum(lo, np.minimum(t0, t1)), np.minimum(hi, np.maximum(t0, t1))
    dedans = hi - lo > .5; X, Y = X.astype(np.float32), Y.astype(np.float32); r, u, f, o = (v.astype(np.float32) for v in (r, np.asarray(u), f, o)); P = C - o; sx, sy, sd = P @ r, P @ u, P @ f; nrm = np.cross(P[:, 1] - P[:, 0], P[:, 3] - P[:, 0]) @ f
    ax, ay, bx, by = sx[:, 1] - sx[:, 0], sy[:, 1] - sy[:, 0], sx[:, 3] - sx[:, 0], sy[:, 3] - sy[:, 0]; det = ax * by - ay * bx; ok = (abs(det) > 1e-6) & (mat != 4)
    front, dos, qui = np.full(len(X), 1e9), np.full(len(X), 1e9), np.full(len(X), -1); V = np.flatnonzero(ok); verre = np.zeros(len(X), bool)
    for L, vit in ((V, False), (np.flatnonzero((abs(det) > 1e-6) & (mat == 4)), True)):
        for bloc in np.array_split(L, max(1, len(L) // 48 + 1)):
            if not len(bloc): continue
            dx, dy = X[:, None] - sx[bloc, 0], Y[:, None] - sy[bloc, 0]; a, b = (dx * by[bloc] - dy * bx[bloc]) / det[bloc], (dy * ax[bloc] - dx * ay[bloc]) / det[bloc]; e = 1e-4; t = (a >= -e) & (a <= 1 + e) & (b >= -e) & (b <= 1 + e)
            if vit: verre |= t.any(1); continue
            for j in np.flatnonzero(genre[bloc] == 5):  # l'anneau est une image découpée
                l = np.flatnonzero(t[:, j]); q = C[bloc[j]]; p = q[0] + a[l, j, None] * (q[1] - q[0]) + b[l, j, None] * (q[3] - q[0]); t[l, j] = anneau[np.clip(p[:, 2].astype(int), 0, w - 1), np.clip(p[:, 0].astype(int), 0, w - 1)]
            z = np.where(t, sd[bloc, 0] + a * (sd[bloc, 1] - sd[bloc, 0]) + b * (sd[bloc, 3] - sd[bloc, 0]), 1e9); av = nrm[bloc] < 0
            front = np.minimum(front, np.where(av, z, 1e9).min(1)); zd = np.where(av, 1e9, z); j = zd.argmin(1); zz = zd[np.arange(len(X)), j]; mieux = zz < dos; dos = np.where(mieux, zz, dos); qui = np.where(mieux, bloc[j], qui)
    return forme, dedans, front, dos, qui, verre


def controle(style, n):
    m = Mesh(style, n); out = []; anneau = np.asarray(Image.open(A + f'textures/block/trap/ring_{n}.png').convert('RGBA'))[..., 3] > 127
    for i in (0, 1, 2, m.N // 4, m.N // 2, 3 * m.N // 4, m.N, m.N + 1):
        C, mat, genre = pieces(m, i); nu = pieces(m, i, 0)[0]
        for vue in VUES:
            _, dedans, front, dos, qui, verre = tire(C, mat, genre, anneau, n * 32, vue, 1.1 if n == 1 else 2.1 if n == 2 else 3.1, nu); envers = (dos < front - .2) & (dos < 1e8)
            vide = dedans & (front > 1e8) & (dos > 1e8) & ~verre if i == 0 else np.zeros_like(dedans); g = np.bincount(genre[qui[envers]], minlength=20)
            out.append((i, vue, envers.sum() / max(1, dedans.sum()), vide.sum() / max(1, dedans.sum()), g))
    return style, n, m.N, out


if __name__ == '__main__':
    st = [a for a in sys.argv[1:] if a in T.IDS] or T.IDS; NOMS = {0: 'dessus', 1: 'nord', 2: 'sud', 3: 'ouest', 4: 'est', 5: 'bague', 6: 'biais', 7: 'ame', 9: 'flanc'}
    k = [int(a[1:]) for a in sys.argv[1:] if a[0] == '/']  # /0, /1, /2 : un tiers des modèles, pour les répartir sur trois programmes
    R = [controle(s, n) for s in (st[k[0]::3] if k else st) for n in (3, 2, 1)]
    print('part des rayons, en %, qui tombent sur un envers (le pire angle) : fermée, 1re, 2e, quart, moitié, trois quarts, fin, ouverte ; vide si fermée')
    for s, n, N, out in R:
        etapes = sorted({o[0] for o in out}); e = [max(o[2] for o in out if o[0] == i) * 100 for i in etapes]; v = max(o[3] for o in out) * 100; g = sum(o[4] for o in out); q = [f'{NOMS[k % 10]}{"*" if k > 9 else ""} {c}' for k, c in sorted(enumerate(g), key=lambda t: -t[1])[:4] if c]
        print(f'{s:11s} {n} ' + ' '.join(f'{x:6.2f}' for x in e) + f'  | {v:5.2f} | ' + ', '.join(q))
