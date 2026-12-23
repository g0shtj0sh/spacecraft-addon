"""Les 6 écrans de la maquette. Coordonnées = celles du jeu (26.2), jamais déplacées."""
import math
from base import *

I_REACTEUR = (['...ooo...', '.oo...oo.', '.o.....o.', 'o...W...o', 'o..WYW..o', 'o...W...o', '.o.....o.', '.oo...oo.', '...ooo...'],
              {'o': '#ff8a2b', 'Y': YELLOW, 'W': '#ffffff'})
I_PLAN = (['...ccc...', '.c.ccc.c.', '.ccccccc.', 'cccc.cccc', 'ccc...ccc', 'cccc.cccc', '.ccccccc.', '.c.ccc.c.', '...ccc...'], {'c': CYAN2})
I_PRESSE = (['.........', 'ssssssss.', '.sssssss.', '..ssssss.', '....sss..', '....sss..', '...sssss.', '..sssssss', '.........'], {'s': TEXT})
I_SIGNAL = (['....W....', '....W....', '...WWW...', '..WWWWW..', 'WWWWWWWWW', '..WWWWW..', '...WWW...', '....W....', '....W....'], {'W': '#d9b8ff'})
I_VIDE = (['..ttttt..', '.tt...tt.', 'tt.....tt', 't...W...t', 't..WWW..t', 't...W...t', 'tt.....tt', '.tt...tt.', '..ttttt..'],
          {'t': '#2fe0b8', 'W': '#ffffff'})
I_CARGO = (['ooooooooo', 'oo.....oo', 'o.o...o.o', 'o..o.o..o', 'o...o...o', 'o..o.o..o', 'o.o...o.o', 'oo.....oo', 'ooooooooo'], {'o': ORANGE2})

