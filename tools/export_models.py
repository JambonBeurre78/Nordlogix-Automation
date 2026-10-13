# Game block models + textures of the prototype, from the preview builders (tools/preview/preview3d.py), through the
# voxel texture pipeline of Mekanism Diesel Generators (pack/src of that repo):
#   PYTHONPATH=<MDG>/pack/src:tools/preview MEK_DIRS=... python3 tools/export_models.py <scratch_dir>
# Writes src/main/resources/assets/mcautomation/{models/block,textures/block}. ASCII only.
import sys, os, json, shutil, math

SCRATCH = sys.argv[1] if len(sys.argv) > 1 else "build/models_tmp"
sys.argv = [sys.argv[0], os.path.join(SCRATCH, "preview")]
import textures as TX
import preview3d as P
from motor import new

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "mcautomation")
MODID = "mcautomation"


def builder(size=(2, 2, 1)):
    m, b0 = new(list(size))

    def b(g, n, f, t, col):
        f = [int(math.floor(v)) for v in f]
        t = [max(int(math.ceil(v)), f[i] + 1) for i, v in enumerate(t)]
        b0(g, n, f, t, col)
    return m, b


def io_module(b, output, lit):
    """Remote I/O module, one block: a small box, an interface module, a channel card with a coloured stripe (green =
    input, orange = output) and a lamp that lights with the signal."""
    stripe = "pipe" if output is None else ("orange" if output else "busg")
    lamp = ("lampy" if output else "lampg") if lit else "plinth"
    b("io", "base", [1, 0, 1], [15, 1, 15], "plinth")
    b("io", "box", [2, 1, 6], [14, 13, 15], "ral")
    b("io", "ifm", [3, 2, 3], [7, 12, 6], "nl")
    b("io", "ifm_lamp", [4, 10, 2], [5, 11, 3], "lampg")
    b("io", "card", [8, 2, 3], [13, 12, 6], "nl")
    b("io", "stripe", [8, 11, 2], [13, 12, 3], stripe)
    b("io", "lamp", [9, 8, 2], [12, 10, 3], lamp)
    b("io", "terminals", [8, 2, 2], [13, 4, 3], "term")
    b("io", "socket", [6, 1, 15], [10, 4, 16], stripe)


def section(b, open_, wall_l, wall_r):
    """One cabinet section, 1 x 2 x 1 (front at z = 0, the viewer's right is x = 0). Bayed sections share their walls:
    a connected side only keeps a slim front post. Open: the door swings out on the viewer's right."""
    b("cab", "plinth", [0, 0, 1], [16, 2, 16], "plinth")
    b("cab", "back", [0, 2, 15], [16, 31, 16], "ral")
    b("cab", "roof", [0, 31, 0], [16, 32, 16], "rald")
    b("cab", "floor", [1, 2, 1], [15, 3, 15], "rald")
    if wall_r:
        b("cab", "side_r", [0, 2, 1], [1, 31, 15], "ral")
    else:
        b("cab", "post_r", [0, 2, 1], [1, 31, 2], "rald")
    if wall_l:
        b("cab", "side_l", [15, 2, 1], [16, 31, 15], "ral")
    else:
        b("cab", "post_l", [15, 2, 1], [16, 31, 2], "rald")
    if not open_:
        b("door", "door", [1, 3, 0], [15, 31, 1], "ral")
        b("door", "handle", [13, 15, -1], [14, 20, 0], "plinth")
        b("door", "grille", [4, 4, -1], [12, 8, 0], "grate")
        b("door", "plate", [4, 25, -1], [10, 27, 0], "brk")
        return
    b("door", "door", [-1, 3, -13], [0, 31, 1], "ral")
    b("door", "handle", [-2, 15, -12], [-1, 20, -11], "plinth")
    b("in", "mplate", [1, 3, 14], [15, 31, 15], "plate")
    for y in (28, 16, 3):
        b("in", "duct_%d" % y, [1, y, 10], [15, y + 2, 14], "duct")
    for y in (22, 10):
        b("in", "rail_%d" % y, [1, y, 13], [15, y + 2, 14], "steel")


MODULE_LOOK = {
    "psu": ("nl", "lampg", "term"), "cpu": ("nl", "teal", "lampy"), "di8": ("nl", "busg", "lampg"),
    "do8": ("nl", "orange", "lampy"), "vfd": ("plinth", "pipe", "screen"),
    "ai4": ("nl", "busg", "lampy"), "aq4": ("nl", "orange", "lampg"),
}


