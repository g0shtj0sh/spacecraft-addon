"""Convertit les modèles Blockbench du projet en ressources Minecraft : maillages, textures, états de blocs et objets.

Usage : python tools/modeles.py   (depuis spacecraft-combat ; lit ../armes animees et ../modeles blocs, écrit src/main/resources)
"""
import io
import json
import math
import random
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent.parent
SOURCE = HERE.parent
ASSETS = HERE / "src/main/resources/assets/spacecraft_combat"
NS = "spacecraft_combat"

SMALL, LARGE, LONG, CELL, WIDE = (1, 2, 1), (2, 2, 2), (1, 1, 3), (1, 1, 1), (2, 2, 1)
ARMS = {
    "heavy_machinegun": ("mitrailleuse_lourde_opti", SMALL), "autocannon": ("canon_automatique", SMALL),
    "ion_cannon": ("ionique_d", SMALL), "light_laser": ("laser_leger", SMALL), "light_plasma": ("plasma_leger", SMALL),
    "medium_plasma": ("plasma_moyen", SMALL), "light_missile": ("missiles_leger", SMALL), "artillery": ("artillerie", SMALL),
    "flak": ("fragmentation_c2", SMALL), "emp_cannon": ("canon_emp", SMALL), "disruptor": ("disrupteur", SMALL),
    "anti_emp_turret": ("tourelle_anti_iem", SMALL), "heavy_ion": ("canon_ionique_lourd", LARGE),
    "heavy_cannon": ("canon_lourd", LARGE), "torpedo": ("lance_torpilles", LARGE), "heavy_laser": ("laser_lourd", LARGE),
    "heavy_missile": ("missiles_lourd", LARGE), "heavy_plasma": ("plasma_lourd", LARGE), "railgun": ("railgun_c3", LONG),
}
DEVICES = {
    "power_distributor": ("distributeur_puissance", SMALL), "load_shedding_relay": ("relais_delestage", CELL),
    "targeting_computer_basic": ("ordinateur_ciblage_basique", CELL), "targeting_computer_advanced": ("ordinateur_ciblage_avance", CELL),
    "targeting_computer_military": ("ordinateur_ciblage_militaire", WIDE),
}
# Rotations de blockstate des 24 orientations (avant_haut).
TURNS = {'down_east': (90, 90, 0), 'down_north': (90, 0, 0), 'down_south': (90, 180, 0), 'down_west': (90, 270, 0), 'east_down': (180, 270, 0),
    'east_north': (90, 0, 270), 'east_south': (270, 0, 90), 'east_up': (0, 90, 0), 'north_down': (0, 0, 180), 'north_east': (0, 0, 90),
    'north_up': (0, 0, 0), 'north_west': (0, 0, 270), 'south_down': (180, 0, 0), 'south_east': (0, 180, 90), 'south_up': (0, 180, 0),
    'south_west': (0, 180, 270), 'up_east': (270, 270, 0), 'up_north': (270, 180, 0), 'up_south': (270, 0, 0), 'up_west': (270, 90, 0),
    'west_down': (180, 90, 0), 'west_north': (90, 0, 90), 'west_south': (270, 0, 270), 'west_up': (0, 270, 0)}
STEPS = [(0, -1, 0), (0, 1, 0), (0, 0, -1), (0, 0, 1), (-1, 0, 0), (1, 0, 0)]
# Coins de chaque face vus de l'extérieur : haut gauche, bas gauche, bas droite, haut droite (0 = from, 1 = to).
CORNERS = {
    "north": [(1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)], "south": [(0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)],
    "west": [(0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)], "east": [(1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)],
    "up": [(0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)], "down": [(0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1)],
}
GLOW_OFFSET = 0.05


def euler(rotation):
    x, y, z = (math.radians(a) for a in rotation)
    rx = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
    ry = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
    rz = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
    return rz @ ry @ rx


