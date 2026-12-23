"""Outils de dessin pixel par pixel et pièces communes à tous les écrans (jetons repris de site.css)."""
import math
from PIL import Image, ImageDraw

VOID, DEEP, NIGHT = '#050b1a', '#071228', '#0b1a3a'
HULL, HULL2 = '#0e1f42', '#13254d'
LINE, LINE2 = '#24407a', '#3a5da3'
INK, TEXT, TEXT2 = '#04112a', '#e8eef8', '#a3b4d4'
ORANGE, ORANGE2, ORANGE3 = '#f0a12a', '#ffc35c', '#8a4d0c'
CYAN, CYAN2 = '#3fd6f5', '#8be8fa'
RED, YELLOW, MINT, VIOLET = '#e03a3a', '#f5d65c', '#5ee3b0', '#a27bc8'
STEEL = ['#1b2436', '#2f3c56', '#4d5f80', '#7d90b2', '#b9c8e2']
CASE = '#2b4475'

BAYER = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]


def rgb(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5))


class Toile:
    def __init__(s, w, h):
        s.im = Image.new('RGBA', (w, h), (0, 0, 0, 0))
        s.d = ImageDraw.Draw(s.im)
        s.w, s.h = w, h

    def r(s, x, y, w, h, c):
        """Rectangle plein."""
        if w > 0 and h > 0:
            s.d.rectangle((x, y, x + w - 1, y + h - 1), fill=c)

    def p(s, pts, c):
        for x, y in pts:
            if 0 <= x < s.w and 0 <= y < s.h:
                s.im.putpixel((x, y), rgb(c) + (255,))

    def l(s, x0, y0, x1, y1, c, e=1):
        s.d.line((x0, y0, x1, y1), fill=c, width=e)

    def vide(s, pts):
        for x, y in pts:
            s.im.putpixel((x, y), (0, 0, 0, 0))

    def cran(s, x, y, w, h, c):
        """Rectangle à coins crantés (1 px)."""
        s.r(x + 1, y, w - 2, h, c)
        s.r(x, y + 1, w, h - 2, c)

    def boite(s, x, y, w, h, fond, clair, sombre, bord=INK):
        """Pièce de métal : contour encre cranté, arête claire en haut à gauche, sombre en bas à droite."""
        s.cran(x, y, w, h, bord)
        s.r(x + 1, y + 1, w - 2, h - 2, sombre)
        s.r(x + 1, y + 1, w - 3, h - 3, clair)
        s.r(x + 2, y + 2, w - 4, h - 4, fond)

    def cylindre(s, x, y, w, h, tons, horizontal=False):
        """Tube ombré ; tons = du sombre au clair."""
        n = h if horizontal else w
        for i in range(n):
            t = 1 - abs((i + .5) / n - .36) / .64
            c = tons[max(0, min(len(tons) - 1, int(t * len(tons))))]
            s.r(x, y + i, w, 1, c) if horizontal else s.r(x + i, y, 1, h, c)

    def halo(s, cx, cy, rx, ry, tons, zone):
        """Halo tramé (trame ordonnée) : tons = du centre vers le bord ; dehors rien n'est touché."""
        x0, y0, w, h = zone
        n = len(tons)
        for y in range(y0, y0 + h):
            for x in range(x0, x0 + w):
                k = math.hypot((x - cx) / rx, (y - cy) / ry) * n
                k = int(k + (BAYER[y % 4][x % 4] / 16 - .5) * .9)
                if 0 <= k < n:
                    s.im.putpixel((x, y), rgb(tons[k]) + (255,))

    def etoiles(s, zone, n, graine, tons=('#3a5da3', '#a3b4d4', '#24407a')):
        x0, y0, w, h = zone
        g = graine
        for i in range(n):
            g = (g * 1103515245 + 12345) % 2147483648
            x = x0 + (g >> 8) % w
            g = (g * 1103515245 + 12345) % 2147483648
            s.p([(x, y0 + (g >> 8) % h)], tons[i % len(tons)])

    def chantier(s, x, y, w, h, a=ORANGE, b=INK, pas=4):
        """Bande de chantier, rayures à 45°."""
        for j in range(h):
            for i in range(w):
                s.p([(x + i, y + j)], a if ((i + j) // pas) % 2 == 0 else b)

    def dessin(s, x, y, lignes, pal):
        for j, l in enumerate(lignes):
            for i, c in enumerate(l):
                if c in pal:
                    s.p([(x + i, y + j)], pal[c])


def panneau(t, w, h):
    """Coque de l'écran : contour encre, liseré bleu, tôle nuit."""
    t.r(0, 0, w, h, INK)
    t.r(1, 1, w - 2, h - 2, LINE)
    t.r(1, 1, w - 3, h - 3, LINE2)
    t.r(2, 2, w - 4, h - 4, HULL2)
    t.r(3, 3, w - 6, h - 6, HULL)
    a, b = w - 1, h - 1
    t.vide([(0, 0), (1, 0), (0, 1), (a, 0), (a - 1, 0), (a, 1), (0, b), (1, b), (0, b - 1), (a, b), (a - 1, b), (a, b - 1)])
    t.p([(1, 1), (a - 1, 1), (1, b - 1), (a - 1, b - 1)], INK)
    t.p([(2, 2), (a - 2, 2), (2, b - 2), (a - 2, b - 2)], LINE2)


def bandeau(t, w, insigne, cote='droite', bas=14, fin=None):
    """Plaque orange du titre : le jeu y écrit en gris foncé (#404040)."""
    x0, x1 = 4, w - 4
    t.cran(x0, 3, x1 - x0, bas - 2, ORANGE3)
    t.cran(x0, 3, x1 - x0, max(bas - 3, 11), ORANGE)
    t.r(x0 + 1, 3, x1 - x0 - 2, 1, ORANGE2)
    h = 11
    if cote == 'droite':
        x1 = fin or x1
        t.chantier(x1 - 25, 4, 10, h - 1, INK, ORANGE, 3)
        t.r(x1 - 15, 3, 14, h, INK)
        t.dessin(x1 - 13, 4, insigne[0], insigne[1])
    else:
        t.r(x0 + 1, 3, 14, h, INK)
        t.dessin(x0 + 3, 4, insigne[0], insigne[1])
        t.chantier(x0 + 15, 4, 10, h - 1, INK, ORANGE, 3)


def case(t, x, y, n=18, fond=CASE, clair=LINE2, sombre=VOID):
    """Case à sa place d'origine : x, y = coin de la bordure."""
    t.r(x, y, n, n, clair)
    t.r(x, y, n - 1, n - 1, sombre)
    t.r(x + 1, y + 1, n - 2, n - 2, fond)
    t.p([(x + n - 1, y), (x, y + n - 1)], fond)


def soute(t, y, fin=84, filet=True):
    """Inventaire du joueur : plaque claire du libellé + 27 cases + barre d'objets. y = bordure de la 1re rangée."""
    t.cran(4, y - 12, fin - 4, 11, LINE2)
    t.cran(4, y - 12, fin - 4, 10, '#b4c3e0')
    t.r(5, y - 12, fin - 6, 1, TEXT)
    if filet:
        for i in range(3):
            t.r(fin + 3 + i * 4, y - 7, 2, 2, [ORANGE, LINE2, LINE][i])
        t.r(fin + 15, y - 6, 172 - fin - 15, 1, LINE)
    for j in range(3):
        for i in range(9):
            case(t, 7 + i * 18, y + j * 18)
    for i in range(9):
        case(t, 7 + i * 18, y + 58, clair=ORANGE)
    t.chantier(7, y + 55, 162, 2, ORANGE, INK, 3)


def baie(t, x, y, w, h, fond, bord=LINE2):
    """Grande vitre de la machine."""
    t.r(x, y, w, h, bord)
    t.r(x, y, w - 1, h - 1, VOID)
    t.r(x + 1, y + 1, w - 2, h - 2, fond)
    t.p([(x + 1, y + 1), (x + w - 2, y + 1), (x + 1, y + h - 2), (x + w - 2, y + h - 2)], VOID)


FLECHE = [
    '.............X..........',
    '.............XX.........',
    '.............XXX........',
    '.............XXXX.......',
    'XXXXXXXXXXXXXXXXXX......',
    'XXXXXXXXXXXXXXXXXXX.....',
    'XXXXXXXXXXXXXXXXXXXX....',
    'XXXXXXXXXXXXXXXXXXXXX...',
    'XXXXXXXXXXXXXXXXXXXX....',
    'XXXXXXXXXXXXXXXXXXX.....',
    'XXXXXXXXXXXXXXXXXX......',
    '.............XXXX.......',
    '.............XXX........',
    '.............XX.........',
    '.............X..........',
]


def fleche(t, x, y, fond, clair, bord=INK):
    """Flèche de 21 x 15 avec contour, lisible sur tout décor."""
    pts = {(x + i, y + j) for j, l in enumerate(FLECHE) for i, c in enumerate(l) if c == 'X'}
    for a, b in pts:
        for u, v in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (a + u, b + v) not in pts:
                t.p([(a + u, b + v)], bord)
    t.p(pts, fond)
    t.p([q for q in pts if (q[0], q[1] - 1) not in pts], clair)


def livre(t, x, y):
    """Bouton du livre de recettes, 20 x 18 : carnet de bord orange sur touche bleue."""
    t.cran(x, y, 20, 18, INK)
    t.cran(x + 1, y + 1, 18, 15, LINE2)
    t.r(x + 2, y + 2, 16, 13, HULL2)
    t.r(x + 5, y + 3, 10, 11, ORANGE3)
    t.r(x + 6, y + 3, 9, 9, ORANGE)
    t.r(x + 6, y + 12, 9, 1, TEXT)
    t.r(x + 8, y + 5, 5, 1, INK)
    t.r(x + 8, y + 7, 5, 1, INK)
    t.p([(x + 14, y + 3), (x + 14, y + 4)], ORANGE2)
