# Nordlogix Automation - robot range assets (ASCII only, python3 + Pillow).
# Writes: swatch textures (textures/entity/robot*.png, 16x16 = 4x4 cells of 4 px, one flat colour per cell, see RobotParts), base tiles
# (textures/block/robot_arm.png and robot_*_base.png), swatch copies for the item models, the block models (the fixed base: plinth and column),
# the item models (the arm in the compact pose of RobotParts.itemPose, boxes read from the dump of RobotPartsTest), blockstates, loot tables,
# recipes, and the recoloured teach pendant. Usage:
#   ROBOT_DUMP_DIR=/tmp/robot_dump ./gradlew test --tests '*RobotPartsTest*'
#   python3 tools/gen_robots.py /tmp/robot_dump
import json, os, sys, math
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
TEX = os.path.join(ROOT, "assets", "mcautomation", "textures")
MOD = os.path.join(ROOT, "assets", "mcautomation", "models")
STATE = os.path.join(ROOT, "assets", "mcautomation", "blockstates")
LOOT = os.path.join(ROOT, "data", "mcautomation", "loot_table", "blocks")
RECIPE = os.path.join(ROOT, "data", "mcautomation", "recipe")

# swatch cells: body, body shade, joint, joint dark, accent, steel, pad, cable
PALETTES = {
    "ind": [(232, 236, 238), (186, 194, 202), (112, 128, 148), (62, 76, 94), (242, 196, 36), (176, 184, 192), (30, 34, 40), (46, 58, 74)],
    "cobot": [(240, 242, 244), (196, 204, 212), (128, 146, 168), (82, 100, 124), (60, 148, 232), (176, 184, 192), (40, 48, 60), (70, 86, 108)],
    "generic": [(140, 156, 176), (104, 120, 140), (226, 230, 234), (176, 184, 194), (242, 196, 36), (176, 184, 192), (30, 34, 40), (60, 70, 84)],
}
ENTITY = {"ind": "robot", "cobot": "robot_cobot", "generic": "robot_generic"}
FAMILY = {"INDUSTRIAL": "ind", "COBOT": "cobot", "GENERIC": "generic"}
TILE = {"ind": "robot_arm", "cobot": "robot_cobot_base", "generic": "robot_generic_base"}
SW = {"ind": "robot_sw_ind", "cobot": "robot_sw_cobot", "generic": "robot_sw_generic"}
BLOCK_ID = {"ra_3": "robot_arm_mini", "ra_6": "robot_arm", "ra_12": "robot_arm_large", "cx_3": "cobot_arm_small", "cx_6": "cobot_arm", "ga_8": "robot_arm_general"}
# fixed base per model: plinth (x0, y0, z0, x1, y1, z1) and column, in block pixels
BASES = {
    "ra_3": ((1, 0, 1, 15, 2, 15), (3, 2, 3, 13, 6, 13)),
    "ra_6": ((1, 0, 1, 15, 3, 15), (3, 3, 3, 13, 8, 13)),
    "ra_12": ((0, 0, 0, 16, 4, 16), (1, 4, 1, 15, 10, 15)),
    "cx_3": ((2, 0, 2, 14, 2, 14), (4, 2, 4, 12, 6, 12)),
    "cx_6": ((2, 0, 2, 14, 2, 14), (4, 2, 4, 12, 6, 12)),
    "ga_8": ((1, 0, 1, 15, 3, 15), (3, 3, 3, 13, 8, 13)),
}
HAZ = (242, 196, 36)


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def swatch(fam):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for i, c in enumerate(PALETTES[fam]):
        cx, cy = (i & 3) * 4, (i >> 2) * 4
        for y in range(4):
            for x in range(4):
                im.putpixel((cx + x, cy + y), c + (255,))
    return im


def tile(fam):
    """16x16 base tile: panel seams, 4 bolts, and a hazard band (industrial, generic) or an accent band (cobot) on the plinth rows."""
    pal = PALETTES[fam]
    body, seam, bolt, acc = (pal[2] if fam != "generic" else pal[0]), pal[3], (214, 220, 226), pal[4]
    if fam == "generic":
        body, seam = (150, 164, 180), (84, 98, 118)
    im = Image.new("RGBA", (16, 16), body + (255,))
    for y in (0, 4, 8, 9, 12):
        for x in range(16):
            im.putpixel((x, y), seam + (255,))
    for y in range(13, 16):
        for x in range(16):
            if fam == "cobot":
                im.putpixel((x, y), acc + (255,))
            else:
                im.putpixel((x, y), (HAZ if ((x + y) // 2) % 2 == 0 else (22, 22, 24)) + (255,))
    for (bx, by) in ((1, 1), (13, 1), (1, 6), (13, 6)):
        for dx in range(2):
            for dy in range(2):
                im.putpixel((bx + dx, by + dy), bolt + (255,))
    return im


def faces(tex):
    return {d: {"texture": tex} for d in ("north", "south", "east", "west", "up", "down")}


def base_elements(mid, tex="#base"):
    plinth, col = BASES[mid]
    return [{"name": "plinth", "from": list(plinth[:3]), "to": list(plinth[3:]), "faces": faces(tex)},
            {"name": "column", "from": list(col[:3]), "to": list(col[3:]), "faces": faces(tex)}]


DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [1.5, -2.4, 0], "scale": [0.55, 0.55, 0.55]},
    "ground": {"scale": [0.4, 0.4, 0.4]},
    "fixed": {"translation": [0, -2, 0], "scale": [0.55, 0.55, 0.55]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.45, 0.45, 0.45]},
}


