"""Convertit les modèles de « modeles projectiles » pour le jeu : shots/<id>.json et textures/projectile/<id>.png.
Longueurs en blocs, avant = -Z, faces de 4 sommets (x y z u v). À relancer après toute modification du générateur."""
import json, os, sys
import numpy as np
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, os.path.join(HERE, "..", "..", "modeles projectiles"))
import generateur as G, explosion as X
OUT = os.path.join(HERE, "..", "src/main/resources/assets/spacecraft_combat"); os.makedirs(OUT+"/shots", exist_ok=True); os.makedirs(OUT+"/textures/projectile", exist_ok=True)
for m in G.MODELS:
    m.bake(); H, W = m.tex.shape[:2]; bones = {}
    for P, uv, mat, g in m.quads:
        P, uv = [*P, P[-1]][:4], [*uv, uv[-1]][:4]
        kind = "skin" if mat in G.METAL or mat == "danger" else "shell" if mat[0] == "s" else "glow"
        bones.setdefault(g, dict(skin=[], glow=[], shell=[]))[kind].append([round(float(v), 4) for p, (a, b) in zip(P, uv) for v in (*(p/16), a/W, b/H)])
    json.dump(dict(length=round(float(m.len), 3), diameter=round(float(m.dia), 3), pixels=m.minpx, bones=bones), open(f"{OUT}/shots/{m.id}.json", "w"), separators=(",", ":"))
    Image.fromarray(m.tex).save(f"{OUT}/textures/projectile/{m.id}.png")
# Explosion : 16 images de 64 x 32, puis une ligne de quatre matières de débris de 8 x 8.
T = np.zeros((X.TH*(X.NF+1), X.TW, 4), np.uint8); T[:X.TH*X.NF] = X.STRIP
for i, k in enumerate(("plaque", "orange", "sombre", "acier")): T[X.TH*X.NF:X.TH*X.NF+8, i*8:i*8+8] = X.TILES[k]
Image.fromarray(T).save(OUT+"/textures/projectile/explosion.png")
print(len(G.MODELS), "modèles,", max(len(m.quads) for m in G.MODELS), "faces au plus")
