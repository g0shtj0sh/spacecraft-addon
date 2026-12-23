"""Affichage en jeu (barre d'objets, cœurs, armure, nourriture, air, expérience, monture).
Fonctions de dessin = tailles exactes de textures/gui/sprites/hud (26.2). Lancé seul : planches de la maquette.
Usage : affichage.py <assets/minecraft> <fr_fr.json> <sortie>"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from base import *

# x = intérieur, k = contour
COEUR = ['.kkk.kkk.', 'kxxxkxxxk', 'kxxxxxxxk', 'kxxxxxxxk', 'kxxxxxxxk', '.kxxxxxk.', '..kxxxk..', '...kxk...', '....k....']
# facettes : h reflet, a clair, b moyen, c sombre
FACETTES = ['.........', '.aab.bbc.', '.ahabbbc.', '.aabbbbc.', '.abbbbcc.', '..bbbcc..', '...bcc...', '....c....', '.........']
# tons : reflet, clair, moyen, sombre
TONS = {'normal': ('#ffffff', '#ff6b5e', '#ee2b34', '#a3121f'), 'absorption': ('#ffffff', '#ffe67a', '#f5b81f', '#b06a08'),
        'poison': ('#f4ffc0', '#b6e03a', '#7fae1c', '#46690d'), 'wither': ('#8a8496', '#4a4456', '#322d3c', '#1d1925'),
        'gel': ('#ffffff', '#c4f5ff', '#62cdf2', '#2b83c4'), 'monture': ('#ffffff', '#ffb36b', '#e8742a', '#96400e')}


def icone():
    return Toile(9, 9)


def conteneur(clignote=False, hardcore=False):
    t = icone()
    t.dessin(0, 0, COEUR, {'k': '#ffffff' if clignote else INK, 'x': '#2c4a86'})
    t.p([(1, 1), (2, 1), (1, 2), (5, 1), (6, 1)], '#17294f')
    if hardcore:
        t.p([(2, 3), (6, 3), (3, 4), (5, 4)], INK)
    return t.im


def coeur(sorte='normal', demi=False, clignote=False, hardcore=False):
    """Se pose sur le conteneur ; la moitié de la monture reste à droite, les autres à gauche (comme le jeu)."""
    t = icone()
    h, a, b, c = TONS[sorte]
    if clignote:
        a, b, c = h, a, b
    t.dessin(0, 0, FACETTES, {'h': h, 'a': a, 'b': b, 'c': c})
    if sorte == 'poison':
        t.p([(5, 2), (3, 5), (6, 4)], '#2f4a08')
        t.p([(5, 3)], h)
    if sorte == 'wither':
        t.p([(4, 2), (3, 3), (4, 4), (5, 5), (4, 6)], '#c77dff')
        t.p([(5, 3), (3, 4), (4, 5)], '#241c33')
    if sorte == 'gel':
        t.p([(4, 3), (3, 4), (4, 5), (5, 4), (6, 2), (2, 2)], '#ffffff')
    if hardcore:  # visière fendue
        t.p([(2, 3), (6, 3), (3, 4), (5, 4)], INK)
        t.p([(2, 4), (6, 4)], '#ffffff' if sorte != 'wither' else ORANGE)
    if demi:
        t.r(*((0, 0, 4, 9) if sorte == 'monture' else (5, 0, 4, 9)), (0, 0, 0, 0))
    return t.im


PLASTRON = ['kkkk.kkkk', 'kaakkkabk', 'kaaaaabbk', 'kkaaabbkk', '.kaaabbk.', '.kaaabbk.', '.kkkkkkk.', '.kaaabbk.', '.kkkkkkk.']


def armure(etat):
    """Plastron de combinaison ; témoin cyan = plein. Moitié gauche remplie pour la demie."""
    t = icone()
    vide = {'k': INK, 'a': '#2c4a86', 'b': '#223c70'}
    plein = {'k': INK, 'a': '#e8eef8', 'b': '#93a5c8'}
    t.dessin(0, 0, PLASTRON, plein if etat == 'pleine' else vide)
    if etat == 'demie':
        t.dessin(0, 0, [l[:5] for l in PLASTRON], plein)
    if etat != 'vide':
        t.p([(4, 3), (4, 4)], '#12a5cf')
        t.p([(2, 1)], '#ffffff')
    return t.im


CUISSE = ['...kkkk..', '..kaaabk.', '..kahabbk', '..kaabbck', '..kabbcck', 'kkwkccck.', 'kwwwkkk..', 'kkwwk....', '.kkkk....']


def nourriture(etat, faim=False):
    t = icone()
    if faim:
        plein = {'k': '#14210a', 'h': '#eaff9a', 'a': '#c8dc55', 'b': '#a9c23c', 'c': '#6f8226', 'w': '#d5dba0'}
        vide = {'k': '#14210a', 'h': '#55702f', 'a': '#55702f', 'b': '#4a622a', 'c': '#3d5222', 'w': '#7d9652'}
    else:
        plein = {'k': INK, 'h': '#ffe9c4', 'a': '#f0943c', 'b': '#c9661f', 'c': '#82370f', 'w': '#ffffff'}
        vide = {'k': INK, 'h': '#2c4a86', 'a': '#2c4a86', 'b': '#2c4a86', 'c': '#223c70', 'w': '#3a5da3'}
    t.dessin(0, 0, CUISSE, plein if etat == 'pleine' else vide)
    if etat == 'demie':  # il reste la moitié droite : la barre se vide de la gauche vers la droite
        t.dessin(5, 0, [l[5:] for l in CUISSE], plein)
    return t.im


BULLE = ['..kkkkk..', '.kaaaabk.', 'kahhaabbk', 'kahaaabbk', 'kaaaabbbk', 'kaaabbbck', 'kabbbbcck', '.kbbbcck.', '..kkkkk..']


def bulle(etat):
    """Réserve d'oxygène."""
    t = icone()
    if etat == 'pleine':
        t.dessin(0, 0, BULLE, {'k': INK, 'h': '#ffffff', 'a': '#8be8fa', 'b': '#3fd6f5', 'c': '#1787b0'})
    elif etat == 'eclate':
        c = '#1787b0'
        t.p([(2, 1), (3, 1), (1, 2), (1, 3), (5, 1), (6, 1), (7, 2), (7, 3), (1, 5), (1, 6), (2, 7), (3, 7), (7, 5), (7, 6), (6, 7), (5, 7)], c)
        t.p([(2, 2), (6, 6)], CYAN2)
    else:
        t.dessin(2, 2, ['.kkk.', 'kxxxk', 'kxxxk', 'kxxxk', '.kkk.'], {'k': INK, 'x': '#2c4a86'})
    return t.im


