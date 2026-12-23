"""Tous les autres conteneurs du jeu, un décor chacun. Coordonnées = celles du jeu 26.2 (contrôle : controle.py)."""
import math
from base import *
import ecrans as E

METAL = ['#3b4a67', '#7d90b2', '#d9e4f7']


def I(couleur, *l, **autres):
    return (list(l), {'x': couleur, 'w': '#ffffff', **autres})


I_CASQUE = I(CYAN2, '..xxxxx..', '.xxxxxxx.', 'xx.....xx', 'xx.www.xx', 'xx.....xx', 'xx.....xx', '.xxxxxxx.', '..xxxxx..', '.xxxxxxx.')
I_CAISSE = I(ORANGE2, 'xxxxxxxxx', 'x...x...x', 'x...x...x', 'xxxxwxxxx', 'x..www..x', 'x...w...x', 'x.......x', 'xxxxxxxxx', '.........')
I_FUT = I('#ffb36b', '..xxxxx..', '.x.....x.', '.xxxxxxx.', '.x.....x.', '.x..w..x.', '.x.www.x.', '.xxxxxxx.', '.x.....x.', '..xxxxx..')
I_AIMANT = I('#ff8ae0', 'www...www', 'www...www', 'xxx...xxx', 'xxx...xxx', 'xxx...xxx', 'xxxx.xxxx', '.xxxxxxx.', '..xxxxx..', '.........')
I_ENTONNOIR = I(YELLOW, 'xxxxxxxxx', '.xxxxxxx.', '..xxxxx..', '...xxx...', '...xxx...', '....x....', '..w.x.w..', '...www...', '....w....')
I_MIRE = I('#ff7a6b', '....x....', '..xxxxx..', '.x..x..x.', '.x.....x.', 'xxx.w.xxx', '.x.....x.', '.x..x..x.', '..xxxxx..', '....x....')
I_USINE = I('#ff9a6b', '......xx.', '......xx.', '...x..xx.', '.x.xx.xx.', 'xxxxxxxxx', 'xwxwxwxxx', 'xxxxxxxxx', 'xxxxxxxxx', '.........')
I_MEULE = I(YELLOW, '..xxxxx..', '.xx.x.xx.', 'xx..x..xx', 'x...x...x', 'xxxxwxxxx', 'x...x...x', 'xx..x..xx', '.xx.x.xx.', '..xxxxx..')
I_BOUCLIER = I('#d9b8ff', 'xxxxxxxxx', 'xwwwxxxxx', 'xwwwxxxxx', 'xwwxxxxxx', '.xxxxxxx.', '.xxxxxxx.', '..xxxxx..', '...xxx...', '....x....')
I_LASER = I('#ff7a6b', '..xxxxx..', '...xxx...', '....x....', '....w....', '....w....', 'w...w...w', '.w..w..w.', '..w.w.w..', 'xxxxxxxxx')
I_BOBINE = I('#ff9ad0', 'xxxxxxxxx', '.wwwwwww.', '..xxxxx..', '.wwwwwww.', '..xxxxx..', '.wwwwwww.', '..xxxxx..', '.wwwwwww.', 'xxxxxxxxx')
I_RADAR = I('#8df5a0', '..xxxxx..', '.x..x..x.', 'x..xxx.wx', 'x.x.x.w.x', 'xxxxwxxxx', 'x.x.x.x.x', 'x..xxx..x', '.x..x..x.', '..xxxxx..')
I_FIOLE = I(MINT, '..xxxxx..', '...x.x...', '...x.x...', '...x.x...', '..x...x..', '.xwwwwwx.', '.xwwwwwx.', 'xwwwwwwwx', '.xxxxxxx.')
I_PLASMA = I(CYAN2, '....x....', '...xx....', '..xxx....', '.xxxxxxx.', '...wwx...', '..xxx....', '..xx.....', '.xx......', '.x.......')
I_CUISINE = I('#ffc98a', '..w..w...', '.w..w....', '..w..w...', '.........', 'xxxxxxxxx', '.xxxxxxx.', '.xxxxxxx.', '.xxxxxxx.', '..xxxxx..')
I_FER = I('#ffd9a0', '.xx...xx.', 'xx.....xx', 'xw.....wx', 'xx.....xx', 'xw.....wx', 'xxx...xxx', '.xwx.xwx.', '.xxxxxxx.', '..xxxxx..')
I_VAGUE = I(CYAN2, '...xx....', '..x..x...', '.x....x.x', 'x......x.', '.........', '..xx..xx.', 'xx..xx..x', '.........', '.xx..xx..')
I_ECHANGE = I(MINT, '.....x...', '.....xx..', 'xxxxxxxx.', '.....xx..', '...w.x...', '..ww.....', '.wwwwwwww', '..ww.....', '...w.....')
I_LOUPE = I(CYAN2, '..xxxx...', '.x....x..', 'x..w...x.', 'x.w....x.', 'x......x.', 'x......x.', '.x....x..', '..xxxxxx.', '.......xx')


def ecran(insigne, h=166, w=176, **k):
    t = Toile(256, 256)
    panneau(t, w, h)
    bandeau(t, w, insigne, **k)
    return t


def rivets(t, x, y, w, h, pas=14, c=INK):
    for i in range(x, x + w, pas):
        t.p([(i, y), (i, y + h - 1)], c)


