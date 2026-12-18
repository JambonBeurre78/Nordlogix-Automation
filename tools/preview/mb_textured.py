# Textured isometric render of the machining multiblocks from the generated block models (no game needed). ASCII only.
# usage: python3 mb_textured.py <resources root> <out.png> [machine ...]   (resources root = dir holding assets/mcautomation)
# Camera: front (north face) + east side + top, like the concept sheet. Draws cell models mb/<key>_<ci>.json (with the port variants).
import sys, os, json, math
from PIL import Image, ImageDraw, ImageFont

C30 = math.cos(math.radians(30)); S30 = 0.5
SHADE = {"up": 1.0, "north": 0.9, "east": 0.72, "south": 0.6, "west": 0.55, "down": 0.45}


class Res:
    def __init__(self, root):
        self.a = os.path.join(root, "assets", "mcautomation")
        self.tex = {}
        self.pal_cache = {}

    def model(self, name):
        return json.load(open(os.path.join(self.a, "models", "block", name + ".json")))

    def texture(self, ref):
        if ref not in self.tex:
            self.tex[ref] = Image.open(os.path.join(self.a, "textures", ref.split(":")[1] + ".png")).convert("RGBA")
        return self.tex[ref]


def proj(p, S, ox, oy):
    x, y, z = p
    return (ox - (x + z) * C30 * S, oy - y * C30 * S - ((z - x) / 1.4142) * S30 * S * 1.4142 * 0.5)


def face_geom(face, f, t):
    fx, fy, fz = f; tx, ty, tz = t
    return {"north": ((tx, ty, fz), (fx, ty, fz), (tx, fy, fz)),
            "east": ((tx, ty, tz), (tx, ty, fz), (tx, fy, tz)),
            "up": ((fx, ty, fz), (tx, ty, fz), (fx, ty, tz))}.get(face)


def draw_elements(canvas, res, model, off, S, ox, oy, order_pts=None):
    tex = {k: v for k, v in model["textures"].items()}
    ev = []
    for e in model["elements"]:
        f = [e["from"][i] + off[i] for i in range(3)]; t = [e["to"][i] + off[i] for i in range(3)]
        ev.append((f, t, e))
    ev.sort(key=lambda q: (q[0][0] + q[1][0]) - (q[0][2] + q[1][2]) + (q[0][1] + q[1][1]) * 0.6)
    for f, t, e in ev:
        for face in ("east", "north", "up"):
            fd = e["faces"].get(face)
            if not fd: continue
            ref = fd["texture"]
            ref = tex.get(ref[1:], ref)
            im = res.texture(ref)
            g = face_geom(face, f, t)
            u0, v0, u1, v1 = fd.get("uv", [0, 0, 16, 16])
            O, A, B = [proj(p, S, ox, oy) for p in g]
            # screen = O + a*(A-O) + b*(B-O), a,b in 0..1 over the uv rectangle
            ax, ay, bx, by = A[0] - O[0], A[1] - O[1], B[0] - O[0], B[1] - O[1]
            det = ax * by - ay * bx
            if abs(det) < 1e-6: continue
            xs = [O[0], A[0], B[0], A[0] + B[0] - O[0]]; ys = [O[1], A[1], B[1], A[1] + B[1] - O[1]]
            x0, y0, x1, y1 = int(min(xs)) - 1, int(min(ys)) - 1, int(max(xs)) + 2, int(max(ys)) + 2
            w, h = x1 - x0, y1 - y0
            if w <= 0 or h <= 0 or w > 4000 or h > 4000: continue
            # inverse: (X,Y) -> a,b -> source u,v
            ia = by / det; ib = -bx / det; ic = -ay / det; id_ = ax / det
            # a = ia*(X-Ox) + ib*(Y-Oy) ; b = ic*(X-Ox) + id_*(Y-Oy)
            du, dv = (u1 - u0), (v1 - v0)
            ca = (ia, ib, -ia * (O[0] - x0) - ib * (O[1] - y0))
            cb = (ic, id_, -ic * (O[0] - x0) - id_ * (O[1] - y0))
            coef = (ca[0] * du, ca[1] * du, ca[2] * du + u0, cb[0] * dv, cb[1] * dv, cb[2] * dv + v0)
            # sample at pixel centres
            coef = (coef[0], coef[1], coef[2] + 0.5 * (coef[0] + coef[1]), coef[3], coef[4], coef[5] + 0.5 * (coef[3] + coef[4]))
            src = im
            q = src.transform((w, h), Image.AFFINE, coef, resample=Image.NEAREST)
            mask = Image.new("L", (w, h), 0)
            # restrict to the parallelogram so that clamped edges do not smear
            md = ImageDraw.Draw(mask)
            md.polygon([(O[0] - x0, O[1] - y0), (A[0] - x0, A[1] - y0), (A[0] + B[0] - O[0] - x0, A[1] + B[1] - O[1] - y0), (B[0] - x0, B[1] - y0)], fill=255)
            sh = SHADE[face]
            r, gch, b, a = q.split()
            r, gch, b = [c.point(lambda v: min(255, int(v * sh))) for c in (r, gch, b)]
            a = Image.composite(a, Image.new("L", (w, h), 0), mask)
            canvas.alpha_composite(Image.merge("RGBA", (r, gch, b, a)), (max(x0, 0), max(y0, 0)) if x0 >= 0 and y0 >= 0 else (0, 0)) if x0 >= 0 and y0 >= 0 else paste_clip(canvas, Image.merge("RGBA", (r, gch, b, a)), x0, y0)