# ---------------------------------------------------------------- Four = réacteur
def four():
    t = Toile(256, 256)
    panneau(t, 176, 166)
    bandeau(t, 176, I_REACTEUR)
    baie(t, 4, 16, 168, 54, '#1a0b16', '#6b2a22')
    z = (5, 17, 166, 52)
    t.halo(64, 43, 92, 62, ['#a8321a', '#7a2218', '#571a19', '#3a1319', '#280f18'], z)
    # réservoir d'alimentation à gauche (le bouton du livre se pose sur son hublot)
    t.cylindre(11, 19, 36, 49, ['#141b2b', '#1f2a40', '#2f3c56', '#435372', '#5b6e92'])
    for y in (19, 30, 55, 66):
        t.r(10, y, 38, 2, INK)
        t.r(11, y, 36, 1, '#7d90b2')
    t.r(16, 32, 27, 22, INK)
    t.r(17, 33, 25, 20, '#3a1319')
    for i in range(3):
        t.r(15 + i * 10, 23, 7, 5, INK)
        t.r(16 + i * 10, 24, 5, 3, ['#ff6a2b', ORANGE, YELLOW][i])
    t.chantier(12, 58, 34, 7, ORANGE, INK, 4)
    # cœur du réacteur : anneau de confinement octogonal autour de la flamme
    octogone(t, 64, 43, 29, INK)
    octogone(t, 64, 43, 28, '#7d90b2')
    octogone(t, 64, 42, 27, '#d9e4f7')
    octogone(t, 64, 43, 26, '#4d5f80')
    octogone(t, 64, 43, 24, INK)
    for r, c in ((23, '#8a2c12'), (21, '#c4441a'), (18, '#ff7a24'), (14, '#ffb04a')):
        octogone(t, 64, 43, r, c)
    for x, y in ((41, 30), (41, 55), (85, 28), (85, 57)):
        t.r(x - 1, y - 1, 4, 4, INK)
        t.r(x, y, 2, 2, ORANGE2)
    t.r(55, 34, 18, 18, INK)
    # chambre de plasma (la jauge du jeu s'y dessine)
    t.r(56, 35, 16, 16, '#2a0d10')
    plasma(t, 56, 36, ['#4a1a16', '#5e2219', '#6e2a1c'])
    # conduit vers la sortie
    t.r(78, 32, 34, 20, INK)
    t.r(78, 33, 34, 18, '#7d90b2')
    t.r(78, 33, 34, 1, '#d9e4f7')
    t.r(78, 50, 34, 1, '#2f3c56')
    t.r(78, 35, 34, 14, '#180a12')
    for y in (22, 60):  # deux conduites du cœur au berceau
        t.r(82, y, 47, 5, INK)
        t.r(82, y + 1, 47, 3, '#7d90b2')
        t.r(82, y + 1, 47, 1, '#d9e4f7')
    for y in (22, 56):
        t.r(122, y, 5, 9, INK)
        t.r(123, y, 3, 9, '#7d90b2')
        t.r(123, y, 1, 9, '#d9e4f7')
    fleche(t, 80, 34, '#7a4450', '#9c5c66')
    # berceau de sortie
    t.boite(107, 26, 34, 34, '#4d5f80', '#b9c8e2', '#1f2a40')
    for x, y in ((108, 27), (132, 27), (108, 51), (132, 51)):
        t.chantier(x, y, 8, 8, ORANGE, INK, 2)
    # tuyère et radiateurs à droite
    t.r(140, 38, 5, 10, INK)
    t.r(140, 39, 5, 8, '#7d90b2')
    # piscine de refroidissement et barres de combustible
    t.r(144, 17, 27, 52, INK)
    t.r(145, 18, 25, 50, '#0b2f52')
    t.halo(157, 46, 20, 32, ['#3fd6f5', '#2596c4', '#17699a', '#0f4a75'], (145, 24, 25, 44))
    t.r(145, 23, 25, 1, CYAN2)
    for x in (147, 153, 159, 165):
        t.r(x - 1, 18, 5, 46, INK)
        t.r(x, 18, 3, 6, '#b9c8e2')
        t.r(x, 25, 3, 38, '#ff8a2b')
        t.r(x, 25, 1, 38, '#ffd27a')
        for y in (34, 44, 54):
            t.r(x, y, 3, 1, INK)
    # étincelles
    t.p([(96, 30), (104, 29), (92, 55), (101, 57), (133, 21), (138, 65), (114, 20)], ORANGE)
    case(t, 55, 16, 18, '#4b2a35', '#ff8a2b', '#12060c')
    case(t, 55, 52, 18, '#4b2a35', '#ff8a2b', '#12060c')
    case(t, 111, 30, 26, '#4b2a35', '#ff8a2b', '#12060c')
    soute(t, 83)
    return t.im


PLASMA = ['......3.......', '.....33...3...', '..3..333..3...', '.33.3223..33..', '.323.223.323..', '.3223223.323..',
          '33222122323333', '32221122223223', '32211112222123', '32111011221123', '32110001211123', '33210001110123', '.332100001233.', '...333333333..']


def octogone(t, cx, cy, r, c):
    k = round(r * .414)
    t.d.polygon([(cx - k, cy - r), (cx + k - 1, cy - r), (cx + r - 1, cy - k), (cx + r - 1, cy + k), (cx + k - 1, cy + r), (cx - k, cy + r),
                 (cx - r, cy + k), (cx - r, cy - k)], fill=c)


def plasma(t, x, y, tons):
    """Flamme de 14 x 14 ; tons = cœur, milieu, bord (+ blanc)."""
    k = {'0': tons[0], '1': tons[0] if len(tons) < 4 else tons[3], '2': tons[1], '3': tons[2]}
    t.dessin(x, y, PLASMA, k)


def four_vivant(p_fleche=.6, p_feu=.75):
    """Jauges en marche : le jeu découvre la flèche de gauche à droite et la flamme du bas vers le haut."""
    f = Toile(24, 16)
    fleche(f, 1, 0, ORANGE, '#ffe2a0')
    feu = Toile(14, 14)
    plasma(feu, 0, 0, ['#fff6c8', '#ffb02e', '#ff5a1f', '#ffe05c'])
    return f.im, feu.im