def module(b, kind):
    """A rack module, 3 x 8 x 5 px, front at z = 0, centred on x (the cabinet renderer moves it to its slot)."""
    body, accent, extra = MODULE_LOOK[kind]
    b("m", "body", [7, 4, 6], [10, 12, 11], body)
    b("m", "stripe", [7, 11, 5], [10, 12, 6], accent)
    if kind == "vfd":
        b("m", "screen", [7, 9, 5], [10, 10, 6], "screen")
        b("m", "keys", [8, 7, 5], [9, 8, 6], "brk")
        b("m", "fan", [7, 4, 5], [10, 6, 6], "grate")
    elif kind == "psu":
        b("m", "led", [8, 9, 5], [9, 10, 6], "lampg")
        b("m", "terms", [7, 4, 5], [10, 6, 6], "term")
    elif kind == "cpu":
        b("m", "led1", [7, 9, 5], [8, 10, 6], "lampg")
        b("m", "led2", [9, 9, 5], [10, 10, 6], "lampy")
        b("m", "card", [8, 6, 5], [9, 8, 6], "brk")
    else:
        b("m", "led1", [7, 9, 5], [8, 10, 6], extra)
        b("m", "led2", [9, 9, 5], [10, 10, 6], extra)
        b("m", "terms", [7, 4, 5], [10, 7, 6], "term")


EXTRA_PAL = {"fluix": (122, 74, 176), "stL": (226, 229, 232), "st": (190, 194, 198), "stM": (150, 154, 160), "stD": (96, 100, 106),
             "stK": (52, 56, 62), "cu": (214, 130, 70), "cuL": (248, 184, 126), "pw": (232, 156, 80), "da": (80, 214, 118),
             "rs2": (218, 48, 38), "pe": (78, 140, 236), "lcd": (24, 44, 34), "lcdg": (110, 240, 150)}
TX.PALS["mekanism"].update(EXTRA_PAL)
for _k, _v in EXTRA_PAL.items():
    TX.COL.setdefault(_k, _v)


def me_coupler(b):
    """ME coupler, head at z = 0 (north): a fluix cable stub at the back, steps, a recessed 8x8 head with a rim, copper core and
    four 1 px contacts (power, data, redstone, peripherals)."""
    b("c", "stub", [5, 5, 8], [11, 11, 16], "fluix")
    b("c", "band", [4, 4, 11], [12, 12, 12], "stM")
    b("c", "ring", [6, 6, 6], [10, 10, 8], "stD")
    b("c", "ring_glow", [7, 7, 6], [9, 9, 7], "cu")
    b("c", "s6", [5, 5, 4], [11, 11, 6], "stM")
    b("c", "head", [4, 4, 1], [12, 12, 4], "stD")
    b("c", "rim_t", [4, 11, 0], [12, 12, 1], "st")
    b("c", "rim_b", [4, 4, 0], [12, 5, 1], "st")
    b("c", "rim_l", [4, 5, 0], [5, 11, 1], "st")
    b("c", "rim_r", [11, 5, 0], [12, 11, 1], "st")
    b("c", "core", [7, 7, 0], [9, 9, 1], "cu")
    b("c", "core_hi", [7, 8, 0], [8, 9, 1], "cuL")
    for name, (x, y), col in (("pw", (5, 10), "pw"), ("da", (10, 10), "da"), ("rs", (5, 5), "rs2"), ("pe", (10, 5), "pe")):
        b("c", name, [x, y, 0], [x + 1, y + 1, 1], col)


def patch_unit(b, k, y, kind):
    """one rack unit 14 x 4 px: 'patch' = ports with copper contacts, 'switch' = ports + LEDs, 'fibre' = fibre tray."""
    b("rack", "u%d" % k, [1, y, 1], [15, y + 4, 10], "stM")
    b("rack", "uf%d" % k, [1, y, 0], [15, y + 4, 1], "stD")
    b("rack", "ut%d" % k, [1, y + 3, -1], [15, y + 4, 0], "st")
    b("rack", "ub%d" % k, [1, y, -1], [15, y + 1, 0], "st")
    if kind == "fibre":
        for i in range(3):
            b("rack", "fb%d_%d" % (k, i), [3 + i * 4, y + 1, -1], [5 + i * 4, y + 3, 0], "cu")
        return
    for i in range(6):
        b("rack", "h%d_%d" % (k, i), [2 + i * 2, y + 1, 0], [3 + i * 2, y + 2, 1], "stK")
        if kind == "switch":
            b("rack", "l%d_%d" % (k, i), [2 + i * 2, y + 2, -1], [3 + i * 2, y + 3, 0], "da" if i % 3 else "cuL")
        else:
            b("rack", "c%d_%d" % (k, i), [2 + i * 2, y + 2, 0], [3 + i * 2, y + 3, 1], "cu")


