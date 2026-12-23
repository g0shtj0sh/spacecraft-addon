"""Éléments communs et menus : boutons, champs, onglets, infobulles, notifications, icônes, fonds.
sprites() rend {chemin sous gui/sprites : image} ; fonds() rend {chemin sous gui : image} ; META = bords nine-slice à nous."""
import math
from base import *
import conteneurs as K

T0 = (0, 0, 0, 0)
S, META = {}, {}
OK, KO = '#5ee37a', '#ff5a4a'
GRIS = '#7d90b2'


def nine(nom, w, h, bord, **k):
    META[nom] = {'gui': {'scaling': {'type': 'nine_slice', 'width': w, 'height': h, 'border': bord, **k}}}


def alpha(c, a):
    return rgb(c) + (a,)


def contour(t, pts, fond, clair=None, bord=INK):
    pts = set(pts)
    for a, b in pts:
        t.p([q for q in ((a + 1, b), (a - 1, b), (a, b + 1), (a, b - 1)) if q not in pts], bord)
    t.p(pts, fond)
    if clair:
        t.p([q for q in pts if (q[0], q[1] - 1) not in pts], clair)


def motif(t, x, y, lignes, fond, clair=None, bord=INK):
    contour(t, [(x + i, y + j) for j, l in enumerate(lignes) for i, c in enumerate(l) if c == 'x'], fond, clair, bord)


def sprite(w, h, *dessins):
    t = Toile(w, h)
    for f in dessins:
        f(t)
    return t.im


# ------------------------------------------------ boutons
def bouton(w, h, etat):
    t = Toile(w, h)
    f, c, s = {'': ('#1b3262', LINE2, '#13254d'), 'on': ('#28509a', ORANGE, '#1b3f73'), 'off': ('#101a30', '#2a3a5c', '#0c1426')}[etat]
    t.cran(0, 0, w, h, INK)
    t.cran(1, 1, w - 2, h - 2, c)
    t.r(2, 2, w - 4, h - 4, f)
    if etat != 'off':
        t.r(2, 2, w - 4, 1, '#2c4f8e' if etat == '' else '#4a7fd0')
        t.r(2, h - 4, w - 4, 2, s)
        o = ORANGE if etat == '' else ORANGE2
        for x in (1, w - 4):
            t.r(x, h - 2, 3, 1, o)
        t.r(1, h - 4, 1, 3, o)
        t.r(w - 2, h - 4, 1, 3, o)
    if etat == 'on':
        for x, y in ((1, 1), (w - 4, 1)):
            t.r(x, y, 3, 1, ORANGE2)
    return t


ETATS = (('', ''), ('_highlighted', 'on'), ('_disabled', 'off'))
for fam in ('widget', 'friends'):
    for suf, e in ETATS:
        S[f'{fam}/button{suf}'] = bouton(200, 20, e).im
        nine(f'{fam}/button{suf}', 200, 20, 5)

for suf, on in (('', False), ('_highlighted', True)):
    # glissière
    t = Toile(200, 20)
    t.cran(0, 0, 200, 20, INK)
    t.cran(1, 1, 198, 18, ORANGE if on else LINE)
    t.r(2, 2, 196, 16, '#0a1630')
    S['widget/slider' + suf] = t.im
    nine('widget/slider' + suf, 200, 20, 3)
    t = Toile(8, 20)
    t.cran(0, 0, 8, 20, INK)
    # milieu sombre : le jeu écrit la valeur en blanc par-dessus
    t.r(1, 1, 6, 18, ORANGE2 if on else ORANGE)
    t.r(2, 4, 4, 12, '#5a3208')
    t.r(1, 1, 6, 1, '#ffffff' if on else ORANGE2)
    t.r(1, 18, 6, 1, ORANGE3)
    S['widget/slider_handle' + suf] = t.im
    nine('widget/slider_handle' + suf, 8, 20, {'left': 3, 'top': 4, 'right': 3, 'bottom': 4})
    # champ de texte
    t = Toile(200, 20)
    t.r(0, 0, 200, 20, ORANGE if on else LINE2)
    t.r(1, 1, 198, 18, '#071224')
    S['widget/text_field' + suf] = t.im
    nine('widget/text_field' + suf, 200, 20, 1)
    # case à cocher
    for coche in (False, True):
        t = Toile(20, 20)
        t.cran(0, 0, 20, 20, INK)
        t.cran(1, 1, 18, 18, ORANGE if on else LINE2)
        t.r(3, 3, 14, 14, INK)
        t.r(4, 4, 12, 12, '#0a1a2c')
        if coche:
            t.r(4, 4, 12, 12, '#17406e')
            motif(t, 5, 6, ['........xx', '.......xx.', 'xx....xx..', '.xx..xx...', '..xxxx....', '...xx.....'], ORANGE2, '#ffffff')
        S['widget/checkbox' + ('_selected' if coche else '') + suf] = t.im
    # croix de fermeture
    t = Toile(14, 14)
    t.boite(0, 0, 14, 14, '#c4441a' if on else '#7a2a24', '#ffb08a' if on else '#b0564a', '#4b1a16')
    for i in range(6):
        t.p([(4 + i, 4 + i), (9 - i, 4 + i)], '#ffffff')
        if i < 5:
            t.p([(5 + i, 4 + i), (8 - i, 4 + i)], '#ffffff')
    S['widget/cross_button' + suf] = t.im
    # pages de la tablette (fond clair)
    for sens in ('forward', 'backward'):
        t = Toile(23, 13)
        motif(t, 4, 3, ['..........xx...', '..........xxx..', 'xxxxxxxxxxxxxx.', 'xxxxxxxxxxxxxxx', 'xxxxxxxxxxxxxx.', '..........xxx..', '..........xx...'],
              ORANGE if on else '#3a6cc0', ORANGE2 if on else '#7fb0ff')
        S[f'widget/page_{sens}{suf}'] = t.im if sens == 'forward' else t.im.transpose(Image.FLIP_LEFT_RIGHT)

t = Toile(200, 20)
t.r(0, 0, 200, 20, MINT)
t.r(1, 1, 198, 18, '#e8eef8')
S['widget/preedit'] = t.im
nine('widget/preedit', 200, 20, 1)
t = Toile(6, 32)
t.r(0, 0, 6, 32, INK)
t.r(1, 1, 4, 30, ORANGE3)
t.r(1, 1, 3, 29, ORANGE)
t.r(1, 1, 3, 1, ORANGE2)
S['widget/scroller'] = t.im
nine('widget/scroller', 6, 32, 2)
t = Toile(6, 32)
t.r(0, 0, 6, 32, LINE)
t.r(1, 0, 4, 32, '#071224')
S['widget/scroller_background'] = t.im
nine('widget/scroller_background', 6, 32, 1)


def cadenas(t, ouvert, gris):
    a, b, o = ('#4d5f80', '#3b4a67', '#5b6e92') if gris else ('#d9e4f7', '#7d90b2', ORANGE)
    arc = ['..xxxx..', '.xx..xx.', '.x....x.', '.x....x.', '.x....x.'] if not ouvert else ['..xxxx..', '.xx..xx.', '.x....x.', '.x......', '.x......']
    motif(t, 6 if not ouvert else 8, 3, arc if not ouvert else [l[::-1] for l in arc], a, None)
    motif(t, 5, 9, ['xxxxxxxxxx'] * 7, o, ORANGE2 if not gris else None)
    t.r(9, 11, 2, 3, INK)


def alerte(t, gris=False, dx=0, dy=0):
    motif(t, 4 + dx, 4 + dy, ['.....xx.....', '....xxxx....', '....xxxx....', '...xxxxxx...', '...xxxxxx...', '..xxxxxxxx..', '..xxxxxxxx..', '.xxxxxxxxxx.', '.xxxxxxxxxx.', 'xxxxxxxxxxxx', 'xxxxxxxxxxxx'],
          '#4d5f80' if gris else YELLOW, None if gris else '#fff2b0')
    t.r(9 + dx, 7 + dy, 2, 5, INK)
    t.r(9 + dx, 13 + dy, 2, 1, INK)


BULLE_CHAT = ['.xxxxxxxxxx.', 'xxxxxxxxxxxx', 'xxxxxxxxxxxx', 'xxxxxxxxxxxx', 'xxxxxxxxxxxx', 'xxxxxxxxxxxx', '.xxxxxxxxxx.', '..xxx.......', '..xx........', '..x.........']


def discussion(t, x=4, y=5, barre=False):
    motif(t, x, y, BULLE_CHAT, '#8be8fa', '#ffffff')
    t.r(x + 2, y + 2, 8, 1, '#1787b0')
    t.r(x + 2, y + 4, 6, 1, '#1787b0')
    if barre:
        t.l(x - 1, y - 1, x + 12, y + 11, INK, 3)
        t.l(x - 1, y - 1, x + 12, y + 11, KO, 1)


for suf, e in ETATS:
    for n, o in (('locked', False), ('unlocked', True)):
        t = bouton(20, 20, e)
        cadenas(t, o, e == 'off')
        S[f'widget/{n}_button{suf}'] = t.im
    for n in ('dialog/warning_button', 'social_interactions/report_button'):
        t = bouton(20, 20, e)
        alerte(t, e == 'off', 0, -1)
        S[n + suf] = t.im
    if e != 'off':
        for n, b in (('mute', False), ('unmute', True)):
            t = bouton(20, 20, e)
            discussion(t, 4, 5, b)
            S[f'social_interactions/{n}_button{suf}'] = t.im

t = Toile(80, 80)
panneau(t, 80, 80)
t.d.rectangle((3, 3, 76, 76), fill=T0)
t.r(3, 3, 74, 1, INK); t.r(3, 76, 74, 1, INK); t.r(3, 3, 1, 74, INK); t.r(76, 3, 1, 74, INK)
for x in (2, 70):
    for y in (1, 78):
        t.r(x, y, 8, 1, ORANGE)
