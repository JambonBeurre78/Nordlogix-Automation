#!/usr/bin/env python3
"""Checks that every item model fits the 16x16 inventory slot when drawn in the GUI.

Resolves each assets/<ns>/models/item/*.json (parents, elements, display.gui) the way vanilla does and projects
the element corners (display scale, rotation XYZ, translation, centred on 8,8,8, orthographic, 16 px per unit).
Prints the items whose projected box leaves 0..16 by more than the tolerance; builtin/entity models are listed apart.

  python3 tools/check_gui_fit.py [--assets DIR] [--tol 0.5] [--sheet OUT.png] [--fix]

--sheet renders a contact sheet (textured software rasteriser, slot outlined) of every item.
--fix rewrites display.gui (scale, translation) of the offending item models in place (used by sync_assets).
Importable: gui_box(), item_models(), fit_models().
"""
import argparse
import glob
import json
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_ASSETS = os.path.join(os.path.dirname(HERE), "src", "main", "resources", "assets")
BLOCK_GUI = {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]}
FLAT = ("minecraft:item/generated", "minecraft:item/handheld", "minecraft:item/handheld_rod")
IDENTITY = {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}
CUBE = [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": {}}]


def model_path(assets, ref):
    ns, _, path = ref.rpartition(":")
    return os.path.join(assets, ns or "minecraft", "models", path + ".json")


def vanilla_cube(ref):
    n = ref.replace("minecraft:", "").replace("block/", "")
    side = {"cube_bottom_top": ("#top", "#bottom", "#side"), "cube_column": ("#end", "#end", "#side"),
            "cube_top": ("#top", "#side", "#side"), "orientable": ("#top", "#bottom", "#side"),
            "cube": None}.get(n, ("#all", "#all", "#all"))
    if side is None:
        faces = {f: {"texture": "#" + f} for f in ("up", "down", "north", "south", "east", "west")}
    else:
        faces = {"up": {"texture": side[0]}, "down": {"texture": side[1]}}
        for f in ("north", "south", "east", "west"):
            faces[f] = {"texture": side[2]}
        if n == "orientable":
            faces["north"] = {"texture": "#front"}
    return [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}]


def load_chain(assets, ref, seen=()):
    """Returns (elements, gui display dict, flat, builtin) for a model, parents resolved."""
    if ref in FLAT or ref.replace("minecraft:", "") in [f.replace("minecraft:", "") for f in FLAT]:
        return None, None, True, False
    if ref.replace("minecraft:", "") == "builtin/entity":
        return None, None, False, True
    p = model_path(assets, ref)
    if not os.path.exists(p):
        # a vanilla parent we do not ship: a full block with the usual display
        return vanilla_cube(ref), dict(BLOCK_GUI), False, False
    with open(p) as f:
        m = json.load(f)
    parent = m.get("parent")
    els, gui, flat, builtin = None, None, False, False
    if parent:
        els, gui, flat, builtin = load_chain(assets, parent)
    if ref.replace("minecraft:", "") == "block/block":
        gui = dict(BLOCK_GUI)
    if "elements" in m:
        els = m["elements"]
    g = m.get("display", {}).get("gui")
    if g:
        gui = dict(gui or {})
        gui.update(g)
    return els, gui, flat, builtin


def rot_xyz(v, r):
    x, y, z = v
    rx, ry, rz = (math.radians(a) for a in r)
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)       # Z first
    x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)       # then Y
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)        # then X
    return [x, y, z]


def elem_rot(v, er):
    o = er["origin"]
    ang = math.radians(er["angle"])
    d = [v[i] - o[i] for i in range(3)]
    c, s = math.cos(ang), math.sin(ang)
    a = er["axis"]
    if a == "x":
        d = [d[0], d[1] * c - d[2] * s, d[1] * s + d[2] * c]
    elif a == "y":
        d = [d[0] * c + d[2] * s, d[1], -d[0] * s + d[2] * c]
    else:
        d = [d[0] * c - d[1] * s, d[0] * s + d[1] * c, d[2]]
    return [d[i] + o[i] for i in range(3)]


