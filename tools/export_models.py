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


def builder():
    m, b0 = new([2, 2, 1])

    def b(g, n, f, t, col):
        f = [int(math.floor(v)) for v in f]
        t = [max(int(math.ceil(v)), f[i] + 1) for i, v in enumerate(t)]
        b0(g, n, f, t, col)
    return m, b


def io_module(b, output, lit):
    """Remote I/O module, one block: a small box, an interface module, a channel card with a coloured stripe (green =
    input, orange = output) and a lamp that lights with the signal."""
    stripe = "orange" if output else "busg"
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


def export(tag, name, build):
    m, b = builder()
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
        tc = (min(max(c[0], 0), 1), min(max(c[1], 0), 1), 0)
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
    export("cabinet", "cabinet_closed", lambda b: P.cabinet(b, 0, False))
    export("cabinet", "cabinet_open", lambda b: P.cabinet(b, 0, True))
    for output in (False, True):
        for lit in (False, True):
            export("io", "io_%s_%s" % ("output" if output else "input", "on" if lit else "off"),
                   lambda b, o=output, l=lit: io_module(b, o, l))
