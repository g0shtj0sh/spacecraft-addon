"""Synthétise tous les sons des armes (aucun enregistrement, rien d'emprunté) : OGG mono, sounds.json, contrôles et page d'écoute.
Lancer depuis la racine du projet : python tools/sons.py"""
import base64, io, json, os, sys, zlib
from concurrent.futures import ProcessPoolExecutor
import numpy as np, soundfile as sf

SR = 44100
NS = "spacecraft_combat"
A = f"src/main/resources/assets/{NS}"
PAGE = "../sons des armes/ecouter les sons.html"
VARIANTS = 3


class Synth:
    """Boîte à outils d'une variante : même recette, hasard et hauteur un peu différents."""

    def __init__(self, name, variant):
        self.r = np.random.default_rng(zlib.crc32(name.encode()) + variant)
        self.k = [1, 0.965, 1.035][variant]

    def t(self, d):
        return np.arange(int(d * SR)) / SR

    def env(self, d, attack, decay, hold=0.0):
        t = self.t(d)
        return np.clip(t / max(attack, 1e-4), 0, 1) * np.exp(-np.maximum(t - attack - hold, 0) / decay)

    def noise(self, d, lo, hi):
        """Bruit coloré entre deux fréquences, bords doux, niveau moyen 1."""
        n = int(d * SR)
        f = np.fft.rfftfreq(n, 1 / SR) + 1e-6
        x = np.fft.irfft(np.fft.rfft(self.r.standard_normal(n)) / np.sqrt((1 + (lo / f) ** 4) * (1 + (f / hi) ** 4)), n)
        return x / (np.sqrt((x ** 2).mean()) + 1e-9)

    def falling(self, d, lo, hi, end, tau):
        """Bruit dont l'aigu s'éteint avant le grave, comme une vraie détonation."""
        t, bands = self.t(d), np.geomspace(hi, end, 5)
        return sum(self.noise(d, lo, b) * np.exp(-t / (tau * (0.25 + 0.75 * i / 4))) for i, b in enumerate(bands)) / 5

    def phase(self, d, a, b, tau):
        """Phase d'une fréquence qui glisse de a vers b."""
        return 2 * np.pi * np.cumsum((b + (a - b) * np.exp(-self.t(d) / tau)) * self.k) / SR

    def sine(self, d, a, b, tau, fm=0.0, ratio=2.0):
        p = self.phase(d, a, b, tau)
        return np.sin(p + fm * np.sin(p * ratio))

    def saw(self, d, a, b, tau, cut=8):
        p = self.phase(d, a, b, tau)
        return sum(np.sin(p * n * det) / n for n in range(1, cut + 1) for det in (0.994, 1.006)) / 2

    def ring(self, d, freqs, tau):
        """Résonance métallique : partiels non harmoniques."""
        t = self.t(d)
        return sum(np.sin(2 * np.pi * f * self.k * t + self.r.uniform(0, 6)) * np.exp(-t / (tau * (1 - 0.12 * i))) / (1 + 0.4 * i)
                   for i, f in enumerate(freqs)) / 2

    def crackle(self, d, count, start, end, lo=1500, hi=9000):
        """Petites étincelles réparties au hasard."""
        out = np.zeros(int(d * SR))
        for at in self.r.uniform(start, end, count):
            burst = self.noise(0.02, lo, hi) * self.env(0.02, 0.0004, 0.003) * self.r.uniform(0.3, 1)
            i = int(at * SR)
            m = min(len(burst), len(out) - i)
            if m > 0:
                out[i:i + m] += burst[:m]
        return out

    def room(self, x, size, amount):
        """Queue diffuse, sans salle réelle : donne de l'ampleur aux gros calibres."""
        n = len(x)
        ir = self.noise(size, 60, 2600) * np.exp(-self.t(size) / (size / 5))
        ir /= np.sqrt((ir ** 2).sum())
        m = 1 << int(np.ceil(np.log2(n + len(ir))))
        return x + amount * np.fft.irfft(np.fft.rfft(x, m) * np.fft.rfft(ir, m), m)[:n]


