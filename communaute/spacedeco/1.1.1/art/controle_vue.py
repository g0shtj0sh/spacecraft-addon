"""Montre en rose où une trappe laisse voir à travers. python art/controle_vue.py sortie.png modèle:taille:image:yaw:pitch:sens ..."""
import sys; import numpy as np
sys.path.insert(0, 'art'); from PIL import Image, ImageDraw
from controle import pieces, tire, A
from apercu import Mesh
vues = [a.split(':') for a in sys.argv[2:]]; G = []
for s, n, i, yaw, pitch, sens in vues:
    n = int(n); m = Mesh(s, n); i = {'f': 0, 'm': m.N // 2, 'd': 1, 'e': m.N, 'o': m.N + 1}[i]; C, mat, genre = pieces(m, i); nu = pieces(m, i, 0)[0]; an = np.asarray(Image.open(A + f'textures/block/trap/ring_{n}.png').convert('RGBA'))[..., 3] > 127
    forme, dedans, front, dos, qui, verre = tire(C, mat, genre, an, n * 32, (float(yaw), float(pitch), int(sens)), n * 32 * 1.5 / 430, nu)
    x = np.where(front < 1e8, front, np.nan); g = np.nan_to_num((np.nanmax(x) - x) / (np.nanmax(x) - np.nanmin(x)) * 150 + 70); im = np.stack([g] * 3, -1); im[front > 1e8] = (25, 30, 40)
    P = C.reshape(-1, 4, 3); cols = {0: (255, 0, 255), 6: (255, 160, 0), 5: (255, 255, 0), 9: (0, 255, 120)}; bug = (dos < front - .06) & (dos < 1e8)
    for k in range(20): im[bug & (genre[qui] == k)] = cols.get(k, (255, 60, 60) if k < 10 else (0, 200, 255))
    b = Image.fromarray(im.reshape(forme + (3,))[::-1].astype(np.uint8)).resize((440, 440)); ImageDraw.Draw(b).text((6, 6), f'{s} {n} img{i}', fill=(255, 255, 0)); G.append(b)
c = 4; out = Image.new('RGB', (440 * c, 440 * ((len(G) + c - 1) // c)))
for k, b in enumerate(G): out.paste(b, (k % c * 440, k // c * 440))
out.save(sys.argv[1])
