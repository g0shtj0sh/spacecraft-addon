import math
from pathlib import Path

from PIL import Image

N, ZOOM, ICI = 32, 8, Path(__file__).resolve().parent
NOIR = "101219"
ACIER = "232730 363C47 4E5662 6A737F 8C959F B1B8C0 D6DBE0 F2F5F7".split()
ORANGE = "5c331c 8a4d18 b96f1a e08f22 f2a22b ffc25a ffe3a0".split()
CYAN = "07304f 0b4a6e 12698f 1d8db0 2fb4d3 4fd0ee 83e6fa b9f4fe effdff".split()
VIOLET = "2a1250 40207a 5a2fa3 7643c8 935fe0 b184f2 d2b4fb f0e4ff".split()


def trait(x0, y0, x1, y1):
    n = max(abs(x1 - x0), abs(y1 - y0), 1)
    return [(round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n)) for i in range(n + 1)]


class Toile:
    """Grille N x N ; l'objet est sur son propre calque, le contour l'entoure à la fin."""

    def __init__(self, halo):
        self.c = {}
        self.sans_contour = set()
        self.fond = {}
        for y in range(N):
            for x in range(N):
                d = math.hypot(x - 15.5, y - 15.5)
                self.fond[x, y] = halo[0] if d < 11.6 else halo[1] if d < 16.2 else halo[2]
        for x, y, k in ((4, 6, "6fadd0"), (27, 3, "a8d8ec"), (29, 25, "4482b0"), (3, 26, "6fadd0")):
            self.fond[x, y] = k

    def p(self, x, y, k):
        if 0 <= x < N and 0 <= y < N:
            self.c[x, y] = k

    def rect(self, x0, y0, x1, y1, k):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.p(x, y, k)

    def ligne(self, x0, y0, x1, y1, k):
        for x, y in trait(x0, y0, x1, y1):
            self.p(x, y, k)

    def poly(self, pts, k):
        """Remplit le polygone (cases dont le centre est dedans) ; k = couleur ou fonction (x, y)."""
        for y in range(N):
            for x in range(N):
                dedans = False
                for (xa, ya), (xb, yb) in zip(pts, pts[1:] + pts[:1]):
                    if (ya > y) != (yb > y) and x < (xb - xa) * (y - ya) / (yb - ya) + xa:
                        dedans = not dedans
                if dedans:
                    self.p(x, y, k(x, y) if callable(k) else k)

    def carte(self, x0, y0, lignes, couleurs):
        for j, ligne in enumerate(lignes):
            for i, s in enumerate(ligne):
                if s != ".":
                    self.p(x0 + i, y0 + j, couleurs[s])

    def png(self, nom):
        plein = set(self.c) - self.sans_contour
        for x, y in list(plein):
            for v in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if v not in self.c:
                    self.p(*v, NOIR)
        im = Image.new("RGB", (N, N))
        for (x, y), k in (self.fond | self.c).items():
            im.putpixel((x, y), tuple(int(k[i:i + 2], 16) for i in (0, 2, 4)))
        im.resize((N * ZOOM, N * ZOOM), Image.NEAREST).save(ICI / f"{nom}.png", optimize=True)


