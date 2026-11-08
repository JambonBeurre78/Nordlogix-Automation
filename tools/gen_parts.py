# Textures, models and item models of the AE2 parts (the small peripherals clipped on ME cables). ASCII only.
import os, json
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(ROOT, "src", "main", "resources", "assets", "mcautomation")
M = "mcautomation"

# name -> (item id, front colour, label bars)
PARTS = {
    "adapter": ("network_adapter", (60, 160, 230), "rj45"),
    "input": ("digital_input", (70, 200, 90), "in"),
    "output": ("digital_output", (230, 150, 50), "out"),
    "stock": ("stock_reader", (230, 70, 70), "stock"),
}
MODELS = {"adapter": "adapter", "input": "input", "output": "output", "analog_in": "analog_in", "analog_out": "analog_out",
          "terminal": "terminal", "stock": "stock"}


def front(name, col, kind):
    img = Image.new("RGBA", (16, 16), (46, 50, 58, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=(20, 22, 26, 255))
    d.rectangle([2, 2, 13, 13], fill=(30, 33, 40, 255))
    if kind == "rj45":
        # steel frame, dark recess, four coloured cubes round a copper core (the coupler look)
        d.rectangle([0, 0, 15, 15], fill=(150, 154, 158, 255))
        d.rectangle([0, 0, 15, 0], fill=(205, 210, 214, 255))
        d.rectangle([0, 15, 15, 15], fill=(98, 102, 106, 255))
        d.rectangle([2, 2, 13, 13], fill=(70, 73, 78, 255))
        d.rectangle([3, 3, 12, 12], fill=(54, 56, 60, 255))
        for (x, y, c) in ((3, 3, (60, 190, 100)), (10, 3, (214, 150, 70)), (3, 10, (70, 120, 210)), (10, 10, (190, 50, 40))):
            d.rectangle([x, y, x + 2, y + 2], fill=c + (255,))
            d.rectangle([x, y, x + 2, y], fill=tuple(min(255, v + 40) for v in c) + (255,))
        d.rectangle([6, 6, 9, 9], fill=(184, 112, 60, 255))
        d.rectangle([6, 6, 9, 6], fill=(225, 160, 100, 255))
        d.rectangle([6, 9, 9, 9], fill=(120, 70, 36, 255))
    elif kind in ("in", "out"):
        d.rectangle([3, 3, 12, 12], fill=tuple(c // 3 for c in col) + (255,))
        for i in range(4):
            d.rectangle([4 + i * 2, 4, 4 + i * 2, 11], fill=col + (255,)) if kind == "in" else d.rectangle([4, 4 + i * 2, 11, 4 + i * 2], fill=col + (255,))
    elif kind in ("ain", "aout"):
        d.rectangle([3, 3, 12, 12], fill=tuple(c // 4 for c in col) + (255,))
        pts = [(3, 11), (6, 8), (8, 9), (11, 4), (12, 5)] if kind == "ain" else [(3, 5), (6, 6), (8, 10), (11, 11), (12, 11)]
        d.line(pts, fill=col + (255,))
    elif kind == "motor":
        d.ellipse([3, 3, 12, 12], outline=col + (255,))
        d.rectangle([7, 7, 8, 8], fill=col + (255,))
    else:
        d.rectangle([3, 3, 12, 12], fill=(25, 25, 25, 255))
        for i in range(3):
            d.rectangle([4, 4 + i * 3, 4 + (i + 1) * 2 + 1, 5 + i * 3], fill=col + (255,))
    return img


def model(tex):
    face = lambda t: {"texture": "#" + t}
    def box(a, b, up, south_tex="back", north_tex=None):
        faces = {"down": face(up), "up": face(up), "east": face(up), "west": face(up), "south": face(south_tex)}
        if north_tex:
            faces["north"] = face(north_tex)
        return {"from": a, "to": b, "faces": faces}
    return {
        "textures": {"sides": "mcautomation:part/import_bus_sides", "back": "mcautomation:part/monitor_back", "front": tex, "particle": "mcautomation:part/monitor_back"},
        "elements": [box([4, 4, 2], [12, 12, 4], "sides", "back", "front"),
                     box([5, 5, 1], [11, 11, 2], "sides", "back", "front"),
                     box([6, 6, 0], [10, 10, 1], "sides", "back", "front"),
                     box([6, 6, 4], [10, 10, 5], "sides", "back")]}


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=1)


def run():
    for name, (item, col, kind) in PARTS.items():
        tdir = os.path.join(A, "textures", "part")
        os.makedirs(tdir, exist_ok=True)
        front(name, col, kind).save(os.path.join(tdir, name + ".png"))
        write(os.path.join(A, "models", "block", "part", name + "_0_0.json"), model(M + ":part/" + name))
        write(os.path.join(A, "models", "item", item + ".json"),
              {"parent": M + ":block/part/" + name + "_0_0",
               "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, -2, 0], "scale": [2, 2, 2]},
                           "ground": {"scale": [1, 1, 1]}, "fixed": {"rotation": [0, 180, 0], "scale": [2, 2, 2]},
                           "thirdperson_righthand": {"rotation": [75, 45, 0], "scale": [1, 1, 1]},
                           "firstperson_righthand": {"rotation": [0, 135, 0], "scale": [1.4, 1.4, 1.4]}}})