# ---------------------------------------------------------------- Craft = atelier d'assemblage
def craft():
    t = Toile(256, 256)
    panneau(t, 176, 166)
    bandeau(t, 176, I_PLAN)
    baie(t, 4, 16, 168, 54, '#0d3a72', '#3fa9d6')
    for x in range(5, 171, 6):
        t.r(x, 17, 1, 52, '#134a8a')
    for y in range(17, 69, 6):
        t.r(5, y, 166, 1, '#134a8a')
    t.halo(132, 43, 40, 34, ['#2a86c4', '#1f6cab', '#175896'], (5, 17, 166, 52))
    # rail et portique
    t.r(86, 18, 84, 5, INK)
    t.r(86, 19, 84, 3, '#7d90b2')
    t.r(86, 19, 84, 1, '#d9e4f7')
    for x in range(89, 168, 7):
        t.p([(x, 21)], INK)
    # tapis roulant sous la sortie
    t.r(86, 60, 84, 9, INK)
    t.r(86, 61, 84, 2, '#7d90b2')
    t.r(86, 61, 84, 1, '#d9e4f7')
    for x in range(88, 168, 8):
        t.r(x, 64, 5, 4, '#4d5f80')
        t.r(x + 1, 65, 3, 2, '#b9c8e2')
    # socle de la pièce finie
    t.boite(115, 26, 34, 34, '#4d5f80', '#b9c8e2', '#1f2a40')
    for x, y in ((116, 27), (140, 27), (116, 51), (140, 51)):
        t.r(x, y, 8, 8, CYAN)
        t.r(x + (2 if x == 116 else 0), y + (2 if y == 27 else 0), 6, 6, '#4d5f80')
    # bras robot orange : socle à droite, coude, avant-bras, torche
    bras(t)
    fleche(t, 90, 35, CYAN, '#d6f8ff')
    for j in range(3):
        for i in range(3):
            case(t, 29 + i * 18, 16 + j * 18, 18, '#25609c', CYAN, '#061a38')
    case(t, 119, 30, 26, '#25609c', CYAN, '#061a38')
    soute(t, 83)
    return t.im


def segment(t, x0, y0, x1, y1, e):
    """Poutre orange avec contour encre."""
    t.l(x0, y0, x1, y1, INK, e + 2)
    t.l(x0, y0, x1, y1, ORANGE, e)
    t.l(x0, y0, x1, y1, ORANGE2, 1)


def articulation(t, x, y, r=3):
    t.d.ellipse((x - r - 1, y - r - 1, x + r + 1, y + r + 1), fill=INK)
    t.d.ellipse((x - r, y - r, x + r, y + r), fill='#b9c8e2')
    t.r(x - 1, y - 1, 2, 2, INK)


def bras(t):
    t.boite(152, 57, 18, 11, '#4d5f80', '#b9c8e2', '#1f2a40')
    t.chantier(154, 63, 14, 3, ORANGE, INK, 2)
    segment(t, 161, 56, 164, 38, 5)
    segment(t, 164, 38, 157, 25, 4)
    articulation(t, 161, 55, 3)
    articulation(t, 164, 38, 3)
    t.r(149, 21, 9, 6, INK)
    t.r(150, 22, 7, 4, '#7d90b2')
    t.r(150, 22, 7, 1, '#d9e4f7')
    t.r(148, 24, 3, 4, INK)
    t.r(149, 25, 1, 3, ORANGE2)
    t.p([(148, 28), (147, 27), (149, 28), (147, 29)], '#ffffff')
    t.p([(146, 27), (148, 30), (146, 30), (150, 29)], CYAN2)
    t.p([(152, 31), (145, 24), (153, 34), (151, 32), (143, 25), (152, 28)], YELLOW)


