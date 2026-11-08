# Model builder + texture helpers for the sensor redesign previews (ASCII only).
import json, os, math, colorsys
from PIL import Image, ImageDraw

FACES = ("north", "south", "east", "west", "up", "down")
NS = "mcautomation:block/sensor/"


def rgba(c, a=255): return (int(c[0]), int(c[1]), int(c[2]), a)
def mul(c, k): return tuple(max(0, min(255, int(v * k))) for v in c[:3])
def add(c, k): return tuple(max(0, min(255, int(v + k))) for v in c[:3])


class Bd:
    def __init__(s, outdir, kind, lit):
        s.outdir, s.kind, s.lit = outdir, kind, lit
        s.els, s.used = [], set()

    def _face(s, spec, default):
        if spec is False: return None
        if spec is None: spec = default
        if isinstance(spec, str): spec = (spec,)
        d = {"texture": "#" + spec[0]}
        s.used.add(spec[0])
        if len(spec) > 1 and spec[1]: d["uv"] = list(spec[1])
        if len(spec) > 2 and spec[2]: d["rotation"] = spec[2]
        return d

    def box(s, name, f, t, tex, rot=None, **faces):
        fd = {}
        for fc in FACES:
            d = s._face(faces.get(fc), tex)
            if d: fd[fc] = d
        e = {"name": name, "from": list(f), "to": list(t), "faces": fd}
        if rot: e["rotation"] = {"origin": list(rot[0]), "axis": rot[1], "angle": rot[2]}
        s.els.append(e)

    def octo(s, name, axis, c1, c2, D, l0, l1, tex, cap=None, thread=False, **kw):
        """octagonal prism of flat-to-flat D along `axis` (z: c1=x,c2=y ; y: c1=x,c2=z ; x: c1=y,c2=z)."""
        sd = D * 0.4142
        cap = cap or tex
        mid = (l0 + l1) / 2
        def mk(a, b):    # half extents along the two cross-section axes
            if axis == "z": return ([c1 - a, c2 - b, l0], [c1 + a, c2 + b, l1])
            if axis == "y": return ([c1 - a, l0, c2 - b], [c1 + a, l1, c2 + b])
            return ([l0, c1 - a, c2 - b], [l1, c1 + a, c2 + b])
        def origin():
            if axis == "z": return [c1, c2, mid]
            if axis == "y": return [c1, mid, c2]
            return [mid, c1, c2]
        ends = {"z": ("north", "south"), "y": ("up", "down"), "x": ("west", "east")}[axis]
        for i, (a, b, ang) in enumerate(((D / 2, sd / 2, 0), (sd / 2, D / 2, 0), (D / 2, sd / 2, 45), (D / 2, sd / 2, -45))):
            f, t = mk(a, b)
            faces = {}
            for fc in ends: faces[fc] = cap
            if thread:
                # stripes vary along the length: rotate the texture on the faces whose u runs along the axis
                rot_faces = {"z": ("east", "west"), "x": ("up", "down", "north", "south"), "y": ()}[axis]
                for fc in rot_faces: faces[fc] = (tex, None, 90)
            faces.update(kw)
            s.box(name + str(i), f, t, tex, rot=(origin(), axis, ang) if ang else None, **faces)

    def save(s, models_dir, tex_names):
        m = {"parent": "minecraft:block/block", "ambientocclusion": False,
             "textures": dict({n: NS + n for n in sorted(s.used)}, particle=NS + "steel"), "elements": s.els}
        os.makedirs(models_dir, exist_ok=True)
        json.dump(m, open(os.path.join(models_dir, "%s_%s.json" % (s.kind, "on" if s.lit else "off")), "w"), indent=1)


# ---------------- textures ----------------
def mat(base, edge=0.8, hi=1.12, noise=None):
    im = Image.new("RGBA", (16, 16), rgba(base)); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=rgba(mul(base, edge)))
    d.line([(1, 1), (14, 1)], fill=rgba(mul(base, hi)))
    return im


def stripes(base, dark=0.78, period=2):
    im = Image.new("RGBA", (16, 16), rgba(base)); d = ImageDraw.Draw(im)
    for y in range(16):
        if y % period == period - 1: d.line([(0, y), (15, y)], fill=rgba(mul(base, dark)))
        elif y % period == 0: d.line([(0, y), (15, y)], fill=rgba(mul(base, 1.1)))
    return im