def late(x, seconds):
    n = int(seconds * SR)
    return np.concatenate([np.zeros(n), x[:len(x) - n]])


def gun(s, d, crack, thump, tau, metal, tail=0.0):
    x = 1.5 * s.falling(d, 250, crack, 700, tau) + 0.9 * s.sine(d, thump * 3, thump, 0.018) * s.env(d, 0.001, tau * 1.5)
    x += 0.35 * s.ring(d, metal, tau * 0.7)
    x = np.tanh(1.3 * x) + 1.5 * s.falling(d, 420, crack * 1.3, 900, tau * 0.45) + 0.5 * s.falling(d, 300, 1900, 600, tau * 1.3)
    return s.room(x, min(d, tail * 2), tail) if tail else x


def boom(s, d, deep, tau, crack):
    x = 1.6 * s.falling(d, 40, crack, 260, tau) + 1.0 * s.sine(d, deep * 3.2, deep, 0.05) * s.env(d, 0.002, tau * 1.2)
    x = np.tanh(1.3 * x) + 1.7 * s.falling(d, 280, crack * 1.4, 480, tau * 0.75)
    return s.room(x, d * 0.7, 0.5)


def rocket(s, d, low, high, rise, fall, eject):
    t = s.t(d)
    push = np.clip(t / rise, 0, 1) ** 1.5 * np.exp(-np.maximum(t - rise, 0) / fall)
    roar = s.noise(d, low, high) * (1 + 0.35 * s.noise(d, 3, 28)) + 0.5 * s.noise(d, high, high * 3)
    x = 0.8 * roar * push + eject * s.sine(d, 260, 62, 0.03) * s.env(d, 0.001, 0.09) + 0.6 * eject * s.falling(d, 200, 4000, 500, 0.05)
    return np.tanh(1.3 * x + 0.5 * s.crackle(d, int(26 * d), rise, d * 0.7, 500, 3500))


def plasma(s, d, top, low, tau, wob):
    t = s.t(d)
    p = s.phase(d, top, low, tau * 0.45) + 2.2 * np.sin(2 * np.pi * wob * t) * np.exp(-t / tau)
    x = (np.sin(p + 1.5 * np.sin(p * 0.5)) + 0.4 * np.sin(2 * p)) * s.env(d, 0.006, tau)
    return np.tanh(1.5 * (x + 0.6 * s.falling(d, 120, 2600, 300, tau) + 0.25 * s.crackle(d, int(18 * d), 0.04, d * 0.6, 900, 4000)))


def ion(s, d, top, low, tau, sub):
    x = s.sine(d, top, low, tau * 0.5, 2.4, 1.41) * s.env(d, 0.002, tau) + 0.35 * s.sine(d, top * 2.02, low * 2.02, tau * 0.4) * s.env(d, 0.001, tau * 0.6)
    x += 0.5 * s.falling(d, 1200, 8000, 2200, tau * 0.4) + sub * s.sine(d, 170, 52, 0.05) * s.env(d, 0.002, tau * 1.2)
    return np.tanh(1.4 * x)


def laser(s, d, top, low, tau, body):
    t = s.t(d)
    x = s.saw(d, top, low, tau * 0.6, 5) * s.env(d, 0.002, tau) + body * s.saw(d, 190, 92, 0.12) * (1 + 0.5 * np.sin(2 * np.pi * 47 * t)) * s.env(d, 0.004, tau * 1.5)
    return np.tanh(1.2 * (x + 0.25 * s.falling(d, 3000, 9000, 4000, tau * 0.3)))


def flak(s):
    return gun(s, 1.0, 5000, 78, 0.09, (410, 690, 1130), 0.4) + 0.7 * s.crackle(1.0, 16, 0.05, 0.3, 1200, 6000)


