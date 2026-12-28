"""Vue de trois quarts des trappes, pour les vignettes du menu et les planches."""
import math
import numpy as np
from PIL import Image
from trappes import A, P

def rendu(c, h, W0, H0, yaw=-18, pitch=56, z=3.1, q=2):
    """Vue de trois quarts : chaque rayon descend jusqu'au relief. Distances en seizièmes de bloc."""
    ya, pi = math.radians(yaw), math.radians(pitch); SY, SX = h.shape; e = P / 16
    f = np.array((math.sin(ya) * math.cos(pi), -math.cos(ya) * math.cos(pi), -math.sin(pi))); r = np.array((math.cos(ya), math.sin(ya), 0)); up = np.cross(r, f); up = up if up[2] > 0 else -up
    j, i = np.mgrid[0:H0 * q, 0:W0 * q] / q; o = np.array((SX / e / 2, SY / e / 2, 16.)) + ((i - W0 / 2) / z)[..., None] * r - ((j - H0 / 2) / z)[..., None] * up
    pos = (o + ((20 - o[..., 2]) / f[2])[..., None] * f).reshape(-1, 3); idx = np.arange(len(pos)); img = np.tile(A(22, 24, 29), (len(pos), 1)); st = .25 / -f[2] * f
    for _ in range(190):
        X, Y = np.floor(pos[:, 0] * e).astype(int), np.floor(pos[:, 1] * e).astype(int); ok = (X >= 0) & (X < SX) & (Y >= 0) & (Y < SY); X, Y = np.clip(X, 0, SX - 1), np.clip(Y, 0, SY - 1); zz = pos[:, 2]; hh = h[Y, X]
        hit = ok & (zz <= hh); top = hit & (zz > hh - .55); side = hit & ~top; img[idx[top]] = c[Y, X][top]
        if side.any():
            d = np.where(zz > 12.5, .66, np.clip(.46 + zz * .014, .08, .5))[:, None]; mur = np.where((zz < 12.5)[:, None], A(98, 102, 112) * np.where(np.floor(zz) % 5 == 0, .75, 1)[:, None], c[Y, X]); img[idx[side]] = (mur * d)[side]
        deep = ~hit & (zz < -12); img[idx[deep & ok]] = (9, 10, 13); vit = ~hit & ~deep
        pos, idx = pos[vit] + st, idx[vit]
        if not len(idx): break
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8).reshape(H0 * q, W0 * q, 3)).resize((W0, H0), Image.BOX)