def knurl(base):
    im = Image.new("RGBA", (16, 16), rgba(base)); d = ImageDraw.Draw(im)
    for x in range(0, 16, 2): d.line([(x, 0), (x, 15)], fill=rgba(mul(base, 1.5 if base[0] < 90 else 0.8)))
    return im


def plate_holes(base, hole=(40, 42, 46), pts=((3, 3), (12, 3), (3, 12), (12, 12)), rivet=False):
    im = mat(base); d = ImageDraw.Draw(im)
    for x, y in pts:
        d.rectangle([x - 1, y - 1, x, y], fill=rgba(mul(base, 0.55) if rivet else hole))
        if rivet: d.point([(x - 1, y - 1)], fill=rgba(mul(base, 1.4)))
        else: d.point([(x, y)], fill=rgba(mul(hole, 1.8)))
    return im


def led(col, on):
    c = col if on else mul(col, 0.28)
    im = Image.new("RGBA", (16, 16), rgba(c)); d = ImageDraw.Draw(im)
    if on: d.rectangle([4, 4, 11, 11], fill=rgba(add(c, 70)))
    return im


def save_tex(outdir, texs):
    p = os.path.join(outdir, "textures"); os.makedirs(p, exist_ok=True)
    for n, im in texs.items(): im.save(os.path.join(p, n + ".png"))


def face_art(bg, fg, icon, border=None, size=16):
    """icon: callable(draw, fg) painting inside 16x16."""
    im = Image.new("RGBA", (16, 16), rgba(bg)); d = ImageDraw.Draw(im)
    if border: d.rectangle([0, 0, 15, 15], outline=rgba(border))
    icon(d, rgba(fg))
    return im


# icons (16x16 canvases)
def ic_ring(d, c):
    for r in (6, 3): d.ellipse([8 - r, 8 - r, 7 + r, 7 + r], outline=c)
    d.rectangle([7, 7, 8, 8], fill=c)
def ic_cap(d, c):
    for y in (3, 6, 9, 12): d.line([(3, y), (12, y)], fill=c)
def ic_lens(d, c):
    d.ellipse([3, 3, 12, 12], fill=c); d.ellipse([6, 6, 9, 9], fill=(255, 190, 170, 255))
def ic_hall(d, c):
    d.line([(4, 3), (4, 12)], fill=c); d.line([(11, 3), (11, 12)], fill=c); d.line([(4, 7), (11, 7)], fill=c)
def ic_limit(d, c):
    d.rectangle([5, 5, 10, 10], fill=c); d.rectangle([7, 7, 8, 8], fill=(40, 40, 44, 255))
def ic_level(d, c):
    for y in (4, 8, 12): d.line([(3, y), (12, y)], fill=c)
    d.line([(3, 2), (3, 13)], fill=c)
def ic_temp(d, c):
    d.line([(8, 3), (8, 10)], fill=c); d.ellipse([6, 9, 9, 12], fill=c)
def ic_angle(d, c):
    d.arc([3, 3, 12, 12], 200, 340, fill=c); d.line([(8, 8), (11, 4)], fill=c)
def ic_rot(d, c):
    d.ellipse([2, 2, 13, 13], outline=c); d.rectangle([7, 7, 8, 8], fill=c)
    for a in range(8): d.point([(8 + int(5 * math.cos(a * 0.785)), 8 + int(5 * math.sin(a * 0.785)))], fill=c)
def ic_lin(d, c):
    for x in range(2, 14, 2): d.line([(x, 4), (x, 4 + (5 if x % 4 == 0 else 3))], fill=c)

ICONS = {"inductive_sensor": ic_ring, "capacitive_sensor": ic_cap, "photo_sensor": ic_lens, "hall_sensor": ic_hall,
         "limit_switch": ic_limit, "level_sensor": ic_level, "temperature_sensor": ic_temp, "angle_sensor": ic_angle,
         "rotary_encoder": ic_rot, "linear_encoder": ic_lin}
# colour code (shared by B, C and D)
CODE = {"inductive_sensor": (40, 104, 196), "capacitive_sensor": (232, 204, 70), "photo_sensor": (200, 40, 40),
        "hall_sensor": (48, 158, 82), "limit_switch": (230, 132, 30), "level_sensor": (46, 166, 200),
        "temperature_sensor": (214, 70, 40), "angle_sensor": (122, 80, 180), "rotary_encoder": (150, 156, 164),
        "linear_encoder": (90, 100, 116)}
KINDS = list(CODE)
LED_G = (90, 255, 100)
