# Scene / sheet composition for the sensor previews (ASCII only).
import json, os, sys
from PIL import Image, ImageDraw, ImageFont
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from rlib import *

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = "/home/user/minecraft-automation-/src/main/resources/assets/mcautomation/"
OUT = "/home/user/MekanismDieselGenerators/dist/previews/nordlogix_sensors/"
KINDS = ["inductive_sensor", "capacitive_sensor", "photo_sensor", "hall_sensor", "limit_switch", "level_sensor",
         "temperature_sensor", "angle_sensor", "rotary_encoder", "linear_encoder"]
BG = (44, 50, 60, 255)
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"


def font(n):
    try: return ImageFont.truetype(FONT, n)
    except Exception: return ImageFont.load_default()


class Src:
    """A set of models + textures: either the repo (current) or a direction folder."""
    def __init__(s, name, root=None):
        s.name, s.root = name, root

    def model(s, kind, lit=True):
        suffix = "on" if lit else "off"
        p = (REPO + "models/block/sensor/%s_%s.json" % (kind, suffix)) if s.root is None else os.path.join(s.root, "models", "%s_%s.json" % (kind, suffix))
        return json.load(open(p))

    def tex(s, ref):
        n = ref.split(":")[1]
        if s.root is not None:
            p = os.path.join(s.root, "textures", os.path.basename(n) + ".png")
            if os.path.exists(p): return load_tex(p)
        return load_tex(REPO + "textures/" + n + ".png")

    def quads(s, kind, lit=True, **kw):
        m = s.model(kind, lit)
        tm = {k: s.tex(v) for k, v in m["textures"].items() if k != "particle"}
        return model_quads(m, tm, **kw)


def plain_tex(base, hi=None, lo=None):
    im = Image.new("RGBA", (16, 16), base)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=lo or tuple(int(c * 0.8) for c in base[:3]) + (255,))
    return im


def cube_quads(tex, off, shade_tex=None):
    m = {"textures": {"t": ""}, "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": {f: {"texture": "#t"} for f in DIRV}}]}
    return model_quads(m, {"t": tex}, off=off)


def floor_tex():
    import random
    r = random.Random(3)
    im = Image.new("RGBA", (16, 16), (112, 116, 122, 255))
    d = ImageDraw.Draw(im)
    for _ in range(40):
        x, y = r.randrange(16), r.randrange(16); v = r.choice((-10, 8, 14))
        d.point([(x, y)], fill=(112 + v, 116 + v, 122 + v, 255))
    d.rectangle([0, 0, 15, 15], outline=(88, 92, 98, 255))
    return im


def wall_tex():
    im = Image.new("RGBA", (16, 16), (170, 176, 170, 255))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(140, 146, 140, 255))
    d.line([(0, 8), (15, 8)], fill=(150, 156, 150, 255))
    return im


def robot_quads(off):
    m = json.load(open(REPO + "models/block/robot_arm.json"))
    tm = {"base": load_tex(REPO + "textures/block/robot_arm.png")}
    return model_quads(m, tm, off=off)


def scene_quads(src, kind_wall, kind_floor):
    q = []
    ft, wt = floor_tex(), wall_tex()
    for x in range(-1, 7):
        for z in range(0, 4):
            q += cube_quads(ft, (x, -1, z))
    for x in range(-1, 7):
        for y in range(0, 2):
            q += cube_quads(wt, (x, y, 4))
    for i, k in enumerate(kind_wall):
        q += src.quads(k, True, off=(i, 1, 3))      # back plate against the wall (south)
    for i, k in enumerate(kind_floor):
        q += src.quads(k, True, off=(i, 0, 1), bx=270)   # head up, back plate on the floor
    q += robot_quads((6, 0, 2))
    return q


def label(im, text, xy, size=22, fill=(235, 238, 242, 255)):
    ImageDraw.Draw(im).text(xy, text, font=font(size), fill=fill)