S['widget/slot_frame'] = t.im

# onglets de menu (création de monde, progrès…) : texte blanc du jeu
for sel in (False, True):
    for on in (False, True):
        t = Toile(130, 24)
        y = 0 if sel else 4
        t.r(0, y, 130, 24 - y, INK)
        c = ORANGE if sel else (CYAN2 if on else LINE2)
        t.r(1, y + 1, 128, 23 - y, c if on or sel else LINE)
        t.r(1, y + 1, 128, 2 if sel else 1, ORANGE2 if sel and on else c)
        t.r(2, y + (3 if sel else 2), 126, 24, HULL2 if sel else ('#1b3262' if on else '#0c1a36'))
        if not sel:
            t.r(0, 23, 130, 1, LINE2)
        S['widget/tab' + ('_selected' if sel else '') + ('_highlighted' if on else '')] = t.im
        nine('widget/tab' + ('_selected' if sel else '') + ('_highlighted' if on else ''), 130, 24, {'left': 2, 'top': 4 if sel else 6, 'right': 2, 'bottom': 0 if sel else 1})


# ------------------------------------------------ panneaux extensibles
def cadre(w, h, clair=False, fond=None, b=3):
    """Panneau à coins crantés dont l'intérieur est uni (nine-slice)."""
    t = Toile(w, h)
    t.cran(0, 0, w, h, INK)
    t.cran(1, 1, w - 2, h - 2, LINE2)
    t.r(2, 2, w - 4, h - 4, fond or (HULL if not clair else '#dfe9f7'))
    for x, y in ((1, 1), (w - 3, 1), (1, h - 2), (w - 3, h - 2)):
        t.r(x, y, 2, 1, ORANGE)
    for x in (1, w - 2):
        t.r(x, 1, 1, 2, ORANGE)
        t.r(x, h - 3, 1, 2, ORANGE)
    return t


for n in ('social_interactions/background', 'friends/background'):
    t = cadre(236, 34)
    t.r(6, 6, 224, 22, INK)
    t.r(7, 7, 222, 20, '#0a1630')
    S[n] = t.im
    nine(n, 236, 34, 8)
for n in ('popup/background', 'friends/background_dark'):
    t = cadre(236, 34, fond='#0c1a36')
    S[n] = t.im
    nine(n, 236, 34, 6)

# infobulle : même zone utile que le jeu (8 -> 92)
t = Toile(100, 100)
t.d.rectangle((9, 8, 90, 91), fill=alpha('#081430', 242))
t.d.rectangle((8, 9, 91, 90), fill=alpha('#081430', 242))
S['tooltip/background'] = t.im
nine('tooltip/background', 100, 100, 9)
t = Toile(100, 100)
t.d.rectangle((9, 9, 90, 90), outline=alpha(LINE2, 255))
for x, y, w, h in ((9, 9, 4, 1), (9, 9, 1, 4), (87, 9, 4, 1), (90, 9, 1, 4), (9, 90, 4, 1), (9, 87, 1, 4), (87, 90, 4, 1), (90, 87, 1, 4)):
    t.r(x, y, w, h, ORANGE)
S['tooltip/frame'] = t.im
nine('tooltip/frame', 100, 100, 13)

# ------------------------------------------------ notifications
t = cadre(160, 32, fond='#0c1a36')
t.r(4, 4, 24, 24, INK)
t.r(5, 5, 22, 22, ORANGE)
t.r(6, 6, 20, 20, '#1b3262')
S['toast/advancement'] = t.im
t = cadre(160, 32, True)
t.r(3, 3, 24, 26, '#9db8dd')
t.r(4, 4, 22, 24, '#b9cdea')
S['toast/recipe'] = t.im
for n, cl, b in (('toast/tutorial', True, 4), ('toast/now_playing', False, 4), ('friends/toast_background', False, 4)):
    S[n] = cadre(160, 32, cl, None if cl else '#0c1a36').im
    nine(n, 160, 32, b)
t = cadre(160, 64, fond='#0c1a36')
t.r(4, 5, 10, 22, INK)
t.r(5, 6, 8, 20, ORANGE)
t.r(8, 9, 2, 9, INK)
t.r(8, 20, 2, 3, INK)
S['toast/system'] = t.im
nine('toast/system', 160, 64, {'left': 17, 'top': 30, 'right': 4, 'bottom': 4})


def souris(t, droite=False):
    t.r(9, 0, 1, 3, GRIS)
    motif(t, 6, 4, ['..xxxx..', '.xxxxxx.', 'xxxxxxxx', 'xxxxxxxx', 'xxxxxxxx', 'xxxxxxxx', 'xxxxxxxx', 'xxxxxxxx', 'xxxxxxxx', 'xxxxxxxx', 'xxxxxxxx', '.xxxxxx.', '..xxxx..'], '#e8eef8', '#ffffff')
    t.r(6, 9, 8, 1, INK)
    t.r(9, 5, 2, 4, INK)
    t.r(9, 6, 1, 2, ORANGE)
    if droite:
        t.r(11, 5, 1, 4, ORANGE); t.r(12, 6, 2, 3, ORANGE); t.r(12, 5, 1, 1, ORANGE)


S['toast/mouse'] = sprite(20, 20, souris)
S['toast/right_click'] = sprite(20, 20, lambda t: souris(t, True))
t = Toile(20, 20)
for x, y, on in ((7, 3, 1), (1, 10, 0), (7, 10, 0), (13, 10, 0)):
    t.boite(x, y, 6, 6, ORANGE if on else '#e8eef8', ORANGE2 if on else '#ffffff', '#7d90b2')
S['toast/movement_keys'] = t.im
t = Toile(20, 20); livre(t, 0, 1); S['toast/recipe_book'] = t.im
S['toast/social_interactions'] = sprite(20, 20, lambda t: discussion(t, 4, 4))
S['pause_menu/social_interactions'] = S['toast/social_interactions']
t = Toile(20, 20)
motif(t, 3, 2, ['....xxxxxx....', '..xxxxxxxxxx..', '.xxxxxxxxxxxx.', '.xxxxxxxxxxxx.', 'xxxxxxxxxxxxxx', 'xxxxxxxxxxxxxx', '.xxxxxxxxxxxx.', '..xxxxxxxxxx..'], '#2fae5a', '#7fe08a')
motif(t, 9, 11, ['xx'] * 7, '#96581c', None)
t.p([(6, 6), (11, 5), (13, 8), (8, 8), (5, 7)], '#1a7a3c')
S['toast/tree'] = t.im
t = Toile(20, 20)
t.cran(2, 2, 16, 16, INK)
for i in range(4):
    t.r(3, 3 + i * 4, 14, 3, '#d99a4e'); t.r(3, 3 + i * 4, 14, 1, '#ffc98a')
    t.r(6 + (i % 2) * 6, 3 + i * 4, 1, 3, '#96581c')
S['toast/wooden_planks'] = t.im


# ------------------------------------------------ flèches de listes
def triangle(w, h, sens, on, zone):
    """Flèche pleine dans la zone (x, y, l, h) d'origine."""
    t = Toile(w, h)
    x, y, a, b = zone
    pts = []
    for j in range(b - 2):
        for i in range(a - 2):
            u, v = (i + .5) / (a - 2), (j + .5) / (b - 2)
            ok = {'droite': abs(v - .5) * 2 <= 1 - u + .06, 'gauche': abs(v - .5) * 2 <= u + .06, 'haut': abs(u - .5) * 2 <= v + .12, 'bas': abs(u - .5) * 2 <= 1 - v + .12}[sens]
            if ok:
                pts.append((x + 1 + i, y + 1 + j))
    contour(t, pts, ORANGE if on else '#b9c8e2', ORANGE2 if on else '#ffffff')
    return t.im


def exclamation(t, x, y, c, clair):
    t.cran(x, y, 6, 22, INK)
    t.r(x + 1, y + 1, 4, 13, c); t.r(x + 1, y + 1, 2, 13, clair)
    t.r(x + 1, y + 17, 4, 4, c); t.r(x + 1, y + 17, 2, 2, clair)


for suf, on in (('', False), ('_highlighted', True)):
    S['server_list/join' + suf] = S['world_list/marked_join' + suf] = triangle(32, 32, 'droite', on, (16, 5, 14, 22))
    S['world_list/join' + suf] = S['transferable_list/select' + suf] = triangle(32, 32, 'droite', on, (10, 5, 14, 22))
    S['transferable_list/unselect' + suf] = triangle(32, 32, 'gauche', on, (2, 5, 14, 22))
    for n, x in (('server_list', 3), ('transferable_list', 18)):
        S[f'{n}/move_up{suf}'] = triangle(32, 32, 'haut', on, (x, 5, 11, 7))
        S[f'{n}/move_down{suf}'] = triangle(32, 32, 'bas', on, (x, 20, 11, 7))
    S['recipe_book/page_forward' + suf] = triangle(12, 17, 'droite', on, (0, 0, 11, 17))
    S['recipe_book/page_backward' + suf] = triangle(12, 17, 'gauche', on, (1, 0, 11, 17))
    S['world_list/error' + suf] = sprite(32, 32, lambda t: exclamation(t, 6, 5, KO if on else '#c4303a', '#ffd0c0' if on else '#ff8a7a'))
    S['world_list/warning' + suf] = sprite(32, 32, lambda t: exclamation(t, 6, 5, YELLOW if on else ORANGE, '#ffffff' if on else ORANGE2))
    # accepter / refuser
    for fam in ('pending_invite', 'friends'):
        S[f'{fam}/accept{suf}'] = sprite(18, 18, lambda t: motif(t, 3, 4, ['.........xx', '........xxx', 'xx.....xxx.', 'xxx...xxx..', '.xxx.xxx...', '..xxxxx....', '...xxx.....', '....x......'], '#b8ffd0' if on else OK, '#ffffff'))
        S[f'{fam}/reject{suf}'] = sprite(18, 18, lambda t: motif(t, 4, 3, ['xx......xx', 'xxx....xxx', '.xxx..xxx.', '..xxxxxx..', '...xxxx...', '...xxxx...', '..xxxxxx..', '.xxx..xxx.', 'xxx....xxx', 'xx......xx'], '#ffb0a0' if on else KO, '#ffffff'))