def corners(e):
    f, t = e["from"], e["to"]
    out = []
    for x in (f[0], t[0]):
        for y in (f[1], t[1]):
            for z in (f[2], t[2]):
                v = [x, y, z]
                if "rotation" in e:
                    v = elem_rot(v, e["rotation"])
                out.append(v)
    return out


def to_screen(v, gui):
    """Model point (0..16 space) -> slot pixel (0..16, y down)."""
    s = gui.get("scale", [1, 1, 1])
    t = gui.get("translation", [0, 0, 0])
    p = [(v[i] / 16.0 - 0.5) * s[i] for i in range(3)]
    p = rot_xyz(p, gui.get("rotation", [0, 0, 0]))
    return 8 + 16 * (p[0] + t[0] / 16.0), 8 - 16 * (p[1] + t[1] / 16.0), p[2]


def gui_box(els, gui):
    xs, ys = [], []
    for e in els:
        for v in corners(e):
            x, y, _ = to_screen(v, gui)
            xs.append(x)
            ys.append(y)
    return (min(xs), min(ys), max(xs), max(ys)) if xs else None


def item_models(assets):
    for p in sorted(glob.glob(os.path.join(assets, "*", "models", "item", "*.json"))):
        ns = os.path.relpath(p, assets).split(os.sep)[0]
        yield ns, os.path.splitext(os.path.basename(p))[0], p


def overflow(box):
    return max(0 - box[0], 0 - box[1], box[2] - 16, box[3] - 16)


def fit_gui(els, gui, margin=0.3):
    """New gui dict (scale, translation) so the projected box fits 0..16 with margin; None when it already fits."""
    gui = json.loads(json.dumps(gui))
    gui.setdefault("scale", [1, 1, 1])
    box = gui_box(els, gui)
    if box is None or overflow(box) <= 0.5:
        return None
    w, h = box[2] - box[0], box[3] - box[1]
    k = min((16 - 2 * margin) / w, (16 - 2 * margin) / h, 1.0)
    # scale about the model centre: box scales about the screen point of the model centre (8 + translation)
    t = gui.get("translation", [0, 0, 0])
    cx, cy = 8 + t[0], 8 - t[1]
    gui["scale"] = [round(v * k, 4) for v in gui["scale"]]
    box = gui_box(els, gui)
    # centre the box on the slot: screen x = 8 + 16*(p + t/16) -> translation shifts by pixels (1 px = 1 unit of t)
    gui["translation"] = [round(t[0] + 8 - (box[0] + box[2]) / 2, 3), round(t[1] - (8 - (box[1] + box[3]) / 2), 3), t[2]]
    return gui


def fit_models(assets, fix=False, tol=0.5, log=None, write=None):
    bad, builtin = [], []
    for ns, name, p in item_models(assets):
        els, gui, flat, bi = load_chain(assets, "%s:item/%s" % (ns, name))
        gui = gui or IDENTITY
        if bi:
            builtin.append((ns, name))
            continue
        if flat or not els:
            continue
        box = gui_box(els, gui)
        if box is None or overflow(box) <= tol:
            continue
        bad.append((ns, name, box))
        if fix:
            new = fit_gui(els, gui)
            with open(p) as f:
                m = json.load(f)
            d = m.setdefault("display", {})
            g = dict(gui)
            g.update(new)
            d["gui"] = g
            if write:
                write(p, m)
            else:
                with open(p, "w") as f:
                    json.dump(m, f, indent=1)
                    f.write("\n")
            nb = gui_box(els, g)
            if log:
                log("fit %s:%s overflow %.1f -> %.1f" % (ns, name, overflow(box), overflow(nb)))
    return bad, builtin


# ---------------------------------------------------------------- contact sheet

def _face_quad(e, face):
    x0, y0, z0 = e["from"]
    x1, y1, z1 = e["to"]
    return {
        "down": [(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)],
        "up": [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)],
        "north": [(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)],
        "south": [(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)],
        "west": [(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)],
        "east": [(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)],
    }[face]


def _default_uv(e, face):
    x0, y0, z0 = e["from"]
    x1, y1, z1 = e["to"]
    return {"north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
            "west": (z0, 16 - y1, z1, 16 - y0), "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0),
            "up": (x0, z0, x1, z1), "down": (x0, 16 - z1, x1, 16 - z0)}[face]