def railgun(s):
    d = 2.4
    x = 1.6 * s.falling(d, 700, 11000, 1500, 0.05) + 1.1 * s.sine(d, 240, 38, 0.06) * s.env(d, 0.001, 0.32)
    x += 0.7 * s.sine(d, 5200, 160, 0.09, 1.8, 1.5) * s.env(d, 0.001, 0.22) + 0.3 * s.ring(d, (287, 541, 873, 1409), 0.55)
    return s.room(np.tanh(1.4 * x) + 1.8 * s.falling(d, 450, 9000, 700, 0.14) + 0.45 * s.crackle(d, 22, 0.08, 0.9), 1.8, 0.55)


def charge(step):
    """Un quart du maintien de 2 s ; les quatre montent, et se taisent si le pilote lâche avant la fin."""
    def build(s):
        d, t = 0.62, s.t(0.62)
        f = 62 * 1.42 ** (step + t / 0.5)
        p = 2 * np.pi * np.cumsum(f) / SR
        swell = np.clip(t / 0.1, 0, 1) * np.clip((d - t) / 0.12, 0, 1) * (0.55 + 0.15 * step)
        x = np.sin(p) + 0.5 * np.sin(2 * p + 0.6 * np.sin(p * 0.5)) + 0.22 * (1 + step * 0.5) * np.sin(6.02 * p)
        return np.tanh(1.2 * x * swell) + 0.35 * s.crackle(d, 2 + 3 * step, 0.05, 0.5) + 0.35 * s.ring(d, (620, 1010), 0.05) * swell.max()
    return build


def emp(s):
    d, t = 1.4, s.t(1.4)
    x = s.saw(d, 1500, 70, 0.11, 6) * s.env(d, 0.002, 0.3) * (1 + 0.8 * np.sin(2 * np.pi * (34 - 14 * t) * t)) + 1.3 * s.sine(d, 200, 44, 0.07) * s.env(d, 0.002, 0.35)
    return np.tanh(1.3 * (x + 0.4 * s.falling(d, 1500, 9000, 2500, 0.08))) + 0.65 * s.crackle(d, 34, 0.06, 0.95)


def disruptor(s):
    d, t = 0.9, s.t(0.9)
    swell = np.exp(-((t - 0.1) / 0.07) ** 2) + 0.55 * np.exp(-((t - 0.28) / 0.09) ** 2) + 0.28 * np.exp(-((t - 0.48) / 0.11) ** 2)
    x = (s.sine(d, 330, 210, 0.4, 1.2, 1.5) + 0.6 * s.sine(d, 337, 214, 0.4)) * swell + 0.35 * s.ring(d, (1320, 1980, 2790), 0.22)
    return np.tanh(1.3 * (x + 0.6 * s.sine(d, 150, 60, 0.05) * s.env(d, 0.002, 0.12)))


def torpedo(s):
    d = 2.8
    clunk = gun(s, d, 1800, 58, 0.09, (180, 312, 505)) + 0.5 * s.noise(d, 900, 5000) * s.env(d, 0.01, 0.11)
    return clunk + 1.1 * late(rocket(s, d, 45, 700, 0.35, 0.75, 0.3), 0.22)


def blast(d, deep, tau, crack, debris):
    def build(s):
        x = boom(s, d, deep, tau, crack) + 0.7 * s.noise(d, 30, 170) * s.env(d, 0.05, tau * 2.4)
        return x + 0.45 * s.crackle(d, debris, 0.12, d * 0.65, 500, 3800)
    return build


