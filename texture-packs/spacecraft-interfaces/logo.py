"""Icône du pack (32 x 32, agrandie en 256), même famille que les logos des addons. Usage : logo.py <dossier de sortie>"""
import pathlib, sys
import toile_logo as L

L.ICI = pathlib.Path(sys.argv[1])
t = L.Toile(("8a4d18", "6b3b16", "4a2812"))
O, C, A = L.ORANGE, L.CYAN, L.ACIER
t.rect(4, 5, 27, 27, "1b3262")            # fenêtre
t.rect(4, 5, 27, 5, O[5]); t.rect(4, 6, 27, 8, O[4]); t.rect(4, 9, 27, 9, O[2])  # bandeau
t.rect(6, 7, 13, 7, O[1])                  # titre
for x in (16, 20):                         # hachures
    for i in range(3):
        t.p(x + 2 - i, 6 + i, L.NOIR); t.p(x + 3 - i, 6 + i, L.NOIR)
t.rect(25, 6, 26, 8, L.NOIR); t.p(25, 7, C[5])
t.rect(4, 10, 4, 27, C[3]); t.rect(27, 10, 27, 27, C[1]); t.rect(5, 27, 27, 27, C[1])
for j in range(3):                         # neuf cases
    for i in range(3):
        x, y = 6 + i * 7, 11 + j * 5
        t.rect(x, y, x + 5, y + 3, "0a1630"); t.rect(x, y, x + 5, y, "3a5da3"); t.rect(x, y, x, y + 3, "3a5da3")
t.rect(12, 14, 19, 21, O[4]); t.rect(13, 15, 18, 20, "0f2450")   # case choisie, agrandie
t.carte(13, 15, ["..aa..", ".abbc.", "abbccd", "bbccdd", ".ccdd.", "..dd.."], {"a": C[8], "b": C[5], "c": C[4], "d": C[2]})
for x, y, w in ((8, 13, "ffc25a"), (22, 13, "ff6b5e"), (8, 23, "7fe08a"), (22, 23, "d2b4fb")):  # objets
    t.rect(x, y, x + 2, y + 1, w)
t.png("logo")