def tole(t, zone, joint, clair, pas=28):
    x, y, w, h = zone
    for i in range(x + pas // 2, x + w, pas):
        t.r(i, y, 1, h, joint)
        if i + 1 < x + w:
            t.r(i + 1, y, 1, h, clair)


def tuyau(t, x, y, l, e=6, horizontal=True, tons=METAL):
    if horizontal:
        t.r(x, y - 1, l, e + 2, INK)
        t.cylindre(x, y, l, e, tons, True)
    else:
        t.r(x - 1, y, e + 2, l, INK)
        t.cylindre(x, y, e, l, tons)


def bride(t, x, y, w, h):
    t.boite(x, y, w, h, '#7d90b2', '#d9e4f7', '#3b4a67')


def voyants(t, x, y, couleurs, pas=6):
    for i, c in enumerate(couleurs):
        t.r(x + i * pas, y, 4, 4, INK)
        t.r(x + i * pas + 1, y + 1, 2, 2, c)


def ecran_radar(t, cx, cy, r, c, fond):
    t.d.ellipse((cx - r - 2, cy - r - 2, cx + r + 2, cy + r + 2), fill=INK)
    t.d.ellipse((cx - r - 1, cy - r - 1, cx + r + 1, cy + r + 1), fill='#7d90b2')
    t.d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=fond)
    for k in (r - 2, r * 2 // 3, r // 3):
        t.d.ellipse((cx - k, cy - k, cx + k, cy + k), outline=c)
    t.l(cx - r + 2, cy, cx + r - 2, cy, c)
    t.l(cx, cy - r + 2, cx, cy + r - 2, c)


def croix(t, cx, cy, c, clair):
    for x, y, w, h, k in ((cx - 3, cy - 7, 6, 14, INK), (cx - 7, cy - 3, 14, 6, INK), (cx - 2, cy - 6, 4, 12, c), (cx - 6, cy - 2, 12, 4, c), (cx - 2, cy - 6, 4, 1, clair)):
        t.r(x, y, w, h, k)


# ------------------------------------------------ Inventaire de survie = vestiaire de la combinaison
def sas_joueur(t, x, y, w, h):
    """Cabine derrière le personnage (dessiné par le jeu)."""
    t.r(x, y, w, h, LINE2)
    t.r(x, y, w - 1, h - 1, VOID)
    t.r(x + 1, y + 1, w - 2, h - 2, '#0a1630')
    cx, cy = x + w // 2, y + h // 2
    t.halo(cx, cy, w * .72, h * .62, ['#2f6fb0', '#245a96', '#1b477c', '#143660', '#0e2747'], (x + 1, y + 1, w - 2, h - 2))
    for j in range(y + 6, y + h - 6, 8):
        t.r(x + 1, j, 3, 1, CYAN)
        t.r(x + w - 4, j, 3, 1, CYAN)
    t.r(x + 1, y + h - 6, w - 2, 5, '#4d5f80')
    t.r(x + 1, y + h - 6, w - 2, 1, '#b9c8e2')
    t.chantier(x + 1, y + h - 4, w - 2, 3, ORANGE, INK, 3)


def inventaire():
    t = Toile(256, 256)
    panneau(t, 176, 166)
    # vestiaire à gauche
    t.r(3, 3, 92, 79, INK)
    t.r(4, 4, 90, 77, '#1b3262')
    t.r(4, 4, 90, 1, LINE2)
    for y in range(6, 80, 5):
        t.r(4, y, 90, 1, '#16294f')
    sas_joueur(t, 25, 7, 51, 72)
    for y in (7, 25, 43, 61):
        case(t, 7, y, clair=CYAN)
    # porte-outils (main gauche)
    t.boite(77, 7, 16, 52, '#4d5f80', '#b9c8e2', '#1f2a40')
    voyants(t, 80, 10, [MINT, YELLOW], 5)
    t.r(80, 17, 10, 22, INK)
    t.cylindre(82, 18, 6, 20, ['#0f5c80', '#1787b0', '#3fd6f5', '#d6f8ff'])
    t.r(81, 17, 8, 3, '#b9c8e2')
    t.r(81, 36, 8, 3, '#b9c8e2')
    t.chantier(79, 43, 12, 13, ORANGE, INK, 3)
    case(t, 76, 61, clair=ORANGE)
    # atelier de poche à droite ; le titre du jeu s'y écrit à x = 97
    t.cran(95, 3, 77, 13, ORANGE3)
    t.cran(95, 3, 77, 12, ORANGE)
    t.r(96, 3, 75, 1, ORANGE2)
    baie(t, 95, 16, 77, 38, '#0d3a72', '#3fa9d6')
    for x in range(96, 171, 6):
        t.r(x, 17, 1, 36, '#134a8a')
    for y in range(17, 53, 6):
        t.r(96, y, 75, 1, '#134a8a')
    for x, y in ((97, 17), (115, 17), (97, 35), (115, 35)):
        case(t, x, y, 18, '#25609c', CYAN, '#061a38')
    t.boite(150, 24, 24 - 3, 24, '#4d5f80', '#b9c8e2', '#1f2a40')
    case(t, 153, 27, 18, '#25609c', CYAN, '#061a38')
    petite_fleche(t, 135, 29, CYAN, '#d6f8ff')
    # sous l'établi : livre de recettes (104, 61) et baie de diagnostic
    t.r(95, 56, 77, 25, INK)
    t.r(96, 57, 75, 23, HULL2)
    t.r(96, 57, 75, 1, LINE2)
    t.r(127, 60, 42, 17, INK)
    t.r(128, 61, 40, 15, '#0a1a2c')
    pouls = [0, 0, 0, 0, -1, -1, 0, 0, 3, -5, 6, -2, 0, 0, 0, 1, 1, 0, 0, 0]
    for i in range(39):
        a, b = pouls[i % 20], pouls[(i + 1) % 20]
        t.r(128 + i, 69 - max(a, b), 1, abs(a - b) + 1, MINT)
    t.chantier(97, 59, 4, 19, ORANGE, INK, 3)
    soute_nue(t, 83)
    return t.im


def soute_nue(t, y, x0=7):
    for j in range(3):
        for i in range(9):
            case(t, x0 + i * 18, y + j * 18)
    for i in range(9):
        case(t, x0 + i * 18, y + 58, clair=ORANGE)
    t.chantier(x0, y + 55, 162, 2, ORANGE, INK, 3)


def petite_fleche(t, x, y, c, clair):
    l = ['.......x....', '.......xx...', 'xxxxxxxxxx..', 'xxxxxxxxxxx.', 'xxxxxxxxxxxx', 'xxxxxxxxxxx.', 'xxxxxxxxxx..', '.......xx...', '.......x....']
    pts = {(x + 1 + i, y + 1 + j) for j, s in enumerate(l) for i, k in enumerate(s) if k == 'x'}
    for a, b in pts:
        t.p([q for q in ((a + 1, b), (a - 1, b), (a, b + 1), (a, b - 1)) if q not in pts], INK)
    t.p(pts, c)
    t.p([q for q in pts if (q[0], q[1] - 1) not in pts], clair)


# ------------------------------------------------ Coffres
def montants(t, y0, y1, c1, c2):
    """Rails verticaux dans les marges de 7 px d'une grille."""
    for x in (3, 169):
        t.r(x, y0, 4, y1 - y0, INK)
        t.r(x + 1, y0, 2, y1 - y0, c1)
        t.r(x + 1, y0, 1, y1 - y0, c2)
        for y in range(y0 + 4, y1 - 2, 9):
            t.r(x, y, 4, 2, INK)


def coffre():
    """generic_54 : le jeu découpe le haut selon le nombre de rangées, le bas commence à y = 126."""
    t = ecran(I_CAISSE, 222)
    t.r(3, 16, 170, 110, INK)
    montants(t, 17, 125, '#7d90b2', '#d9e4f7')
    for j in range(6):
        for i in range(9):
            case(t, 7 + i * 18, 17 + j * 18, 18, '#33508a', '#5b80c4')
    soute(t, 139)
    return t.im


def grand_coffre():
    """Double coffre (par le titre) : soute à deux ponts."""
    t = ecran(I_CAISSE, 222)
    t.r(3, 16, 170, 110, INK)
    montants(t, 17, 125, ORANGE, ORANGE2)
    for j in range(6):
        for i in range(9):
            case(t, 7 + i * 18, 17 + j * 18, 18, '#33508a', '#5b80c4')
    soute(t, 139)
    return lateraux(t.im, 222, ['#8a4d0c', '#c87d1c', '#f0a12a', '#ffd98a'])


def tonneau():
    """Tonneau (par le titre) : fût pressurisé, cerclages orange."""
    t = ecran(I_FUT, 168)
    t.r(3, 16, 170, 56, INK)
    for j in range(3):
        for i in range(9):
            case(t, 7 + i * 18, 17 + j * 18, 18, ['#6b4a2c', '#75512f'][i % 2], '#d99a4e', '#1c0f06')
    montants(t, 17, 71, '#c87d1c', '#ffc35c')
    soute(t, 84)
    return lateraux(t.im, 168, ['#5a2f0c', '#96581c', '#d98a34', '#ffc98a'])


def lateraux(corps, h, tons):
    """Deux bouteilles sous pression de chaque côté du panneau (débord de 12 px, comme le coffre de l'Ender)."""
    M = E.MARGE
    t = Toile(176 + 2 * M, h)
    for cote in (0, 1):
        m = Toile(M + 3, h)
        haut = 14 if h < 200 else 18
        long = h - 2 * haut - 60 if h < 200 else 108
        m.cran(2, haut, M + 1, long, INK)
        m.cylindre(3, haut + 5, 8, long - 10, tons)
        m.r(4, haut + 2, 6, 3, '#b9c8e2')
        m.r(4, haut + long - 5, 6, 3, '#7d90b2')
        for y in range(haut + 14, haut + long - 12, 18):
            m.r(2, y, 10, 4, INK)
            m.r(3, y + 1, 9, 2, '#b9c8e2')
        t.im.alpha_composite(m.im if cote == 0 else m.im.transpose(Image.FLIP_LEFT_RIGHT), (0 if cote == 0 else 176 + M - 3, 0))
    t.im.alpha_composite(corps.crop((0, 0, 176, h)), (M, 0))
    return t.im


def shulker():
    t = ecran(I_AIMANT, 167)
    t.r(3, 16, 170, 56, INK)
    montants(t, 17, 71, '#b04a9a', '#ff9ae6')
    for j in range(3):
        for i in range(9):
            x, y = 7 + i * 18, 17 + j * 18
            case(t, x, y, 18, '#573a78', '#c07ad8', '#160a24')
            for a, b in ((x + 2, y + 2), (x + 15, y + 2), (x + 2, y + 15), (x + 15, y + 15)):
                t.p([(a, b)], '#ff9ae6')
    soute(t, 83 + 0)
    return t.im


# ------------------------------------------------ Entonnoir = trémie de tri
def entonnoir():
    t = ecran(I_ENTONNOIR, 133)
    t.r(4, 16, 168, 22, INK)
    t.r(5, 17, 166, 20, '#232c3d')
    for x in (5, 137):  # tapis roulant vers les cases
        t.r(x, 20, 34, 15, '#4d5f80')
        t.r(x, 20, 34, 1, '#b9c8e2')
        t.r(x, 34, 34, 1, '#1f2a40')
        for i in range(4):
            for j in range(9):
                d = j if j < 5 else 8 - j
                t.r(x + 3 + i * 8 + (d if x == 5 else 4 - d), 23 + j, 2, 1, YELLOW)
    t.chantier(39, 17, 98, 20, YELLOW, INK, 4)
    t.r(41, 18, 94, 20, INK)
    for i in range(5):
        case(t, 43 + i * 18, 19, 18, '#46536e', YELLOW, '#0f1522')
    soute(t, 50)
    return t.im


# ------------------------------------------------ Distributeur / dropper = tube de lancement
def distributeur():
    t = ecran(I_MIRE)
    baie(t, 4, 16, 168, 54, '#2a1420', '#b04a3a')
    t.halo(88, 43, 88, 44, ['#a83a2a', '#7a2a24', '#541f22', '#3a1820'], (5, 17, 166, 52))
    for s in (0, 1):  # deux missiles prêts, de profil, pointés vers la grille
        for k, y in enumerate((20, 37, 54)):
            x = 9 if s == 0 else 122
            m = Toile(46, 12)
            m.r(4, 2, 28, 8, INK)
            m.cylindre(5, 3, 26, 6, ['#7d90b2', '#b9c8e2', '#ffffff'], True)
            m.d.polygon([(32, 2), (41, 5), (41, 6), (32, 9)], fill=INK)
            m.d.polygon([(32, 3), (39, 5), (39, 6), (32, 8)], fill='#ff5a3c')
            m.r(9, 3, 3, 6, '#ff5a3c')
            m.d.polygon([(1, 0), (6, 0), (9, 3), (9, 8), (6, 11), (1, 11)], fill=INK)
            m.d.polygon([(2, 1), (5, 1), (8, 4), (8, 7), (5, 10), (2, 10)], fill='#ff5a3c')
            m.r(1, 4, 3, 4, ORANGE2)
            im = m.im if s == 0 else m.im.transpose(Image.FLIP_LEFT_RIGHT)
            t.im.alpha_composite(im, (x, y))
    t.boite(55, 16, 66, 54, '#4d5f80', '#b9c8e2', '#1f2a40')
    t.chantier(57, 18, 62, 50, '#ff5a3c', INK, 4)
    for j in range(3):
        for i in range(3):
            case(t, 61 + i * 18, 16 + j * 18, 18, '#4b2f3c', '#ff8a6b', '#14070c')
    soute(t, 83)
    return t.im


# ------------------------------------------------ Fabricateur = ligne automatique
def fabricateur():
    t = ecran(I_USINE)
    baie(t, 4, 16, 168, 54, '#23304a', '#e08a5a')
    tole(t, (5, 17, 166, 52), '#1a2438', '#31425f')
    # engrenages à gauche
    for cx, cy, r in ((14, 30, 7), (14, 52, 9)):
        engrenage(t, cx, cy, r, '#c87d1c' if r != 9 else '#7d90b2')
    tuyau(t, 80, 38, 50, 11, tons=['#2f3c56', '#4d5f80', '#7d90b2'])
    for x in range(84, 128, 8):
        t.r(x, 38, 1, 11, INK)
    t.boite(93, 31, 24, 24, HULL2, '#e08a5a', '#1f2a40')
    t.boite(125, 26, 34, 34, '#4d5f80', '#b9c8e2', '#1f2a40')
    t.chantier(127, 28, 30, 30, ORANGE, INK, 4)
    t.r(82, 19, 86 - 10, 5, INK)
    t.r(82, 20, 75, 3, '#7d90b2')
    t.r(82, 20, 75, 1, '#d9e4f7')
    t.r(138, 23, 8, 5, INK)
    t.r(139, 23, 6, 4, '#b9c8e2')
    voyants(t, 90, 61, [MINT, MINT, YELLOW, '#ff5a3c', LINE2], 6)
    case(t, 129, 30, 26, '#46536e', '#ffb36b', '#0f1522')
    for j in range(3):
        for i in range(3):
            case(t, 25 + i * 18, 16 + j * 18, 18, '#46536e', '#ffb36b', '#0f1522')
    soute(t, 83)
    return t.im


def engrenage(t, cx, cy, r, c):
    for e, k in ((1, INK), (0, c)):
        for a in range(0, 360, 45):
            x, y = cx + round((r - 1) * math.cos(math.radians(a))), cy + round((r - 1) * math.sin(math.radians(a)))
            t.r(x - 1 - e, y - 1 - e, 3 + 2 * e, 3 + 2 * e, k)
        t.d.ellipse((cx - r + 2 - e, cy - r + 2 - e, cx + r - 2 + e, cy + r - 2 + e), fill=k)
    t.d.ellipse((cx - 2, cy - 2, cx + 2, cy + 2), fill=INK)


def redstone(actif):
    """Flèche-courant du fabricateur, 16 x 16."""
    t = Toile(16, 16)
    a, b = ('#ff5a3c', '#ffd0a0') if actif else ('#5b6e92', '#8ea2c9')
    pts = {(i, 7 + j) for i in range(1, 9) for j in range(3)} | {(8 + i, 8 + j) for i in range(7) for j in range(-(6 - i) + 1, 7 - i) if -5 < j < 5}
    for x, y in pts:
        t.p([(u, v) for u, v in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)) if (u, v) not in pts], INK)
    t.p(pts, a)
    t.p([p for p in pts if (p[0], p[1] - 1) not in pts], b)
    if actif:
        t.r(3, 8, 6, 1, '#ffffff')
    return t.im