# ---------------------------------------------------------------- Enclume = presse de forge
def enclume():
    t = Toile(256, 256)
    panneau(t, 176, 166)
    bandeau(t, 176, I_PRESSE, cote=34)
    baie(t, 4, 16, 168, 54, '#232c3d', '#8393ae')
    # murs de tôle rivetée
    for x in range(5, 171, 28):
        t.r(x, 17, 1, 50, '#1a2130')
        t.r(x + 1, 17, 1, 50, '#33405a')
    t.halo(35, 50, 46, 34, ['#b98a2a', '#8a6a2c', '#5f5232', '#3f4238'], (5, 17, 166, 49))
    # établi : rail continu
    t.r(8, 49, 162, 12, INK)
    t.r(8, 50, 162, 10, '#4d5f80')
    t.r(8, 50, 162, 1, '#b9c8e2')
    t.r(8, 59, 162, 1, '#2f3c56')
    for x in (54, 66, 97, 129, 160):
        t.r(x, 54, 2, 2, INK)
    # presse : traverse, deux colonnes, gros piston et marteau posé sur la 1re case
    for x in (8, 46):
        t.r(x - 1, 17, 7, 34, INK)
        t.cylindre(x, 17, 5, 33, ['#3b4a67', '#7d90b2', '#d9e4f7'])
        t.boite(x - 2, 47, 9, 5, '#7d90b2', '#d9e4f7', '#3b4a67')
    t.boite(5, 17, 49, 8, '#7d90b2', '#e8eef8', '#3b4a67')
    t.r(24, 25, 21, 6, INK)
    t.cylindre(25, 24, 19, 7, ['#8a4d0c', '#c87d1c', '#f0a12a', '#ffc35c'])
    t.boite(14, 30, 31, 10, '#7d90b2', '#e8eef8', '#3b4a67')
    t.chantier(16, 32, 27, 6, YELLOW, INK, 3)
    t.r(18, 40, 23, 4, INK)
    t.r(19, 40, 21, 3, '#fff2b0')
    t.r(19, 42, 21, 1, '#ff9a2b')
    t.p([(15, 42), (16, 45), (14, 46), (43, 42), (42, 45), (44, 46), (17, 40)], YELLOW)
    # enclume sous la 1re case : corne à gauche, pied large
    t.d.polygon([(10, 50), (24, 50), (24, 58), (18, 57)], fill=INK)
    t.d.polygon([(12, 51), (24, 51), (24, 56), (18, 55)], fill='#b9c8e2')
    t.boite(16, 60, 38, 8, '#7d90b2', '#d9e4f7', '#3b4a67')
    # signe plus et flèche, à leur place d'origine
    for x, y, w, h, c in ((57, 49, 6, 13, INK), (53, 53, 14, 5, INK), (58, 50, 4, 11, YELLOW), (54, 54, 12, 3, YELLOW), (58, 50, 4, 1, '#fff2b0')):
        t.r(x, y, w, h, c)
    fleche(t, 103, 48, YELLOW, '#fff2b0')
    # berceaux des cases
    for x in (26, 75, 133):
        t.boite(x - 3, 43, 24, 23, '#7d90b2', '#d9e4f7', '#3b4a67')
        case(t, x, 46, 18, '#46536e', '#d9e4f7', '#0f1522')
    # logement du coût : le jeu y écrit en vert ou en rouge
    t.r(62, 66, 109, 15, '#8393ae')
    t.r(62, 66, 108, 14, VOID)
    t.r(63, 67, 107, 13, '#0a1a2c')
    # terminal du nom (le champ du jeu se pose dedans)
    t.boite(56, 17, 115, 22, '#4d5f80', '#b9c8e2', '#1f2a40')
    champ = champ_nom()
    t.im.paste(champ, (59, 20))
    soute(t, 83, 61, False)
    return t.im


def champ_nom(actif=True):
    c = Toile(110, 16)
    c.r(0, 0, 110, 16, '#b9c8e2')
    c.r(0, 0, 109, 15, VOID)
    c.r(1, 1, 108, 14, '#0a1a2c' if actif else '#1a2130')
    if actif:
        c.r(1, 14, 108, 1, ORANGE)
    return c.im