def patch_cabinet(b):
    """Patch cabinet (armoire de brassage), 1 x 2 blocks: steel frame, fibre tray, patch panels and switches in relief, patch
    leads in the colours of the buses (power, data, redstone, peripherals)."""
    b("cab", "plinth", [0, 0, 1], [16, 2, 16], "stK")
    b("cab", "back", [0, 2, 15], [16, 31, 16], "stM")
    b("cab", "roof", [0, 31, 0], [16, 32, 16], "stD")
    b("cab", "side_l", [15, 2, 1], [16, 31, 15], "stM")
    b("cab", "side_r", [0, 2, 1], [1, 31, 15], "stM")
    b("cab", "rail_l", [14, 2, 1], [15, 31, 2], "stD")
    b("cab", "rail_r", [1, 2, 1], [2, 31, 2], "stD")
    for k, (kind, y) in enumerate((("fibre", 26), ("patch", 21), ("switch", 16), ("patch", 11), ("switch", 6))):
        patch_unit(b, k, y, kind)
    for k, (col, x, y0, y1) in enumerate((("rs2", 3, 13, 22), ("pe", 7, 13, 22), ("da", 11, 8, 17), ("pw", 5, 8, 17))):
        b("lead", "l%d" % k, [x, y0, -2], [x + 1, y1, -1], col)


def probe(b):
    """Data probe, reading towards north (z = 0): a steel body with a recessed lens and a copper contact at the front, a stripe and
    three status LEDs on top, a bus plug at the back."""
    b("p", "plug", [6, 6, 10], [10, 10, 16], "stM")
    b("p", "plug_band", [5, 5, 12], [11, 11, 13], "stD")
    b("p", "body", [4, 4, 3], [12, 12, 10], "st")
    b("p", "shade", [4, 4, 3], [12, 5, 10], "stM")
    b("p", "head", [4, 4, 1], [12, 12, 3], "stD")
    b("p", "rim_t", [4, 11, 0], [12, 12, 1], "st")
    b("p", "rim_b", [4, 4, 0], [12, 5, 1], "st")
    b("p", "rim_l", [4, 5, 0], [5, 11, 1], "st")
    b("p", "rim_r", [11, 5, 0], [12, 11, 1], "st")
    b("p", "lens", [6, 6, 0], [10, 10, 1], "lcd")
    b("p", "lens_bar", [7, 7, 0], [9, 8, 1], "lcdg")
    b("p", "tip", [7, 9, 0], [8, 10, 1], "cu")
    for i, col in enumerate(("da", "pw", "pe")):
        b("p", "led%d" % i, [5 + 3 * i, 12, 5], [6 + 3 * i, 13, 7], col)


def cable_core(b):
    """Field cable core, 6 x 6 px: dark jacket with the three-colour ribbon on top (red power, green bus, orange I/O)."""
    b("c", "jacket", [5, 5, 5], [11, 11, 11], "plinth")
    for i, col in enumerate(("rs", "busg", "orange")):
        b("c", "rib%d" % i, [5 + 2 * i, 11, 5], [7 + 2 * i, 12, 11], col)


def cable_arm(b):
    """Field cable arm towards north (z 0..5), same ribbon; the blockstate turns it to the other sides."""
    b("c", "jacket", [5, 5, 0], [11, 11, 5], "plinth")
    for i, col in enumerate(("rs", "busg", "orange")):
        b("c", "rib%d" % i, [5 + 2 * i, 11, 0], [7 + 2 * i, 12, 5], col)
    b("c", "collar", [4, 4, 0], [12, 12, 1], "steel")