def case_coupee():
    t = Toile(18, 18)
    case(t, 0, 0, 18, '#1a2130', '#5b6e92', INK)
    t.chantier(2, 2, 14, 14, '#7a2a24', '#1a2130', 3)
    t.r(4, 4, 10, 10, '#1a2130')
    for i in range(8):
        t.p([(5 + i, 5 + i), (6 + i if i < 7 else 12, 5 + i), (12 - i, 5 + i), (11 - i if i < 7 else 5, 5 + i)], '#ff5a3c')
    return t.im


# ------------------------------------------------ Meule = banc de polissage
def meule():
    t = ecran(I_MEULE)
    baie(t, 4, 16, 168, 54, '#2b2f3a', '#a89a5a')
    tole(t, (5, 17, 166, 52), '#20232c', '#3a4050')
    t.halo(57, 44, 60, 36, ['#8a6a2c', '#5f5232', '#444338', '#353941'], (5, 17, 166, 52))
    # deux disques abrasifs de part et d'autre
    for cx in (27, 87):
        t.d.ellipse((cx - 19, 24, cx + 19, 62), fill=INK)
        t.d.ellipse((cx - 18, 25, cx + 18, 61), fill='#b9c8e2')
        t.d.ellipse((cx - 17, 26, cx + 18, 61), fill='#7d90b2')
        t.d.ellipse((cx - 13, 30, cx + 13, 56), fill='#5b6e92')
        for a in range(0, 360, 30):
            x, y = cx + round(16 * math.cos(math.radians(a))), 43 + round(16 * math.sin(math.radians(a)))
            t.r(x, y, 2, 2, INK)
        t.d.ellipse((cx - 5, 38, cx + 5, 48), fill=INK)
        t.d.ellipse((cx - 3, 40, cx + 3, 46), fill=YELLOW)
    t.boite(41, 16, 32, 54, '#4d5f80', '#b9c8e2', '#1f2a40')
    t.chantier(43, 57, 28, 10, YELLOW, INK, 4)
    t.r(43, 36, 28, 3, INK)
    t.r(46, 57, 22, 1, INK)
    t.p([(38, 20), (36, 23), (34, 19), (78, 21), (80, 18), (82, 24), (39, 25), (76, 26), (107, 24), (110, 28), (104, 20)], '#ffe05c')
    t.p([(37, 21), (79, 20), (106, 23)], '#ffffff')
    t.r(94, 30, 28, 19, INK)
    t.r(94, 31, 28, 17, '#4d5f80')
    t.r(94, 31, 28, 1, '#b9c8e2')
    fleche(t, 95, 32, YELLOW, '#fff2b0')
    t.boite(121, 26, 32, 32, '#7d90b2', '#d9e4f7', '#3b4a67')
    for x, y in ((123, 28), (145, 28), (123, 50), (145, 50)):
        t.chantier(x, y, 6, 6, YELLOW, INK, 2)
    t.r(157, 20, 11, 46, INK)
    t.cylindre(158, 21, 9, 44, ['#3b4a67', '#7d90b2', '#d9e4f7'])
    for y in (28, 40, 52):
        t.r(157, y, 11, 4, INK)
        t.r(158, y + 1, 9, 2, YELLOW)
    for x, y in ((48, 18), (48, 39), (128, 33)):
        case(t, x, y, 18, '#46536e', '#ffe08a', '#0f1522')
    soute(t, 83)
    return t.im


