# Field cables in the AE2 spirit (own art, inspired by its covered / dense / smart cables: straight runs are
# plain tubes, hubs only at corners and tees): a thin and a dense cable, neutral or in the 16 dye colours (tinted jacket, so one
# set of models and textures serves every colour), a small power / bus / I/O ribbon along each arm.
# Called by tools/gen_assets.py; can also run alone. ASCII only.
import os, json
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(ROOT, "src", "main", "resources", "assets", "mcautomation")
D = os.path.join(ROOT, "src", "main", "resources", "data", "mcautomation")
M = "mcautomation"
DYES = ["white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple",
        "blue", "brown", "green", "red", "black"]


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=1)


def shade(across, half):
    """Round-tube shading: light along the middle line, darker towards the edges (across = distance from 7.5)."""
    t = min(1.0, abs(across) / (half + 0.5))
    return 1.0 - 0.38 * t * t


def tex(name, fn):
    td = os.path.join(A, "textures", "block", "cable")
    os.makedirs(td, exist_ok=True)
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            v = max(0, min(255, int(fn(x, y))))
            im.putpixel((x, y), (v, v, v, 255))
    im.save(os.path.join(td, name + ".png"))


def textures():
    # covered cable: coloured edges, a light band along the middle of every face, a faint wrap
    def covered(along, across):
        d = abs(across - 7.5)
        v = 255 if d < 1 else 222 if d < 2 else 168
        if d >= 2 and (along + across) % 4 == 0:
            v -= 12
        return v
    tex("thin_u", lambda x, y: covered(y, x))
    tex("thin_v", lambda x, y: covered(x, y))
    # dense cable: coloured ridges with dark grooves between them, a binding ring every 8 px
    ridge = [196, 240, 38, 228, 228, 38, 240, 196]
    def dense(along, across):
        i = int(across) - 4
        v = ridge[i] if 0 <= i < 8 else 196
        if along % 8 == 0 and v > 60:
            v = 150
        return v
    tex("dense_u", lambda x, y: dense(y, x))
    tex("dense_v", lambda x, y: dense(x, y))
    # thin hub: a node with a bevelled frame and a connector socket in the middle of each face
    def hub_thin(x, y):
        d = max(abs(x - 7.5), abs(y - 7.5))
        if d > 3: return 150
        if d > 2: return 245
        if d > 1: return 205
        return 70 if (x + y) % 2 else 250
    # dense hub: concentric squares around a dark socket
    def hub_dense(x, y):
        d = max(abs(x - 7.5), abs(y - 7.5))
        return [80, 250, 205, 160, 240, 140][min(5, int(d))]
    tex("hub_thin", hub_thin)
    tex("hub_dense", hub_dense)
    td = os.path.join(A, "textures", "block", "cable")
    # smart strip: dark band with small lights, red = power, green = bus, orange = I/O
    im = Image.new("RGBA", (16, 16))
    lanes = {(3, 4): (235, 60, 60), (7, 8): (70, 225, 110), (11, 12): (250, 175, 50)}
    for y in range(16):
        for x in range(16):
            col = (30, 32, 36)
            for (x0, x1), c in lanes.items():
                if x0 <= x <= x1 and (y + x0) % 4 != 0:
                    col = c
            im.putpixel((x, y), col + (255,))
    im.save(os.path.join(td, "ribbon.png"))


def face(t, uv, tint=True):
    f = {"uv": [round(v, 3) for v in uv], "texture": t}
    if tint:
        f["tintindex"] = 0
    return f


def tube(name, lo, hi, z0, z1, kind, ends=()):
    """A tube along z from z0 to z1, square section lo..hi: top / bottom take the texture shaded across u, the sides
    the one shaded across v; ends listed in `ends` get the connector cap."""
    faces = {"up": face("#%s_u" % kind, [lo, z0, hi, z1]), "down": face("#%s_u" % kind, [lo, z0, hi, z1]),
             "east": face("#%s_v" % kind, [z0, 16 - hi, z1, 16 - lo]), "west": face("#%s_v" % kind, [z0, 16 - hi, z1, 16 - lo])}
    for e in ends:
        faces[e] = face("#end", [0, 0, 16, 16], tint=False)
    return {"name": name, "from": [lo, lo, z0], "to": [hi, hi, z1], "faces": faces}


def ribbon(lo, hi, top, z0, z1):
    return {"name": "lights", "from": [lo, top, z0], "to": [hi, top + 0.25, z1],
            "faces": {"up": face("#ribbon", [0, z0, 16, z1], tint=False),
                      "east": face("#ribbon", [0, 0, 16, 1], tint=False), "west": face("#ribbon", [0, 0, 16, 1], tint=False)}}


