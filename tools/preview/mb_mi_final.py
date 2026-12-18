# Assembled render of the 8 Modern Industrialization style machining multiblocks, built from the GENERATED block models (layouts.json + models/block/mb/*.json),
# no game needed. ASCII only.
# usage: python3 mb_mi_final.py <resources root> <out.jpg>      (resources root = src/main/resources)
import sys, os, json, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from PIL import Image, ImageDraw, ImageFont
import mb_textured as T

FACES6 = ("north", "south", "east", "west", "up", "down")
LETTER = {"n": 1, "s": 2, "e": 4, "w": 8, "u": 16, "d": 32}
HATCH_OF = {"item_in": "item_in", "item_out": "item_out", "fluid": "fluid", "fluid_in": "fluid_in", "fluid_out": "fluid_out", "fe": "fe", "net": "net", "item": "item"}


def expand(model, res):
    """Resolves the vanilla parents the generated models use (cube_bottom_top, cube_all, orientable) into elements."""
    if "elements" in model: return model
    tex = dict(model["textures"]); par = model.get("parent", "")
    full = lambda f: {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {k: {"texture": v, "uv": [0, 0, 16, 16]} for k, v in f.items()}}
    if par.endswith("cube_bottom_top"): f = {"up": "#top", "down": "#bottom", "north": "#side", "south": "#side", "east": "#side", "west": "#side"}
    elif par.endswith("cube_all"): f = {k: "#all" for k in FACES6}
    elif par.endswith("orientable"): f = {"up": "#top", "down": "#top", "north": "#front", "south": "#side", "east": "#side", "west": "#side"}
    else: raise SystemExit("unknown parent " + par)
    return {"textures": tex, "elements": [full(f)]}


def mask_letters(mask):
    return "".join(k for k, v in LETTER.items() if mask & v)


def exterior(W, D, H, x, y, z):
    m = (1 if y == 0 else 0) | (2 if y == D - 1 else 0) | (4 if x == 0 else 0) | (8 if x == W - 1 else 0) | (16 if z == H - 1 else 0)
    return m or (32 if z == 0 else 0)


def machine_models(res, lay):
    W, D, H = lay["size"]
    pal = json.load(open(os.path.join(res.a, "..", "..", "data", "mcautomation", "mfg", "layouts.json")))["palette"]
    ports = {tuple(p["cell"]): p for p in lay["ports"]}
    out = []
    for z in range(H):
        for y in range(D):
            for x in range(W):
                ch = lay["layers"][z][y][x]
                if ch == ".": continue
                off = (16 * (W - 1 - x), 16 * z, 16 * y)
                if ch == "X": out.append((expand(res.model("mb/mi_%s_controller_on" % lay["id"]), res), off)); continue
                out.append((expand(res.model("mb/mi_plated" if (x, y, z) in ports else "mb/mi_" + pal[ch]), res), off))
                if (x, y, z) in ports:
                    p = ports[(x, y, z)]
                    t = p["type"] if p["type"] != "item" else {"in": "item_in", "out": "item_out", "both": "item"}[p["io"]]
                    out.append((res.model("mb/hatch_%s_%s" % (t, mask_letters(exterior(W, D, H, x, y, z)))), off))
    return out, W, D, H


def render(res, lay, size):
    models, W, D, H = machine_models(res, lay)
    canvas, S, ox, oy, _ = T.render_cells([], W, D, H, size, (34, 40, 52))
    for model, off in sorted(models, key=lambda mo: mo[1][0] - mo[1][2] + mo[1][1]):
        T.draw_elements(canvas, res, model, off, S, ox, oy)
    return canvas.convert("RGB")


def font(sz):
    for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/usr/share/fonts/dejavu/DejaVuSans.ttf"):
        if os.path.exists(p): return ImageFont.truetype(p, sz)
    return ImageFont.load_default()


if __name__ == "__main__":
    root, out = sys.argv[1], sys.argv[2]
    res = T.Res(root)
    lays = json.load(open(os.path.join(root, "data", "mcautomation", "mfg", "layouts.json")))["machines"]
    lang = json.load(open(os.path.join(res.a, "lang", "en_us.json")))
    PW, PH = 800, 600
    sheet = Image.new("RGB", (PW * 2, PH * 4 + 56), (20, 24, 32))
    d = ImageDraw.Draw(sheet)
    d.text((16, 14), "Nordlogix machining multiblocks - Modern Industrialization style, assembled from the generated block models (controllers lit)", fill=(236, 240, 246), font=font(20))
    for i, lay in enumerate(lays):
        im = render(res, lay, (PW, PH))
        dd = ImageDraw.Draw(im)
        W, D, H = lay["size"]
        dd.rectangle([0, 0, PW, 30], fill=(18, 22, 30))
        dd.text((10, 5), "%s   %d x %d x %d" % (lang.get("gui.mcautomation.plan.machine." + lay["id"], lay["id"]), W, D, H), fill=(236, 240, 246), font=font(18))
        sheet.paste(im, ((i % 2) * PW, 56 + (i // 2) * PH))
    sheet.save(out, quality=88)
    print("ok", sheet.size)