# ------------------------------------------------ Table de forge = blindage (titre à x = 44, y = 15)
def forge():
    t = Toile(256, 256)
    panneau(t, 176, 166)
    baie(t, 4, 4, 168, 66, '#1f1a35', '#7a56b8')
    t.halo(140, 48, 60, 44, ['#5a3f96', '#46317a', '#352760', '#2a214c'], (5, 5, 166, 64))
    t.r(5, 5, 166, 6, '#4d5f80')
    t.r(5, 5, 166, 1, '#b9c8e2')
    for x in range(10, 170, 10):
        t.r(x, 7, 2, 2, INK)
    # plaque du titre
    t.cran(40, 11, 132, 14, INK)
    t.cran(40, 12, 131, 12, ORANGE3)
    t.cran(40, 12, 131, 11, ORANGE)
    t.r(41, 12, 129, 1, ORANGE2)
    # marteau pneumatique
    t.boite(8, 9, 28, 14, '#7d90b2', '#e8eef8', '#3b4a67')
    t.chantier(10, 12, 24, 7, ORANGE, INK, 4)
    t.r(14, 23, 16, 5, INK)
    t.cylindre(15, 23, 14, 5, ['#8a4d0c', '#c87d1c', '#f0a12a', '#ffc35c'])
    t.boite(11, 28, 22, 9, '#5b4a86', '#c79bf2', '#241751')
    t.r(12, 37, 20, 3, INK)
    t.r(13, 37, 18, 2, '#ffd9a0')
    t.p([(8, 41), (10, 39), (36, 39), (38, 42), (34, 41), (7, 38)], ORANGE2)
    # établi
    t.r(5, 44, 113, 24, INK)
    t.r(5, 45, 113, 22, '#4d5f80')
    t.r(5, 45, 113, 1, '#b9c8e2')
    t.r(5, 66, 113, 1, '#2f3c56')
    for x in (7, 25, 43, 97):
        case(t, x, 47, 18, '#4b3a86', '#c79bf2', '#0d0724')
    fleche(t, 68, 49, '#c79bf2', '#ffffff')
    # socle de présentation du mannequin
    for y in range(28, 66, 6):
        t.r(121, y, 2, 3, '#c79bf2')
        t.r(167, y, 2, 3, '#c79bf2')
    t.d.ellipse((124, 59, 165, 68), fill=INK)
    t.d.ellipse((125, 59, 164, 67), fill='#7a56b8')
    t.d.ellipse((128, 60, 161, 65), fill='#c79bf2')
    t.d.ellipse((131, 61, 158, 64), fill='#5a3f96')
    soute(t, 83)
    return t.im


# ------------------------------------------------ Tailleur de pierre = découpe laser (titre y = 5)
def tailleur():
    t = ecran(I_LASER, bas=12)
    baie(t, 4, 14, 168, 57, '#2a1a24', '#b0564a')
    t.halo(28, 44, 40, 36, ['#8a2f2a', '#642628', '#472127', '#361d25'], (5, 15, 45, 55))
    t.r(5, 16, 44, 5, INK)
    t.r(5, 17, 44, 3, '#7d90b2')
    t.r(5, 17, 44, 1, '#d9e4f7')
    t.boite(20, 15, 16, 9, '#7d90b2', '#e8eef8', '#3b4a67')
    t.r(25, 24, 6, 3, INK)
    t.r(26, 24, 4, 2, '#b9c8e2')
    t.r(27, 26, 2, 7, '#ff5a3c')
    t.r(28, 26, 1, 7, '#ffd0c0')
    t.boite(9, 50, 38, 9, '#7d90b2', '#d9e4f7', '#3b4a67')
    t.chantier(11, 52, 34, 4, ORANGE, INK, 3)
    t.r(12, 59, 5, 10, INK)
    t.r(39, 59, 5, 10, INK)
    t.p([(14, 31), (12, 35), (42, 30), (44, 36), (16, 28), (40, 27)], YELLOW)
    case(t, 19, 32, 18, '#4b2f3c', '#ff8a6b', '#14070c')
    vitrine(t, 51, 14, 67, 56, '#1a0f18', '#ff8a6b')
    puits(t, 118, 14, 14, 56)
    t.boite(134, 24, 34, 34, '#4d5f80', '#b9c8e2', '#1f2a40')
    for x, y in ((135, 25), (159, 25), (135, 49), (159, 49)):
        t.chantier(x, y, 8, 8, '#ff5a3c', INK, 2)
    case(t, 138, 28, 26, '#4b2f3c', '#ff8a6b', '#14070c')
    voyants(t, 141, 62, ['#ff5a3c', YELLOW, MINT], 7)
    soute(t, 83)
    return t.im


def vitrine(t, x, y, w, h, fond, bord):
    t.r(x, y, w, h, bord)
    t.r(x, y, w - 1, h - 1, INK)
    t.r(x + 1, y + 1, w - 2, h - 2, fond)


def puits(t, x, y, w, h):
    t.r(x, y, w, h, LINE2)
    t.r(x, y, w - 1, h - 1, INK)
    t.r(x + 1, y + 1, w - 2, h - 2, '#0a1630')
    for j in range(y + 4, y + h - 3, 6):
        t.r(x + 4, j, w - 8, 1, LINE)


def recette(etat, w=16, h=18, pal=('#4b2f3c', '#b0564a', '#7a3a34')):
    """Bouton d'un choix (tailleur : 16 x 18, métier : 14 x 14)."""
    t = Toile(w, h)
    f, c, s = {'': pal, 'survol': ('#2f5a9c', CYAN2, '#1b3f73'), 'choisi': ('#7a4d14', ORANGE2, ORANGE3)}[etat]
    t.cran(0, 0, w, h, INK)
    t.r(1, 1, w - 2, h - 2, s)
    t.r(1, 1, w - 3, h - 3, c)
    t.r(2, 2, w - 4, h - 4, f)
    return t.im


# ------------------------------------------------ Métier à tisser = imprimante de drapeaux (titre y = 4)
def metier():
    t = ecran(I_BOBINE, bas=11, fin=136)
    t.r(4, 12, 168, 70 - 12 + 11, INK)
    baie(t, 4, 12, 168, 60, '#2e1a38', '#b0568a')
    t.halo(30, 42, 44, 40, ['#7a3470', '#5a2a5a', '#452449', '#381f3f'], (5, 13, 52, 58))
    # bobines et fils
    t.r(5, 14, 51, 8, INK)
    t.cylindre(5, 15, 51, 6, METAL, True)
    for i, c in enumerate(('#ff5a3c', ORANGE, YELLOW, MINT, CYAN, '#c77dff')):
        t.r(8 + i * 8, 13, 6, 10, INK)
        t.cylindre(9 + i * 8, 14, 4, 8, [c, '#ffffff', c])
        t.r(10 + i * 8, 23, 1, 40, c)
    t.boite(5, 63, 51, 8, '#7d90b2', '#d9e4f7', '#3b4a67')
    t.chantier(7, 65, 47, 3, ORANGE, INK, 3)
    for x, y in ((12, 25), (32, 25), (22, 44)):
        case(t, x, y, 18, '#5a3a62', '#ff9ad0', '#180a1c')
    vitrine(t, 59, 12, 59, 58, '#1c1024', '#ff9ad0')
    puits(t, 118, 12, 14, 58)
    # aperçu du drapeau (dessiné par le jeu : 141, 8 -> 161, 48)
    t.boite(138, 14, 26, 35, '#4d5f80', '#b9c8e2', '#1f2a40')
    vitrine(t, 140, 7, 22, 41, '#1c1024', '#ff9ad0')
    t.r(139, 6, 24, 1, INK)
    t.halo(151, 28, 12, 22, ['#5a3a7a', '#43305e', '#2e2244'], (141, 8, 20, 39))
    t.r(133, 49, 36, 32, INK)
    t.boite(134, 49, 34, 32, '#4d5f80', '#b9c8e2', '#1f2a40')
    case(t, 138, 52, 26, '#5a3a62', '#ff9ad0', '#180a1c')
    soute(t, 83, filet=False)
    return t.im