S['spectator/scroll_left'] = triangle(16, 16, 'gauche', False, (1, 2, 7, 11))
S['spectator/scroll_right'] = triangle(16, 16, 'droite', False, (8, 2, 7, 11))
S['statistics/sort_up'] = triangle(18, 18, 'haut', True, (4, 5, 11, 7))
S['statistics/sort_down'] = triangle(18, 18, 'bas', True, (4, 6, 11, 7))


# ------------------------------------------------ signal, nombres, états
def barres(n, c, croix=False, une=False):
    t = Toile(10, 8)
    for i in range(5):
        h = 3 + i
        on = (i == n - 1) if une else i < n
        t.r(i * 2, 8 - h, 1, h, c if on else '#3a4a6e')
    if croix:
        for i in range(6):
            t.p([(2 + i, 1 + i), (7 - i, 1 + i)], KO)
    return t.im


C5 = [KO, ORANGE, YELLOW, OK, OK]
for i in range(1, 6):
    S[f'icon/ping_{i}'] = S[f'server_list/ping_{i}'] = barres(i, C5[i - 1])
    S[f'server_list/pinging_{i}'] = barres(i, CYAN, une=True)
S['icon/ping_unknown'] = S['server_list/incompatible'] = S['server_list/unreachable'] = barres(0, KO, True)
CH = {'1': ['.x', 'xx', '.x', '.x'], '2': ['xx.', '..x', '.x.', 'xxx'], '3': ['xxx', '.xx', '..x', 'xx.'], '4': ['x.x', 'x.x', 'xxx', '..x'], '5': ['xxx', 'xx.', '..x', 'xx.'], 'more': ['.x.', 'xxx', '.x.']}
for n, l in CH.items():
    t = Toile(8, 8)
    t.cran(0, 0, 8, 8, INK); t.cran(1, 0, 6, 7, ORANGE)
    t.dessin(3 if n == '1' else 2, 2, l, {'x': INK})
    S['notification/' + n] = t.im
t = Toile(10, 10)
t.cran(0, 0, 10, 10, INK); t.cran(1, 1, 8, 8, ORANGE); t.r(4, 2, 2, 4, INK); t.r(4, 7, 2, 1, INK)
S['icon/unseen_notification'] = t.im


def feu(allume):
    t = Toile(10, 28)
    t.cran(0, 0, 10, 28, INK); t.cran(1, 1, 8, 26, LINE2); t.r(2, 2, 6, 24, '#071224')
    for i, c in enumerate((OK, YELLOW, KO)):
        on = allume == i
        t.cran(2, 2 + i * 8 + (1 if i else 0), 6, 6, c if on else '#1b3262')
        if on:
            t.p([(4, 4 + i * 8 + (1 if i else 0))], '#ffffff')
    return t.im


S['realm_status/open'], S['realm_status/closed'], S['realm_status/expired'] = feu(0), feu(2), feu(9)
im = Image.new('RGBA', (10, 56)); im.paste(feu(1), (0, 0)); im.paste(feu(9), (0, 28)); S['realm_status/expires_soon'] = im

# ------------------------------------------------ petites icônes
GLOBE = ['...xxxxx...', '..xxxxxxx..', '.xxxxxxxxx.', 'xxxxxxxxxxx', 'xxxxxxxxxxx', 'xxxxxxxxxxx', 'xxxxxxxxxxx', 'xxxxxxxxxxx', '.xxxxxxxxx.', '..xxxxxxx..', '...xxxxx...']
TERRES = ['...........', '....xxx....', '..xxxx.....', '.xxxx...xx.', '..xx...xxx.', '.......xxx.', '..xx...xx..', '..xxx......', '...xx...x..', '...x.......', '...........']


def globe(t, x, y, on=False, n=11):
    motif(t, x, y, GLOBE, CYAN if on else '#1787d0', '#d6f8ff' if on else CYAN2)
    t.dessin(x, y, TERRES, {'x': '#b8ffd0' if on else OK})


PERSO = ['...xxx...', '...xxx...', '...xxx...', '.........', '.xxxxxxx.', 'x.xxxxx.x', 'x.xxxxx.x', '..xxxxx..', '..xx.xx..', '..xx.xx..', '..xx.xx..']


def icone(nom, w, h, f):
    S[nom] = sprite(w, h, f)


icone('icon/accessibility', 15, 15, lambda t: motif(t, 3, 2, ['...xxx...', '...xxx...', 'xx.....xx', '.xxxxxxx.', '...xxx...', '...xxx...', '..xx.xx..', '..x...x..', '.xx...xx.'], '#e8eef8', '#ffffff'))
icone('icon/language', 15, 15, lambda t: globe(t, 2, 2))
icone('icon/link', 15, 15, lambda t: globe(t, 2, 2))
icone('icon/link_highlighted', 15, 15, lambda t: globe(t, 2, 2, True))


def cle_info(t):
    t.boite(0, 0, 20, 20, '#1787b0', CYAN2, '#0f5c80')
    t.r(9, 4, 3, 3, '#ffffff'); t.r(8, 8, 4, 1, '#ffffff'); t.r(9, 8, 3, 7, '#ffffff'); t.r(8, 14, 5, 2, '#ffffff')


icone('icon/info', 20, 20, cle_info)


