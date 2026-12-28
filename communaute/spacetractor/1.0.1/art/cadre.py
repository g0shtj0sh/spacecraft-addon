"""Le cadre de champ de force : tôles claires rivetées, rail graphite, cœur turquoise ; un aspect par état du bloc."""
import random
from PIL import Image

def mix(a, b, t): return tuple(round(p + (q - p) * t) for p, q in zip(a, b))

T, R, B, L = 1, 2, 4, 8  # côtés où le cadre continue, dans l'image

def tile(mask, band=None):
    """Une face du bloc. La bordure ne suit que les bords libres ; le rail graphite longe le tube.
    band : 'h' ou 'v' si le tube traverse toute la face, sinon il part du centre vers les côtés reliés."""
    rnd = random.Random(20); im = Image.new('RGB', (16, 16)); px = im.load()
    def lit(x, y):
        x0, y0 = 5 <= x <= 10, 5 <= y <= 10
        if band: return y0 if band == 'h' else x0
        return x0 and y0 or x0 and (y < 5 and mask & T or y > 10 and mask & B) or y0 and (x < 5 and mask & L or x > 10 and mask & R)
    for y in range(16):
        for x in range(16):
            free = [(e, k) for e, k, m in ((y, 'a', T), (x, 'a', L), (15 - y, 'b', B), (15 - x, 'b', R)) if not mask & m]
            for a, b, m in ((x, y, T | L), (15 - x, y, T | R), (x, 15 - y, B | L), (15 - x, 15 - y, B | R)):
                if mask & m == m: free.append((max(a, b), 'b'))  # coin rentrant
            d, k = min(free) if free else (9, 'a')
            c = (146, 149, 150) if d == 0 else ((228, 230, 225) if k == 'a' else (184, 187, 185)) if d == 1 else (207, 209, 205)
            if lit(x, y): c = (62, 64, 70)
            elif any(0 <= x + i < 16 and 0 <= y + j < 16 and lit(x + i, y + j) for i in (-1, 0, 1) for j in (-1, 0, 1)): c = (84, 87, 93)
            n = rnd.choice((-4, -2, 0, 0, 0, 2, 4)); px[x, y] = tuple(p + n for p in c)
            if x in (3, 12) and y in (3, 12): px[x, y] = (128, 142, 168)
            elif d > 1 and c[0] > 200 and ((x in (7, 8) and y in (2, 13)) or (y in (7, 8) and x in (2, 13))): px[x, y] = (186, 189, 187)
    return im

def partial(base):
    """À moitié soudé : les tôles du haut à gauche sont posées, ailleurs on voit la charpente."""
    im = base.copy(); px = im.load()
    for y in range(16):
        for x in range(16):
            if x < 8 and y < 8: continue
            u, v = x % 8, y % 8; edge = min(x, y, 15 - x, 15 - y)
            c = (31, 32, 35)
            k = u - v if (x < 8) != (y < 8) else u + v - 7
            if k == 0: c = (128, 135, 151)
            elif k == 1: c = (84, 90, 104)
            if u in (0, 7) or v in (0, 7): c = (98, 105, 121) if u == 0 or v == 0 else (70, 76, 89)
            if edge == 0: c = (58, 63, 75)
            px[x, y] = c
    for x, y in ((14, 1), (1, 14), (14, 14), (8, 8)): px[x, y] = (238, 158, 34)
    for x, y in ((13, 1), (1, 13), (13, 14), (9, 8)): px[x, y] = (158, 92, 16)
    for i in range(1, 7):  # bord de soudure encore chaud
        if i % 3: px[i, 7] = (112, 104, 100); px[7, i] = (112, 104, 100)
    return im

def damaged(base):
    im = base.copy(); px = im.load(); rnd = random.Random(90)
    for cx, cy, r in ((3.5, 12, 4.2), (12.5, 3, 3.4), (12, 13, 2.4)):
        for y in range(16):
            for x in range(16):
                t = 1 - ((x - cx) ** 2 + (y - cy) ** 2) ** .5 / r
                if t > 0: px[x, y] = mix(px[x, y], (52, 42, 37), min(.85, t * 1.4) * rnd.uniform(.75, 1))
    for x, y in ((1, 1), (2, 1), (2, 2), (3, 2), (3, 3), (3, 4), (2, 4), (13, 6), (13, 7), (12, 8), (13, 9), (13, 10), (7, 14), (8, 13), (8, 12), (9, 12)): px[x, y] = (22, 22, 24)
    for x, y in ((6, 1), (7, 1), (8, 2), (10, 14), (11, 14), (2, 9), (1, 9)): px[x, y] = (244, 244, 240)
    return im

EDGE, MID, CORE = (74, 214, 216), (168, 246, 243), (246, 255, 254)

def tube(state, straight):
    """Le cœur lumineux : un nœud pour les coins, ou une ligne droite qui file de bloc en bloc. state : '', '_off' ou '_broken'."""
    im = Image.new('RGB', (16, 16)); px = im.load()
    dead = {2, 3, 9, 12, 13}
    for y in range(16):
        for x in range(16):
            across, along = (abs(y - 7.5), abs(x - 7.5)) if straight else (min(abs(x - 7.5), abs(y - 7.5)), max(abs(x - 7.5), abs(y - 7.5)))
            i = 0 if across < 1 else 1 if across < 2 else 2
            c = (CORE, MID, EDGE)[i]; off = ((86, 112, 120), (62, 84, 92), (42, 60, 68))[i]
            if state == '_off': c = off
            if state == '_broken':
                if straight and x in dead or not straight and (x * 3 + y * 5) % 11 < 3: c = off
                elif straight and x - 1 in dead: c = mix(c, off, .45)
                if straight and (x, y) in ((4, 6), (5, 7), (5, 8), (6, 9), (10, 9), (11, 8), (11, 7)): c = (24, 32, 36)
            px[x, y] = c
    return im

def save(folder):
    base = tile(0); base.save(folder + 'force_field_frame.png'); partial(base).save(folder + 'force_field_frame_partial.png')
    for mask in range(16):
        for band in (None, 'h', 'v'):
            # Sur le côté du cadre, seuls les deux bouts du tube peuvent continuer.
            if band and mask & (T | B if band == 'h' else L | R): continue
            face = tile(mask, band); name = f'{folder}frame/{band or "f"}{mask:02d}'
            face.save(name + '.png'); damaged(face).save(name + '_damaged.png')
    for s in ('', '_off', '_broken'):
        tube(s, False).save(folder + f'force_field_neon{s}.png'); tube(s, True).save(folder + f'force_field_tube{s}.png')