def faces(element, size, glow):
    """Quads d'un cube : 4 sommets (x, y, z, u, v), en unités du modèle ; second résultat : quads lumineux."""
    base, light = [], []
    lo, hi = np.array(element["from"], float), np.array(element["to"], float)
    inflate = element.get("inflate", 0) or 0
    lo, hi = lo - inflate, hi + inflate
    turn, origin = euler(element.get("rotation") or (0, 0, 0)), np.array(element.get("origin") or (0, 0, 0), float)
    for name, face in element["faces"].items():
        if face.get("texture") is None or not face.get("uv"):
            continue
        axis = {"west": 0, "east": 0, "up": 1, "down": 1, "north": 2, "south": 2}[name]
        if any(abs(hi[i] - lo[i]) < 1e-6 for i in range(3) if i != axis):
            continue
        u1, v1, u2, v2 = face["uv"]
        uv = [(u1, v1), (u1, v2), (u2, v2), (u2, v1)]
        shift = (face.get("rotation") or 0) // 90
        uv = [uv[(i + shift) % 4] for i in range(4)]
        points = [turn @ (np.array([(lo, hi)[c[i]][i] for i in range(3)]) - origin) + origin for c in CORNERS[name]]
        normal = np.cross(points[1] - points[0], points[2] - points[0])
        normal /= np.linalg.norm(normal)
        base.append([(*p, a / size[0], b / size[1]) for p, (a, b) in zip(points, uv)])
        if glow is not None:
            x1, x2 = sorted((u1, u2))
            y1, y2 = sorted((v1, v2))
            k = glow.shape[1] / size[0]
            area = glow[int(y1 * k):max(int(math.ceil(y2 * k)), int(y1 * k) + 1), int(x1 * k):max(int(math.ceil(x2 * k)), int(x1 * k) + 1), 3]
            if area.size and area.max() > 8:
                light.append([(*(p + normal * GLOW_OFFSET), a / size[0], b / size[1]) for p, (a, b) in zip(points, uv)])
    return base, light


class Model:
    def __init__(self, path, glow):
        data = json.loads(path.read_text(encoding="utf-8"))
        self.size = (data["resolution"]["width"], data["resolution"]["height"])
        elements = {e["uuid"]: e for e in data["elements"]}
        self.bones = []
        animated = {bone: True for a in data.get("animations", []) for bone in a["animators"]}

        def visit(node, parent, moving):
            index = len(self.bones)
            moving = moving or node["uuid"] in animated
            bone = {"name": node["name"], "parent": parent, "pivot": [float(v) for v in node["origin"]],
                "rotation": [float(v) for v in node.get("rotation") or (0, 0, 0)], "moving": moving, "base": [], "glow": []}
            self.bones.append(bone)
            for child in node["children"]:
                if isinstance(child, str):
                    base, light = faces(elements[child], self.size, glow)
                    bone["base"] += base
                    bone["glow"] += light
                else:
                    visit(child, index, moving)

        for node in data["outliner"]:
            if isinstance(node, dict):
                visit(node, -1, False)
        self.animations = {}
        for a in data.get("animations", []):
            tracks = {}
            for animator in a["animators"].values():
                bone = {}
                for key in sorted(animator["keyframes"], key=lambda k: k["time"]):
                    value = [float(key["data_points"][0][axis]) for axis in "xyz"]
                    # Convention Bedrock des animations : x et y de rotation, x de position, à l'envers de Minecraft.
                    if key["channel"] == "rotation":
                        value = [-value[0], -value[1], value[2]]
                    elif key["channel"] == "position":
                        value = [-value[0] / 16, value[1] / 16, value[2] / 16]
                    assert key["interpolation"] in ("linear", "catmullrom"), key["interpolation"]
                    bone.setdefault(key["channel"], []).append([round(key["time"], 4)] + [round(v, 5) + 0.0 for v in value])
                tracks[animator["name"]] = bone
            self.animations[a["name"].split(".")[-1]] = {"length": a["length"], "loop": a["loop"] == "loop", "bones": tracks}

    def baked(self, bone, quads):
        """Quads d'un os avec les rotations de repos de toute sa chaîne."""
        chain = []
        while bone is not None:
            if any(bone["rotation"]):
                chain.append((euler(bone["rotation"]), np.array(bone["pivot"])))
            bone = self.bones[bone["parent"]] if bone["parent"] >= 0 else None
        result = []
        for quad in quads:
            points = []
            for x, y, z, u, v in quad:
                p = np.array([x, y, z])
                for turn, pivot in chain:
                    p = turn @ (p - pivot) + pivot
                points.append((*p, u, v))
            result.append(points)
        return result