def grid(src, cell=300, scale=12.5, cols=5):
    rows = (len(KINDS) + cols - 1) // cols
    im = Image.new("RGBA", (cols * cell, rows * cell), BG)
    for i, k in enumerate(KINDS):
        q = src.quads(k, True)
        c = render(q, size=(cell, cell), scale=scale, center=(8, 8, 8), bg=BG)
        im.paste(c, ((i % cols) * cell, (i // cols) * cell))
        label(im, k.replace("_", " "), ((i % cols) * cell + 8, (i // cols) * cell + cell - 28), 16)
    return im


def full_image(src, title, sub, close_kind="photo_sensor", W=1500):
    g = grid(src)
    sc = scene_quads(src, KINDS[:5], KINDS[5:])
    scene = render(sc, size=(900, 620), scale=6.2, bg=BG)
    close = render(src.quads(close_kind, True), size=(600, 620), scale=30, center=(8, 8, 8), bg=BG)
    close2 = render(src.quads(close_kind, False), size=(300, 300), scale=14, center=(8, 8, 8), bg=BG)
    H = 70 + g.height + 620 + 30
    im = Image.new("RGBA", (W, H), BG)
    label(im, title, (16, 10), 30); label(im, sub, (16, 44), 16, (190, 198, 208, 255))
    im.paste(g, (0, 70))
    y = 70 + g.height
    im.paste(close, (0, y)); im.paste(scene, (600, y))
    label(im, "close-up (output on)", (10, y + 4), 16)
    label(im, "wall (top row) / floor (bottom row) + robot arm block", (610, y + 4), 16)
    return im


if False:
    os.makedirs(OUT, exist_ok=True)
    cur = Src("current")
    full_image(cur, "Current sensors", "10 blocks: body+flange+barrel+coloured head, 4 px LED").convert("RGB").save(OUT + "current.png")


DIRS = {
    "A": ("Direction A - Realistic", "SICK / IFM / Balluff look: threaded M18 barrels + lock nuts, status ring, M12 plug, bracket plate"),
    "B": ("Direction B - Industrial stylised", "chunky, colour-coded per type, bevelled riveted steel bracket, big LED lens"),
    "C": ("Direction C - Panel module", "anthracite module on a DIN rail plate, colour label strip, two status LEDs, small sensing nose"),
    "D": ("Direction D - Network adapter (import-bus) geometry", "stepped adapter body + Sea_Kerman textures, colour band + front glyph per type, status LED at the back"),
}


def make_all():
    os.makedirs(OUT, exist_ok=True)
    srcs = {"current": Src("current")}
    for d, (t, sub) in DIRS.items():
        src = Src(d, os.path.join(HERE, "direction_" + d)); srcs[d] = src
        full_image(src, t, sub, close_kind="inductive_sensor" if d in "AB" else "photo_sensor").convert("RGB").save(OUT + "direction_%s.png" % d)
    # sheet
    cell, lw, top = 190, 250, 60
    names = [("current", "Current"), ("A", "A  Realistic"), ("B", "B  Industrial stylised"), ("C", "C  Panel module"), ("D", "D  Adapter geometry")]
    sh = Image.new("RGBA", (lw + cell * 10, top + cell * len(names) + 10), BG)
    label(sh, "Nordlogix sensors - redesign directions (3/4 view, output on)", (12, 14), 24)
    for r, (key, cap) in enumerate(names):
        label(sh, cap, (12, top + r * cell + cell // 2 - 12), 20)
        for i, k in enumerate(KINDS):
            c = render(srcs[key].quads(k, True), size=(cell, cell), scale=7.8, center=(8, 8, 8), bg=BG)
            sh.paste(c, (lw + i * cell, top + r * cell))
            if r == 0: label(sh, k.replace("_", " "), (lw + i * cell + 6, top - 20), 13)
    sh.convert("RGB").save(OUT + "sheet.png")
make_all()