# nom : recette, niveau perçu (voir loud), sous-titre français, anglais, tirs par seconde pour l'écoute
SOUNDS = {
    "gatling": (lambda s: gun(s, 0.30, 5200, 105, 0.028, (930, 1510)), 0.095, "Tir de Gatling", "Gatling fires", 10),
    "heavy_machinegun": (lambda s: gun(s, 0.42, 4200, 84, 0.042, (610, 1040, 1720)), 0.11, "Tir de mitrailleuse lourde", "Heavy machine gun fires", 6),
    "autocannon": (lambda s: gun(s, 0.65, 3800, 68, 0.065, (430, 760, 1290), 0.22), 0.125, "Tir de canon automatique", "Autocannon fires", 3),
    "heavy_cannon": (lambda s: gun(s, 1.4, 3400, 50, 0.13, (240, 415, 700), 0.5), 0.155, "Tir de canon lourd", "Heavy cannon fires", 1.5),
    "flak": (flak, 0.14, "Tir de canon à fragmentation", "Flak cannon fires", 1.5),
    "artillery": (lambda s: boom(s, 2.0, 41, 0.22, 2400) + 0.25 * s.ring(2.0, (150, 263, 441), 0.4), 0.165, "Tir d'artillerie", "Artillery fires", 0.5),
    "railgun": (railgun, 0.19, "Tir de railgun", "Railgun fires", 0),
    "ion_cannon": (lambda s: ion(s, 0.45, 1500, 260, 0.09, 0.4), 0.1, "Tir ionique", "Ion cannon fires", 4),
    "heavy_ion": (lambda s: ion(s, 1.1, 980, 120, 0.21, 1.1), 0.14, "Tir ionique lourd", "Heavy ion cannon fires", 1.5),
    "light_laser": (lambda s: laser(s, 0.22, 2300, 780, 0.045, 0.25), 0.085, "Tir de laser léger", "Light laser fires", 10),
    "heavy_laser": (lambda s: laser(s, 0.75, 1150, 230, 0.15, 0.9), 0.115, "Tir de laser lourd", "Heavy laser fires", 2.5),
    "light_plasma": (lambda s: plasma(s, 0.55, 720, 170, 0.11, 21), 0.11, "Tir de plasma léger", "Light plasma fires", 3),
    "medium_plasma": (lambda s: plasma(s, 0.95, 520, 105, 0.19, 15), 0.135, "Tir de plasma moyen", "Medium plasma fires", 1.5),
    "heavy_plasma": (lambda s: plasma(s, 1.6, 360, 58, 0.34, 10), 0.16, "Tir de plasma lourd", "Heavy plasma fires", 0.8),
    "light_missile": (lambda s: rocket(s, 1.1, 260, 2600, 0.06, 0.24, 0.6), 0.12, "Départ de missile léger", "Light missile launches", 0.8),
    "standard_missile": (lambda s: rocket(s, 1.5, 150, 1700, 0.10, 0.36, 0.85), 0.14, "Départ de missile", "Missile launches", 0.4),
    "heavy_missile": (lambda s: rocket(s, 2.1, 80, 1100, 0.16, 0.55, 1.1), 0.165, "Départ de missile lourd", "Heavy missile launches", 0),
    "torpedo": (torpedo, 0.175, "Départ de torpille", "Torpedo launches", 0),
    "emp_cannon": (emp, 0.15, "Tir de canon EMP", "EMP cannon fires", 1),
    "disruptor": (disruptor, 0.125, "Tir de disrupteur", "Disruptor fires", 2),
    "interceptor": (lambda s: rocket(s, 0.6, 700, 5200, 0.02, 0.11, 0.7), 0.12, "Tir anti-IEM", "Anti-EMP turret fires", 0),
    "intercepted": (lambda s: np.tanh(ion(s, 0.9, 420, 1500, 0.12, 0.5) + 0.5 * s.ring(0.9, (1180, 1770, 2630), 0.2)) + 0.6 * s.crackle(0.9, 22, 0, 0.5), 0.13,
                    "Impulsion EMP interceptée", "EMP pulse intercepted", 0),
    **{f"railgun_charge_{i + 1}": (charge(i), 0.05 + 0.018 * i, "Charge du railgun", "Railgun charges", 0) for i in range(4)},
    "blast_light_missile": (blast(1.4, 62, 0.13, 3600, 14), 0.15, "Explosion", "Explosion", 0),
    "blast_artillery": (blast(1.7, 54, 0.17, 2800, 22), 0.165, "Explosion", "Explosion", 0),
    "blast_standard_missile": (blast(1.9, 48, 0.20, 3000, 24), 0.175, "Explosion", "Explosion", 0),
    "blast_heavy_missile": (blast(2.5, 40, 0.28, 2500, 34), 0.19, "Grosse explosion", "Large explosion", 0),
    "blast_torpedo": (blast(3.4, 32, 0.42, 2200, 50), 0.21, "Énorme explosion", "Huge explosion", 0),
}