# ------------------------------------------------ Cartographie = station radar (titre y = 4)
def cartographie():
    t = ecran(I_RADAR, bas=11)
    baie(t, 4, 12, 168, 69, '#0c2a2c', '#3fae7a')
    for x in range(8, 171, 8):
        t.r(x, 13, 1, 67, '#103638')
    for y in range(16, 80, 8):
        t.r(5, y, 166, 1, '#103638')
    t.halo(100, 46, 62, 48, ['#1f7a5c', '#17604c', '#12493f', '#0f3a36'], (5, 13, 166, 67))
    ecran_radar(t, 100, 46, 32, '#2fae7a', '#0a3a30')
    t.d.pieslice((69, 15, 131, 77), -70, -38, fill='#1f7a5c')
    t.p([(112, 30), (113, 30), (112, 31), (84, 54), (85, 54), (92, 28)], '#b8ffd0')
    # colonne des deux cases
    t.boite(9, 12, 28, 60, '#4d5f80', '#b9c8e2', '#1f2a40')
    croix(t, 23, 42, '#5ee37a', '#d0ffd8')
    fleche(t, 36, 34, '#5ee37a', '#d0ffd8')
    t.boite(136, 30, 34, 34, '#4d5f80', '#b9c8e2', '#1f2a40')
    # antenne au-dessus de la sortie
    t.r(152, 22, 3, 8, INK)
    t.d.polygon([(143, 14), (165, 14), (158, 23), (150, 23)], fill=INK)
    t.d.polygon([(145, 15), (163, 15), (157, 21), (151, 21)], fill='#b9c8e2')
    t.r(145, 15, 18, 1, '#ffffff')
    voyants(t, 139, 68, [MINT, MINT, YELLOW, '#ff5a3c'], 7)
    for x, y in ((14, 14), (14, 51)):
        case(t, x, y, 18, '#2a5a50', '#8df5a0', '#041512')
    case(t, 140, 34, 26, '#2a5a50', '#8df5a0', '#041512')
    soute(t, 83, fin=68, filet=False)
    return t.im


def carte(w, h):
    """Fond de carte : plan lumineux (le jeu y dessine la carte)."""
    t = Toile(w, h)
    t.cran(0, 0, w, h, INK)
    t.cran(1, 1, w - 2, h - 2, '#8df5a0')
    t.r(2, 2, w - 4, h - 4, '#cfe6da')
    t.r(3, 3, w - 6, h - 6, '#b9d6c8')
    for i in range(6, w - 4, 8):
        t.r(i, 3, 1, h - 6, '#a6c8b8')
    for j in range(6, h - 4, 8):
        t.r(3, j, w - 6, 1, '#a6c8b8')
    return t.im


def verrou():
    t = Toile(10, 14)
    t.dessin(0, 0, ['..kkkkkk..', '.kssssssk.', 'kssk..kssk', 'ksk....ksk', 'ksk....ksk', 'kkkkkkkkkk', 'koooooooKk', 'kooookooKk', 'koookkkoKk', 'kooookooKk', 'kooookooKk', 'koooooooKk', 'kKKKKKKKKk', 'kkkkkkkkkk'],
             {'k': INK, 's': '#d9e4f7', 'o': ORANGE, 'K': ORANGE3})
    return t.im


# ------------------------------------------------ Alambic = laboratoire
def alambic():
    t = ecran(I_FIOLE)
    baie(t, 4, 16, 168, 60, '#0c2a34', '#3f9e96')
    t.halo(87, 40, 74, 44, ['#1f6e74', '#175860', '#12464f', '#0f3742'], (5, 17, 166, 58))
    tole(t, (5, 17, 166, 58), '#0a222b', '#154450', 22)
    # réservoir de plasma bleu : combustible
    t.boite(10, 16, 31, 26, '#4d5f80', '#b9c8e2', '#1f2a40')
    # serpentin du combustible vers le brûleur
    tuyau(t, 41, 25, 12, 4, tons=['#c87d1c', '#ffc35c', '#c87d1c'])
    for i, y in enumerate((29, 33, 37)):
        t.r(41, y, 14, 4, INK)
        t.r(42, y + 1, 12, 2, [ORANGE, ORANGE2][i % 2])
    tuyau(t, 41, 41, 14, 4, tons=['#c87d1c', '#ffc35c', '#c87d1c'])
    # brûleur : jauge 18 x 4 en (60, 44)
    t.boite(57, 41, 24, 10, '#4d5f80', '#b9c8e2', '#1f2a40')
    t.r(59, 43, 20, 6, INK)
    t.r(60, 44, 18, 4, '#0a1a2c')
    # colonne de bulles 12 x 29 en (63, 14)
    t.r(61, 16, 16, 27, INK)
    t.r(62, 17, 14, 26, '#0f3f4c')
    t.r(62, 17, 1, 26, '#3f9e96')
    bulles(t, 63, 14, '#1c5a68', '#1c5a68', 17)
    # tubes vers les trois fioles
    for x, y, w, h in ((82, 34, 10, 26), (62, 54, 20, 8), (92, 54, 12, 8)):
        t.r(x, y, w, h, INK)
    t.cylindre(83, 34, 8, 24, ['#0f5c80', '#1787b0', '#3fd6f5', '#d6f8ff'])
    t.cylindre(70, 55, 14, 6, ['#0f5c80', '#1787b0', '#3fd6f5', '#d6f8ff'], True)
    t.cylindre(90, 55, 14, 6, ['#0f5c80', '#1787b0', '#3fd6f5', '#d6f8ff'], True)
    # flèche de progression 9 x 28 en (97, 16)
    t.r(95, 15, 13, 32, INK)
    t.r(96, 17, 11, 29, '#0a1a2c')
    distillation(t, 97, 16, '#28566a', '#28566a')
    # étagère d'échantillons à droite
    t.boite(124, 20, 45, 50, '#1b3262', LINE2, '#13254d')
    for j, y in enumerate((40, 63)):
        t.r(127, y, 39, 3, INK)
        t.r(127, y, 39, 1, '#b9c8e2')
        for i in range(4):
            x = 128 + i * 10
            c = [['#ff5a3c', MINT, '#c77dff', YELLOW], [CYAN, '#ff9ad0', ORANGE, '#8df5a0']][j][i]
            t.r(x + 2, y - 15, 4, 5, INK)
            t.r(x + 3, y - 14, 2, 4, '#d9e4f7')
            t.cran(x, y - 11, 8, 11, INK)
            t.cran(x + 1, y - 10, 6, 9, '#8ea2c9')
            t.r(x + 1, y - 6, 6, 4, c)
            t.p([(x + 2, y - 8), (x + 2, y - 7)], '#ffffff')
    case(t, 16, 16, 18, '#6b4a2c', ORANGE2, '#1c0f06')
    for x, y in ((78, 16), (55, 50), (101, 50), (78, 57)):
        case(t, x, y, 18, '#25616e', '#6be0d0', '#04161c')
    soute(t, 83, fin=76, filet=False)
    return t.im


def bulles(t, x, y, c, clair, mini=0):
    for bx, by, r in ((2, 24, 2), (7, 21, 2), (3, 17, 2), (8, 14, 1), (4, 10, 1), (8, 7, 1), (5, 3, 1)):
        if y + by - r < mini:
            continue
        t.d.ellipse((x + bx - r, y + by - r, x + bx + r, y + by + r), fill=c)
        t.p([(x + bx - 1, y + by - 1)], clair)