def flat(quads, move=lambda p: p):
    return [[round(float(v), 5) + 0.0 for x, y, z, u, w in quad for v in (*move((x, y, z)), u, w)] for quad in quads]


def write(path, data, pretty=True):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent="\t" if pretty else None, separators=None if pretty else (",", ":")) + "\n", encoding="utf-8")


def scorched(image, seed):
    """Peau abîmée : plus sombre, avec des taches de suie."""
    rng = np.random.default_rng(seed)
    a = np.array(image.convert("RGBA")).astype(float)
    h, w = a.shape[:2]
    noise = np.kron(rng.random((h // 4, w // 4)), np.ones((4, 4))) * 0.7 + rng.random((h, w)) * 0.3
    a[..., :3] *= np.where(noise > 0.62, 0.38, 0.8)[..., None]
    return Image.fromarray(a.clip(0, 255).astype("uint8"))


def primer(image):
    """Peau d'un bloc en cours de montage : métal nu, sans peinture ni voyant."""
    a = np.array(image.convert("RGBA")).astype(float)
    grey = a[..., :3].mean(axis=2, keepdims=True)
    a[..., :3] = grey * 0.45 * np.array([1.0, 0.97, 0.9]) + 48
    return Image.fromarray(a.clip(0, 255).astype("uint8"))


def creative_generator():
    """Générateur créatif : renvoie aux modèles du petit réacteur de SpaceCraft (cœur allumé), sans rien en recopier."""
    id, native = "creative_generator", "spacecraft:block/small_reactor_"
    cells = [(x, y, z) for z in range(2) for y in range(2) for x in range(2)]
    variants = {}
    for stage in ("complete", "damaged", "partial", "frame"):
        for orientation, turn in TURNS.items():
            for part, (x, y, z) in enumerate(cells):
                if stage == "frame":
                    mask = sum(1 << i for i, (dx, dy, dz) in enumerate(STEPS) if (x + dx, y + dy, z + dz) not in cells)
                    variant = {"model": f"spacecraft:block/construction_frame_cage_{mask}"}
                else:
                    suffix = {"complete": "_active_true", "damaged": "_active_true_damaged", "partial": "_partial"}[stage]
                    variant = {"fabric:type": "spacecraft:multicell_part", "model": f"{native}{x}{y}{z}{suffix}"}
                variant |= {k: v for k, v in zip("xyz", turn) if v}
                variants[f"build_stage={stage},orientation={orientation},part={part}"] = variant
    write(ASSETS / f"blockstates/{id}.json", {"variants": dict(sorted(variants.items()))})
    write(ASSETS / f"items/{id}.json", {"model": {"type": "minecraft:model", "model": f"{native}item"}})


def main():
    creative_generator()
    archive = zipfile.ZipFile(SOURCE / "armes animees/textures_et_animations_pour_le_code.zip")
    textures = ASSETS / "textures/block"
    textures.mkdir(parents=True, exist_ok=True)

    def picture(name, arm):
        if arm:
            return Image.open(io.BytesIO(archive.read(f"textures/{name}.png"))).convert("RGBA")
        return Image.open(SOURCE / f"modeles blocs/textures/{name}.png").convert("RGBA")

    for id, (name, shape) in {**ARMS, **DEVICES}.items():
        arm = id in ARMS
        skin, light = picture(name, arm), picture(name + "_lumiere", arm)
        model = Model(SOURCE / ("armes animees" if arm else "modeles blocs") / f"{name}.bbmodel", np.array(light))
        if id == "anti_emp_turret":
            # Toute la tête tourne : le corps qui porte le radar suit la visée.
            for bone in model.bones:
                bone["moving"] = bone["moving"] or bone["name"] == "lacet"
        skin.save(textures / f"{id}.png")
        light.save(textures / f"{id}_glow.png")
        scorched(skin, len(id) * 7 + 1).save(textures / f"{id}_damaged.png")
        primer(skin).save(textures / f"{id}_partial.png")
        if arm:
            picture(name + "_eteint", True).save(textures / f"{id}_off.png")

        sx, sy, sz = shape
        mx, mz = (sx - 1) // 2, (sz - 1) // 2
        cell = lambda p: (p[0] / 16 + sx / 2 - mx, p[1] / 16, p[2] / 16 + sz / 2 - mz)
        still = [b for b in model.bones if not b["moving"]]
        every = [q for b in model.bones for q in model.baked(b, b["base"])]
        lights = [q for b in model.bones for q in model.baked(b, b["glow"])]
        tex = {"skin": f"{NS}:block/{id}", "glow": f"{NS}:block/{id}_glow", "particle": f"{NS}:block/{id}_partial"}
        mesh = {"fabric:type": f"{NS}:mesh"}
        write(ASSETS / f"models/block/{id}.json", {**mesh, "textures": tex, "skin": flat([q for b in still for q in model.baked(b, b["base"])], cell),
            "glow": flat([q for b in still for q in model.baked(b, b["glow"])], cell)}, False)
        write(ASSETS / f"models/block/{id}_damaged.json", {"parent": f"{NS}:block/{id}", "textures": {"skin": f"{NS}:block/{id}_damaged"}})
        write(ASSETS / f"models/block/{id}_partial.json", {**mesh, "textures": {**tex, "skin": f"{NS}:block/{id}_partial"}, "skin": flat(every, cell),
            "glow": []}, False)
        write(ASSETS / f"models/block/{id}_cell.json", {**mesh, "textures": {"particle": f"{NS}:block/{id}_partial"}, "skin": [], "glow": []})

        # Objet : le modèle entier ramené dans un cube d'inventaire.
        points = np.array([p[:3] for q in every for p in q])
        low, high = points.min(axis=0), points.max(axis=0)
        scale = min(1.0, 17.0 / max(high - low))
        middle = (low + high) / 2
        fit = lambda p: tuple(((p[i] - middle[i]) * scale + 8) / 16 for i in range(3))
        write(ASSETS / f"models/item/{id}.json", {**mesh, "parent": "minecraft:block/block", "textures": tex, "skin": flat(every, fit), "glow": flat(lights, fit)}, False)
        write(ASSETS / f"items/{id}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/{id}"}})

        # États, cases dans l'ordre de SpaceCraft (x puis y puis z) : le corps entier sur la case principale, rien sur les autres.
        cells = [(x, y, z) for z in range(sz) for y in range(sy) for x in range(sx)]
        variants = {}
        for stage in ("complete", "damaged", "partial", "frame"):
            for orientation, (rx, ry, rz) in TURNS.items():
                for part, (x, y, z) in enumerate(cells):
                    key = f"build_stage={stage},orientation={orientation}" + (f",part={part}" if len(cells) > 1 else "")
                    if stage == "frame":
                        mask = sum(1 << i for i, (dx, dy, dz) in enumerate(STEPS) if (x + dx, y + dy, z + dz) not in cells)
                        variant = {"model": f"spacecraft:block/construction_frame_cage_{mask}"}
                    else:
                        main = (x, y, z) == (mx, 0, mz)
                        variant = {"fabric:type": f"{NS}:mesh", "model": f"{NS}:block/{id}" + ("_cell" if not main else "" if stage == "complete" else "_" + stage)}
                    variant |= {k: v for k, v in zip("xyz", (rx, ry, rz)) if v}
                    variants[key] = variant
        write(ASSETS / f"blockstates/{id}.json", {"variants": dict(sorted(variants.items()))})

        moving = [b for b in model.bones if b["moving"]]
        if moving:
            index = {id_: n for n, id_ in enumerate(i for i, b in enumerate(model.bones) if b["moving"])}
            for b in moving:
                parent = b["parent"]
                while parent >= 0 and not model.bones[parent]["moving"]:
                    assert not any(model.bones[parent]["rotation"]), name
                    parent = model.bones[parent]["parent"]
                b["link"] = index.get(parent, -1)
            write(ASSETS / f"arms/{id}.json", {"bones": [{"name": b["name"], "parent": b["link"], "pivot": [round(v, 5) for v in cell(b["pivot"])],
                "rotation": b["rotation"], "skin": flat(b["base"], cell), "glow": flat(b["glow"], cell)} for b in moving], "animations": model.animations}, False)
        print(f"{id:30} {len(every):4} quads, {len(lights):3} lumineux, {sum(len(b['base']) for b in moving):4} mobiles, {len(cells)} case(s)")


if __name__ == "__main__":
    main()