def modem(b):
    """Wireless modem: a small grey box, a status lamp, an antenna."""
    b("m", "base", [3, 0, 3], [13, 2, 13], "plinth")
    b("m", "box", [4, 2, 4], [12, 8, 12], "ral")
    b("m", "lamp", [6, 5, 3], [7, 6, 4], "lampg")
    b("m", "lamp2", [8, 5, 3], [9, 6, 4], "lampy")
    b("m", "label", [5, 3, 3], [11, 4, 4], "teal")
    b("m", "antenna", [7, 8, 7], [9, 15, 9], "steel")
    b("m", "tip", [6, 15, 6], [10, 16, 10], "rs")


def power_feed(b):
    """Creative power feed: a red casing with lightning-yellow bands."""
    b("p", "casing", [0, 0, 0], [16, 16, 16], "rwred")
    b("p", "band_n", [2, 6, 0], [14, 10, 1], "lampy")
    b("p", "band_s", [2, 6, 15], [14, 10, 16], "lampy")


def laptop(b):
    """Engineering laptop (Nordlogix Field PG): dark chassis, keyboard and touchpad, lid up at the back. The display is
    added after the export (laptop_screen()): its own texture, full bright."""
    b("l", "base", [2, 0, 2], [14, 1, 12], "nl")
    b("l", "keys", [3, 1, 3], [13, 2, 8], "term")
    b("l", "pad", [6, 1, 9], [10, 2, 11], "steel")
    b("l", "hinge", [2, 1, 11], [14, 2, 12], "plinth")
    b("l", "lid", [2, 1, 12], [14, 12, 13], "nl")
    b("l", "badge", [7, 1, 12], [9, 2, 13], "teal")
    b("l", "lamp", [12, 1, 8], [13, 2, 9], "lampg")


def laptop_screen(path):
    """Adds the display (pixel art of the engineering tool, full bright) in front of the lid."""
    with open(path) as f:
        mdl = json.load(f)
    mdl["textures"]["1"] = MODID + ":block/bus/laptop_screen"
    mdl["elements"].append({"name": "screen", "from": [3, 2, 11.9], "to": [13, 11, 12], "shade": False,
                            "neoforge_data": {"block_light": 15, "sky_light": 15},
                            "faces": {"north": {"uv": [0, 0, 16, 14.4], "texture": "#1"}}})
    with open(path, "w") as f:
        json.dump(mdl, f, indent=1)
    draw_screen(os.path.join(ASSETS, "textures", "block", "bus", "laptop_screen.png"))


def draw_screen(out):
    """64 x 64 pixel art (top 58 rows used) of NX Studio: title bar, toolbar, project tree, a ladder network, palette."""
    from PIL import Image, ImageDraw
    im = Image.new("RGBA", (64, 64), (213, 219, 226, 255))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 63, 3], fill=(43, 74, 94))
    d.rectangle([1, 1, 14, 2], fill=(200, 214, 224))
    d.rectangle([0, 4, 63, 8], fill=(238, 241, 244))
    for x in (2, 9, 16, 25, 32):
        d.rectangle([x, 5, x + 5, 7], fill=(247, 248, 250), outline=(181, 190, 200))
    d.rectangle([44, 5, 47, 7], fill=(18, 176, 58))
    d.rectangle([0, 9, 14, 57], fill=(255, 255, 255), outline=(151, 163, 175))
    for i, y in enumerate(range(12, 40, 4)):
        d.line([2 + (i % 3) * 2, y, 10 + (i % 3), y], fill=(70, 86, 100))
    d.rectangle([2, 27, 13, 29], fill=(195, 221, 245))
    d.rectangle([16, 9, 51, 46], fill=(255, 255, 255), outline=(151, 163, 175))
    for n, y in enumerate((14, 27, 39)):
        d.rectangle([17, y - 3, 50, y - 2], fill=(228, 233, 238))
        d.line([18, y, 18, y + 6], fill=(18, 176, 58))
        d.line([18, y + 2, 48, y + 2], fill=(18, 176, 58) if n != 1 else (47, 111, 214))
        for cx in (23, 30):
            d.line([cx, y, cx, y + 4], fill=(30, 30, 30))
            d.line([cx + 3, y, cx + 3, y + 4], fill=(30, 30, 30))
        d.text((43, y), "", fill=(0, 0, 0))
        d.line([42, y + 1, 42, y + 3], fill=(30, 30, 30))
        d.line([46, y + 1, 46, y + 3], fill=(30, 30, 30))
    d.rectangle([53, 9, 63, 46], fill=(255, 255, 255), outline=(151, 163, 175))
    for y in range(12, 44, 3):
        d.line([55, y, 61, y], fill=(110, 122, 134))
    d.rectangle([16, 48, 63, 57], fill=(255, 255, 255), outline=(151, 163, 175))
    d.line([18, 51, 40, 51], fill=(70, 86, 100))
    d.line([18, 54, 32, 54], fill=(18, 176, 58))
    im.save(out)


