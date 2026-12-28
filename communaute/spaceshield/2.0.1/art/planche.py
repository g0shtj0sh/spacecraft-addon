"""Range toutes les faces d'un bloc dans une seule image."""
from PIL import Image
from stockage import G_S

class Atlas:
    """Une seule planche pour tout le bloc : les pièces lumineuses y sont deux fois, allumées et éteintes."""
    def __init__(self, paint, glowing, ramps, w, h):
        self.w = w; self.h = h; self.faces = {}; self.at = {}; self.paint = paint; self.glowing = glowing; self.ramps = ramps
    def want(self, kind, w, h, on):
        key = (kind, w, h, on or kind not in self.glowing); self.faces[key] = None; return key
    def pack(self):
        """Les plus grandes d'abord, chacune dans le plus petit trou qui lui va."""
        self.im = Image.new('RGB', (self.w, self.h), G_S); free = [(0, 0, self.w, self.h)]
        for key in sorted(self.faces, key=lambda k: (-max(k[1], k[2]), -k[1] * k[2], k[0])):
            kind, w, h, on = key; x, y, fw, fh = min((f for f in free if f[2] >= w and f[3] >= h), key=lambda f: min(f[2] - w, f[3] - h))
            free.remove((x, y, fw, fh)); self.at[key] = (x, y); self.im.paste(self.paint(kind, w, h, self.ramps[0 if on else 1]), (x, y))
            free += [(x + w, y, fw - w, h), (x, y + h, fw, fh - h)] if fw - w < fh - h else [(x + w, y, fw - w, fh), (x, y + h, w, fh - h)]
    def uv(self, key): x, y = self.at[key]; k, l = 16 / self.w, 16 / self.h; return [x * k, y * l, (x + key[1]) * k, (y + key[2]) * l]
