"""Les seize trappes, dessinées pixel par pixel : couleur, relief et matière de chaque pixel, à chaque instant de l'ouverture. 32 pixels par bloc."""
import math
import numpy as np
from PIL import Image, ImageFilter

A = lambda *c: np.array(c, float)
BL, BL1, BL0, JOINT = A(212, 212, 206), A(238, 238, 233), A(166, 166, 161), A(92, 94, 100)
GR, GR1, GR0 = A(68, 70, 76), A(104, 107, 114), A(40, 42, 47)
AL, AL1, AL0 = A(152, 157, 167), A(204, 208, 216), A(98, 102, 112)
OR, OR1, OR0 = A(238, 158, 34), A(255, 196, 88), A(180, 108, 18)
RO, RO1, RO0 = A(204, 52, 44), A(236, 98, 84), A(140, 30, 28)
NOIR, VERT = A(18, 20, 24), A(96, 232, 128)
VITRES = (((120, 176, 226), 58), ((170, 214, 250), 92), ((236, 249, 255), 150))
"""Ce que deviennent VE, VE1 et VE2 : du verre, sa couleur et son opacité (sur 255)."""
CY, CY1 = A(74, 214, 216), A(190, 250, 247)
VE, VE1, VE2 = A(20, 42, 84), A(44, 92, 172), A(142, 200, 250)
P = 32