def barre(sorte, plein):
    """Barres 182 x 5 : expérience (vert, comme le chiffre du jeu), saut (cyan), recharge (rouge)."""
    t = Toile(182, 5)
    t.cran(0, 0, 182, 5, INK)
    t.r(1, 1, 180, 3, '#1f3768')
    if plein:
        a, b, c = {'xp': ('#d8ff9a', '#80ff20', '#3f9a10'), 'saut': ('#ffffff', '#3fd6f5', '#1787b0'), 'recharge': ('#ff8a8a', '#e03a3a', '#7a1620')}[sorte]
        t.r(1, 1, 180, 1, a)
        t.r(1, 2, 180, 1, b)
        t.r(1, 3, 180, 1, c)
    for i in range(1, 10):
        t.r(round(i * 18.2) - 1, 1, 1, 3, INK)
    return t.im


def barre_objets():
    t = Toile(182, 22)
    t.r(0, 0, 182, 22, INK)
    t.r(1, 1, 180, 20, LINE2)
    t.r(1, 1, 180, 1, '#6f8fd0')
    t.r(2, 2, 178, 18, INK)
    for i in range(9):
        x = 2 + i * 20
        t.r(x, 2, 18, 18, CASE)
        t.r(x, 2, 18, 1, '#1a2c52')
        t.r(x, 2, 1, 18, '#1a2c52')
        t.r(x, 19, 18, 1, ORANGE)
        if i:
            t.r(x - 2, 1, 2, 20, INK)
    t.p([(1, 1), (180, 1), (1, 20), (180, 20)], ORANGE)
    return t.im