def export(tag, name, build, size=(2, 2, 1)):
    m, b = builder(size)
    build(b)
    out = os.path.join(SCRATCH, "tex")
    D = TX.build("mekanism", {name: m}, tag=tag, out_root=out)
    src = os.path.join(out, "mekanism", "java")
    # cells outside the 2 x 2 x 1 footprint (open doors) belong to the nearest real cell, drawn past its edge
    cells = {}
    mdir = os.path.join(src, "models", "block", tag, name)
    for fn in os.listdir(mdir):
        c = [int(v) for v in fn[:-5].split("_")[-3:]]
        with open(os.path.join(mdir, fn)) as f:
            mdl = json.load(f)
        tc = (min(max(c[0], 0), size[0] - 1), min(max(c[1], 0), size[1] - 1), 0)
        for e in mdl["elements"]:
            for k in range(3):
                d = (c[k] - tc[k]) * 16
                e["from"][k] += d
                e["to"][k] += d
                if "rotation" in e:
                    e["rotation"]["origin"][k] += d
            assert all(-16 <= v <= 32 for v in e["from"] + e["to"]), (name, e["name"])
            cells.setdefault(tc, []).append(e)
    tex = "%s:block/%s/%s" % (MODID, tag, name)
    od = os.path.join(ASSETS, "models", "block", tag)
    os.makedirs(od, exist_ok=True)
    for (cx, cy, cz), els in cells.items():
        with open(os.path.join(od, "%s_%d_%d.json" % (name, cx, cy)), "w") as f:
            json.dump({"parent": "minecraft:block/block", "ambientocclusion": False,
                       "textures": {"0": tex, "particle": tex}, "elements": els}, f, indent=1)
    td = os.path.join(ASSETS, "textures", "block", tag)
    os.makedirs(td, exist_ok=True)
    shutil.copy(os.path.join(src, "textures", "block", tag, name + ".png"), os.path.join(td, name + ".png"))
    print(name, sorted(cells))


def export_laptop():
    export("bus", "laptop", laptop, (1, 1, 1))
    laptop_screen(os.path.join(ASSETS, "models", "block", "bus", "laptop_0_0.json"))


if __name__ == "__main__":
    ONLY = [os.environ["ONLY"].split(",")] if os.environ.get("ONLY") else []
    if ONLY:
        for n in ONLY[0]:
            {"modem": lambda: export("bus", "modem", modem, (1, 1, 1)),
             "power_feed": lambda: export("bus", "power_feed", power_feed, (1, 1, 1)),
             "laptop": export_laptop}[n]()
        raise SystemExit(0)
    for op in (False, True):
        for wl in (False, True):
            for wr in (False, True):
                export("section", "section_%s_%s%s" % ("open" if op else "closed", "l" if wl else "", "r" if wr else ""),
                       lambda b, o=op, l=wl, r=wr: section(b, o, l, r), (1, 2, 1))
    for n, fn in (("modem", modem), ("power_feed", power_feed)):
        export("bus", n, fn, (1, 1, 1))
    export_laptop()
    for kind in MODULE_LOOK:
        export("module", "module_" + kind, lambda b, k=kind: module(b, k), (1, 1, 1))
    export("io", "me_coupler", me_coupler, (1, 1, 1))
    export("io", "probe", probe, (1, 1, 1))
    export("section", "patch", patch_cabinet, (1, 2, 1))
    for lit in (False, True):
        export("io", "io_motor_%s" % ("on" if lit else "off"), lambda b, l=lit: io_module(b, None, l), (1, 1, 1))
    for output in (False, True):
        for lit in (False, True):
            export("io", "io_%s_%s" % ("output" if output else "input", "on" if lit else "off"),
                   lambda b, o=output, l=lit: io_module(b, o, l), (1, 1, 1))
