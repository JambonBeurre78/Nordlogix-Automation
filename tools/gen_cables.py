# Field cables in the spirit of AE2 covered cables (own art: whole-colour sleeve, straight runs are plain tubes,
# hubs only at corners, tees and ends): a thin and a dense cable, neutral or in the 16 dye colours (tinted jacket, so one
# set of models and textures serves every colour).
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
    # covered cable (AE2 "covered" spirit): the whole sleeve takes the colour, only a soft round shading and a faint
    # wrap texture; no stripe, no lights
    def covered(along, across, half):
        d = abs(across - 7.5)
        return 242 - 60 * (d / (half + 0.5)) ** 2
    tex("thin_u", lambda x, y: covered(y, x, 3))
    tex("thin_v", lambda x, y: covered(x, y, 3))
    # dense covered cable: the same plain sleeve, just thicker
    tex("dense_u", lambda x, y: covered(y, x, 4))
    tex("dense_v", lambda x, y: covered(x, y, 4))
    # grey middle band laid on every face of the sleeve (not tinted), like the AE2 covered cable
    tex("band", lambda x, y: 168 + (10 if (x + y) % 5 == 0 else 0) + (12 if x in (7, 8) else 0))
    # hubs: coloured cubes with a darker rim and a slightly raised middle
    def hub(x, y, a):
        d = max(abs(x - 7.5), abs(y - 7.5))
        half = 7.5 - a
        if d > half - 1: return 165
        if d > half - 2: return 238
        return 214
    tex("hub_thin", lambda x, y: hub(x, y, 4))
    tex("hub_dense", lambda x, y: hub(x, y, 3))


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


def band(lo, hi, z0, z1, w=1):
    """Grey middle band on the four long faces of a tube along z (plates 0.01 px proud, not tinted)."""
    m0, m1, e = 8 - w, 8 + w, 0.01
    g = lambda f, uv: {f: face("#band", uv, tint=False)}
    return [{"name": "band_up", "from": [m0, hi, z0], "to": [m1, hi + e, z1], "faces": g("up", [m0, z0, m1, z1])},
            {"name": "band_down", "from": [m0, lo - e, z0], "to": [m1, lo, z1], "faces": g("down", [m0, z0, m1, z1])},
            {"name": "band_east", "from": [hi, m0, z0], "to": [hi + e, m1, z1], "faces": g("east", [z0, 16 - m1, z1, 16 - m0])},
            {"name": "band_west", "from": [lo - e, m0, z0], "to": [lo, m1, z1], "faces": g("west", [z0, 16 - m1, z1, 16 - m0])}]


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
                 "hub": M + ":block/cable/hub_" + kind, "band": M + ":block/cable/band",
                 "particle": M + ":block/cable/%s_u" % kind}
    bw = 1.5 if dense else 1

    def model(path, els, extra=None):
        m = {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": textures_, "elements": els}
        if extra:
            m.update(extra)
        write(os.path.join(A, "models", path + ".json"), m)

    hub = {"name": "hub", "from": [h, h, h], "to": [16 - h] * 3,
           "faces": {f: face("#hub", [h, h, 16 - h, 16 - h]) for f in ("north", "south", "east", "west", "up", "down")}}
    model("block/cable/%s_hub" % kind, [hub])
    # arm from the block edge to the hub, pointing north; its outer end is a connector when it meets a device
    model("block/cable/%s_arm" % kind, [tube("arm", lo, hi, 0, h, kind)] + band(lo, hi, 0, h, bw))
    # the middle of a straight run, along z
    model("block/cable/%s_mid" % kind, [tube("mid", lo, hi, h, 16 - h, kind)] + band(lo, hi, h, 16 - h, bw))
    model("item/" + block, [tube("tube", lo, hi, h, 16 - h, kind)] + band(lo, hi, h, 16 - h, bw) + [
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
