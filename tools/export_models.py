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


if __name__ == "__main__":
    ONLY = [os.environ["ONLY"].split(",")] if os.environ.get("ONLY") else []
    if ONLY:
        for n in ONLY[0]:
            {"cable_core": lambda: export("bus", "cable_core", cable_core, (1, 1, 1)),
             "cable_arm": lambda: export("bus", "cable_arm", cable_arm, (1, 1, 1)),
             "modem": lambda: export("bus", "modem", modem, (1, 1, 1)),
             "power_feed": lambda: export("bus", "power_feed", power_feed, (1, 1, 1))}[n]()
        raise SystemExit(0)
    for op in (False, True):
        for wl in (False, True):
            for wr in (False, True):
                export("section", "section_%s_%s%s" % ("open" if op else "closed", "l" if wl else "", "r" if wr else ""),
                       lambda b, o=op, l=wl, r=wr: section(b, o, l, r), (1, 2, 1))
    for n, fn in (("cable_core", cable_core), ("cable_arm", cable_arm), ("modem", modem), ("power_feed", power_feed)):
        export("bus", n, fn, (1, 1, 1))
    for kind in MODULE_LOOK:
        export("module", "module_" + kind, lambda b, k=kind: module(b, k), (1, 1, 1))
    for lit in (False, True):
        export("io", "io_motor_%s" % ("on" if lit else "off"), lambda b, l=lit: io_module(b, None, l), (1, 1, 1))
    for output in (False, True):
        for lit in (False, True):
            export("io", "io_%s_%s" % ("output" if output else "input", "on" if lit else "off"),
                   lambda b, o=output, l=lit: io_module(b, o, l), (1, 1, 1))