def _all_textures(assets, ref, seen=()):
    p = model_path(assets, ref)
    if not os.path.exists(p):
        return {}
    with open(p) as f:
        m = json.load(f)
    tex = _all_textures(assets, m["parent"]) if m.get("parent") else {}
    tex.update(m.get("textures", {}))
    return tex


def _tex_image(assets, ref, cache):
    from PIL import Image
    if ref in cache:
        return cache[ref]
    ns, _, path = ref.rpartition(":")
    img = None
    for root in [assets] + EXTRA_ASSETS:
        p = os.path.join(root, ns or "minecraft", "textures", path + ".png")
        if os.path.exists(p):
            img = Image.open(p).convert("RGBA")
            if img.height > img.width:
                img = img.crop((0, 0, img.width, img.width))
            break
    cache[ref] = img
    return img


EXTRA_ASSETS = []
SC = 8       # sheet pixels per slot pixel
PAD = 8      # slot pixels shown around the slot


def render_item(assets, ns, name, cache):
    import numpy as np
    from PIL import Image
    ref = "%s:item/%s" % (ns, name)
    els, gui, flat, bi = load_chain(assets, ref)
    gui = gui or IDENTITY
    size = (16 + 2 * PAD) * SC
    img = np.zeros((size, size, 4), np.float32)
    tex = _all_textures(assets, ref)
    if flat:
        for k in sorted(k for k in tex if k.startswith("layer")):
            im = _tex_image(assets, tex[k], cache)
            if im is not None:
                im = im.resize((16 * SC, 16 * SC), Image.NEAREST)
                lay = np.zeros((size, size, 4), np.float32)
                lay[PAD * SC:(16 + PAD) * SC, PAD * SC:(16 + PAD) * SC] = np.asarray(im).astype(np.float32) / 255
                a = lay[..., 3:] > 0.1
                img = np.where(a, lay, img)
        return img, "flat"
    if bi or not els:
        return img, "entity" if bi else "noelements"

    def resolve(t):
        for _ in range(10):
            if not t.startswith("#"):
                return t
            t = tex.get(t[1:], "")
        return None
    zbuf = np.full((size, size), -1e9, np.float32)
    for e in els:
        for fname, face in e.get("faces", {}).items():
            tref = resolve(face.get("texture", ""))
            im = _tex_image(assets, tref, cache) if tref else None
            q = _face_quad(e, fname)
            if "rotation" in e:
                q = [tuple(elem_rot(v, e["rotation"])) for v in q]
            sp = [to_screen(v, gui) for v in q]
            nrm = np.cross(np.subtract(sp[1], sp[0]), np.subtract(sp[2], sp[1]))
            if nrm[2] >= 0 and not e.get("double"):     # y is flipped: front faces have negative z in screen space
                pass
            u0, v0, u1, v1 = face.get("uv", _default_uv(e, fname))
            uvs = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
            r = (face.get("rotation", 0) // 90) % 4
            uvs = uvs[r:] + uvs[:r]
            # quad -> two triangles
            for tri in ((0, 1, 2), (0, 2, 3)):
                P = [((sp[i][0] + PAD) * SC, (sp[i][1] + PAD) * SC, sp[i][2]) for i in tri]
                a = (P[1][0] - P[0][0]) * (P[2][1] - P[0][1]) - (P[2][0] - P[0][0]) * (P[1][1] - P[0][1])
                if abs(a) < 1e-6 or a > 0:      # degenerate or back face
                    continue
                xmin = max(int(min(p[0] for p in P)), 0)
                xmax = min(int(max(p[0] for p in P)) + 1, size)
                ymin = max(int(min(p[1] for p in P)), 0)
                ymax = min(int(max(p[1] for p in P)) + 1, size)
                if xmax <= xmin or ymax <= ymin:
                    continue
                xs, ys = np.meshgrid(np.arange(xmin, xmax) + 0.5, np.arange(ymin, ymax) + 0.5)
                w1 = ((xs - P[0][0]) * (P[2][1] - P[0][1]) - (P[2][0] - P[0][0]) * (ys - P[0][1])) / a
                w2 = ((P[1][0] - P[0][0]) * (ys - P[0][1]) - (xs - P[0][0]) * (P[1][1] - P[0][1])) / a
                w0 = 1 - w1 - w2
                m = (w0 >= 0) & (w1 >= 0) & (w2 >= 0)
                if not m.any():
                    continue
                z = w0 * P[0][2] + w1 * P[1][2] + w2 * P[2][2]
                u = w0 * uvs[tri[0]][0] + w1 * uvs[tri[1]][0] + w2 * uvs[tri[2]][0]
                v = w0 * uvs[tri[0]][1] + w1 * uvs[tri[1]][1] + w2 * uvs[tri[2]][1]
                if im is not None:
                    tw, th = im.size
                    px = np.asarray(im)
                    ix = np.clip((u / 16 * tw).astype(int), 0, tw - 1)
                    iy = np.clip((v / 16 * th).astype(int), 0, th - 1)
                    col = px[iy, ix].astype(np.float32) / 255
                else:
                    col = np.ones(xs.shape + (4,), np.float32) * np.array([0.6, 0.2, 0.8, 1], np.float32)
                shade = {"up": 1.0, "down": 0.5, "north": 0.8, "south": 0.8, "east": 0.6, "west": 0.6}[fname]
                # side faces after the 225 degree turn: keep left/right distinct
                col[..., :3] *= shade
                sub = zbuf[ymin:ymax, xmin:xmax]
                upd = m & (z > sub) & (col[..., 3] > 0.1)
                sub[upd] = z[upd]
                img[ymin:ymax, xmin:xmax][upd] = col[upd]
    return img, ""


def contact_sheet(assets, out, cols=12):
    import numpy as np
    from PIL import Image, ImageDraw
    cache = {}
    items = list(item_models(assets))
    size = (16 + 2 * PAD) * SC
    cell = size // 2
    rows = (len(items) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * cell, rows * cell), (60, 60, 60, 255))
    d = ImageDraw.Draw(sheet)
    for i, (ns, name, _) in enumerate(items):
        arr, note = render_item(assets, ns, name, cache)
        tile = Image.new("RGBA", (size, size), (139, 139, 139, 255))
        tile.alpha_composite(Image.fromarray((np.clip(arr, 0, 1) * 255).astype(np.uint8), "RGBA"))
        ImageDraw.Draw(tile).rectangle([PAD * SC, PAD * SC, (16 + PAD) * SC - 1, (16 + PAD) * SC - 1], outline=(255, 0, 0, 255))
        tile = tile.resize((cell, cell), Image.LANCZOS)
        x, y = (i % cols) * cell, (i // cols) * cell
        sheet.paste(tile, (x, y))
        d.text((x + 2, y + 1), (name[:22] + (" [" + note + "]" if note else "")), fill=(255, 255, 0, 255))
    sheet.save(out)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--assets", default=DEFAULT_ASSETS)
    ap.add_argument("--tol", type=float, default=0.5)
    ap.add_argument("--sheet")
    ap.add_argument("--fix", action="store_true")
    ap.add_argument("--extra-assets", action="append", default=[])
    a = ap.parse_args()
    EXTRA_ASSETS.extend(a.extra_assets)
    bad, builtin = fit_models(a.assets, a.fix, a.tol, print)
    for ns, name, box in bad:
        print("OVERFLOW %s:%s box=(%.1f,%.1f)-(%.1f,%.1f)" % ((ns, name) + tuple(box)))
    for ns, name in builtin:
        print("ENTITY   %s:%s (custom renderer, check by hand)" % (ns, name))
    n = len(list(item_models(a.assets)))
    print("%d item models, %d overflow, %d entity" % (n, len(bad), len(builtin)))
    if a.sheet:
        os.makedirs(os.path.dirname(os.path.abspath(a.sheet)), exist_ok=True)
        contact_sheet(a.assets, a.sheet)
    return 1 if bad and not a.fix else 0


if __name__ == "__main__":
    sys.exit(main())