def distillation(t, x, y, c, clair):
    t.r(x + 3, y + 1, 3, 21, c)
    t.r(x + 3, y + 1, 1, 21, clair)
    for j in range(5):
        t.r(x + j, y + 22 + j, 9 - 2 * j, 1, c)


# ------------------------------------------------ Haut fourneau et fumoir : mêmes cases que le four
def cuisson(kind):
    if kind == 'haut':
        t = ecran(I_PLASMA)
        f, c, s = '#2a4a6e', CYAN2, '#04101e'
        baie(t, 4, 16, 168, 54, '#0c1c38', '#3f8ec4')
        t.halo(64, 43, 86, 52, ['#2f8ec4', '#23699e', '#1a4c7c', '#143760', '#102848'], (5, 17, 166, 52))
        # bobines magnétiques de part et d'autre d'une colonne de plasma
        for x in (26, 82):
            t.boite(x, 18, 20, 50, '#4d5f80', '#b9c8e2', '#1f2a40')
            for y in range(21, 66, 6):
                t.r(x + 2, y, 16, 4, INK)
                t.cylindre(x + 2, y, 16, 3, ['#8a4d0c', '#f0a12a', '#ffc35c'], True)
        for x in (46, 74):
            t.r(x, 20, 8, 46, INK)
            t.r(x + 1, 21, 6, 44, '#1787b0')
            t.r(x + 2, 21, 4, 44, '#8be8fa')
            t.r(x + 3, 21, 2, 44, '#ffffff')
        t.r(54, 34, 20, 18, INK)
        t.r(55, 35, 18, 16, '#0a2036')
        E.plasma(t, 56, 36, ['#173a5c', '#1d4a72', '#245a88'])
        t.boite(8, 20, 16, 11, '#4d5f80', '#b9c8e2', '#1f2a40')
        voyants(t, 11, 23, [CYAN, MINT], 6)
        t.chantier(8, 56, 16, 10, ORANGE, INK, 4)
        a, b, cond = '#33597e', '#4a78a4', '#0a2036'
        # lingotière et coulée à droite
        t.boite(107, 26, 34, 34, '#4d5f80', '#b9c8e2', '#1f2a40')
        for x, y in ((108, 27), (132, 27), (108, 51), (132, 51)):
            t.chantier(x, y, 8, 8, CYAN, INK, 2)
        t.r(144, 18, 26, 50, INK)
        for i in range(4):
            y = 21 + i * 12
            t.boite(146, y, 22, 9, '#7d90b2', '#e8eef8', '#3b4a67')
            t.r(149, y + 3, 16, 3, ['#ffffff', '#ffe05c', '#ff8a2b', '#c4441a'][i])
    else:
        t = ecran(I_CUISINE)
        f, c, s = '#5a4632', '#ffc98a', '#1a0f06'
        baie(t, 4, 16, 168, 54, '#2b2a2c', '#a8845a')
        t.halo(64, 60, 80, 56, ['#8a5a2c', '#664528', '#4b3828', '#3a3029'], (5, 17, 166, 52))
        # hotte et fumée
        t.d.polygon([(34, 30), (94, 30), (82, 17), (46, 17)], fill=INK)
        t.d.polygon([(36, 29), (92, 29), (81, 18), (47, 18)], fill='#7d90b2')
        t.r(36, 28, 57, 2, '#b9c8e2')
        t.boite(40, 32, 48, 37, '#4d5f80', '#b9c8e2', '#1f2a40')
        t.r(54, 34, 20, 18, INK)
        t.r(55, 35, 18, 16, '#20140c')
        E.plasma(t, 56, 36, ['#4a2c18', '#5c3820', '#6c4628'])
        for x in (42, 75):
            for y in range(36, 66, 4):
                t.r(x, y, 11, 2, INK)
        for x, y, r in ((27, 22, 3), (22, 27, 2), (100, 21, 3), (105, 26, 2), (110, 21, 2)):
            t.d.ellipse((x - r, y - r, x + r, y + r), fill='#6b6660')
            t.p([(x - 1, y - r + 1)], '#a8a29a')
        t.boite(8, 54, 28, 14, '#96581c', '#ffc98a', '#5a2f0c')
        t.r(11, 60, 22, 1, INK)
        a, b, cond = '#6b5238', '#8a6c4c', '#20140c'
        t.boite(107, 26, 34, 34, '#7a5230', '#ffc98a', '#3f2512')
        # garde-manger : jambons suspendus
        t.r(144, 18, 26, 50, INK)
        t.r(145, 19, 24, 48, '#3a2a1c')
        t.r(145, 21, 24, 2, '#b9c8e2')
        for i, x in enumerate((147, 154, 161)):
            for y in (23, 45):
                t.r(x + 2, y, 1, 4, '#d9e4f7')
                t.dessin(x, y + 4, ['..kk..', '.kaak.', 'kaabbk', 'kaabbk', 'kabbbk', 'kabbck', '.kbck.', '.kwwk.', '..kk..'],
                         {'k': INK, 'a': '#f0943c', 'b': '#c9661f', 'c': '#82370f', 'w': '#ffffff'})
            if i < 3:
                t.r(145, 43, 24, 2, '#b9c8e2')
    # conduit
    t.r(76, 32, 34, 20, INK)
    t.r(76, 33, 32, 18, '#7d90b2')
    t.r(76, 33, 32, 1, '#d9e4f7')
    t.r(76, 35, 32, 14, cond)
    fleche(t, 80, 34, a, b)
    case(t, 55, 16, 18, f, c, s)
    case(t, 55, 52, 18, f, c, s)
    case(t, 111, 30, 26, f, c, s)
    soute(t, 83)
    return t.im


def cuisson_vivante(kind):
    fl, feu = Toile(24, 16), Toile(14, 14)
    if kind == 'haut':
        fleche(fl, 1, 0, CYAN, '#d6f8ff')
        E.plasma(feu, 0, 0, ['#ffffff', '#5fe0ff', '#1787e0', '#c8f6ff'])
    else:
        fleche(fl, 1, 0, '#ffb35c', '#ffe9c4')
        E.plasma(feu, 0, 0, ['#fff2b0', '#ff9a3c', '#d9541f', '#ffd27a'])
    return fl.im, feu.im