def loud(x):
    """Niveau perçu : pondération A (sensibilité de l'oreille), moyenne des 60 ms les plus fortes."""
    n = len(x)
    f = np.fft.rfftfreq(n, 1 / SR) + 1e-6
    a = 12194 ** 2 * f ** 4 / ((f ** 2 + 20.6 ** 2) * np.sqrt((f ** 2 + 107.7 ** 2) * (f ** 2 + 737.9 ** 2)) * (f ** 2 + 12194 ** 2)) * 1.26
    y, w = np.fft.irfft(np.fft.rfft(x) * a, n), int(0.06 * SR)
    return np.sqrt(np.max(np.convolve(y ** 2, np.ones(w) / w, "valid")[::64]))


# Armes à 3 tirs par seconde ou plus, adoucies à la demande de l'utilisateur : part du niveau, attaque, coupure des aigus (Hz)
SOFT = {"gatling": (0.55, 0.3, 2600), "light_laser": (0.5, 0.0, 2400), "heavy_machinegun": (0.6, 0.4, 2600), "ion_cannon": (0.6, 0.2, 2600),
        "autocannon": (0.7, 0.6, 3000), "light_plasma": (0.7, 0.4, 2600)}


# Portée en blocs ; 88 pour les autres
RANGE = {**dict.fromkeys(("light_laser", "gatling", "heavy_machinegun", "ion_cannon", "light_plasma", "interceptor"), 64),
         **dict.fromkeys(("heavy_cannon", "artillery", "heavy_plasma", "heavy_missile", "torpedo", "emp_cannon", "blast_light_missile"), 112),
         "railgun": 144, "blast_artillery": 128, "blast_standard_missile": 128, "blast_heavy_missile": 160, "blast_torpedo": 192}
WALL = 0.7  # niveau de la version étouffée : ce qui passe un bloc plein (PER_WALL dans CombatSounds)


def muffle(x, level):
    """Le même son derrière un mur : graves gardés, claquement et aigus arrêtés."""
    f = np.fft.rfftfreq(len(x), 1 / SR)
    return finish(np.fft.irfft(np.fft.rfft(x) / (1 + (f / 650) ** 2), len(x)), level * WALL, 0, 1500)