class Trappe:
    def __init__(s, n, rond=False):
        s.n, s.w, s.rond = n, n * P, rond; w = s.w; s.F = F = 5 if n > 1 else 4
        s.y, s.x = np.mgrid[0:w, 0:w]; s.m = (w - 1) / 2; s.dx, s.dy = s.x - s.m, s.y - s.m; s.r = np.hypot(s.dx, s.dy); s.a = np.arctan2(s.dy, s.dx)
        s.d = np.minimum.reduce([s.x, s.y, w - 1 - s.x, w - 1 - s.y]); s.R = w / 2 - F - (0 if n == 1 else 1)
        s.trou = s.r < s.R if rond else s.d >= F
        s.c = np.tile(BL, (w, w, 1)); s.h = np.full((w, w), 14.); s.p = np.full((w, w), 2); s.id = np.where(s.trou, 1, -9)
        s.move = {1: (0, 0)}; s.iris = None; s.volant = None; s.lamp = VERT; s.baisse = 0; s.danger = True
        s.fc, s.fh, s.fp = s.cadre()

    # --- outils
    def put(s, m, col, h=None, paint=0):
        m = m & s.trou; s.c[m] = col; s.p[m] = paint
        if h is not None: s.h[m] = h

    @staticmethod
    def bords(ids):
        a = np.pad(ids, 1, constant_values=-99); o = a[1:-1, 1:-1]
        return (a[:-2, 1:-1] != o) | (a[1:-1, :-2] != o), (a[2:, 1:-1] != o) | (a[1:-1, 2:] != o)

    def biseau(s, hi=BL1, lo=BL0, paint=2):
        a, b = s.bords(s.id); s.put(b, lo, None, paint); s.put(a, hi, None, paint)

    def dedans(s, k):
        ins = s.id != -9
        for _ in range(k):
            a, b = s.bords(np.where(ins, s.id, -9)); ins &= ~(a | b)
        return ins

    def creux(s, k, fond, hi, lo, h=13, paint=0):
        ins = s.dedans(k); s.put(ins, fond, h, paint); a, b = s.bords(np.where(ins, s.id, -9)); s.put(ins & a, hi, h, paint); s.put(ins & b, lo, h, paint); return ins

    def boulon(s, x, y, c=AL, gros=False, h=None):
        x, y = int(round(x)), int(round(y)); g = 2 if gros else 1
        for j in range(-1, g + 1):
            for i in range(-1, g + 1):
                if 0 <= x + i < s.w and 0 <= y + j < s.w and s.trou[y + j, x + i]:
                    s.c[y + j, x + i] = c if 0 <= i < g and 0 <= j < g else s.c[y + j, x + i] * (.72 if i + j > 0 else .95); s.p[y + j, x + i] = 0
                    if h: s.h[y + j, x + i] = h

    def danger_(s, m, h=None):
        k = ((s.x + s.y) // 4) % 2 == 0; s.put(m & k, OR, h); s.put(m & ~k, NOIR, h)

    def deux(s, axe='x'):
        k = s.dx if axe == 'x' else s.dy; s.id = np.where(s.trou, np.where(k < 0, 1, 2), -9); d = s.w / 2
        s.move = {1: (-d, 0), 2: (d, 0)} if axe == 'x' else {1: (0, -d), 2: (0, d)}

    def cadre(s):
        """Poutre blanche à joints, lèvre graphite, danger aux coins ; rond : plaque carrée et anneau boulonné."""
        w, F = s.w, s.F; c = np.tile(BL, (w, w, 1)); h = np.full((w, w), 17.); p = np.ones((w, w), int); d = s.d
        c[(d == 0) & ((s.x == 0) | (s.y == 0))] = BL1; c[(d == 0) & ((s.x == w - 1) | (s.y == w - 1))] = BL0
        if s.rond:
            for k in range(1, s.n): c[(np.abs(s.x - k * P + .5) < 1) | (np.abs(s.y - k * P + .5) < 1)] = JOINT
            e = 3 if s.n == 1 else 5; an = s.r < s.R + e; c[an] = GR; h[an] = 18; p[an] = 0
            c[an & (s.r > s.R + e - 1.2)] = GR1; c[an & (s.r < s.R + 1.1)] = GR0
            if s.n > 1:
                for q in range(8 * s.n):
                    t = (q + .5) * 2 * math.pi / (8 * s.n); x, y = round(s.m + (s.R + 2.6) * math.cos(t)), round(s.m + (s.R + 2.6) * math.sin(t))
                    if 0 <= x < w and 0 <= y < w: c[y, x] = AL1
            q = 3 if s.n == 1 else 6
            for X in (q - 1, w - q):
                for Y in (q - 1, w - q): c[Y:Y + 2, X:X + 2] = GR if s.n > 1 else AL; c[Y, X] = AL1; p[Y:Y + 2, X:X + 2] = 0
        else:
            for k in range(1, s.n): c[((np.abs(s.x - k * P + .5) < 1) | (np.abs(s.y - k * P + .5) < 1)) & (d < F)] = JOINT
            c[d == F - 2] = GR1; c[d == F - 1] = GR0; p[(d >= F - 2)] = 0
        return c, h, p

    def coins(s):
        w, F = s.w, s.F; u, v = np.minimum(s.x, w - 1 - s.x), np.minimum(s.y, w - 1 - s.y); k = ((s.x + s.y) // 3) % 2 == 0
        if s.rond: z = ~s.trou & (s.r > s.R + 7) & (u + v < 13) & (s.d > 0) & (s.n > 1) & (u + v > 9)
        else: z = (s.d < F - 2) & (s.d > 0) & (np.maximum(u, v) < (9 if s.n == 1 else 14))
        s.fc[z & k] = OR; s.fc[z & ~k] = NOIR; s.fp[z] = 0

    # --- à l'ouverture t
    def at(s, t):
        w = s.w; s.qui, s.decale = np.zeros((w, w), int), {0: (0, 0)}; c, h, p = s.c.copy(), s.h.copy(), s.p.copy(); hole = np.zeros((w, w), bool); tv = min(1, t / .35)
        if s.iris: c, h, p, hole = s.iris(s, t)
        else:
            if s.volant: C, H, Q = s.volant(s, tv, c, h, p)
            else: C, H, Q = c, h, p
            if s.volant: t = max(0, (t - .35) / .65)  # le volant tourne d'abord, puis la trappe s'ouvre
            if t > 0:
                c, h, p = np.zeros_like(c), np.full_like(h, -30), np.zeros_like(p); hole[:] = True
                for i, (mx, my) in s.move.items():
                    sx, sy = s.x - round(mx * t), s.y - round(my * t); ok = (sx >= 0) & (sx < w) & (sy >= 0) & (sy < w)
                    X, Y = np.clip(sx, 0, w - 1), np.clip(sy, 0, w - 1); ok &= (s.id[Y, X] == i) & s.trou
                    c[ok], h[ok], p[ok] = C[Y, X][ok], np.minimum(H[Y, X][ok] - s.baisse * min(1, t / .2), 15.5 if s.baisse else 99), Q[Y, X][ok]; hole[ok] = False; s.qui[ok] = i; s.decale[i] = (round(mx * t), round(my * t))
            else: c, h, p = C.copy(), H.copy(), Q.copy()
        h[hole] = -30; c[hole] = 0; p[hole] = 0
        if s.danger: s.coins()
        f = ~s.trou; c[f], h[f], p[f] = s.fc[f], s.fh[f], s.fp[f]
        la = f & (s.d >= (1 if s.n == 1 else 2)) & (s.d <= (1 if s.n == 1 else 3)) & ((np.abs(s.dx) < 2.1) | (np.abs(s.dy) < 2.1))
        c[la] = s.lamp if tv == 0 else OR1 if s.lamp is VERT else s.lamp; p[la] = 0
        return c, h, p


# ------------------------------------------------------------------ coulissantes
def sas(n):
    s = Trappe(n); s.deux(); s.biseau()
    if n == 1: s.creux(3, GR, GR0, GR1)
    else:
        for k in range(1, n): s.put((np.abs(s.y - k * P + .5) < 1) & (np.abs(s.dx) > 5), JOINT)
        s.put((np.abs(np.abs(s.dx) - s.w * .27) < 3 + n) & (np.abs(s.dy) < s.w * .3), GR, 13); z = (np.abs(np.abs(s.dx) - s.w * .27) < 3 + n) & (np.abs(s.dy) < s.w * .3)
        a, b = s.bords(z.astype(int)); s.put(z & a, GR0, 13); s.put(z & b, GR1, 13)
        for k in (.36, .43):
            for i in (-1, 1):
                for j in (-1, 1): s.boulon(s.m + i * s.w * k * (1 if k < .4 else .5), s.m + j * s.w * .4)
    s.danger_((np.abs(s.dx) >= 1) & (np.abs(s.dx) < 3 + n) & (s.d > s.F + 1)); s.put(np.abs(s.dx) < 1, GR0, 13.5); return s

def quatre(n):
    s = Trappe(n); d = s.w / 2; s.id = np.where(s.trou, 1 + (s.dx > 0) + 2 * (s.dy > 0), -9); s.move = {1: (-d, -d), 2: (d, -d), 3: (-d, d), 4: (d, d)}
    s.biseau(); s.creux(3 if n == 1 else 5, GR, GR0, GR1)
    if n > 1:
        q = np.abs(np.abs(s.dx) - s.w * .23); v = np.abs(np.abs(s.dy) - s.w * .23); k = s.w * .1
        s.put((q < k) & (v < k), BL, 14, 2); s.put((q < k) & (v < k) & (np.maximum(q, v) > k - 1.2), BL0, 14, 2)
        for i in (-1, 1):
            for j in (-1, 1): s.boulon(s.m + i * s.w * .23, s.m + j * s.w * .23, OR, n > 2)
    s.put((np.abs(s.dx) < 1) | (np.abs(s.dy) < 1), GR0, 13.5)
    k = np.abs(s.dx) + np.abs(s.dy); s.put(k < 6 + 3 * n, GR0, 15); s.put(k < 5 + 3 * n, OR, 15); s.put(k < 2 + 2 * n, AL0, 15); s.put(k < 1 + 2 * n, AL, 15); return s

def rideau(n):
    s = Trappe(n); s.move = {1: (0, -s.w)}; k = (s.y - s.F) % 8
    for i, (c, h) in enumerate(((BL1, 15), (BL, 15), (BL, 15), (BL, 15), (BL, 15), (BL, 15), (BL0, 14.5), (JOINT, 14))): s.put(k == i, c, h, 2 if i < 7 else 0)
    e = s.d - s.F; s.put((np.minimum(s.x, s.w - 1 - s.x) - s.F < 3) & (k < 7), AL, 15); s.put((np.minimum(s.x, s.w - 1 - s.x) - s.F == 1) & (k == 3), GR0)
    if n > 1:
        for q in range(1, n): s.put((np.abs(s.x - q * P + .5) < 1) & (k > 0) & (k < 4), BL0, None, 2)
    s.danger_(s.y >= s.w - s.F - 5, 15); return s

def crocs(n):
    s = Trappe(n); z = 6 + 3 * n; pas = 8 if n == 1 else 12; tooth = np.where(((s.y - s.F) // pas) % 2 == 0, z / 2, -z / 2)
    s.id = np.where(s.trou, np.where(s.dx < tooth, 1, 2), -9); d = s.w / 2 + z / 2; s.move = {1: (-d, 0), 2: (d, 0)}
    s.biseau(); s.put((np.abs(s.dx) < z / 2 + 4) & s.dedans(1), GR, 14); s.put((np.abs(np.abs(s.dx) - z / 2 - 4) < .8) & s.dedans(1), OR, 14)
    if n > 1:
        for i in (-1, 1):
            for j in range(n): s.boulon(s.m + i * s.w * .38, j * P + 16, AL, True)
        s.put((np.abs(np.abs(s.dx) - s.w * .3) < 1), BL0, None, 2)
    return s

def hublot(n):
    s = Trappe(n); s.deux(); s.biseau(); R = s.w * (.27 if n == 1 else .3); r = np.maximum(s.r, (np.abs(s.dx) + np.abs(s.dy)) * .77)
    for k in range(1, n): s.put((np.abs(s.y - k * P + .5) < 1) & (r > R + 5), JOINT)
    s.put(r < R + 3 + n * .5, GR0, 14.5); s.put(r < R + 2 + n * .5, AL, 15); s.put(r < R + .6, GR0, 14); s.put(r < R, VE, 13)
    k = s.dx + s.dy; s.put((r < R) & (np.abs(k + s.w * .13) < 3 + n), VE1, 13); s.put((r < R - 1) & (np.abs(k + s.w * .25) < 1.2), VE2, 13)
    for q in range(8):
        t = q * math.pi / 4 + .39; s.boulon(s.m + (R + 1.6 + n * .3) * math.cos(t) * 1.02, s.m + (R + 1.6 + n * .3) * math.sin(t) * 1.02, OR)
    for i in (-1, 1):
        for j in (-1, 1): s.boulon(s.m + i * s.w * .36, s.m + j * s.w * .36, AL, n > 1)
    s.put((np.abs(s.dx) < 1) & (r >= R), GR0, 13.5); return s

def blindee(n):
    s = Trappe(n); s.deux('y'); s.put(s.trou, GR, 14); a, b = s.bords(s.id); s.put(b, GR0); s.put(a, GR1)
    for q in range(n):
        for j in (-1, 1):
            x0, y0 = q * P + 15.5, s.m + j * (s.w / 4 - 1); u, v = np.abs(s.x - x0), np.abs(s.y - y0); U, V = 11.5 - (3 if n == 1 else 1) * (n < 3), s.w / 4 - s.F - 2.5
            z = (u < U) & (v < V) & (u + v < U + V - 3); s.put(z, BL, 16.5, 2); A_, B_ = s.bords(np.where(z, 1, 0)); s.put(z & B_, BL0, 16.5, 2); s.put(z & A_, BL1, 16.5, 2)
            if n > 1:
                for i in (-1, 1): s.boulon(x0 + i * (U - 4), y0 - j * (V - 5), AL)
                s.put((u < 4) & (np.abs(s.y - y0 - j * 2) < 2.2), GR0, 15); s.put((u < 3) & (np.abs(s.y - y0 - j * 2) < 1.2), OR, 15)
    s.danger_((np.abs(s.dy) >= 1) & (np.abs(s.dy) < 4) & (s.d > s.F)); s.put(np.abs(s.dy) < 1, GR0, 13.5); return s

def croix(n):
    s = Trappe(n); a, b = s.dx, s.dy; d = s.w / 2; s.id = np.where(s.trou, np.where(np.abs(a) > np.abs(b), np.where(a < 0, 1, 2), np.where(b < 0, 3, 4)), -9)
    s.move = {1: (-d, 0), 2: (d, 0), 3: (0, -d), 4: (0, d)}; s.biseau(); k, l = np.maximum(np.abs(a), np.abs(b)), np.minimum(np.abs(a), np.abs(b))
    z = (k > s.w * .2) & (k < s.w * .4) & (l < k - 4 - n) & (s.d > s.F + 2); s.put(z, GR, 13); A_, B_ = s.bords(np.where(z, s.id, 0)); s.put(z & A_, GR0, 13); s.put(z & B_, GR1, 13)
    s.put((np.abs(k - s.w * .33) < .6 + n * .35) & (l < s.w * .17), CY, 14); s.put(k < 3 + 2 * n, GR0, 15); s.put(k < 2 + 2 * n, OR, 15); s.put(k < 2 * n, AL0, 15); s.put(k < 2 * n - 1, AL, 15); s.lamp = CY1; return s

def neon(n):
    s = Trappe(n); s.deux(); s.put(s.trou, GR, 14, 2); s.biseau(GR1, GR0); k = np.maximum(np.maximum(np.abs(s.dx), np.abs(s.dy)), (np.abs(s.dx) + np.abs(s.dy)) * .74); r = s.w * .28
    for q in range(1, n): s.put(np.abs(s.y - q * P + .5) < 1, GR0, 13)
    s.put((k > r - 2) & (k < r + 3), GR0, 13); s.put((k > r - .6) & (k < r + 1.4), CY, 14); s.put((k > r) & (k < r + .8), CY1, 14)
    s.put(np.abs(s.dx) < 3, GR0, 13); s.put(np.abs(s.dx) < 1, CY1, 13); s.lamp = CY1; s.danger = False; return s


# ------------------------------------------------------------------ appareil photo
def lames(N, base, hi, lo, bout=None, tour=1.05, depart=.25, groupe=2, bande=None, courbe=0):
    """Le vrai diaphragme : chaque lame a un bord droit, le trou est un polygone qui grandit en tournant."""
    def f(s, t):
        r = t * s.R * .97 + (.02 if t == 0 else 0); b = math.radians(0) + depart + t * tour; w = s.w
        rot = courbe * np.maximum(0, 1 - s.r / s.R); X, Y = s.dx * np.cos(rot) - s.dy * np.sin(rot), s.dx * np.sin(rot) + s.dy * np.cos(rot)
        th = b + np.arange(N) * 2 * math.pi / N; V = np.stack([X * math.cos(k) + Y * math.sin(k) for k in th]); T = np.stack([-X * math.sin(k) + Y * math.cos(k) for k in th])
        S = V > r; prem = S & ~np.roll(S, 1, 0); hole = ~S.any(0) & s.trou; i = prem.argmax(0); v = np.take_along_axis(V, i[None], 0)[0] - r; u = np.take_along_axis(T, i[None], 0)[0]
        lum = 1 + .13 * np.cos(th[i] + 2.2 + courbe * .6); c = np.tile(base, (w, w, 1)) * lum[..., None]; h = 14 - np.minimum(v, 12) * .06; p = np.full((w, w), groupe)
        ids = np.where(hole, -5, i); A_, B_ = s.bords(ids); e = 1.1 if s.n == 1 else 1.7
        c[(v < e) & ~hole] = hi; p[(v < e) & ~hole] = 0 if hi is OR else groupe; C_ = np.pad(ids, 1, mode='edge'); aut = (C_[2:, 1:-1] != ids) | (C_[1:-1, 2:] != ids) | (C_[:-2, 1:-1] != ids) | (C_[1:-1, :-2] != ids); c[aut & (v >= e)] = lo
        if bande is not None:
            m = (v > e + 1) & (v < e + 2 + s.n * 1.4) & (s.r > s.R * .3); c[m] = bande; p[m] = 0
        if bout is not None:
            m = (s.r > s.R * .7) & (s.r < s.R * .7 + 1.5 + s.n) & (np.abs(u - s.R * (.64 - t * 1.2)) < 1 + s.n) & ~hole; c[m] = bout; p[m] = 0
        ex = s.r > s.R - 1.3; c[ex] = lo; p[ex] = groupe
        return c, h, p, hole
    return f

def photo(n):
    s = Trappe(n, True); s.iris = lames(8, GR, AL, GR0); return s

def iris_blanc(n):
    s = Trappe(n, True); s.iris = lames(6, BL, BL1, JOINT, OR, 1.0, .5); return s

def obturateur(n):
    s = Trappe(n, True); s.iris = lames(5, BL * .97, OR, JOINT, None, 1.15, .1); return s

def tourbillon(n):
    s = Trappe(n, True); s.iris = lames(10, AL, AL1, AL0, None, 1.3, 0, 2, None, 1.5); return s


# ------------------------------------------------------------------ sous-marin
def roue(R, coul, branches=4, moyeu=OR):
    """Le volant : il tourne avant que la trappe bouge."""
    K, K1, K0 = coul
    def f(s, t, c, h, p):
        c, h, p = c.copy(), h.copy(), p.copy(); q = R * s.w; e = 1.2 + s.n * .55; a = s.a - t * 2.2; r = s.r
        def put(m, col, hh): m = m & s.trou; c[m] = col; h[m] = hh; p[m] = 0
        om = np.roll(np.roll((np.abs(r - q) < e), 2, 0), 2, 1) & (h < 16); c[om] = c[om] * .62
        for k in range(branches):
            z = k * 2 * math.pi / branches; u, v = r * np.cos(a - z), r * np.sin(a - z); put((u > 0) & (r < q) & (np.abs(v) < .5 + s.n * .5), K0, 17.5); put((u > 0) & (r < q) & (np.abs(v + .4) < .1 + s.n * .35), K, 18)
        put(np.abs(r - q) < e, K, 18.5); put((np.abs(r - q) < e) & (r > q + e - 1.1) & (s.dx + s.dy > 0), K0, 18.5); put((np.abs(r - q) < e) & (r < q) & (s.dx + s.dy > 0), K1, 18.5)
        put((np.abs(r - q) < e) & (r > q) & (s.dx + s.dy < 0), K1, 18.5); put(r < 1.6 + s.n * 1.3, GR0, 18.5); put(r < .8 + s.n * 1.2, moyeu, 19); return c, h, p
    f.cercle = lambda s: (R * s.w, 1.2 + s.n * .55)
    return f

def couvercle(s, base=BL, hi=BL1, lo=BL0, g=2):
    R = s.R; s.put(s.trou, GR0, 14); s.put(s.r < R - 1.5, base, 15, g); v = s.dx + s.dy; s.put((s.r < R - 1.5) & (s.r > R - 2.9) & (v < 0), hi, 15, g); s.put((s.r < R - 1.5) & (s.r > R - 2.9) & (v > 0), lo, 15, g)
    e = R * .76; s.put(np.abs(s.r - e) < .8, lo, 15, g); s.put((s.r < e - .8), base * 1.02, 16, g)

def ecoutille(n):
    s = Trappe(n, True); s.move = {1: (0, -s.w)}; s.baisse = 5; couvercle(s)
    for q in range(8 if n == 1 else 12):
        t = q * 2 * math.pi / (8 if n == 1 else 12) + .26; s.boulon(s.m + s.R * .86 * math.cos(t), s.m + s.R * .86 * math.sin(t), GR0 if n == 1 else AL, n > 2)
    s.volant = roue(.2, (OR, OR1, OR0), 4, GR); return s

def kiosque(n):
    s = Trappe(n, True); s.deux(); s.baisse = 5; couvercle(s, AL, AL1, AL0); s.put((np.abs(s.dx) >= 1) & (np.abs(s.dx) < 2 + n) & (s.r < s.R - 3), GR, 16)
    for q in range(6):
        t = q * math.pi / 3 + math.pi / 6; u, v = s.dx * math.cos(t) + s.dy * math.sin(t), -s.dx * math.sin(t) + s.dy * math.cos(t)
        z = (u > s.R * .68) & (u < s.R - .5) & (np.abs(v) < 2 + n * 1.3); s.put(z, OR, 17); s.put(z & (v > 1 + n * 1.1), OR0, 17); s.put(z & (u < s.R * .74), OR0, 17)
    s.put(np.abs(s.dx) < 1, GR0, 15); s.volant = roue(.17, (RO, RO1, RO0), 3, AL); return s

def bathyscaphe(n):
    s = Trappe(n, True); s.move = {1: (0, -s.w)}; s.baisse = 5; couvercle(s); R = s.w * .15
    for q in range(4 if n == 1 else 8):
        t = q * 2 * math.pi / (4 if n == 1 else 8) + (math.pi / 4 if n == 1 else math.pi / 8); s.boulon(s.m + s.R * .87 * math.cos(t), s.m + s.R * .87 * math.sin(t), OR, n > 1, 16)
    s.put(s.r < R + 2 + n, GR0, 17); s.put(s.r < R + 1 + n, AL, 17); s.put((s.r < R + 1 + n) & (s.dx + s.dy < 0), AL1, 17); s.put(s.r < R + .5, GR0, 16); s.put(s.r < R, VE, 15)
    s.put((s.r < R) & (np.abs(s.dx + s.dy + R * .4) < 1.5 + n), VE1, 15); s.put((s.r < R - 1) & (np.abs(s.dx + s.dy + R * 1.05) < 1), VE2, 15)
    for i in (-1, 1):
        z = (np.abs(s.dx - i * s.w * .285) < .8 + n * .7) & (np.abs(s.dy) < s.w * .1); s.put(z, OR, 18); s.put(z & (s.dx - i * s.w * .285 > n * .5), OR0, 18); s.put((np.abs(s.dx - i * s.w * .285) < 1.4 + n * .7) & (np.abs(np.abs(s.dy) - s.w * .1) < 1 + n * .4), GR, 18)
    return s

def torpille(n):
    s = Trappe(n, True); s.deux('y'); s.baisse = 5; couvercle(s, GR, GR1, GR0, 2); N = 8; a = (s.a + math.pi / N) % (2 * math.pi / N) - math.pi / N; u, v = s.r * np.cos(a), s.r * np.sin(a)
    z = (u > s.w * .16) & (u < s.R * .93) & (np.abs(v) < .7 + n * .9); s.put(z, AL, 17); s.put(z & (np.abs(v) > .1 + n * .6), AL0, 17); s.put(z & (u > s.R * .8), OR, 17)
    s.danger_((s.r < s.w * .16 + 2) & (s.r > s.w * .11), 16); s.put(np.abs(s.dy) < 1, GR0, 15); s.volant = roue(.1 if n == 1 else .11, (BL, BL1, BL0), 3, RO); return s


STYLES = [('Objectif photo', 'huit lames sombres, comme un appareil photo', photo), ('Iris blanc', 'six grandes lames blanches', iris_blanc),
          ('Obturateur', "cinq lames au bord orange", obturateur), ('Tourbillon', 'dix lames courbes en acier', tourbillon),
          ('Écoutille', 'couvercle rond, volant orange qui tourne', ecoutille), ('Kiosque', "s'ouvre en deux, gros verrous, volant rouge", kiosque),
          ('Bathyscaphe', 'hublot au milieu et deux poignées', bathyscaphe), ('Tube lance-torpilles', 'huit barres de verrouillage', torpille),
          ('Sas', 'deux panneaux, bande de danger', sas), ('Quatre coins', "s'ouvre en quatre depuis le centre", quatre),
          ('Crocs', "les panneaux s'emboîtent", crocs), ('Rideau', 'des lamelles, comme la porte de hangar', rideau),
          ('Hublot', 'une vitre au milieu, on voit à travers', hublot), ('Blindée', 'grosses plaques épaisses', blindee),
          ('Croix', 'quatre triangles, traits turquoise', croix), ('Néon', 'assortie à ton champ de force', neon)]


# ------------------------------------------------------------------ matières
METAL, TOLE, PANNEAU, ACCENT, VITRE, ROUGE, LUEUR, VOYANT = range(8)
NOIRCI = 9
"""Ce que devient chaque pixel sous la peinture : le métal et les vitres gardent leur couleur, le reste prend celle du pistolet."""
IDS = ['lens', 'iris', 'shutter', 'vortex', 'hatch', 'conning', 'bathyscaphe', 'torpedo', 'airlock', 'corners', 'fangs', 'blinds', 'porthole', 'armored', 'cross', 'neon']
FONDS = {'lens': (GR, .62), 'vortex': (AL, .75), 'conning': (AL, .75), 'torpedo': (GR, .62), 'neon': (GR, .62), 'shutter': (BL * .97, .8)}
"""La couleur de base des panneaux de chaque style, et la clarté de cette base dans la texture : le reste laisse la place aux reflets."""

def fond(style): return FONDS.get(style, (BL, .83))

def matieres(c, p, lampe):
    """La matière de chaque pixel, lue sur sa couleur."""
    r, g, b = c[..., 0], c[..., 1], c[..., 2]; m = np.full(c.shape[:2], METAL)
    m[(r > 120) & (r > g * 1.15) & (g > b * 1.4)] = ACCENT; m[(r > 110) & (r > g * 1.9)] = ROUGE; m[(g > r * 1.25) & (g > 150)] = LUEUR
    m[(r == NOIR[0]) & (g == NOIR[1]) & (b == NOIR[2])] = NOIRCI; m[p == 1] = TOLE; m[p == 2] = PANNEAU; m[lampe] = VOYANT
    for v in (VE, VE1, VE2): m[(c == v).all(-1)] = VITRE
    return m

def texture(c, m, style):
    """La texture : en gris partout où une teinte s'applique par-dessus."""
    b, k = fond(style); v = c.mean(-1); o = c.copy()
    for z, base, clarte in ((TOLE, BL.mean(), .83), (PANNEAU, b.mean(), k), (ACCENT, OR.mean(), .85), (ROUGE, RO.mean(), .78), (LUEUR, CY.mean(), .85), (NOIRCI, 160, .85)):
        q = m == z; o[q] = (np.clip(v[q] / base * clarte, 0, 1) * 255)[:, None]
    o[m == VOYANT] = 255; m[m == NOIRCI] = ACCENT; return np.clip(o, 0, 255)

def verre(c, o, m):
    """La texture avec son opacité : seules les vitres laissent voir à travers."""
    a = np.full(m.shape, 255.); o = o.copy()
    for v, (couleur, opacite) in zip((VE, VE1, VE2), VITRES): z = (m == VITRE) & (c == v).all(-1); o[z] = couleur; a[z] = opacite
    return np.dstack([o, a])

def lisse(o, m):
    """Les pixels unis de la tôle, où se pose une finition de peinture ; les joints, les arêtes et les reflets restent par-dessus."""
    z = (m == TOLE) | (m == PANNEAU); v = o[..., 0].copy(); v[~z] = np.median(v[z]) if z.any() else 0
    g = np.asarray(Image.fromarray(np.pad(v, 4, mode='edge').astype(np.uint8)).filter(ImageFilter.MedianFilter(9))).astype(float)[4:-4, 4:-4]
    return z & (np.abs(v - g) < 9)

def teintes(style, voyant, peinture=None):
    """La teinte de chaque matière. Même calcul dans TrapTints.java."""
    b, k = fond(style); t = np.full((8, 3), 255.)
    if peinture is None:
        t[TOLE], t[PANNEAU], t[ACCENT], t[ROUGE], t[LUEUR] = BL / .83, b / k, OR / .85, RO / .78, CY / .85
    else:
        q = np.array(peinture, float); fort = lambda c, k: c * min(1 / k, 255 / max(1, c.max())); clair = q * .55 + 255 * .45
        t[TOLE], t[PANNEAU], t[ACCENT], t[ROUGE], t[LUEUR] = fort(q * .94, .83), fort(q * .94, k), fort(clair * .92, .85), fort(clair * .92, .78), q * .3 + 255 * .7
    t[VOYANT] = voyant; return np.clip(np.round(t), 0, 255)
