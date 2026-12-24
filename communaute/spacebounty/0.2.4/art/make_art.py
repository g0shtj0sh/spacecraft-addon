"""Dessine les modèles 3D, les textures et l'icône de SpaceBounty. À lancer depuis le dossier du projet."""
import json, math, os
from PIL import Image, ImageDraw
A = 'src/main/resources/assets/spacebounty/'
def save(path, data):
    os.makedirs(os.path.dirname(A + path), exist_ok=True)
    json.dump(data, open(A + path, 'w', encoding='utf-8'), indent=1)

# ---------- Matières : une planche de 8 carrés de 8 pixels, dégradés doux de haut en bas ----------
MATS = {  # nom : (haut, bas)
    'dark': ((44, 49, 57), (28, 32, 38)), 'steel': ((92, 101, 113), (62, 69, 79)), 'light': ((168, 178, 190), (122, 132, 145)), 'amber': ((255, 190, 40), (214, 138, 0)),
    'cyan': ((190, 235, 255), (84, 185, 255)), 'grip': ((38, 42, 49), (24, 27, 32)), 'panel': ((74, 82, 93), (48, 54, 63)), 'black': ((16, 18, 22), (11, 13, 16)),
    'iron': ((112, 118, 126), (70, 75, 82)), 'edge': ((196, 203, 212), (134, 141, 150)), 'groove': ((38, 41, 46), (30, 33, 37)), 'plate': ((140, 149, 160), (116, 125, 137)),
    'glow1': ((150, 176, 206), (150, 176, 206)), 'glow2': ((186, 216, 246), (186, 216, 246)), 'white': ((244, 251, 255), (226, 243, 255))}