def models(dense):
    kind = "dense" if dense else "thin"
    lo, hi = (4, 12) if dense else (5, 11)
    h = 3 if dense else 4
    block = "field_cable_dense" if dense else "field_cable"
    textures_ = {"thin_u": M + ":block/cable/thin_u", "thin_v": M + ":block/cable/thin_v",
                 "dense_u": M + ":block/cable/dense_u", "dense_v": M + ":block/cable/dense_v",
                 "hub": M + ":block/cable/hub_" + kind, "ribbon": M + ":block/cable/ribbon",
                 "particle": M + ":block/cable/%s_u" % kind}
    rl, rh = lo + 1, hi - 1

    def model(path, els, extra=None):
        m = {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": textures_, "elements": els}
        if extra:
            m.update(extra)
        write(os.path.join(A, "models", path + ".json"), m)

    hub = {"name": "hub", "from": [h, h, h], "to": [16 - h] * 3,
           "faces": {f: face("#hub", [h, h, 16 - h, 16 - h]) for f in ("north", "south", "east", "west", "up", "down")}}
    model("block/cable/%s_hub" % kind, [hub])
    # arm from the block edge to the hub, pointing north; its outer end is a connector when it meets a device
    model("block/cable/%s_arm" % kind, [tube("arm", lo, hi, 0, h, kind), ribbon(rl, rh, hi, 0, h)])
    # the middle of a straight run, along z
    cl, ch = lo - 1, hi + 1
    collar = {"name": "collar", "from": [cl, cl, 6], "to": [ch, ch, 10],
              "faces": {"up": face("#%s_u" % kind, [cl, 6, ch, 10]), "down": face("#%s_u" % kind, [cl, 6, ch, 10]),
                        "east": face("#%s_v" % kind, [6, 16 - ch, 10, 16 - cl]), "west": face("#%s_v" % kind, [6, 16 - ch, 10, 16 - cl]),
                        "north": face("#hub", [cl, 16 - ch, ch, 16 - cl]), "south": face("#hub", [cl, 16 - ch, ch, 16 - cl])}}
    model("block/cable/%s_mid" % kind, [tube("mid", lo, hi, h, 16 - h, kind), collar,
                                         ribbon(rl, rh, hi, h, 6), ribbon(rl, rh, hi, 10, 16 - h), ribbon(rl, rh, ch, 6, 10)])
    model("item/" + block, [tube("tube", lo, hi, h, 16 - h, kind), ribbon(rl, rh, hi, h, 16 - h),
                             dict(hub, name="end0", **{"from": [h, h, 0], "to": [16 - h, 16 - h, h]}),
                             dict(hub, name="end1", **{"from": [h, h, 16 - h], "to": [16 - h, 16 - h, 16]})],
          {"display": {"gui": {"rotation": [30, 45, 0], "scale": [0.9, 0.9, 0.9]},
                       "fixed": {"rotation": [0, 90, 0]}}})
    rot = {"north": {}, "south": {"y": 180}, "east": {"y": 90}, "west": {"y": 270}, "up": {"x": 270}, "down": {"x": 90}}
    parts = [{"when": {"shape": "junction"}, "apply": {"model": "%s:block/cable/%s_hub" % (M, kind)}},
             {"when": {"shape": "z"}, "apply": {"model": "%s:block/cable/%s_mid" % (M, kind)}},
             {"when": {"shape": "x"}, "apply": {"model": "%s:block/cable/%s_mid" % (M, kind), "y": 90}},
             {"when": {"shape": "y"}, "apply": {"model": "%s:block/cable/%s_mid" % (M, kind), "x": 90}}]
    for d, r in rot.items():
        parts.append({"when": {d: "true"}, "apply": dict({"model": "%s:block/cable/%s_arm" % (M, kind)}, **r)})
    write(os.path.join(A, "blockstates", block + ".json"), {"multipart": parts})
    # loot keeps the colour
    write(os.path.join(D, "loot_table", "blocks", block + ".json"), {
        "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":" + block, "functions": [
            {"function": "minecraft:copy_state", "block": M + ":" + block, "properties": ["color"]}]}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    # dyeing: 8 cables around a dye
    for dye in DYES:
        write(os.path.join(D, "recipe", "%s_%s.json" % (block, dye)), {
            "type": "minecraft:crafting_shaped", "category": "redstone", "group": block + "_dye",
            "key": {"C": {"item": M + ":" + block}, "D": {"item": "minecraft:%s_dye" % dye}},
            "pattern": ["CCC", "CDC", "CCC"],
            "result": {"id": M + ":" + block, "count": 8, "components": {"minecraft:block_state": {"color": dye}}}})


def run():
    textures()
    models(False)
    models(True)
    write(os.path.join(D, "recipe", "field_cable_dense.json"), {
        "type": "minecraft:crafting_shaped", "category": "redstone", "key": {"C": {"item": M + ":field_cable"}},
        "pattern": ["CC", "CC"], "result": {"id": M + ":field_cable_dense", "count": 1}})
    write(os.path.join(D, "recipe", "field_cable_from_dense.json"), {
        "type": "minecraft:crafting_shapeless", "category": "redstone", "ingredients": [{"item": M + ":field_cable_dense"}],
        "result": {"id": M + ":field_cable", "count": 4}})


if __name__ == "__main__":
    run()
    print("cables ok")