def finish(x, level, punch, cut=11000):
    n, t = len(x), np.arange(len(x)) / SR
    f = np.fft.rfftfreq(n, 1 / SR) + 1e-6
    x = np.fft.irfft(np.fft.rfft(x) / np.sqrt((1 + (42 / f) ** 4) * (1 + (f / cut) ** 6)), n)
    x *= 1 + punch * np.exp(-t / 0.009)
    fade = min(int(0.05 * SR), n // 4)
    x[-fade:] *= np.linspace(1, 0, fade) ** 2
    x[:44] *= np.linspace(0, 1, 44)
    for _ in range(8):
        x *= level / loud(x)
        over = np.abs(x) > 0.6
        x[over] = np.sign(x[over]) * (0.6 + 0.3 * np.tanh((np.abs(x[over]) - 0.6) / 0.3))
    return x


def render(job):
    name, variant = job
    part, punch, cut = SOFT.get(name, (1, 0 if "charge" in name else 1.3, 11000))
    x = finish(SOUNDS[name][0](Synth(name, variant)), SOUNDS[name][1] * part, punch, cut)
    sf.write(f"{A}/sounds/weapon/{name}_{variant + 1}_muffled.ogg", muffle(x, loud(x)).astype(np.float32), SR, format="OGG", subtype="VORBIS")
    path = f"{A}/sounds/weapon/{name}_{variant + 1}.ogg"
    sf.write(path, x.astype(np.float32), SR, format="OGG", subtype="VORBIS")
    back, rate = sf.read(path)
    s = np.abs(np.fft.rfft(back, 1 << 17)) ** 2
    f = np.fft.rfftfreq(1 << 17, 1 / SR)
    bands = np.array([s[(f >= a) & (f < b)].sum() for a, b in zip(np.geomspace(30, 9000, 11)[:-1], np.geomspace(30, 9000, 11)[1:])])
    env = np.abs(back)
    return name, variant, back, dict(rate=rate, mono=back.ndim == 1, dur=len(back) / SR, peak=env.max(), loud=loud(back), at=int(np.argmax(env > 0.4 * env.max())) / SR,
                                     end=env[-200:].max(), center=float((f * s).sum() / s.sum()), bands=np.log10(bands / bands.sum() + 1e-5), size=os.path.getsize(path))


def main():
    os.makedirs(f"{A}/sounds/weapon", exist_ok=True)
    os.makedirs(os.path.dirname(PAGE), exist_ok=True)
    with ProcessPoolExecutor(6) as pool:
        done = list(pool.map(render, [(n, v) for n in SOUNDS for v in range(VARIANTS)]))
    with open(f"{A}/sounds.json", "w", encoding="utf-8", newline="\n") as f:
        json.dump({f"weapon.{n}{e.replace('_', '.')}": {"sounds": [{"name": f"{NS}:weapon/{n}_{v + 1}{e}", "preload": True, "attenuation_distance": RANGE.get(n, 88)}
                                                                  for v in range(VARIANTS)], "subtitle": f"subtitles.{NS}.weapon.{n}"}
                   for n in SOUNDS for e in ("", "_muffled")}, f, indent=2)
        f.write("\n")
    bad, first = [], {n: m for n, v, _, m in done if v == 0}
    for n, v, x, m in done:
        slow = 0.2 if n.startswith("railgun_charge") else 0.13 if n in ("disruptor", "heavy_missile", "intercepted") else 0.06
        if not m["mono"] or m["peak"] > 0.97 or abs(m["loud"] / SOUNDS[n][1] / SOFT.get(n, (1,))[0] - 1) > 0.15 or m["at"] > slow or m["end"] > 0.01:
            bad.append((n, v, {k: round(float(m[k]), 3) for k in ("peak", "loud", "at", "end")}))
        y, rate = sf.read(f"{A}/sounds/weapon/{n}_{v + 1}_muffled.ogg")
        part = loud(y) / m["loud"]
        if rate != SR or y.ndim != 1 or np.abs(y).max() > 0.97 or not 0.6 < part < 0.8:
            bad.append((n, v, "étouffé", round(float(part), 2), round(float(np.abs(y).max()), 2)))
    for n, m in first.items():
        near = min((np.sqrt(((m["bands"] - o["bands"]) ** 2).mean()) + abs(np.log2(m["dur"] / o["dur"])) * 0.3, k) for k, o in first.items() if k != n)
        print(f"{n:24s} {m['dur']:.2f} s  crête {m['peak']:.2f}  niveau {m['loud']:.2f}  attaque {m['at'] * 1000:3.0f} ms  centre {m['center']:5.0f} Hz  plus proche {near[1]} ({near[0]:.2f})")
    print(f"{len(done)} fichiers, {sum(m['size'] for *_, m in done) // 1024} Ko ; hors limites : {bad or 'aucun'}")
    page({n: [x for k, v, x, _ in done if k == n] for n in SOUNDS})
    sys.exit(bool(bad))


def page(clips):
    def data(x):
        b = io.BytesIO()
        sf.write(b, np.clip(x, -1, 1).astype(np.float32), SR, format="MP3")
        return "data:audio/mpeg;base64," + base64.b64encode(b.getvalue()).decode()

    def mix(parts, gain=1.0):
        out = np.zeros(max(int(a * SR) + len(x) for a, x in parts))
        for a, x in parts:
            out[int(a * SR):int(a * SR) + len(x)] += x
        return 0.95 * np.tanh(out * gain / 0.95)

    names = {v[0]: v[1] for v in WEAPONS}
    rows = {}
    for title, ids in FAMILIES:
        cards = []
        for i in ids:
            c, rate = clips[i], SOUNDS[i][4]
            buttons = [("1 tir", c[0]), ("Derrière un mur", sf.read(f"{A}/sounds/weapon/{i}_1_muffled.ogg")[0])]
            if rate:
                buttons.append(("Rafale", mix([(k / rate, c[k % 3]) for k in range(max(3, int(2 * rate)))])))
            if i == "railgun":
                buttons.append(("Charge + tir", mix([(k * 0.5, clips[f"railgun_charge_{k + 1}"][0]) for k in range(4)] + [(2, c[0])])))
            if "blast_" + i in clips:
                buttons.append(("Explosion", clips["blast_" + i][0]))
            cards.append(f"<div class=card><b>{names[i]}</b>" + "".join(f"<button data-s='{data(x)}'>{t}</button>" for t, x in buttons) + "</div>")
        rows[title] = "".join(cards)
    html = """<!DOCTYPE html><html lang=fr><meta charset=utf-8><title>Sons des armes</title><meta name=viewport content="width=device-width">
<style>body{font:15px system-ui;background:#14181f;color:#e8ecf2;margin:0;padding:24px;max-width:1000px;margin:auto}h1{font-size:22px}h2{font-size:15px;color:#f5b942;margin:22px 0 8px}
.g{display:grid;grid-template-columns:repeat(auto-fill,minmax(230px,1fr));gap:10px}.card{background:#1f2631;border-radius:8px;padding:12px}.card b{display:block;margin-bottom:8px}
button{background:#33405a;color:#fff;border:0;border-radius:6px;padding:7px 11px;margin:0 6px 6px 0;cursor:pointer;font:inherit}button:hover,button:focus-visible{background:#4a6fd0}</style>
<h1>SpaceCraft Combat : sons des armes</h1><p>Clique pour écouter. Baisse un peu le volume avant les explosions.</p>""" + "".join(
        f"<h2>{t}</h2><div class=g>{r}</div>" for t, r in rows.items()) + """
<script>let a;document.onclick=e=>{const s=e.target.dataset.s;if(s){a&&a.pause();a=new Audio(s);a.play()}}</script></html>"""
    with open(PAGE, "w", encoding="utf-8") as f:
        f.write(html)
    print(f"page d'écoute : {os.path.getsize(PAGE) // 1024} Ko")


WEAPONS = [("gatling", "Gatling"), ("heavy_machinegun", "Mitrailleuse lourde"), ("autocannon", "Canon automatique"), ("heavy_cannon", "Canon lourd"), ("flak", "Canon à fragmentation"),
           ("artillery", "Artillerie"), ("railgun", "Railgun"), ("ion_cannon", "Canon ionique"), ("heavy_ion", "Canon ionique lourd"), ("light_laser", "Laser léger"),
           ("heavy_laser", "Laser lourd"), ("light_plasma", "Plasma léger"), ("medium_plasma", "Plasma moyen"), ("heavy_plasma", "Plasma lourd"), ("light_missile", "Missile léger"),
           ("standard_missile", "Missile standard"), ("heavy_missile", "Missile lourd"), ("torpedo", "Torpille"), ("emp_cannon", "Canon EMP"), ("disruptor", "Disrupteur"),
           ("interceptor", "Tourelle anti-IEM : tir"), ("intercepted", "Tourelle anti-IEM : interception")]
FAMILIES = [("Balles et obus", [w[0] for w in WEAPONS[:7]]), ("Ionique et laser", [w[0] for w in WEAPONS[7:11]]), ("Plasma", [w[0] for w in WEAPONS[11:14]]),
            ("Missiles et torpille", [w[0] for w in WEAPONS[14:18]]), ("Armes spéciales et défense", [w[0] for w in WEAPONS[18:]])]

if __name__ == "__main__":
    main()