sheet = Image.new('RGBA', (32, 32), (0, 0, 0, 255))
UV = {}
for i, (name, (a, b)) in enumerate(MATS.items()):
    ox, oy = i % 4 * 8, i // 4 * 8
    for y in range(8):
        c = tuple(round(a[k] + (b[k] - a[k]) * y / 7) for k in range(3))
        if name == 'grip' and y % 2: c = tuple(v // 2 for v in c)
        if name == 'panel' and y in (0, 7): c = MATS['light'][1] if y == 0 else MATS['dark'][1]
        for x in range(8): sheet.putpixel((ox + x, oy + y), c + (255,))
    UV[name] = (ox / 2, oy / 2)
os.makedirs(A + 'textures/item', exist_ok=True)
sheet.save(A + 'textures/item/metal.png')

def box(x0, y0, z0, x1, y1, z1, mat, light=0, turn=0, top=None):
    u, v = UV[mat]; tu, tv = UV[top or mat]
    side = {'uv': [u, v, u + 4, v + 4], 'texture': '#m'}
    # Le dessus et le dessous sont unis : des pièces qui se croisent à la même hauteur restent propres.
    flat = lambda row: {'uv': [tu + 1, tv + row, tu + 1.5, tv + row + .5], 'texture': '#m'}
    e = {'from': [round(n, 3) for n in (x0, y0, z0)], 'to': [round(n, 3) for n in (x1, y1, z1)], 'faces': {**{f: side for f in ('north', 'south', 'east', 'west')}, 'up': flat(1), 'down': flat(3)}}
    if light: e['light_emission'] = light
    if turn: e['rotation'] = {'origin': [8, 0, 8], 'axis': 'y', 'angle': turn}
    return e

def octagon(d, y0, y1, mat, light=0, top=None):
    """Un vrai octogone : quatre barres croisées."""
    h, s = d / 2, d * math.tan(math.pi / 8) / 2
    return [box(8 - a, y0, 8 - b, 8 + a, y1, 8 + b, mat, light, t, top) for t in (0, 45) for a, b in ((h, s), (s, h))]

def puck():
    """Le palet : un projecteur octogonal gris qui tient à plat dans la main."""
    # Tout en métal gris : un pied poli, un corps mat, une gorge sombre, une couronne biseautée.
    e = octagon(9, 0, .3, 'iron') + octagon(9.4, .3, .75, 'edge') + octagon(8.9, .75, .95, 'groove') + octagon(9.1, .95, 2.35, 'iron')
    e += octagon(8.5, 2.35, 2.75, 'groove') + octagon(9.2, 2.75, 3.15, 'iron') + octagon(9.4, 3.15, 3.45, 'edge', top='iron') + octagon(9, 3.45, 3.6, 'iron')
    # Le plateau brossé, puis la lumière froide qui gagne en force vers le centre.
    e += octagon(7.2, 3.6, 3.64, 'groove') + octagon(6.9, 3.6, 3.68, 'plate') + octagon(4.8, 3.6, 3.71, 'glow1', 8) + octagon(3.6, 3.6, 3.74, 'glow2', 12) + octagon(2.2, 3.6, 3.77, 'white', 15)
    for x, z in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        # Une fente en travers de chaque côté du plateau, et une encoche dans le corps.
        ax, az = (.12, .75) if x else (.75, .12)
        for d in (2.75, 3.1):
            e.append(box(8 + x * d - ax, 3.6, 8 + z * d - az, 8 + x * d + ax, 3.7, 8 + z * d + az, 'groove'))
        bx, bz = (.06, .8) if x else (.8, .06)
        e.append(box(8 + x * 4.55 - bx, 1.4, 8 + z * 4.55 - bz, 8 + x * 4.55 + bx, 1.9, 8 + z * 4.55 + bz, 'groove'))
        e.append(box(8 + x * 4.58 - bx * .9, 1.55, 8 + z * 4.58 - bz * .5, 8 + x * 4.58 + bx * .9, 1.75, 8 + z * 4.58 + bz * .5, 'glow2', 12))
        # Quatre renforts discrets dans les angles.
        wx, wz = (.3, .7) if x else (.7, .3)
        e.append(box(8 + x * 4.5 - wx, .75, 8 + z * 4.5 - wz, 8 + x * 4.5 + wx, 3.15, 8 + z * 4.5 + wz, 'edge', 0, 45))
    # Petit : c'est l'hologramme qu'on doit voir d'abord.
    for part in e:
        for end in ('from', 'to'):
            x, y, z = part[end]
            part[end] = [round(8 + (x - 8) * .56, 3), round(y * .5, 3), round(8 + (z - 8) * .56, 3)]
    return e

TEX = {'m': 'spacebounty:item/metal', 'particle': 'spacebounty:item/metal'}
def both(name, value, left=None): return {name + '_righthand': value, name + '_lefthand': left or value}
save('models/item/tracker.json', {'textures': TEX, 'elements': puck(), 'display': {
    'ground': {'translation': [0, 3, 0], 'scale': [.6] * 3}, 'fixed': {'translation': [0, 2, 0], 'scale': [.9] * 3}, 'head': {'translation': [0, 14, 0]},
    **both('thirdperson', {'rotation': [72, 0, 0], 'translation': [0, 3.6, 4], 'scale': [.72] * 3}),
    **both('firstperson', {'rotation': [6, -20, 0], 'translation': [.2, 5.6, -2], 'scale': [.62] * 3}, {'rotation': [6, 20, 0], 'translation': [.2, 5.6, -2], 'scale': [.62] * 3})}})
save('models/item/tracker_icon.json', {'textures': TEX, 'elements': puck(), 'gui_light': 'side', 'display': {'gui': {'rotation': [26, 0, 0], 'translation': [0, 6.0, 0], 'scale': [1.62] * 3}}})
holo = lambda model, **kw: {'type': 'minecraft:composite', 'models': [{'type': 'minecraft:model', 'model': model}, {'type': 'minecraft:special', 'base': model, 'model': {'type': 'spacebounty:hologram', **kw}}]}
save('items/tracker.json', {'model': {'type': 'minecraft:select', 'property': 'minecraft:display_context', 'cases': [{'when': 'gui', 'model': holo('spacebounty:item/tracker_icon', bust=True, height=2.0)}], 'fallback': holo('spacebounty:item/tracker', height=2.0)}})

# ---------- La plaque : une carte de métal, un écran ambre avec le visage, un anneau ----------
f = 8.45  # la face avant
tag = [box(4, .5, 7.55, 12, 13.1, f, 'light'), box(3.5, 1, 7.56, 12.5, 12.6, f - .01, 'light'), box(3.4, 1.6, 7.7, 12.6, 12, 8.3, 'steel'),
       box(4.4, 1.3, f, 11.6, 10.6, f + .12, 'dark'), box(5, 4.4, f + .1, 11, 10.2, f + .22, 'amber'), box(5.25, 4.65, f + .2, 10.75, 9.95, f + .28, 'black'),
       box(5, 3.2, f + .1, 11, 3.7, f + .2, 'light'), box(5, 2, f + .1, 8.6, 2.5, f + .2, 'steel'), box(9.4, 1.9, f + .1, 11, 2.7, f + .2, 'amber'),
       box(6.3, 11.3, 7.5, 9.7, 12.3, 8.5, 'black')]
tag += [box(6.4, 11.6, 7.72, 6.95, 14.7, 8.28, 'steel'), box(9.05, 11.6, 7.72, 9.6, 14.7, 8.28, 'steel'), box(6.9, 14.6, 7.72, 9.1, 15.15, 8.28, 'steel'), box(6.65, 14.3, 7.74, 7.2, 14.95, 8.26, 'steel'), box(8.8, 14.3, 7.74, 9.35, 14.95, 8.26, 'steel')]
x = 4.8
for w in (.5, .25, .8, .25, .5, .25, .25, .8, .5, .25): tag.append(box(x, 2, 7.45, x + w, 5, 7.56, 'black')); x += w + .28
tag.append(box(4.8, 6.4, 7.45, 11.2, 10.4, 7.56, 'dark')); tag.append(box(7, 7.4, 7.38, 9, 9.4, 7.5, 'amber'))
save('models/item/tag.json', {'textures': TEX, 'elements': tag, 'gui_light': 'front', 'display': {
    'gui': {'rotation': [8, -20, 0], 'translation': [0, .1, 0], 'scale': [1.06] * 3}, 'ground': {'translation': [0, 3, 0], 'scale': [.6] * 3}, 'fixed': {'rotation': [0, 180, 0], 'scale': [1] * 3}, 'head': {'translation': [0, 12, 0]},
    **both('thirdperson', {'rotation': [60, 0, 0], 'translation': [0, 3, 1], 'scale': [.45] * 3}),
    **both('firstperson', {'rotation': [2, -14, 4], 'translation': [1.2, 3.4, -1.4], 'scale': [.5] * 3}, {'rotation': [2, 14, -4], 'translation': [1.2, 3.4, -1.4], 'scale': [.5] * 3})}})
save('items/tag.json', {'model': {'type': 'minecraft:composite', 'models': [{'type': 'minecraft:model', 'model': 'spacebounty:item/tag'}, {'type': 'minecraft:special', 'base': 'spacebounty:item/tag', 'model': {'type': 'spacebounty:portrait'}}]}})
if os.path.exists(A + 'textures/item/tag.png'): os.remove(A + 'textures/item/tag.png')

# ---------- Interface ----------
AMBER = (255, 176, 0)
def gui(name, im): os.makedirs(A + 'textures/gui', exist_ok=True); im.save(A + 'textures/gui/' + name + '.png')
def ring(im, r, w, color, step=0):
    c = (im.width - 1) / 2
    for y in range(im.height):
        for x in range(im.width):
            d = math.hypot(x - c, y - c)
            if r - w < d <= r and (not step or int(math.degrees(math.atan2(y - c, x - c)) + 360) // step % 2): im.putpixel((x, y), color)
im = Image.new('RGBA', (44, 44)); ring(im, 21.6, 21.6, (18, 20, 23, 255)); ring(im, 21.6, 1.2, (89, 97, 107, 255)); ring(im, 14, 1, (62, 69, 79, 255)); ring(im, 7, 1, (62, 69, 79, 255))
gui('radar', im)
im = Image.new('RGBA', (64, 64)); ring(im, 31.5, 31.5, (255, 255, 255, 120)); ring(im, 31.5, 3, (255, 255, 255, 255)); gui('zone', im)
im = Image.new('RGBA', (9, 9))
for y, r in enumerate(('....#....', '....#....', '...###...', '...###...', '..#####..', '..#####..', '.#######.', '.###.###.', '.#.....#.')):
    for x, ch in enumerate(r):
        if ch == '#': im.putpixel((x, y), (255, 255, 255, 255))
gui('arrow', im)
im = Image.new('RGBA', (96, 24))  # le socle de l'hologramme, vu de biais
for y in range(24):
    for x in range(96):
        d = math.hypot((x - 47.5) / 47.5, (y - 11.5) / 11.5)
        if d <= 1:
            c = (33, 37, 43, 255) if d < .9 else (89, 97, 107, 255)
            if .62 < d < .72: c = (84, 185, 255, 255)
            elif d <= .62: c = (30, 58, 82, 255) if d > .3 else (84, 185, 255, 200)
            im.putpixel((x, y), c)
gui('stage', im)
def target(size, scale, color):  # une mire, tracée en grand puis réduite
    k = 8; im = Image.new('RGBA', (size * k,) * 2); d = ImageDraw.Draw(im); c = size * k / 2; r = c * scale; w = max(1, round(r * .16))
    d.ellipse((c - r, c - r, c + r, c + r), outline=color, width=w)
    for a in range(4):
        dx, dy = ((1, 0), (0, 1), (-1, 0), (0, -1))[a]; p, q = r * .55, r * 1.28
        x0, x1 = sorted((c + dx * p, c + dx * q)); y0, y1 = sorted((c + dy * p, c + dy * q))
        d.rectangle((x0 - w / 2 * abs(dy), y0 - w / 2 * abs(dx), x1 + w / 2 * abs(dy), y1 + w / 2 * abs(dx)), fill=color)
    d.ellipse((c - w * .8, c - w * .8, c + w * .8, c + w * .8), fill=color)
    return im.resize((size, size), Image.LANCZOS)
gui('target', target(64, .74, (255, 255, 255, 255)))
# icon.png est le logo dessiné par l'auteur : ne pas le générer ici.