def paste_clip(canvas, im, x0, y0):
    cw, ch = canvas.size
    sx, sy = max(0, -x0), max(0, -y0)
    ex, ey = min(im.width, cw - x0), min(im.height, ch - y0)
    if ex <= sx or ey <= sy: return
    canvas.alpha_composite(im.crop((sx, sy, ex, ey)), (x0 + sx, y0 + sy))


def machine_cells(res, lay):
    W, D, H = lay["size"]
    cells = []
    ports = {}
    for p in lay["ports"]: ports[tuple(p["cell"])] = p["type"]
    for ch in range(H):
        for cd in range(D):
            for cx in range(W):
                ci = cx + W * (cd + D * ch)
                name = "mb/%s_%d" % (lay["id"], ci)
                pt = ports.get((cx, cd, ch))
                if pt and os.path.exists(os.path.join(res.a, "models", "block", name + "_" + pt + ".json")): name += "_" + pt
                cells.append((res.model(name), (16 * (W - 1 - cx), 16 * ch, 16 * cd), (cx, cd, ch)))
    return cells, W, D, H


def bounds(W, D, H, S):
    pts = [(x, y, z) for x in (0, W * 16) for y in (0, H * 16) for z in (0, D * 16)]
    q = [proj(p, S, 0, 0) for p in pts]
    return min(a for a, b in q), max(a for a, b in q), min(b for a, b in q), max(b for a, b in q)


def render_cells(cells, W, D, H, size, bg, label=None):
    Wp, Hp = size
    x0, x1, y0, y1 = bounds(W, D, H, 1.0)
    S = min((Wp - 40) / (x1 - x0), (Hp - 56) / (y1 - y0))
    x0, x1, y0, y1 = bounds(W, D, H, S)
    ox = (Wp - (x1 - x0)) / 2 - x0; oy = (Hp - (y1 - y0)) / 2 - y0 + 12
    canvas = Image.new("RGBA", (Wp, Hp), bg + (255,))
    d = ImageDraw.Draw(canvas)
    # floor
    fl = [proj(p, S, ox, oy) for p in ((-4, 0, -4), (W * 16 + 4, 0, -4), (W * 16 + 4, 0, D * 16 + 4), (-4, 0, D * 16 + 4))]
    d.polygon(fl, fill=tuple(int(c * 0.8) for c in bg))
    res_cells = sorted(cells, key=lambda c: (-c[2][0] + c[2][1] * -1 + c[2][2] * 0.6) if False else (c[1][0] - c[1][2]) + c[1][1] * 0.6)
    return canvas, S, ox, oy, res_cells


def render_machine(res, lay, size, bg=(34, 40, 52)):
    cells, W, D, H = machine_cells(res, lay)
    canvas, S, ox, oy, order = render_cells(cells, W, D, H, size, bg)
    for model, off, _ in order:
        draw_elements(canvas, res, model, off, S, ox, oy)
    return canvas.convert("RGB")


def render_block(res, name, size, bg=(34, 40, 52)):
    m = res.model(name)
    canvas, S, ox, oy, _ = render_cells([], 1, 1, 1, size, bg)
    draw_elements(canvas, res, m, (0, 0, 0), S, ox, oy)
    return canvas.convert("RGB")


if __name__ == "__main__":
    root, out = sys.argv[1], sys.argv[2]
    res = Res(root)
    lays = json.load(open(os.path.join(root, "data", "mcautomation", "mfg", "layouts.json")))["machines"]
    sel = sys.argv[3:]
    for lay in lays:
        if sel and lay["id"] not in sel: continue
        render_machine(res, lay, (800, 600)).save(out if len(lays) == 1 or sel else out)