# ------------------------------------------------ Balise = relais d'antenne (230 x 219)
def balise():
    t = Toile(256, 256)
    panneau(t, 230, 219)
    t.r(5, 5, 220, 97, INK)
    t.r(6, 6, 218, 95, LINE2)
    t.r(7, 7, 216, 93, '#0a1a2c')
    t.halo(115, 104, 130, 96, ['#1f7a8a', '#195f74', '#144a60', '#0f364c', '#0c263a'], (7, 7, 216, 93))
    t.etoiles((7, 24, 216, 74), 46, 11, ('#3a5da3', '#8be8fa', '#24407a'))
    # onde émise depuis le bas, visible au centre
    t.r(112, 7, 6, 93, INK)
    t.cylindre(113, 7, 4, 93, METAL)
    # bandeaux des deux libellés (texte clair du jeu, y = 10)
    for x, w in ((9, 101), (120, 101)):
        t.cran(x, 7, w, 13, INK)
        t.cran(x + 1, 8, w - 2, 11, '#1b3262')
        t.r(x + 2, 18, w - 4, 1, ORANGE)
    # antennes : 1, 2 et 3 étages ; et le niveau complet à droite
    for x, y, n in ((26, 41, 1), (26, 66, 2), (26, 91, 3), (166, 41, 4)):
        for k in range(4):
            l = 7 + k * 4
            on = 3 - k < 0 or k < n
            f = (CYAN, '#d6f8ff') if on else ('#24407a', '#2f5290')
            yy = y - 13 + k * 4 - 1
            t.r(x - l // 2 - 1, yy, l + 2, 5, INK)
            t.r(x - l // 2, yy + 1, l, 3, f[0])
            t.r(x - l // 2, yy + 1, l, 1, f[1])
        t.r(x, y - 19, 1, 5, ORANGE2)
    # comptoir des minerais : le jeu pose les objets en y = 109
    t.r(5, 104, 220, 28, INK)
    t.r(6, 105, 218, 26, HULL2)
    t.r(6, 105, 218, 1, LINE2)
    for i in range(5):
        x = 18 + round(i * 21.6)
        t.cran(x, 107, 20, 20, INK)
        t.cran(x + 1, 108, 18, 18, '#1b3262')
        t.r(x + 2, 125, 16, 1, ORANGE)
    t.r(131, 106, 26, 24, INK)
    t.chantier(132, 107, 24, 22, ORANGE, INK, 4)
    case(t, 135, 109, 18, CASE, ORANGE2, VOID)
    soute_nue(t, 136, 35)
    for x in (5, 201):  # caissons d'alimentation de part et d'autre de l'inventaire
        t.boite(x, 136, 25, 78, '#1b3262', LINE2, '#13254d')
        for i in range(3):
            t.r(x + 5, 141 + i * 24, 15, 20, INK)
            t.cylindre(x + 7, 143 + i * 24, 11, 16, ['#0f5c80', '#1787b0', '#3fd6f5', '#d6f8ff'])
            t.r(x + 6, 142 + i * 24, 13, 3, '#b9c8e2')
            t.r(x + 6, 157 + i * 24, 13, 3, '#7d90b2')
    return t.im


def bouton22(etat):
    f, c, s = {'': ('#1b3f73', LINE2, '#13254d'), 'off': ('#141d30', '#24324e', '#0d1424'), 'survol': ('#2f6fb0', CYAN2, '#1b477c'), 'choisi': ('#8a4d0c', ORANGE2, '#5a2f0c')}[etat]
    t = Toile(22, 22)
    t.boite(0, 0, 22, 22, f, c, s)
    return t.im


# ------------------------------------------------ Montures
def monture(marine=False):
    t = ecran(I_VAGUE if marine else I_FER)
    c1, fond, c, tons = (('#3f9ed0', '#0a2440', CYAN2, ['#2a86c4', '#1f6cab', '#175896', '#124478']) if marine
                         else ('#c89a5a', '#2c2418', '#ffd9a0', ['#8a6a3c', '#6b5230', '#524026', '#3e3220']))
    baie(t, 4, 16, 168, 56, fond, c1)
    t.halo(90, 44, 96, 48, tons, (5, 17, 166, 54))
    if marine:  # hublots et algues
        for x, y, r in ((104, 32, 9), (132, 32, 9), (158, 32, 7)):
            t.d.ellipse((x - r - 2, y - r - 2, x + r + 2, y + r + 2), fill=INK)
            t.d.ellipse((x - r - 1, y - r - 1, x + r + 1, y + r + 1), fill='#b9c8e2')
            t.d.ellipse((x - r + 1, y - r + 1, x + r - 1, y + r - 1), fill='#0f5c80')
            t.d.ellipse((x - r + 2, y - r + 2, x + r - 4, y + r - 4), fill='#3fd6f5')
            t.p([(x - r + 4, y - r + 4), (x - r + 5, y - r + 4)], '#ffffff')
        for i in range(12):
            h = 6 + (i * 7) % 11
            for j in range(h):
                t.p([(84 + i * 7 + (j // 3) % 2, 69 - j)], ['#1f9a6a', '#2fc88a'][i % 2])
        t.p([(118, 24), (120, 20), (146, 26), (147, 21), (96, 50), (98, 46), (140, 48)], CYAN2)
    else:  # box d'écurie de hangar
        for x in range(84, 170, 12):
            t.r(x, 19, 4, 50, INK)
            t.cylindre(x + 1, 19, 2, 50, METAL)
        for y in (27, 47):
            t.r(80, y, 91, 6, INK)
            t.cylindre(80, y + 1, 91, 4, ['#8a4d0c', '#f0a12a', '#ffc35c'], True)
        t.d.polygon([(80, 70), (171, 70), (171, 62), (150, 58), (128, 62), (104, 59), (80, 64)], fill='#c89a3c')
        for i in range(30):
            t.p([(82 + (i * 37) % 88, 63 + (i * 5) % 7)], ['#ffe08a', '#8a6a2c'][i % 2])
    # cabine de la bête (modèle dessiné par le jeu)
    t.r(25, 17, 54, 54, c)
    t.r(25, 17, 53, 53, INK)
    t.r(26, 18, 52, 52, fond)
    t.halo(52, 44, 40, 34, tons[:3], (26, 18, 52, 52))
    t.r(26, 64, 52, 6, '#4d5f80')
    t.r(26, 64, 52, 1, '#b9c8e2')
    t.chantier(26, 67, 52, 3, ORANGE, INK, 3)
    for y in (17, 35, 53):  # emplacements selle / armure : la case vient du jeu
        t.r(7, y, 18, 18, INK)
        t.r(8, y + 1, 16, 16, HULL2)
        t.p([(9, y + 2), (22, y + 2), (9, y + 15), (22, y + 15)], LINE2)
    soute(t, 83)
    return t.im


def coffre_monture():
    t = Toile(90, 54)
    for j in range(3):
        for i in range(5):
            case(t, i * 18, j * 18, 18, '#6b4a2c', '#d99a4e', '#1c0f06')
    return t.im


# ------------------------------------------------ Villageois = comptoir commercial (276 x 166)
def villageois():
    t = Toile(512, 256)
    panneau(t, 276, 166)
    t.cran(4, 3, 97, 13, ORANGE3)
    t.cran(4, 3, 97, 12, ORANGE)
    t.r(5, 3, 95, 1, ORANGE2)
    t.cran(103, 3, 169, 12, ORANGE3)
    t.cran(103, 3, 169, 11, ORANGE)
    t.r(104, 3, 167, 1, ORANGE2)
    # catalogue des offres
    vitrine(t, 4, 17, 96, 142, '#0a1630', LINE2)
    t.r(4, 17, 90, 142, INK)
    t.r(5, 18, 88, 140, '#0a1630')
    for y in range(18, 158, 20):
        t.r(5, y + 19, 88, 1, '#13254d')
    t.r(93, 17, 1, 142, LINE2)
    for y in range(22, 156, 6):
        t.r(95, y, 4, 1, LINE)
    # comptoir
    baie(t, 103, 23, 169, 47, '#0f3a34', '#3fae7a')
    t.halo(188, 46, 90, 38, ['#1f7a5c', '#1a664f', '#155143', '#113f38'], (104, 24, 167, 45))
    for x in range(108, 270, 16):  # rayonnages
        t.r(x, 24, 1, 45, '#0c302c')
    t.r(104, 57, 167, 12, INK)
    t.r(104, 58, 167, 10, '#4d5f80')
    t.r(104, 58, 167, 1, '#b9c8e2')
    t.chantier(104, 63, 167, 4, ORANGE, INK, 4)
    for x in (131, 157):
        t.boite(x, 32, 26, 26, '#4d5f80', '#b9c8e2', '#1f2a40')
    t.boite(211, 28, 34, 34, '#4d5f80', '#b9c8e2', '#1f2a40')
    for x, y in ((212, 29), (236, 29), (212, 53), (236, 53)):
        t.chantier(x, y, 8, 8, MINT, INK, 2)
    for x, c in ((109, '#2fe08a'), (119, '#2fe08a'), (250, '#2fe08a'), (260, '#2fe08a')):  # gemmes en vitrine
        t.dessin(x, 38, ['..kkk..', '.khaak.', 'khaaabk', 'khaaabk', 'khaaabk', 'kaaabbk', 'kaaabbk', 'kaaabbk', 'kaabbbk', '.kabbk.', '..kkk..'],
                 {'k': INK, 'h': '#d0ffe0', 'a': c, 'b': '#128a4a'})
    fleche(t, 187, 36, MINT, '#e0fff2')
    for x, y, n in ((135, 36, 18), (161, 36, 18), (215, 32, 26)):
        case(t, x, y, n, '#2a5a50', '#8df5c8', '#041512')
    # inventaire
    x0 = 107
    t.cran(104, 71, 80, 11, LINE2)
    t.cran(104, 71, 80, 10, '#b4c3e0')
    t.r(105, 71, 78, 1, TEXT)
    t.r(187, 76, 82, 1, LINE)
    soute_nue(t, 83, x0)
    return t.im


# ------------------------------------------------ Créatif : recherche et inventaire
def creatif_recherche():
    t = Toile(256, 256)
    t.im.paste(E.creatif())
    # le champ du jeu écrit en (82, 6), 80 de large
    t.r(76, 3, 95, 12, INK)
    t.r(77, 3, 95 - 2, 11, ORANGE)
    t.r(77, 3, 93, 1, ORANGE2)
    t.r(79, 3, 91, 12, ORANGE2)
    t.r(79, 3, 90, 11, INK)
    t.r(80, 4, 88, 10, '#0a1a2c')
    t.r(171, 3, 20, 13, INK)
    t.dessin(176, 5, *I_LOUPE)
    return t.im


def creatif_inventaire():
    t = Toile(256, 256)
    panneau(t, 195, 136)
    t.r(4, 4, 187, 47, INK)
    t.r(5, 5, 185, 45, '#1b3262')
    t.r(5, 5, 185, 1, LINE2)
    for y in range(8, 49, 5):
        t.r(5, y, 185, 1, '#16294f')
    t.boite(8, 8, 22, 39, '#4d5f80', '#b9c8e2', '#1f2a40')
    t.r(11, 12, 16, 26, INK)
    t.cylindre(13, 13, 12, 24, ['#0f5c80', '#1787b0', '#3fd6f5', '#d6f8ff'])
    voyants(t, 11, 41, [MINT, YELLOW, '#ff5a3c'], 6)
    sas_joueur(t, 72, 5, 34, 45)
    for x, y in ((53, 5), (107, 5), (53, 32), (107, 32)):
        case(t, x, y, clair=CYAN)
    case(t, 34, 19, clair=ORANGE)
    t.r(131, 10, 56, 35, INK)
    t.r(132, 11, 54, 33, '#0a1a2c')
    t.halo(159, 27, 24, 16, ['#144a60', '#0f364c', '#0c263a'], (132, 11, 54, 33))
    ecran_radar(t, 146, 27, 11, '#1787b0', '#0c263a')
    for i, l in enumerate((18, 12, 20, 9, 15)):
        t.r(163, 15 + i * 5, l, 2, [CYAN, MINT, CYAN, YELLOW, CYAN][i])
    for j in range(3):
        for i in range(9):
            case(t, 8 + i * 18, 53 + j * 18)
    t.chantier(8, 108, 162, 2, ORANGE, INK, 3)
    for i in range(9):
        case(t, 8 + i * 18, 111, clair=ORANGE)
    # broyeur (destruction d'objets)
    t.boite(171, 54, 20, 55, '#4d5f80', '#b9c8e2', '#1f2a40')
    t.chantier(173, 57, 16, 14, '#ff5a3c', INK, 4)
    for y in range(75, 106, 5):
        t.r(174, y, 14, 2, INK)
    case(t, 172, 111, 18, '#7a2a24', '#ff8a6b', '#14070c')
    for i in range(10):
        for d in (0, 1):
            t.p([(176 + i, 115 + i + (d if i < 9 else 0)), (185 - i, 115 + i + (d if i < 9 else 0))], '#ffd0c0')
    for x in (0, 181):
        t.boite(x, 129, 14, 7, ORANGE, ORANGE2, ORANGE3)
        t.r(x + 4, 131, 6, 2, INK)
    t.vide([(0, 135), (194, 135)])
    return t.im


# ------------------------------------------------ Livre de recettes = manuel de bord ; livre écrit = tablette
def livre_recettes():
    t = Toile(256, 256)
    p = Toile(147, 166)
    panneau(p, 147, 166)
    p.r(6, 6, 135, 154, INK)
    p.r(7, 7, 133, 152, '#0f2a50')
    p.r(7, 7, 133, 1, LINE2)
    for x in range(12, 140, 8):
        p.r(x, 31, 1, 104, '#123060')
    for y in range(31, 136, 8):
        p.r(7, y, 133, 1, '#123060')
    p.r(7, 8, 133, 22, HULL2)
    p.r(7, 30, 133, 1, ORANGE)
    p.dessin(10, 14, *I_LOUPE)
    p.r(7, 134, 133, 25, HULL2)
    p.chantier(7, 156, 133, 3, ORANGE, INK, 3)
    p.r(7, 133, 133, 1, LINE2)
    t.im.paste(p.im, (1, 1))
    return t.im


def tablette():
    """Livre 192 x 192 : le jeu écrit en noir à partir de (36, 30), 114 de large."""
    t = Toile(256, 256)
    t.cran(20, 1, 146, 180, INK)
    t.cran(21, 2, 144, 178, LINE2)
    t.r(22, 3, 142, 176, HULL2)
    for x, y in ((21, 2), (153, 2), (21, 168), (153, 168)):  # coins renforcés
        t.cran(x, y, 12, 12, ORANGE)
        t.r(x + 1, y + 1, 10, 1, ORANGE2)
        t.r(x + 4, y + 4, 4, 4, INK)
    t.r(27, 9, 132, 160, INK)
    t.r(28, 10, 130, 158, '#7fa6d8')
    t.r(29, 11, 128, 156, '#dfe9f7')
    t.r(29, 11, 128, 13, '#c6d6ee')
    t.r(29, 24, 128, 1, '#9db8dd')
    t.r(33, 15, 5, 5, ORANGE)
    t.r(40, 16, 20, 1, '#7f9cc8')
    t.r(40, 18, 12, 1, '#7f9cc8')
    t.r(29, 158, 128, 9, '#d2dff2')
    t.r(83, 172, 20, 4, INK)
    t.r(84, 173, 18, 2, '#b9c8e2')
    return t.im


# ------------------------------------------------ Progrès (fenêtre 252 x 140, centre percé) et choix du mode
def progres():
    t = Toile(256, 256)
    panneau(t, 252, 140)
    t.cran(4, 3, 244, 13, ORANGE3)
    t.cran(4, 3, 244, 12, ORANGE)
    t.r(5, 3, 242, 1, ORANGE2)
    t.chantier(222, 4, 10, 10, INK, ORANGE, 3)
    t.r(232, 3, 15, 12, INK)
    t.dessin(235, 4, *I(YELLOW, 'xxxxxxxxx', 'x.xxxxx.x', 'x.xxwxx.x', '.xxxxxxx.', '...xxx...', '....x....', '....x....', '..xxxxx..', '..xxxxx..'))
    t.r(8, 17, 236, 115, INK)
    t.r(7, 17, 1, 115, LINE2)
    t.r(244, 17, 1, 115, LINE2)
    t.r(8, 132, 236, 1, LINE2)
    t.d.rectangle((9, 18, 242, 130), fill=(0, 0, 0, 0))
    for i, a in enumerate((190, 110, 50)):  # ombre intérieure
        t.d.rectangle((9 + i, 18 + i, 242 - i, 130 - i), outline=(4, 17, 42, a))
    t.chantier(9, 134, 234, 3, ORANGE, INK, 3)
    return t.im


def choix_mode():
    t = Toile(128, 128)
    t.cran(0, 0, 125, 75, INK)
    t.d.rectangle((1, 21, 123, 73), fill=(11, 26, 58, 215))
    t.cran(1, 1, 123, 20, LINE2)
    t.r(2, 2, 121, 18, HULL2)
    t.r(2, 18, 121, 2, ORANGE)
    t.r(1, 21, 1, 52, LINE2)
    t.r(123, 21, 1, 52, LINE2)
    t.r(2, 73, 121, 1, LINE2)
    t.r(0, 21, 125, 1, INK)
    return t.im


TOUS = {'inventory': inventaire, 'generic_54': coffre, 'shulker_box': shulker, 'hopper': entonnoir, 'dispenser': distributeur,
        'crafter': fabricateur, 'grindstone': meule, 'smithing': forge, 'stonecutter': tailleur, 'loom': metier,
        'cartography_table': cartographie, 'brewing_stand': alambic, 'blast_furnace': lambda: cuisson('haut'), 'smoker': lambda: cuisson('fumoir'),
        'beacon': balise, 'horse': monture, 'nautilus': lambda: monture(True), 'villager': villageois,
        'creative_inventory/tab_item_search': creatif_recherche, 'creative_inventory/tab_inventory': creatif_inventaire,
        'gamemode_switcher': choix_mode}