def enveloppe(t, x, y, w, h, c='#dfe9f7'):
    t.boite(x, y, w, h, c, '#ffffff', '#9db8dd')
    for i in range((w - 4) // 2):
        j = min(i * (h - 5) // ((w - 4) // 2) + 1, h - 4)
        t.p([(x + 2 + i, y + 1 + j), (x + w - 3 - i, y + 1 + j)], '#3a5da3')
    t.r(x + w // 2 - 1, y + h // 2 - 1, 2, 2, ORANGE)


icone('icon/invite', 14, 14, lambda t: enveloppe(t, 0, 1, 14, 12))
icone('icon/draft_report', 15, 15, lambda t: enveloppe(t, 0, 0, 15, 12, '#ffe9c4'))
icone('friends/send_request', 15, 15, lambda t: enveloppe(t, 0, 1, 14, 12))


def journal(t):
    t.boite(0, 0, 14, 14, '#dfe9f7', '#ffffff', '#9db8dd')
    t.r(2, 3, 5, 5, ORANGE); t.r(8, 3, 4, 1, INK); t.r(8, 5, 4, 1, INK); t.r(8, 7, 4, 1, INK); t.r(2, 9, 10, 1, INK); t.r(2, 11, 8, 1, INK)


icone('icon/news', 14, 14, journal)
icone('icon/chat_modified', 9, 9, lambda t: t.dessin(0, 1, ['.xxxxxxx.', 'x..xxx..x', 'x.....x.x', 'x...xx..x', 'x.......x', '.xx.x.xx.', '....x....'], {'x': GRIS}))
icone('icon/checkmark', 9, 8, lambda t: motif(t, 1, 1, ['.....xx', '....xx.', 'x..xx..', 'xxxx...', '.xx....'], OK, '#d0ffd8'))


def loupe(t):
    motif(t, 3, 1, ['..xxx..', '.x...x.', 'x.....x', 'x.....x', 'x.....x', '.x...x.', '..xxx..'], '#d9e4f7')
    t.r(5, 3, 3, 3, '#1787b0'); t.p([(5, 3)], '#ffffff')
    motif(t, 1, 8, ['..x', '.x.', 'x..'], ORANGE)


icone('icon/search', 12, 12, loupe)


def tv(t, on):
    motif(t, 3, 4, ['xxxxxxxxx'] * 7, '#4d5f80')
    t.r(4, 5, 7, 5, '#0a1a2c'); t.dessin(5, 5, ['x....', 'xxx..', 'xxxxx', 'xxx..', 'x....'], {'x': ORANGE2 if on else ORANGE})
    t.p([(5, 2), (6, 3), (9, 2), (8, 3)], GRIS)


icone('icon/video_link', 15, 15, lambda t: tv(t, False))
icone('icon/video_link_highlighted', 15, 15, lambda t: tv(t, True))


def nouveau_royaume(t):
    for a in range(0, 360, 30):
        for r in (12, 13, 14):
            x, y = 20 + round(r * 1.02 * math.cos(math.radians(a))), 10 + round(r * .62 * math.sin(math.radians(a)))
            t.p([(x, y)], ORANGE2)
    globe(t, 15, 4)


icone('icon/new_realm', 40, 20, nouveau_royaume)
im = Image.new('RGBA', (8, 48))
for i in range(6):
    t = Toile(8, 8)
    motif(t, 1, 1, ['..xx..', '.xxxx.', 'xxxxxx', 'xxxxxx', '.xxxx.', '..xx..'], ['#2fe0b8', '#7ff0d8', '#ffffff', '#7ff0d8', '#2fe0b8', '#17a287'][i], '#ffffff')
    im.paste(t.im, (0, 8 * i))
S['icon/trial_available'] = im
im = Image.new('RGBA', (16, 128))
for k in range(8):
    t = Toile(16, 16)
    for n in range(3):
        x, y = 1 + n * 5, 4 + round(2 * math.sin((k + n * 2) * math.pi / 4))
        t.r(x + 2, y, 1, 6, '#c8c8c8'); t.p([(x + 3, y + 1), (x + 3, y)], '#ffffff'); t.r(x, y + 6, 3, 2, '#ffffff')
    im.paste(t.im, (0, 16 * k))
S['icon/music_notes'] = im
im = Toile(5, 6)
for k in range(3):
    for i in range(3):
        im.p([(i * 2, k * 2), (i * 2, k * 2 + 1)], ORANGE if i == k else LINE2)
S['friends/loading'] = im.im

VISAGE = ['xxxxxxx', 'xxxxxxx', 'xxxxxxx', 'xxxxxxx', 'xxxxxxx', '.xxxxx.']


def casque(t, x, y, c='#e8eef8', verre='#1787b0'):
    """Tête d'astronaute de 9 x 9 contour compris."""
    motif(t, x + 1, y + 1, ['.xxxxx.', 'xxxxxxx', 'xxxxxxx', 'xxxxxxx', 'xxxxxxx', 'xxxxxxx', '.xxxxx.'], c, '#ffffff')
    t.r(x + 2, y + 3, 5, 3, verre); t.p([(x + 3, y + 3)], '#ffffff')


icone('friends/friends', 16, 16, lambda t: (casque(t, 6, 0, ORANGE), casque(t, 0, 6)))
icone('friends/cancel', 16, 16, lambda t: motif(t, 3, 3, ['xx......xx', 'xxx....xxx', '.xxx..xxx.', '..xxxxxx..', '...xxxx...', '...xxxx...', '..xxxxxx..', '.xxx..xxx.', 'xxx....xxx', 'xx......xx'], KO, '#ffb0a0'))
icone('friends/remove', 14, 13, lambda t: (casque(t, 0, 0), motif(t, 6, 9, ['xxxxxx', 'xxxxxx'], KO)))


def scene_amis(t):
    t.d.ellipse((74, 6, 112, 44), fill=INK); t.d.ellipse((75, 7, 111, 43), fill='#d9662a')
    for y, c in ((14, '#f0943c'), (22, '#ffc98a'), (30, '#b04a1c')):
        for x in range(76, 111):
            if (x - 93) ** 2 + (y - 25) ** 2 < 300:
                t.r(x, y, 1, 3, c)
    t.d.ellipse((66, 20, 120, 31), outline='#ffe0a0')
    t.etoiles((10, 2, 108, 30), 30, 5, ('#ffffff', '#8be8fa', ORANGE2))
    t.d.polygon([(8, 47), (8, 40), (30, 36), (60, 38), (90, 42), (119, 38), (119, 47)], fill=INK)
    t.d.polygon([(8, 47), (8, 41), (30, 37), (60, 39), (90, 43), (119, 39), (119, 47)], fill='#7d90b2')
    for x, c in ((28, '#e8eef8'), (44, ORANGE)):
        motif(t, x, 24, ['xxxxxxxxx', 'xxxxxxxxx', 'x.xxxxx.x', 'x.xxxxx.x', '..xxxxx..', '..xx.xx..', '..xx.xx..', '..xx.xx..', '.xxx.xxx.'], c)
        casque(t, x, 15, c)
        t.r(x + 3, 26, 3, 2, MINT)


icone('friends/illustrations_00', 128, 48, scene_amis)
t = Toile(32, 2); t.r(0, 0, 32, 1, LINE2); t.r(0, 1, 32, 1, INK); t.r(12, 0, 8, 1, ORANGE)
S['friends/list_separator_top'] = t.im


def insecte(t):
    motif(t, 3, 2, ['..xxx..', '.xxxxx.', 'xxxxxxx', 'xxxxxxx', 'xxxxxxx', 'xxxxxxx', 'xxxxxxx', '.xxxxx.', '..xxx..'], KO, '#ffb0a0')
    t.r(6, 4, 1, 7, INK); t.r(4, 2, 5, 1, INK)
    t.p([(1, 3), (2, 4), (11, 3), (10, 4), (0, 6), (1, 6), (12, 6), (11, 6), (1, 10), (2, 9), (11, 10), (10, 9), (4, 0), (8, 0), (5, 1), (7, 1)], GRIS)
    t.p([(4, 6), (8, 6), (5, 9), (8, 9)], INK)


icone('pause_menu/bug', 13, 13, insecte)


def signalement(t):
    casque(t, 0, 0)
    motif(t, 6, 5, ['...xx...', '..xxxx..', '..xxxx..', '.xxxxxx.', '.xxxxxx.', 'xxxxxxxx', 'xxxxxxxx', 'xxxxxxxx'], YELLOW, '#fff2b0')
    t.r(9, 7, 2, 3, INK); t.r(9, 11, 2, 1, INK)


icone('pause_menu/player_reporting', 15, 14, signalement)
COURONNE = ['x..x..x', 'xx.x.xx', 'xxxxxxx', 'xxxxxxx', 'xxxxxxx']
icone('player_list/make_operator', 8, 7, lambda t: t.dessin(0, 1, COURONNE, {'x': GRIS}))
icone('player_list/remove_operator', 8, 7, lambda t: (t.dessin(0, 1, COURONNE, {'x': ORANGE}), t.r(0, 5, 7, 1, ORANGE3), t.p([(3, 4)], CYAN)))
icone('player_list/remove_player', 8, 7, lambda t: [t.p([(i, i), (i + 1, i), (7 - i, i), (6 - i, i)], KO) for i in range(7)])

# spectateur
icone('spectator/close', 16, 16, lambda t: motif(t, 3, 3, ['xx......xx', 'xxx....xxx', '.xxx..xxx.', '..xxxxxx..', '...xxxx...', '...xxxx...', '..xxxxxx..', '.xxx..xxx.', 'xxx....xxx', 'xx......xx'], KO, '#ffb0a0'))
icone('spectator/teleport_to_player', 16, 16, lambda t: (motif(t, 2, 2, ['...xxxx...', '.xx....xx.', 'x........x', 'x........x', 'x........x', '.xx....xx.', '...xxxx...'], CYAN), casque(t, 5, 6)))
icone('spectator/teleport_to_team', 16, 16, lambda t: (casque(t, 0, 1, '#ff6b5e'), casque(t, 7, 1, '#6bb0ff'), casque(t, 4, 6, '#7fe08a')))


# statistiques
def outil(t, tete, c='#b9c8e2', manche=((3, 14), (11, 6)), dx=0, dy=0):
    (x0, y0), (x1, y1) = manche
    n = x1 - x0
    contour(t, [(x0 + i + dx, y0 - i + dy) for i in range(n + 1)] + [(x0 + i + 1 + dx, y0 - i + dy) for i in range(n)], '#96581c', '#d99a4e')
    contour(t, [(x + dx, y + dy) for x, y in tete], c, '#ffffff')


PIOCHE = [(x, y) for j, l in enumerate(['.xxxxx....', 'xxxxxxxx..', '.....xxxx.', '......xxx.', '.......xxx', '.......xxx', '........xx', '........xx', '........x.']) for x, y in [(6 + i, 2 + j) for i, c in enumerate(l) if c == 'x']]
icone('statistics/block_mined', 18, 18, lambda t: outil(t, [(x - 1, y + 1) for x, y in PIOCHE], CYAN))
t = Toile(18, 18); case(t, 0, 0); S['statistics/header'] = t.im
icone('statistics/item_broken', 18, 18, lambda t: (outil(t, [(3, 4), (4, 4), (5, 4), (3, 5), (4, 5), (5, 5), (6, 5), (4, 6), (5, 6)], manche=((5, 13), (8, 10))), outil(t, [(12, 9), (13, 9), (13, 8), (14, 8), (14, 9), (13, 10), (14, 10), (12, 10)], KO, manche=((10, 13), (12, 11)))))
icone('statistics/item_crafted', 18, 18, lambda t: (motif(t, 4, 3, ['xxxxxxxxxx', 'xxxxxxxxxx', '.xxxxxxxx.'], '#b9c8e2', '#ffffff'), motif(t, 6, 8, ['.xxxx.', '.xxxx.', 'xxxxxx', 'xxxxxx'], GRIS), t.chantier(5, 13, 8, 2, ORANGE, INK, 2)))


def caisse(t, x, y, c=ORANGE):
    t.boite(x, y, 11, 9, c, ORANGE2, ORANGE3)
    t.r(x + 5, y + 2, 1, 5, INK); t.r(x + 2, y + 4, 7, 1, INK)


icone('statistics/item_dropped', 18, 18, lambda t: (caisse(t, 4, 8), motif(t, 7, 2, ['.xxx.', '.xxx.', '..x..'], KO)))
icone('statistics/item_picked_up', 18, 18, lambda t: (caisse(t, 4, 8), motif(t, 7, 2, ['..x..', '.xxx.', 'xxxxx'], OK)))
icone('statistics/item_used', 18, 18, lambda t: (motif(t, 5, 4, ['..x.x.x.', '..x.x.x.', '..xxxxxx', 'x.xxxxxx', 'xxxxxxxx', '.xxxxxxx', '..xxxxx.', '..xxxxx.', '..xxxxx.'], '#ffe9c4', '#ffffff')))

# ------------------------------------------------ livre de recettes
for suf, on in (('', False), ('_highlighted', True)):
    t = Toile(20, 18); livre(t, 0, 0)
    if on:
        t.d.rectangle((1, 1, 18, 15), outline=ORANGE2)
    S['recipe_book/button' + suf] = t.im


def fond_case(w, h, craft, on=False):
    t = Toile(w, h)
    f, c = ('#2b4475', LINE2) if craft else ('#4b2430', '#b0463f')
    if on:
        f, c = ('#3a62ad', ORANGE) if craft else ('#6b3038', ORANGE)
    t.cran(0, 0, w, h, INK); t.cran(1, 1, w - 2, h - 2, c); t.r(2, 2, w - 4, h - 4, f)
    return t


for c in (True, False):
    n = 'craftable' if c else 'uncraftable'
    S['recipe_book/slot_' + n] = fond_case(25, 25, c).im
    t = Toile(25, 25)
    t.cran(3, 3, 22, 22, INK); t.cran(4, 4, 20, 20, LINE2 if c else '#b0463f')
    t.im.alpha_composite(fond_case(23, 23, c).im)
    t.r(22, 22, 2, 2, ORANGE)
    S['recipe_book/slot_many_' + n] = t.im
    for on in (False, True):
        suf = ('' if c else '_disabled') + ('_highlighted' if on else '')
        t = fond_case(24, 24, c, on)
        g = '#1b3262' if c else '#2e141c'
        for i in range(3):
            for j in range(3):
                t.r(3 + i * 6 + (i > 0), 3 + j * 6 + (j > 0), 5, 5, g)
        S['recipe_book/crafting_overlay' + suf] = t.im
        t = fond_case(24, 24, c, on)
        t.r(6, 6, 12, 12, INK); t.r(7, 7, 10, 10, g)
        S['recipe_book/furnace_overlay' + suf] = t.im
S['recipe_book/overlay_recipe'] = cadre(32, 32).im
nine('recipe_book/overlay_recipe', 32, 32, 4)
for four in (False, True):
    for actif in (False, True):
        for on in (False, True):
            t = Toile(26, 16)
            t.boite(0, 0, 26, 16, '#1f5a3c' if actif else '#1b3262', ORANGE if on else (OK if actif else LINE2), '#13254d')
            if actif:
                motif(t, 3, 5, ['.....xx', 'x...xx.', 'xx.xx..', '.xxx...', '..x....'], OK, '#d0ffd8')
            else:
                motif(t, 4, 5, ['x...x', '.x.x.', '..x..', '.x.x.', 'x...x'], KO)
            if four:
                t.boite(13, 2, 11, 12, '#7d90b2', '#d9e4f7', '#3b4a67'); t.r(16, 4, 5, 2, INK); t.r(16, 8, 5, 4, INK); t.r(17, 9, 3, 3, '#ff8a2b'); t.r(18, 9, 1, 2, YELLOW)
            else:
                t.boite(13, 2, 11, 12, '#25609c', CYAN, '#0d3a72'); t.r(17, 4, 1, 8, INK); t.r(20, 4, 1, 8, INK); t.r(15, 6, 7, 1, INK); t.r(15, 9, 7, 1, INK)
            S[f"recipe_book/{'furnace_' if four else ''}filter_{'enabled' if actif else 'disabled'}{'_highlighted' if on else ''}"] = t.im
for sel in (False, True):
    t = Toile(35, 27)
    w = 35 if sel else 30
    t.cran(0, 0, w + 2, 26, INK)
    t.r(1, 1, w, 24, ORANGE if sel else LINE2)
    t.r(1, 1, 3, 24, ORANGE2 if sel else ORANGE)
    t.r(4, 2, w, 22, HULL2 if sel else '#1b3262')
    if not sel:
        t.d.rectangle((30, 0, 34, 26), fill=T0)
    S['recipe_book/tab' + ('_selected' if sel else '')] = t.im

# ------------------------------------------------ progrès
for ob in (True, False):
    n = 'obtained' if ob else 'unobtained'
    f, c, s = ('#a8620f', ORANGE2, '#6b3a08') if ob else ('#1b3262', LINE2, '#13254d')
    t = Toile(200, 26); t.boite(0, 3, 200, 20, f, c, s); S['advancements/box_' + n] = t.im
    nine('advancements/box_' + n, 200, 26, 10)
    f2, c2 = (ORANGE, '#ffe2a0') if ob else ('#33508a', '#8ea2c9')
    t = Toile(26, 26); t.boite(1, 1, 24, 24, c2, '#ffffff' if ob else '#b9c8e2', s); t.r(4, 4, 18, 18, INK); t.r(5, 5, 16, 16, f2)
    S[f'advancements/task_frame_{n}'] = t.im
    t = Toile(26, 26)
    oct_ = lambda r, k: t.d.polygon([(13 - r // 2, 13 - r), (12 + r // 2, 13 - r), (12 + r - 2, 13 - r // 2), (12 + r - 2, 12 + r // 2), (12 + r // 2, 12 + r), (13 - r // 2, 12 + r), (13 - r + 2, 12 + r // 2), (13 - r + 2, 13 - r // 2)], fill=k)
    for r, k in ((13, INK), (12, c2), (10, INK), (9, f2)):
        oct_(r, k)
    S[f'advancements/goal_frame_{n}'] = t.im
    t = Toile(26, 26)
    for e, k in ((0, INK), (1, c2)):
        t.d.polygon([(13, e - 1), (17, 4 + e), (24 - e, 1 + e), (21, 8), (26 - e, 12), (26 - e, 13), (21, 17), (24 - e, 24 - e), (17, 21), (13, 26 - e), (12, 26 - e), (8, 21), (1 + e, 24 - e), (4, 17), (e - 1, 13), (e - 1, 12), (4, 8), (1 + e, 1 + e), (8, 4 + e), (12, e - 1)], fill=k)
    t.r(4, 4, 18, 18, INK); t.r(5, 5, 16, 16, f2)
    S[f'advancements/challenge_frame_{n}'] = t.im
t = Toile(200, 26); t.boite(0, 3, 200, 20, '#0c1a36', LINE2, LINE); S['advancements/title_box'] = t.im
nine('advancements/title_box', 200, 26, 10)
for sens in ('above', 'below', 'left', 'right'):
    vert = sens in ('above', 'below')
    for sel in (False, True):
        t = Toile(28, 32)  # dessiné « above », puis tourné
        y0, y1 = (0, 32) if sel else (4, 29)
        t.cran(0, y0, 28, y1 - y0 + 2, INK)
        t.r(1, y0 + 1, 26, y1 - y0, ORANGE if sel else LINE2)
        t.r(1, y0 + 1, 26, 2, ORANGE2 if sel else ORANGE)
        t.r(2, y0 + 3, 24, 32, HULL2 if sel else '#1b3262')
        if not sel:
            t.d.rectangle((0, 29, 27, 31), fill=T0)
        im = t.im
        im = {'above': im, 'below': im.transpose(Image.FLIP_TOP_BOTTOM), 'left': im.transpose(Image.ROTATE_90), 'right': im.transpose(Image.ROTATE_270)}[sens]
        for p in (('left', 'middle', 'right') if vert else ('top', 'middle', 'bottom')):
            S[f"advancements/tab_{sens}_{p}{'_selected' if sel else ''}"] = im

# ------------------------------------------------ barres de boss
for n, (a, b, c) in {'pink': ('#ff7ac8', '#ffc4e8', '#a8327a'), 'blue': (CYAN, '#d6f8ff', '#1787b0'), 'red': (KO, '#ffc0b0', '#a3121f'), 'green': (OK, '#d0ffd8', '#1f9a4a'),
                     'yellow': (YELLOW, '#fff6c8', '#b08a1a'), 'purple': ('#b06bff', '#e3ccff', '#6a2fb0'), 'white': ('#e8eef8', '#ffffff', '#93a5c8')}.items():
    t = Toile(182, 5); t.cran(0, 0, 182, 5, INK); t.r(1, 1, 180, 3, '#13254d'); t.r(1, 1, 180, 1, '#0b1a3a')
    t.r(1, 1, 1, 3, c); t.r(180, 1, 1, 3, c)
    S[f'boss_bar/{n}_background'] = t.im
    t = Toile(182, 5); t.cran(0, 0, 182, 5, INK); t.r(1, 1, 180, 3, a); t.r(1, 1, 180, 1, b); t.r(1, 3, 180, 1, c)
    S[f'boss_bar/{n}_progress'] = t.im
for n in (6, 10, 12, 20):
    t = Toile(182, 5)
    for i in range(1, n):
        t.r(round(182 * i / n) - 1, 1, 1, 3, INK)
    S[f'boss_bar/notched_{n}_background'] = S[f'boss_bar/notched_{n}_progress'] = t.im

# ------------------------------------------------ conteneurs : petites pièces
S['container/slot'] = sprite(18, 18, lambda t: case(t, 0, 0))


def non(w, h, fond=None):
    """Croix rouge « recette impossible », posée sur la flèche."""
    t = Toile(w, h)
    motif(t, (w - 13) // 2, (h - 13) // 2, ['xx.........xx', 'xxx.......xxx', '.xxx.....xxx.', '..xxx...xxx..', '...xxx.xxx...', '....xxxxx....', '.....xxx.....', '....xxxxx....', '...xxx.xxx...', '..xxx...xxx..', '.xxx.....xxx.', 'xxx.......xxx', 'xx.........xx'], KO, '#ffc0b0')
    return t.im


for n in ('anvil', 'grindstone', 'smithing', 'cartography_table'):
    S[f'container/{n}/error'] = non(28, 21)
S['container/villager/out_of_stock'] = non(28, 21)
S['container/loom/error'] = non(26, 26)
for suf, e in (('', ''), ('_disabled', 'off'), ('_highlighted', 'survol'), ('_selected', 'choisi')):
    S['container/beacon/button' + suf] = K.bouton22(e)
S['container/beacon/cancel'] = S['pending_invite/reject']
S['container/beacon/confirm'] = S['pending_invite/accept']
for n, k in (('blast_furnace', 'haut'), ('smoker', 'fumoir')):
    S[f'container/{n}/burn_progress'], S[f'container/{n}/lit_progress'] = K.cuisson_vivante(k)
t = Toile(9, 28); K.distillation(t, 0, 0, CYAN, '#d6f8ff'); S['container/brewing_stand/brew_progress'] = t.im
t = Toile(12, 29); K.bulles(t, 0, 0, '#5ee3b0', '#ffffff'); S['container/brewing_stand/bubbles'] = t.im
t = Toile(18, 4); t.r(0, 0, 18, 4, ORANGE); t.r(0, 0, 18, 1, '#ffe2a0'); t.r(0, 3, 18, 1, ORANGE3); S['container/brewing_stand/fuel_length'] = t.im
S['container/cartography_table/map'] = S['container/cartography_table/scaled_map'] = K.carte(66, 66)
im = Image.new('RGBA', (50, 66)); im.paste(K.carte(50, 50)); S['container/cartography_table/duplicated_map'] = im
S['container/cartography_table/locked'] = K.verrou()
S['container/crafter/disabled_slot'] = K.case_coupee()
S['container/crafter/powered_redstone'], S['container/crafter/unpowered_redstone'] = K.redstone(True), K.redstone(False)
S['container/horse/chest_slots'] = K.coffre_monture()
P = ('#5a3a62', '#b0568a', '#3a2440')
for suf, e in (('', ''), ('_highlighted', 'survol'), ('_selected', 'choisi')):
    S['container/loom/pattern' + suf] = K.recette(e, 14, 14, P)
    S['container/stonecutter/recipe' + suf] = K.recette(e)
import ecrans
for n in ('loom', 'stonecutter'):
    S[f'container/{n}/scroller'] = ecrans.ascenseur()


def eteint(im):
    im = im.copy()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = im.getpixel((x, y))
            v = (r * 3 + g * 5 + b * 2) // 10
            im.putpixel((x, y), (v * 38 // 100 + 14, v * 46 // 100 + 20, v * 66 // 100 + 34, a))
    return im


for n in ('loom', 'stonecutter'):
    S[f'container/{n}/scroller_disabled'] = eteint(ecrans.ascenseur())
t = Toile(6, 27); t.r(0, 0, 6, 27, INK); t.r(1, 1, 4, 25, ORANGE3); t.r(1, 1, 4, 24, ORANGE); t.r(1, 1, 4, 1, ORANGE2)
for y in (9, 12, 15):
    t.r(2, y, 2, 1, INK)
S['container/villager/scroller'] = t.im
S['container/villager/scroller_disabled'] = eteint(t.im)
t = Toile(9, 2); t.r(0, 0, 9, 1, KO); t.r(0, 1, 9, 1, '#7a1a1a'); S['container/villager/discount_strikethrough'] = t.im
for n, (f, c) in {'background': ('#12302c', '#0a1f1c'), 'current': (OK, '#d0ffd8'), 'result': (YELLOW, '#fff6c8')}.items():
    t = Toile(102, 5); t.cran(0, 0, 102, 5, INK); t.r(1, 1, 100, 3, f); t.r(1, 1, 100, 1, c); S['container/villager/experience_bar_' + n] = t.im
FL = ['....x...', '....xx..', 'xxxxxxx.', 'xxxxxxxx', 'xxxxxxx.', '....xx..', '....x...']
t = Toile(10, 9); motif(t, 1, 1, FL, MINT, '#e0fff2'); S['container/villager/trade_arrow'] = t.im
t = Toile(10, 9); motif(t, 1, 1, FL, '#5b6e92')
for i in range(7):
    t.p([(1 + i, 1 + i), (2 + i, 1 + i), (8 - i, 1 + i), (7 - i, 1 + i)], KO)
S['container/villager/trade_arrow_out_of_stock'] = t.im


# survol des cases : voile + cadre orange
def survol(avant, b=4, n=24):
    t = Toile(n, n)
    if avant:
        t.d.rectangle((b, b, n - b - 1, n - b - 1), fill=(255, 255, 255, 34))
        for x, y in ((b - 1, b - 1), (n - b - 3, b - 1), (b - 1, n - b), (n - b - 3, n - b)):
            t.r(x, y, 4, 1, ORANGE2)
        for x in (b - 1, n - b):
            t.r(x, b - 1, 1, 4, ORANGE2); t.r(x, n - b - 3, 1, 4, ORANGE2)
    else:
        t.d.rectangle((b, b, n - b - 1, n - b - 1), fill=(139, 190, 255, 105))
    return t.im


for d in ('container/', 'container/bundle/'):
    S[d + 'slot_highlight_back'], S[d + 'slot_highlight_front'] = survol(False), survol(True)
    nine(d + 'slot_highlight_back', 24, 24, 4)
    nine(d + 'slot_highlight_front', 24, 24, 7)
t = Toile(24, 24); case(t, 3, 3); S['container/bundle/slot_background'] = t.im
nine('container/bundle/slot_background', 24, 24, 4)
t = Toile(12, 12); t.d.rectangle((0, 0, 11, 11), outline=LINE2); t.vide([(0, 0), (11, 0), (0, 11), (11, 11)]); S['container/bundle/bundle_progressbar_border'] = t.im
nine('container/bundle/bundle_progressbar_border', 12, 12, 2)
for n, c, k in (('fill', CYAN, '#d6f8ff'), ('full', KO, '#ffc0b0')):
    t = Toile(6, 6); t.r(0, 0, 6, 6, c); t.r(0, 0, 6, 1, k); S['container/bundle/bundle_progressbar_' + n] = t.im
    nine('container/bundle/bundle_progressbar_' + n, 6, 6, 2)
# effets de statut
for amb in (False, True):
    suf = '_ambient' if amb else ''
    t = Toile(32, 32); t.im.paste(cadre(32, 32, fond='#0c1a36').im)
    if amb:
        t.d.rectangle((1, 2, 1, 29), fill=CYAN); t.d.rectangle((30, 2, 30, 29), fill=CYAN); t.d.rectangle((2, 1, 29, 1), fill=CYAN); t.d.rectangle((2, 30, 29, 30), fill=CYAN)
    S['container/inventory/effect_background' + suf] = t.im
    nine('container/inventory/effect_background' + suf, 32, 32, 4)
    t = Toile(24, 24); t.cran(0, 0, 24, 24, INK); t.cran(1, 1, 22, 22, CYAN if amb else LINE2); t.r(2, 2, 20, 20, '#0c1a36')
    for x, y in ((1, 1), (20, 1), (1, 22), (20, 22)):
        t.r(x, y, 3, 1, ORANGE if not amb else '#ffffff')
    S['hud/effect_background' + suf] = t.im
t = Toile(26, 26); t.cran(0, 0, 26, 26, INK); t.r(1, 1, 24, 24, LINE2); t.r(2, 2, 22, 22, '#2b4475'); S['gamemode_switcher/slot'] = t.im
t = Toile(26, 26); t.cran(0, 0, 26, 26, INK); t.r(1, 1, 24, 24, ORANGE); t.r(1, 1, 24, 1, ORANGE2); t.d.rectangle((3, 3, 22, 22), fill=T0); t.d.rectangle((3, 3, 22, 22), outline=INK)
t.d.rectangle((4, 4, 21, 21), fill=T0); S['gamemode_switcher/selection'] = t.im

# ------------------------------------------------ viseur, attaque, barre de localisation
t = Toile(15, 15)
for x, y, w, h in ((7, 3, 1, 3), (7, 9, 1, 3), (3, 7, 3, 1), (9, 7, 3, 1), (7, 7, 1, 1)):
    t.r(x, y, w, h, '#ffffff')
S['hud/crosshair'] = t.im
t = Toile(16, 4); t.r(0, 0, 16, 1, '#5a5a5a'); t.r(0, 2, 16, 1, '#5a5a5a'); t.r(0, 0, 1, 3, '#5a5a5a'); t.r(15, 0, 1, 3, '#5a5a5a'); S['hud/crosshair_attack_indicator_background'] = t.im
t = Toile(16, 4); t.r(0, 0, 16, 3, '#ffffff'); S['hud/crosshair_attack_indicator_progress'] = t.im
t = Toile(16, 16); t.r(0, 0, 16, 3, '#ffffff'); t.p([(7, 5), (8, 5), (6, 6), (9, 6), (7, 6), (8, 6)], '#ffffff'); S['hud/crosshair_attack_indicator_full'] = t.im


def lame(plein):
    t = Toile(18, 18)
    l = [(5 + i, 12 - i) for i in range(11)] + [(6 + i, 12 - i) for i in range(11)] + [(5 + i, 11 - i) for i in range(10)]
    contour(t, l, CYAN if plein else '#24407a', '#d6f8ff' if plein else None)
    contour(t, [(3, 9), (4, 10), (5, 11), (6, 12), (7, 13), (8, 14), (4, 9), (8, 13)], ORANGE if plein else '#24407a')
    contour(t, [(1, 16), (2, 15), (3, 14), (4, 13), (2, 16), (3, 15), (4, 14)], '#b9c8e2' if plein else '#24407a')
    return t.im


S['hud/hotbar_attack_indicator_progress'], S['hud/hotbar_attack_indicator_background'] = lame(True), lame(False)
t = Toile(12, 5); t.cran(0, 0, 12, 5, INK); t.r(1, 1, 10, 3, '#1b3262'); t.r(1, 1, 10, 1, '#13254d'); S['hud/locator_bar_background'] = t.im
nine('hud/locator_bar_background', 12, 5, {'left': 5, 'right': 5, 'top': 1, 'bottom': 1})
for i, n in enumerate((7, 7, 5, 3)):
    t = Toile(9, 9); o = (9 - n) // 2
    if n == 3:
        t.cran(o, o, n, n, INK); t.p([(4, 4)], '#ffffff')
    else:
        t.cran(o, o, n, n, INK)
        if i == 0:
            t.r(o + 1, o + 1, n - 2, n - 2, '#ffffff'); t.r(o + 1, o + n - 2, n - 2, 1, '#c0c0c0')
        else:
            t.cran(o + 1, o + 1, n - 2, n - 2, '#ffffff')
    S[f'hud/locator_bar_dot/default_{i}'] = t.im
t = Toile(9, 9); motif(t, 1, 2, ['xx...xx', 'xxx.xxx', 'xxxxxxx', 'xx...xx'], '#ffffff'); S['hud/locator_bar_dot/bowtie'] = t.im
for sens in ('up', 'down'):
    im = Image.new('RGBA', (7, 10))
    for k, c in enumerate(('#ffffff', '#ffd98a')):
        t = Toile(7, 5); motif(t, 1, 1 + k * 0, ['..x..', '.xxx.', 'xxxxx'], c)
        im.paste(t.im if sens == 'up' else t.im.transpose(Image.FLIP_TOP_BOTTOM), (0, 5 * k))
    S['hud/locator_bar_arrow_' + sens] = im

# ------------------------------------------------ silhouettes des cases vides (16 x 16, traits clairs)
G = '#8fb0e8'


def sil(nom, *l):
    t = Toile(16, 16)
    h = len(l); w = max(map(len, l))
    t.dessin((16 - w) // 2, (16 - h) // 2, l, {'x': G, 'o': '#6486c2'})
    S['container/slot/' + nom] = t.im


sil('helmet', '..xxxxxx..', '.x......x.', 'x........x', 'x.xxxxxx.x', 'x.xooo.x.x', 'x.xo...x.x', 'x.xxxxxx.x', 'x........x', '.x......x.', 'xxxxxxxxxx')
sil('chestplate', '.xxx..xxx.', 'xx.xxxx.xx', 'x........x', 'xx......xx', '.x..oo..x.', '.x..oo..x.', '.x......x.', '.x.oooo.x.', '.x......x.', '.xxxxxxxx.')
sil('leggings', 'xxxxxxxxx', 'x...o...x', 'x.......x', 'x...x...x', 'x..xxx..x', 'x..x.x..x', 'xoox.xoox', 'x..x.x..x', 'x..x.x..x', 'x..x.x..x', 'xxxx.xxxx')
sil('boots', '.xxxx..xxxx.', '.x..x..x..x.', '.x..x..x..x.', '.x..x..x..x.', '.xoox..xoox.', 'xx..x..x..xx', 'x...x..x...x', 'xxxxx..xxxxx')
sil('shield', 'xxxxxxxxxxx', 'x....o....x', 'x....o....x', 'x....o....x', 'xooooooooox', 'x....o....x', 'x....o....x', '.x...o...x.', '..x..o..x..', '...x.o.x...', '....xxx....')
sil('sword', '.........xxx', '........x..x', '.......x..x.', '......x..x..', '.....x..x...', '....x..x....', 'xx.x..x.....', 'x.x..x......', '.x.xx.......', '.xx.x.......', 'x.x..x......', 'xx.xxx......')
sil('shovel', '........xxxx', '.......x...x', '......x....x', '......x...x.', '......xx.x..', '.....x.xx...', '....x.x.....', '...x.x......', 'xxx.x.......', 'x..x........', 'x..x........', 'xxx.........')
sil('pickaxe', '..xxxxx.....', '.x....xx....', '..xxx..xx...', '.....x..xx..', '.....x.x..x.', '....x.x.x..x', '...x.x..x..x', '..x.x....x.x', '.x.x.....x.x', 'x.x......x.x', 'xx........x.')
sil('axe', '....xxxx....', '...x....x...', '..x.....xx..', '..x....x.x..', '..x...x.x.x.', '...x.x.x..x.', '....x.x...x.', '...x.x.x.x..', '..x.x...x...', '.x.x........', 'x.x.........', 'xx..........')
sil('hoe', '...xxxxxx...', '..x.....xx..', '...xxxx..x..', '......x.x.x.', '.....x.x.xx.', '....x.x.....', '...x.x......', '..x.x.......', '.x.x........', 'x.x.........', 'xx..........')
sil('spear', '.........xxx', '........x..x', '.......x..x.', '......xxxx..', '.....x.xx...', '....x.x.....', '...x.x......', '..x.x.......', '.x.x........', 'x.x.........', 'xx..........')
sil('ingot', '...xxxxxxxx.', '..x......xx.', '.x......x.x.', 'xxxxxxxx..x.', 'x......x.x..', 'x.oooo.xx...', 'xxxxxxxx....')
sil('diamond', '..xxxxxxx..', '.x.x...x.x.', 'x..x...x..x', 'xxxxxxxxxxx', 'x..o...o..x', '.x..o.o..x.', '..x.o.o.x..', '...x.o.x...', '....x.x....', '.....x.....')
sil('emerald', '...xxxx...', '..x....x..', '.x.oooo.x.', 'x.o....o.x', 'x.o....o.x', 'x.o....o.x', 'x.o....o.x', 'x.o....o.x', '.x.oooo.x.', '..x....x..', '...xxxx...')
sil('quartz', '.....x......', '....x.x..x..', '....x.x.x.x.', '.x..x.x.x.x.', 'x.x.x.xx..x.', 'x.x.x.x..x..', 'x..xx.x..x..', '.x..x.x.x...', '.x..xxx.x...', '..x..x.x....', '..xxxxxx....')
sil('amethyst_shard', '.........xx.', '........x.x.', '.......x..x.', '......x..x..', '.....x.o.x..', '....x.o.x...', '...x.o..x...', '...x...x....', '..x...x.....', '..x..x......', '..xxx.......')
sil('lapis_lazuli', '....xxxx....', '..xx....xx..', '.x..oo....x.', 'x..o....o..x', 'x.......o..x', '.x.o......x.', '.x..o..xxx..', '..xx..x.....', '....xx......')
sil('redstone_dust', '.....xx.....', '....x..x.x..', '..xx....x.x.', '.x...o....x.', 'x..o....o..x', 'x....o.....x', '.x.o....o.x.', '..xx....xx..', '....xxxx....')
sil('brewing_fuel', '.....x......', '....x.x.....', '...x..x..x..', '..x...x.x.x.', '..x..x.x..x.', '.x..o.....x.', '.x.o.o..o..x', '.x.o..oo...x', '..x.o..o..x.', '..xx.oo..xx.', '....xxxxx...')
sil('potion', '..xxxx..', '...xx...', '...xx...', '..x..x..', '.x....x.', 'x......x', 'xoooooox', 'x......x', 'x......x', '.xxxxxx.')
sil('dye', '....xxxxx...', '..xx.....x..', '.x..o..o..x.', 'x.o.......x.', 'x......o..x.', 'x.o......x..', '.x..o..xx...', '..xx..x.....', '....xx......')
sil('banner', 'xxxxxxx', '.x...x.', '.x...x.', '.x.o.x.', '.xoo.x.', '.x.o.x.', '.x...x.', '.x.x.x.', '.xx.xx.', '...x...', '...x...', '...x...')
sil('banner_pattern', '.xxxxxxxxx..', 'x.x......x..', 'xxx.o..o.x..', '..x..oo..x..', '..x..oo..x..', '..x.o..o.x..', '..x......xxx', '..x......x.x', '..xxxxxxxxx.')
sil('saddle', '..xxx.....xx', '.x...xxxxx.x', 'x..........x', 'x...oooo..x.', '.xxx....xx..', '...x....x...', '...x....x...', '..xxx..xxx..', '..x.x..x.x..', '..xxx..xxx..')
sil('horse_armor', '.........xx.', '........x..x', '.......x...x', 'xxxxxxxx.xx.', 'x......ox...', 'x..o...ox...', 'xxxxxxxxx...', '.x.x..x.x...', '.x.x..x.x...', '.xxx..xxx...')
sil('llama_armor', 'xxxxxxxxxx', 'x.o.oo.o.x', 'xooooooox.'.replace('.', 'x'), 'x.o.oo.o.x', 'xxxxxxxxxx', '.x.x..x.x.')
sil('nautilus_armor', '....xxxxx...', '..xx.....x..', '.x..xxx...x.', 'x..x...x..x.', 'x.x..o.x..xx', 'x..x..x....x', 'x...xx..o..x', '.x.......xx.', '..xx...xx...', '....xxx.....')
S['container/slot/nautilus_armor_inventory'] = S['container/slot/nautilus_armor']
sil('smithing_template_armor_trim', 'xxxxxxxxxxx', 'x.........x', 'x.oo...oo.x', 'x.o.ooo.o.x', 'x..o...o..x', 'x..o...o..x', 'x..ooooo..x', 'x.........x', '.x.......x.', '..xxxxxxx..')
sil('smithing_template_netherite_upgrade', 'xxxxxxxxxxx', 'x.........x', 'x....o....x', 'x...ooo...x', 'x..o.o.o..x', 'x....o....x', 'x....o....x', 'x.........x', '.x.......x.', '..xxxxxxx..')


def sprites():
    return S


# ------------------------------------------------ fonds de menus
BOIS = {'oak': ('#d9b36a', '#a87c3a'), 'spruce': ('#b0875a', '#6b4a2c'), 'birch': ('#efe0b0', '#c0a868'), 'jungle': ('#d9a07a', '#a06a48'), 'acacia': ('#f0935a', '#b0562a'),
        'dark_oak': ('#a07a50', '#4b3018'), 'mangrove': ('#d97a6a', '#8a342c'), 'cherry': ('#ffd0d0', '#d98a8a'), 'pale_oak': ('#f4ecec', '#b8aaaa'), 'bamboo': ('#f4e07a', '#b89a38'),
        'crimson': ('#d989ac', '#7a2f50'), 'warped': ('#6fd0c4', '#1f7a70')}


def pancarte(essence):
    """24 x 26 : plaque 24 x 12 (texte du joueur), mât dessous."""
    f, s = BOIS[essence]
    t = Toile(24, 26)
    t.r(0, 0, 24, 12, s); t.r(1, 1, 22, 10, f)
    for x in (0, 23):
        for y in (0, 11):
            t.p([(x, y)], ORANGE)
    t.r(1, 11, 22, 1, INK)
    t.r(11, 12, 2, 14, '#7d90b2'); t.r(11, 12, 1, 14, '#d9e4f7')
    for y in (15, 20, 25):
        t.r(11, y, 2, 1, INK)
    return t.im


def pancarte_suspendue(essence):
    f, s = BOIS[essence]
    t = Toile(16, 16)
    t.r(0, 0, 16, 2, '#7d90b2'); t.r(0, 0, 16, 1, '#d9e4f7')
    for x in (3, 12):
        for y in range(2, 6):
            t.r(x, y, 1, 1, ORANGE if y % 2 else INK)
    t.r(1, 6, 14, 10, s); t.r(2, 7, 12, 8, f)
    t.p([(1, 6), (14, 6), (1, 15), (14, 15)], ORANGE)
    return t.im


def dalle(tons, graine, joints=True):
    """Fond d'un onglet de progrès : plaque de sol 16 x 16."""
    t = Toile(16, 16)
    g = graine
    for y in range(16):
        for x in range(16):
            g = (g * 1103515245 + 12345) % 2147483648
            t.p([(x, y)], tons[0] if (g >> 9) % 5 else tons[1])
    if joints:
        t.r(0, 15, 16, 1, tons[2]); t.r(15, 0, 1, 16, tons[2]); t.r(0, 0, 15, 1, tons[3]); t.r(0, 0, 1, 15, tons[3])
        t.p([(2, 2), (12, 2), (2, 12), (12, 12)], tons[2])
    return t.im


def separateur(haut):
    t = Toile(32, 2)
    a, b = (0, 1) if haut else (1, 0)
    t.r(0, a, 32, 1, LINE2); t.r(0, b, 32, 1, INK); t.r(12, a, 8, 1, ORANGE)
    return t.im


def voile(c, a, trame=0):
    im = Image.new('RGBA', (16, 16), alpha(c, a))
    if trame:
        for i in range(16):
            im.putpixel((i, 15), alpha('#3a5da3', trame)); im.putpixel((15, i), alpha('#3a5da3', trame))
    return im


def fonds():
    f = {'menu_background': voile('#050b1a', 96), 'inworld_menu_background': voile('#050b1a', 165),
         'menu_list_background': voile('#0b1a3a', 165), 'inworld_menu_list_background': voile('#0b1a3a', 214),
         'tab_header_background': voile('#050b1a', 170),
         'header_separator': separateur(True), 'footer_separator': separateur(False), 'inworld_header_separator': separateur(True), 'inworld_footer_separator': separateur(False),
         'advancements/window': K.progres(), 'recipe_book': K.livre_recettes(), 'book': K.tablette(),
         'advancements/backgrounds/stone': dalle(('#2b3a58', '#33456a', '#141d30', '#435680'), 3), 'advancements/backgrounds/adventure': dalle(('#3f3a2c', '#4a4434', '#1c1a12', '#5f5842'), 5),
         'advancements/backgrounds/husbandry': dalle(('#1f4434', '#265240', '#0c201a', '#346a54'), 7), 'advancements/backgrounds/nether': dalle(('#4b1a20', '#5a2028', '#220a0e', '#742c34'), 9),
         'advancements/backgrounds/end': dalle(('#33265a', '#3c2d6a', '#160f2a', '#503f88'), 11)}
    t = Toile(16, 16); t.boite(0, 0, 16, 16, HULL2, LINE2, LINE); t.im.paste(Image.new('RGBA', (12, 12), alpha('#1b3262', 255)), (2, 2)); f['realms/empty_frame'] = t.im
    for e in BOIS:
        f['signs/' + e], f['hanging_signs/' + e] = pancarte(e), pancarte_suspendue(e)
    for n, d in K.TOUS.items():
        f['container/' + n] = d()
    return f


# ------------------------------------------------ panorama du menu titre (6 faces d'un ciel à nous)
def panorama(n=256, zoom=4):
    import numpy as np
    B = np.array(BAYER) / 16.0
    pal = np.array([rgb(c) for c in ('#040817', '#060d22', '#091430', '#0d1d42', '#132a58', '#1b3a72', '#2a4f94', '#4a78c0')], float)
    g = (np.arange(n) + .5) / n * 2 - 1
    u, v = np.meshgrid(g, g)
    o = np.ones_like(u)
    # ordre des faces du jeu : 0 devant, 1 droite, 2 derrière, 3 gauche, 4 haut, 5 bas
    faces = [(u, -v, o), (o, -v, -u), (-u, -v, -o), (-o, -v, u), (u, o, v), (u, -o, -v)]
    rs = np.random.RandomState(7)
    ondes = [(rs.randn(3) * k, rs.rand() * 6.28, 1 / k) for k in (1.3, 2.1, 3.4, 5.5, 8.9) for _ in range(4)]
    et = rs.randn(1500, 3); et /= np.linalg.norm(et, axis=1)[:, None]
    ec = rs.choice(['#3a5da3', '#a3b4d4', '#e8eef8', '#8be8fa', '#ffc35c'], 1500, p=[.45, .27, .15, .08, .05])
    planetes = [((.62, -.02, .85), .33, ('#5a1f0c', '#96400e', '#d9662a', '#f0a12a', '#ffd98a'), True), ((-.8, .28, .35), .13, ('#0f3a4a', '#17699a', '#3fa9d6', '#8be8fa', '#e0fbff'), False),
                ((-.25, .1, -1), .24, ('#2a1f50', '#4a2c8a', '#7a56b8', '#a27bc8', '#e3ccff'), False), ((1, .42, -.35), .07, ('#3b4a67', '#5b6e92', '#7d90b2', '#b9c8e2', '#ffffff'), False)]
    res = []
    for x, y, z in faces:
        d = np.stack([x, y, z], -1); d /= np.linalg.norm(d, axis=-1)[..., None]
        b = sum(a * np.sin(d @ k + p) for k, p, a in ondes)
        bande = np.exp(-((d @ np.array((.25, .93, .27))) ** 2) / .09)
        val = np.clip(1.0 + b * .75 + bande * (2.6 + b * 1.1), 0, 6.9)
        t = np.tile(B, (n // 4, n // 4))
        im = pal[np.clip((val + t - .5).astype(int), 0, 7)]
        for e, c in zip(et, ec):  # étoiles
            m = {0: z, 1: x, 2: -z, 3: -x, 4: y, 5: -y}[len(res)]
            axes = [((0, 1), (1, -1), 2, 1), ((2, -1), (1, -1), 0, 1), ((0, -1), (1, -1), 2, -1), ((2, 1), (1, -1), 0, -1), ((0, 1), (2, 1), 1, 1), ((0, 1), (2, -1), 1, -1)][len(res)]
            (iu, su), (iv, sv), im_, sm = axes
            p = e[im_] * sm
            if p > .3:
                a, bb = e[iu] * su / p, e[iv] * sv / p
                if abs(a) < 1 and abs(bb) < 1:
                    im[int((bb + 1) / 2 * n), int((a + 1) / 2 * n)] = rgb(c)
        for centre, r, tons, anneau in planetes:
            c = np.array(centre); c /= np.linalg.norm(c)
            cosr = d @ c
            haut = np.cross(c, np.array((0, 1, 0))); haut /= np.linalg.norm(haut); vert = np.cross(haut, c)
            px, py = d @ haut / np.maximum(cosr, .01) / math.tan(r), d @ vert / np.maximum(cosr, .01) / math.tan(r)
            rr = np.hypot(px, py)
            dedans = (rr < 1) & (cosr > 0)
            pz = np.sqrt(np.clip(1 - rr ** 2, 0, 1))
            nrm = px[..., None] * haut + py[..., None] * vert - pz[..., None] * c
            lum = np.clip(nrm @ (-c * .55 + haut * .5 * (1 if anneau else -1) + vert * .62), -1, 1)
            strie = .35 * np.sin(py * 13 + .8 * np.sin(px * 3)) if anneau else .3 * np.sin(px * 7 + 3 * np.sin(py * 5))
            q = np.clip((lum * 3.1 + 1.3 + strie * (lum > -.1) + t - .5), 0, 4.9).astype(int)
            tp = np.array([rgb(k) for k in tons], float)
            tp2 = np.vstack([tp * .28, tp])
            idx = np.where(lum < -.12, 0, q + 5)
            halo_ = (cosr > 0) & (rr >= 1) & (rr < 1.12 + t * .1)
            im[halo_] = im[halo_] * .5 + np.array(rgb(tons[2])) * .5
            im[dedans] = tp2[idx][dedans]
            if anneau:
                ra = np.hypot(px * .97 + py * .22, (py * .97 - px * .22) * 4.2)
                an = (cosr > 0) & (ra > 1.35) & (ra < 2.15) & ~((ra > 1.72) & (ra < 1.8)) & ((rr >= 1) | (py * .97 - px * .22 < 0))
                teinte = np.where((ra * 9).astype(int) % 2 == 0, 1, 0)[..., None]
                im[an] = (np.array(rgb('#ffc98a')) * teinte + np.array(rgb('#b0764a')) * (1 - teinte))[an]
        res.append(Image.fromarray(im.astype('uint8')).resize((n * zoom, n * zoom), 0).quantize(64).convert('RGB'))
    return res