def selection():
    """Cadre 24 x 23 : la case choisie, orange du site, coins crantés."""
    t = Toile(24, 23)
    t.r(0, 0, 24, 23, INK)
    t.r(1, 1, 22, 22, ORANGE)
    t.r(1, 1, 22, 1, ORANGE2)
    t.r(1, 1, 1, 21, ORANGE2)
    t.r(2, 21, 21, 2, ORANGE3)
    t.r(3, 3, 18, 18, INK)
    t.r(4, 4, 16, 16, (0, 0, 0, 0))
    t.r(3, 3, 18, 18, (0, 0, 0, 0))
    for x, y in ((3, 3), (18, 3), (3, 18), (18, 18)):
        t.r(x, y, 3, 3, ORANGE2)
        t.r(x + (1 if x == 3 else 0), y + (1 if y == 3 else 0), 2, 2, (0, 0, 0, 0))
    t.vide([(0, 0), (23, 0), (0, 22), (23, 22)])
    return t.im


def main_gauche(cote='gauche'):
    t = Toile(29, 24)
    x = 0 if cote == 'gauche' else 7
    t.cran(x, 1, 22, 22, INK)
    t.r(x + 1, 2, 20, 20, LINE2)
    t.r(x + 1, 2, 20, 1, '#6f8fd0')
    t.r(x + 2, 3, 18, 18, CASE)
    t.r(x + 2, 3, 18, 1, '#1a2c52')
    t.r(x + 2, 3, 1, 18, '#1a2c52')
    t.r(x + 2, 20, 18, 1, CYAN)
    t.p([(x + 1, 2), (x + 20, 2), (x + 1, 21), (x + 20, 21)], CYAN)
    return t.im


def sprites():
    """Nom du fichier (hud/…) -> image : la liste complète pour le pack."""
    s = {'hotbar': barre_objets(), 'hotbar_selection': selection(), 'hotbar_offhand_left': main_gauche(), 'hotbar_offhand_right': main_gauche('droite'),
         'air': bulle('pleine'), 'air_bursting': bulle('eclate'), 'air_empty': bulle('vide'),
         'experience_bar_background': barre('xp', 0), 'experience_bar_progress': barre('xp', 1), 'jump_bar_background': barre('saut', 0),
         'jump_bar_progress': barre('saut', 1), 'jump_bar_cooldown': barre('recharge', 1),
         'heart/vehicle_container': conteneur(), 'heart/vehicle_full': coeur('monture'), 'heart/vehicle_half': coeur('monture', True)}
    for a, b in (('full', 'pleine'), ('half', 'demie'), ('empty', 'vide')):
        s['armor_' + a] = armure(b)
        s['food_' + a] = nourriture(b)
        s[f'food_{a}_hunger'] = nourriture(b, True)
    for hc in (False, True):
        for cl in (False, True):
            fin = '_blinking' if cl else ''
            s['heart/container' + ('_hardcore' if hc else '') + fin] = conteneur(cl, hc)
            for n, v in (('', 'normal'), ('absorbing_', 'absorption'), ('poisoned_', 'poison'), ('withered_', 'wither'), ('frozen_', 'gel')):
                for d in (False, True):
                    s[f"heart/{n}{'hardcore_' if hc else ''}{'half' if d else 'full'}{fin}"] = coeur(v, d, cl, hc)
    return s