def item_model(mid, fam, dump):
    scale = dump["scale"]
    boxes = dump["poses"]["item"]
    lo = [1e9] * 3
    hi = [-1e9] * 3
    els = []
    for b in boxes:
        hw = [sum(abs(b["r"][i][j]) * b["h"][j] for j in range(3)) * scale for i in range(3)]
        c = [v * scale for v in b["c"]]
        f = [c[i] - hw[i] for i in range(3)]
        t = [c[i] + hw[i] for i in range(3)]
        els.append((f, t, b["s"]))
        for i in range(3):
            lo[i], hi[i] = min(lo[i], f[i]), max(hi[i], t[i])
    k = min(1.0, 26.0 / max(hi[1], 1), 28.0 / max(hi[0] - lo[0], hi[2] - lo[2]))
    cx, cz = (lo[0] + hi[0]) / 2, (lo[2] + hi[2]) / 2

    def m(v, i):
        return round((8 + (v - (cx if i == 0 else cz)) * k) if i != 1 else v * k, 3)
    out = []
    for e in base_elements(mid):
        out.append({"name": e["name"], "from": [round(8 + (e["from"][0] - 8) * k, 3), round(e["from"][1] * k, 3), round(8 + (e["from"][2] - 8) * k, 3)],
                    "to": [round(8 + (e["to"][0] - 8) * k, 3), round(e["to"][1] * k, 3), round(8 + (e["to"][2] - 8) * k, 3)], "faces": faces("#base")})
    for (f, t, s) in els:
        u = (s & 3) * 4 + 1
        v = (s >> 2) * 4 + 1
        fc = {d: {"texture": "#sw", "uv": [u, v, u + 2, v + 2]} for d in ("north", "south", "east", "west", "up", "down")}
        out.append({"from": [m(f[0], 0), m(f[1], 1), m(f[2], 2)], "to": [m(t[0], 0), m(t[1], 1), m(t[2], 2)], "faces": fc})
    return {"parent": "minecraft:block/block", "textures": {"base": "mcautomation:block/" + TILE[fam], "sw": "mcautomation:block/" + SW[fam], "particle": "mcautomation:block/" + TILE[fam]},
            "elements": out, "display": DISPLAY}


def write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=1)


RECIPES = {
    "robot_arm_mini": (["IPI", "CDC", "I I"], {"I": ("tag", "c:ingots/iron"), "P": ("item", "minecraft:piston"), "C": ("tag", "c:ingots/copper"), "D": ("item", "mcautomation:drive")}),
    "cobot_arm_small": (["QPQ", "CDC", "IRI"], {"I": ("tag", "c:ingots/iron"), "P": ("item", "minecraft:piston"), "C": ("tag", "c:ingots/copper"), "D": ("item", "mcautomation:drive"),
                                                "Q": ("tag", "c:gems/quartz"), "R": ("item", "minecraft:comparator")}),
    "cobot_arm": (["IQI", "CRC", "IDI"], {"I": ("tag", "c:ingots/iron"), "Q": ("tag", "c:gems/quartz"), "C": ("tag", "c:ingots/copper"), "R": ("item", "mcautomation:cobot_arm_small"), "D": ("item", "mcautomation:drive")}),
    "robot_arm_general": (["IPI", "CRC", "IDI"], {"I": ("tag", "c:ingots/iron"), "P": ("item", "minecraft:hopper"), "C": ("tag", "c:ingots/copper"), "R": ("item", "mcautomation:robot_arm"), "D": ("item", "mcautomation:drive")}),
}


def main(dump_dir):
    for fam in PALETTES:
        save(swatch(fam), os.path.join(TEX, "entity", ENTITY[fam] + ".png"))
        save(swatch(fam), os.path.join(TEX, "block", SW[fam] + ".png"))
        save(tile(fam), os.path.join(TEX, "block", TILE[fam] + ".png"))
    for mid, bid in BLOCK_ID.items():
        dump = json.load(open(os.path.join(dump_dir, mid + ".json")))
        fam = FAMILY[dump["family"]]
        write_json(os.path.join(MOD, "block", bid + ".json"), {"parent": "minecraft:block/block", "textures": {"base": "mcautomation:block/" + TILE[fam], "particle": "mcautomation:block/" + TILE[fam]},
                                                                  "elements": base_elements(mid)})
        write_json(os.path.join(MOD, "item", bid + ".json"), item_model(mid, fam, dump))
        write_json(os.path.join(STATE, bid + ".json"), {"variants": {"": {"model": "mcautomation:block/" + bid}}})
        write_json(os.path.join(LOOT, bid + ".json"), {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "mcautomation:" + bid}],
                                                                                              "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    for bid, (pattern, key) in RECIPES.items():
        write_json(os.path.join(RECIPE, bid + ".json"), {"type": "minecraft:crafting_shaped", "category": "redstone",
                                                          "key": {k: ({"tag": v[1]} if v[0] == "tag" else {"item": v[1]}) for k, v in key.items()}, "pattern": pattern,
                                                          "result": {"id": "mcautomation:" + bid, "count": 1}})
    # teach pendant: white / blue-grey / yellow instead of dark grey / orange
    p = os.path.join(TEX, "item", "teach_pendant.png")
    im = Image.open(p).convert("RGBA")
    remap = {(30, 32, 36): (62, 76, 94), (28, 28, 32): (62, 76, 94), (70, 76, 82): (112, 128, 148), (68, 72, 78): (112, 128, 148), (190, 92, 14): (200, 160, 24),
             (238, 126, 20): (242, 196, 36), (200, 206, 212): (232, 236, 238)}
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = im.getpixel((x, y))
            if a and (r, g, b) in remap:
                im.putpixel((x, y), remap[(r, g, b)] + (a,))
    im.save(p)
    print("done")


if __name__ == "__main__":
    main(sys.argv[1])