# ---------------------------------------------------------------- Enchantement = décodeur de signaux
def enchantement():
    t = Toile(256, 256)
    panneau(t, 176, 166)
    bandeau(t, 176, I_SIGNAL, bas=13)
    baie(t, 4, 14, 168, 57, '#150d33', '#7a56b8')
    z = (5, 15, 53, 55)
    t.halo(33, 30, 40, 40, ['#6a3fb0', '#4a2c8a', '#33206b', '#241751'], z)
    t.etoiles((5, 15, 53, 28), 22, 7, ('#c79bf2', '#ffffff', '#6a56b0'))
    # ondes reçues autour du livre (dessiné par le jeu en 3D)
    for r, c in ((25, '#4f3591'), (20, '#7a56b8'), (15, '#a27bc8')):
        for a in range(0, 360, 3):
            x, y = round(33 + r * math.cos(math.radians(a))), round(29 + r * .62 * math.sin(math.radians(a)))
            if (a // 12) % 3 and y > 14:
                t.p([(x, y)], c)
    # projecteur
    t.d.polygon([(24, 44), (42, 44), (50, 30), (16, 30)], outline=None, fill=None)
    t.boite(19, 41, 28, 6, '#7a56b8', '#e3ccff', '#3c2670')
    t.r(26, 41, 14, 2, '#ffffff')
    t.r(28, 39, 10, 2, '#c79bf2')
    # pupitre des deux cases
    t.boite(9, 44, 48, 24, '#3c2670', '#a27bc8', '#241751')
    case(t, 14, 46, 18, '#4b3a86', '#c79bf2', '#0d0724')
    case(t, 34, 46, 18, '#4b3a86', '#c79bf2', '#0d0724')
    # écrans de réception
    t.r(58, 14, 114, 57, INK)
    t.r(59, 14, 111, 58, INK)
    for i in range(3):
        t.im.paste(ligne_signal('off'), (60, 14 + 19 * i))
    soute(t, 83)
    # onde sonore à droite du libellé
    t.r(98, 72, 74, 10, HULL)
    for i in range(72):
        h = round(abs(math.sin(i * .42) * math.cos(i * .11)) * 4)
        t.r(99 + i, 77 - h, 1, 2 * h + 1, '#a27bc8' if i % 2 else '#5a3f96')
    return t.im


def ligne_signal(etat):
    """Une ligne de 108 x 19. Le jeu écrit en brun foncé #685E4A (jaune au survol, #342F25 si trop cher)."""
    f, h, s, g = {'on': ('#d9c9f5', '#ffffff', '#8a68c4', '#5a3f96'), 'survol': ('#6a35c9', '#e3ccff', '#3c2670', '#a45cff'),
                  'off': ('#7d6ba6', '#9d8cc4', '#4a3a78', '#3c2670')}[etat]
    t = Toile(108, 19)
    t.r(0, 0, 108, 19, INK)
    t.r(1, 0, 106, 18, s)
    t.r(1, 0, 105, 17, h)
    t.r(2, 1, 104, 16, f)
    t.r(1, 0, 18, 18, g)
    t.r(1, 0, 17, 1, h)
    t.r(19, 0, 1, 18, INK)
    t.r(93, 8, 14, 10, INK)
    t.r(94, 9, 12, 8, '#1d1440')
    return t.im


def niveau(n, actif=True):
    """Pastille de coût 16 x 16 : cristal + chiffre."""
    t = Toile(16, 16)
    a, b, c = (('#2fe0b8', '#b8fff0', '#0d6b5c') if actif else ('#4a7a78', '#6b9a96', '#24403f'))
    t.dessin(0, 3, ['..kkk..', '.kbbak.', 'kbbaack', 'kbaaack', 'kbaaack', 'kaaacck', '.kacck.', '..kkk..'], {'k': INK, 'a': a, 'b': b, 'c': c})
    ch = {1: ['.x', 'xx', '.x', '.x', '.x', '.x', '.x'], 2: ['xxx.', '...x', '...x', '.xx.', 'x...', 'x...', 'xxxx'],
          3: ['xxx.', '...x', '...x', '.xx.', '...x', '...x', 'xxx.']}[n]
    pts = {(9 + i, 5 + j) for j, l in enumerate(ch) for i, k in enumerate(l) if k == 'x'}
    t.p([(x + 1, y + 1) for x, y in pts], INK)
    t.p(pts, '#ffffff' if actif else '#a08cc8')
    return t.im


# ---------------------------------------------------------------- Ender chest = sas vers le vide
MARGE = 12  # le décor déborde de 12 px de chaque côté (possible par la police, pas par generic_54)


def ender():
    M = MARGE
    t = Toile(176 + 2 * M, 168)
    corps = Toile(176, 168)
    panneau(corps, 176, 168)
    bandeau(corps, 176, I_VIDE)
    # hublot : le vide derrière les 27 cases
    x0, y0, w, h = 7, 17, 162, 54
    corps.r(x0 - 3, y0 - 1, w + 6, h + 2, INK)
    corps.r(x0, y0, w, h, '#0a0820')
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            dx, dy = (x - 88) / 1.75, y - 44
            r = math.hypot(dx, dy)
            v = math.sin(math.atan2(dy, dx) * 3 - r * .22) * .5 + .5
            k = (1 - min(1, r / 52)) * 2.7 + v * 1.9 + (BAYER[y % 4][x % 4] / 16 - .5) * .8
            corps.p([(x, y)], ['#1f1850', '#2a2064', '#372a7c', '#38438c', '#2d6692', '#2a8894'][max(0, min(5, int(k)))])
    for j in range(3):
        for i in range(9):
            x, y = x0 + i * 18, y0 + j * 18
            corps.r(x, y, 18, 1, '#060416')
            corps.r(x, y, 1, 18, '#060416')
            corps.r(x + 1, y + 17, 17, 1, '#2fb89c')
            corps.r(x + 17, y + 1, 1, 17, '#2fb89c')
            for v in range(1, 17):  # centre éclairci en douceur : les objets sombres se détachent
                for u in range(1, 17):
                    f = max(0, 1 - max(abs(u - 8.5), abs(v - 8.5)) / 11) * .62
                    c = corps.im.getpixel((x + u, y + v))[:3]
                    corps.im.putpixel((x + u, y + v), tuple(round(a + (d - a) * f) for a, d in zip(c, (112, 122, 184))) + (255,))
            for u, v, c in (((i * 7 + j * 5) % 13 + 2, 2, '#ffffff'), (2, (i * 5 + j * 3) % 11 + 4, '#8df5dc')):
                corps.p([(x + u, y + v)], c)
    soute(corps, 84)
    # montants du sas, de chaque côté
    for cote in (0, 1):
        m = Toile(M + 3, 168)
        m.cran(0, 8, M + 3, 88, INK)
        m.r(1, 9, M + 1, 86, '#4d5f80')
        m.r(1, 9, M + 1, 1, '#d9e4f7')
        m.r(1, 9, 1, 86, '#b9c8e2')
        m.chantier(3, 12, 8, 14, ORANGE, INK, 4)
        m.chantier(3, 78, 8, 14, ORANGE, INK, 4)
        m.r(3, 29, 8, 46, INK)
        m.cylindre(4, 30, 6, 44, ['#0d6b5c', '#17a287', '#2fe0b8', '#b8fff0'])
        for y in (36, 46, 56, 66):
            m.r(3, y, 8, 3, INK)
            m.r(3, y, 8, 2, '#b9c8e2')
        im = m.im if cote == 0 else m.im.transpose(Image.FLIP_LEFT_RIGHT)
        t.im.alpha_composite(im, (0, 0) if cote == 0 else (176 + M - 3, 0))
    t.im.alpha_composite(corps.im, (M, 0))
    for x in (M - 4, M + 176 - 5):  # brides qui tiennent les montants au cadre
        for y in (24, 72):
            t.boite(x, y, 9, 8, ORANGE, ORANGE2, ORANGE3)
            t.r(x + 4, y + 3, 2, 2, INK)
    return t.im


# ---------------------------------------------------------------- Créatif = soute cargo
def creatif():
    t = Toile(256, 256)
    panneau(t, 195, 136)
    bandeau(t, 195, I_CARGO, fin=172)
    t.r(171, 3, 1, 11, INK)
    # montant riveté de la soute à gauche, verrous de conteneur en bas
    t.r(2, 17, 5, 113, INK)
    t.r(2, 17, 1, 113, LINE2)
    t.r(3, 18, 3, 111, '#4d5f80')
    t.r(3, 18, 1, 111, '#7d90b2')
    for y in range(21, 128, 9):
        t.r(4, y, 1, 2, INK)
        t.r(2, y + 5, 5, 1, INK)
    for j in range(5):
        for i in range(9):
            case(t, 8 + i * 18, 17 + j * 18)
    t.chantier(8, 108, 162, 2, ORANGE, INK, 3)
    for i in range(9):
        case(t, 8 + i * 18, 111, 18, CASE, ORANGE, VOID)
    # puits du monte-charge (barre de défilement)
    t.r(173, 17, 16, 113, INK)
    t.r(174, 17, 14, 112, '#0a1630')
    for y in range(20, 128, 6):
        t.r(178, y, 6, 1, LINE)
    t.r(176, 17, 1, 112, LINE2)
    t.r(185, 17, 1, 112, LINE2)
    t.r(173, 17, 1, 112, VOID)
    t.r(188, 18, 1, 112, LINE2)
    for x in (0, 181):
        t.boite(x, 129, 14, 7, ORANGE, ORANGE2, ORANGE3)
        t.r(x + 4, 131, 6, 2, INK)
    t.vide([(0, 135), (194, 135)])
    return t.im


def boutons_pages():
    """Pages d'onglets ajoutées par Fabric API (assets/fabric/textures/gui/creative_buttons.png)."""
    t = Toile(20, 12)
    for i in range(2):
        x = i * 10
        t.r(x, 0, 10, 12, INK)
        t.r(x + 1, 1, 8, 10, HULL2 if i else NIGHT)
        c = CYAN2 if i else LINE2
        for j in range(4):
            t.r(x + (3 + j if i else 6 - j), 2 + j, 1, 8 - 2 * j, c)
    return t.im


def ascenseur():
    """Curseur 12 x 15 : cabine orange."""
    t = Toile(12, 15)
    t.cran(0, 0, 12, 15, INK)
    t.r(1, 1, 10, 13, ORANGE3)
    t.r(1, 1, 10, 12, ORANGE)
    t.r(1, 1, 10, 1, ORANGE2)
    for y in (4, 7, 10):
        t.r(3, y, 6, 1, INK)
        t.r(3, y + 1, 6, 1, ORANGE2)
    return t.im


def onglet(haut, choisi):
    """Onglet 26 x 32 = porte de conteneur ; choisi = orange, soudé au panneau."""
    t = Toile(26, 32)
    f, c, s = (ORANGE, ORANGE2, ORANGE3) if choisi else ('#1b3262', LINE2, '#13254d')
    y0 = 0 if choisi else 2
    y1 = 32 if choisi else 28
    t.cran(0, y0, 26, y1 - y0 + 1, INK)
    t.r(1, y0 + 1, 24, y1 - y0 - 1, s)
    t.r(1, y0 + 1, 23, y1 - y0 - 1, c)
    t.r(2, y0 + 2, 22, y1 - y0 - 2, f)
    # nervures de conteneur, puis plaque nette derrière l'objet
    for x in (3, 6, 9, 12, 15, 18, 21):
        t.r(x, y0 + 3, 1, y1 - y0 - 4, s)
    t.cran(4, 8, 18, 18, NIGHT if choisi else '#0e1f42')
    for x in (2, 23):
        t.p([(x, y0 + 2)], INK if choisi else ORANGE)
    t.r(8, y0 + 3, 10, 3, INK)
    t.r(9, y0 + 4, 8, 1, '#7d90b2')
    if choisi:
        t.r(1, 28, 24, 4, f)
        t.r(0, 31, 1, 1, INK)
    else:
        t.r(0, 28, 26, 4, (0, 0, 0, 0))
    im = t.im
    return im if haut else im.transpose(Image.FLIP_TOP_BOTTOM)
