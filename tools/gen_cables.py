# Field cables in the AE2 spirit: a thin and a dense cable, neutral or in the 16 dye colours (tinted jacket, so one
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


def textures():
    td = os.path.join(A, "textures", "block", "cable")
    os.makedirs(td, exist_ok=True)
    # thin jacket: braided cover (diagonal weave), light grey to take the tint
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            w = (x + y) % 4
            v = [236, 214, 196, 214][w]
            if (x - y) % 8 == 0:
                v -= 18
            im.putpixel((x, y), (v, v, v, 255))
    im.save(os.path.join(td, "jacket.png"))
    # dense jacket: a bundle of conductors under a braid (ridges along the cable) with binding rings
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            ridge = [200, 232, 240, 214][x % 4]
            if (x + y) % 6 == 0:
                ridge -= 14
            if y % 8 == 0:
                ridge = 160
            im.putpixel((x, y), (ridge, ridge, ridge, 255))
    im.save(os.path.join(td, "jacket_dense.png"))
    # end cap: ring and the three conductors (not tinted except the ring area, drawn grey)
    im = Image.new("RGBA", (16, 16), (60, 64, 70, 255))
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            if d > 6.5:
                im.putpixel((x, y), (40, 42, 46, 255))
    for i, col in enumerate(((200, 40, 40), (40, 170, 70), (235, 140, 30))):
        for y in range(6, 10):
            for x in range(3 + i * 4, 5 + i * 4):
                im.putpixel((x, y), col + (255,))
    im.save(os.path.join(td, "end.png"))
    # ribbon: power (red), bus (green), I/O (orange) stripes, with a dark edge
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            col = (196, 36, 36) if x < 5 else (36, 160, 70) if x < 11 else (230, 140, 30)
            if x in (0, 15):
                col = (40, 42, 46)
            shade = 1.0 if y % 4 else 0.82
            im.putpixel((x, y), tuple(int(c * shade) for c in col) + (255,))
    im.save(os.path.join(td, "ribbon.png"))


def face(tex, uv, tint=True):
    f = {"uv": uv, "texture": tex}
    if tint:
        f["tintindex"] = 0
    return f


def box(name, a, b, tex, faces, tint=True, uvs=None):
    """An element from a to b with the listed faces; uv follows the face rectangle."""
    def uv(f):
        x0, y0, z0 = a
        x1, y1, z1 = b
        if f in ("north", "south"):
            return [x0, 16 - y1, x1, 16 - y0]
        if f in ("east", "west"):
            return [z0, 16 - y1, z1, 16 - y0]
        return [x0, z0, x1, z1]
    return {"name": name, "from": list(a), "to": list(b),
            "faces": {f: face(tex, (uvs or {}).get(f, uv(f)), tint) for f in faces}}


def models(dense):
    a = 3 if dense else 5
    arm = 4 if dense else 5
    jt = "#dense" if dense else "#jacket"
    name = "dense" if dense else "thin"
    tex = {"jacket": M + ":block/cable/jacket", "dense": M + ":block/cable/jacket_dense", "end": M + ":block/cable/end",
           "ribbon": M + ":block/cable/ribbon", "particle": M + ":block/cable/jacket" + ("_dense" if dense else "")}
    core = [box("core", (a, a, a), (16 - a, 16 - a, 16 - a), jt, ["north", "south", "east", "west", "up", "down"])]
    write(os.path.join(A, "models", "block", "cable", name + "_core.json"),
          {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": tex, "elements": core})

    def arm_els(south=False):
        z0, z1 = (0, a) if not south else (16 - a, 16)
        r0, r1 = (arm + 1, 16 - arm - 1)
        els = [box("arm", (arm, arm, z0), (16 - arm, 16 - arm, z1), jt, ["east", "west", "up", "down"]),
               box("ribbon", (r0, 16 - arm, z0), (r1, 16 - arm + 0.25, z1), "#ribbon", ["up", "east", "west"], tint=False,
                   uvs={"up": [0, 0, 16, 16 * (z1 - z0) / 16.0], "east": [0, 0, 16, 1], "west": [0, 0, 16, 1]})]
        # the cut end only shows at the block edge (against a device), a ring with the three conductors
        els[0]["faces"]["south" if south else "north"] = {"uv": [0, 0, 16, 16], "texture": "#end"}
        return els
    write(os.path.join(A, "models", "block", "cable", name + "_arm.json"),
          {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": tex, "elements": arm_els()})
    item = {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": tex,
            "elements": core + arm_els() + arm_els(True),
            "display": {"gui": {"rotation": [30, 45, 0], "scale": [0.8, 0.8, 0.8]}}}
    block = "field_cable_dense" if dense else "field_cable"
    write(os.path.join(A, "models", "item", block + ".json"), item)
    rot = {"north": {}, "south": {"y": 180}, "east": {"y": 90}, "west": {"y": 270}, "up": {"x": 270}, "down": {"x": 90}}
    parts = [{"apply": {"model": "%s:block/cable/%s_core" % (M, name)}}]
    for d, r in rot.items():
        parts.append({"when": {d: "true"}, "apply": dict({"model": "%s:block/cable/%s_arm" % (M, name)}, **r)})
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
