#!/usr/bin/env python3
"""Sensor family assets: ONE common stepped square-section body for the ten sensors (the Network Coupler's frame plate and neck on the
cable / wall side, a 4x4 gland, a 6x6 body with a thin collar in the standards colour, an 8x8 bezel head with a sober detailed face, one
2x2 IEC status LED) and the rotary encoder as a through-shaft block. Also the plain faces of the digital input / output / stock reader
parts. 1 texel per pixel, flat tones, bevel light top-left / shade bottom-right, no glyphs, no text. Writes models/block/sensor/*.json
and textures/block/sensor/sf_*.png, textures/part/{input,output,stock}.png. Idempotent. ASCII only.

Identification colours (cable jacket / collar / bezel), from the standards: EN 60204-1 (DC control circuits blue, interlock orange),
IEC 60751 (Pt100 red), ISO 14726 (water green), IEC 60079-14 (light blue loops), ISO 3864 (yellow), neutral white / grey.
"""
import json
import os
import sys
import zlib
import random
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(ROOT, "src", "main", "resources", "assets", "mcautomation")
M = "mcautomation"
FULL = [0, 0, 16, 16]
FACES = ("north", "south", "east", "west", "up", "down")
KINDS = ["inductive_sensor", "capacitive_sensor", "photo_sensor", "hall_sensor", "limit_switch", "level_sensor", "temperature_sensor",
         "angle_sensor", "rotary_encoder", "linear_encoder"]
ID = {"inductive_sensor": (52, 118, 214), "capacitive_sensor": (226, 228, 232), "photo_sensor": (240, 200, 40), "hall_sensor": (150, 96, 56),
      "limit_switch": (246, 136, 28), "level_sensor": (46, 176, 92), "temperature_sensor": (214, 48, 48), "angle_sensor": (96, 206, 238),
      "rotary_encoder": (150, 156, 166), "linear_encoder": (92, 98, 108),
      "digital_input": (52, 118, 214), "digital_output": (74, 78, 88), "stock_reader": (46, 176, 92)}
GREEN = (84, 232, 110)
MAT = {"frame": (206, 208, 214), "lil1": (96, 102, 128), "body": (96, 102, 114), "head": (74, 80, 92), "gland": (52, 56, 66),
       "socket": (14, 15, 18), "led_on": GREEN, "led_off": (22, 48, 30), "steel": (184, 190, 198)}
for _k, _c in ID.items():
    MAT["col_" + _k] = _c
SB = os.path.join(A, "textures", "block", "sensor")


def sc(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3])


def tex(mat, w, h):
    """A flat face of w x h texels: highlight 1 px top / left, shade 1 px bottom / right, soft darkening to the bottom."""
    w, h = max(1, int(round(w))), max(1, int(round(h)))
    name = "sf_%s_%dx%d" % (mat, w, h)
    path = os.path.join(SB, name + ".png")
    r = random.Random(zlib.crc32(name.encode()))
    im = Image.new("RGBA", (w, h))
    px = im.load()
    base = MAT[mat]
    for y in range(h):
        for x in range(w):
            k = 1.05 - 0.12 * (y / max(1, h - 1)) + r.uniform(-0.012, 0.012)
            if w > 2 and h > 2:
                if y == 0 or x == 0:
                    k *= 1.16
                elif y == h - 1 or x == w - 1:
                    k *= 0.72
            px[x, y] = sc(base, k) + (255,)
    if mat.startswith("led_"):
        for y in range(h):
            for x in range(w):
                px[x, y] = base + (255,)
        if mat == "led_on":
            px[0, 0] = tuple(min(255, v + 70) for v in base) + (255,)
    os.makedirs(SB, exist_ok=True)
    im.save(path)
    return name


def bev(d, x0, y0, x1, y1, c):
    d.rectangle([x0, y0, x1, y1], fill=sc(c, 1) + (255,))
    d.line([(x0, y0), (x1, y0)], fill=sc(c, 1.25) + (255,))
    d.line([(x0, y0), (x0, y1)], fill=sc(c, 1.25) + (255,))
    d.line([(x0, y1), (x1, y1)], fill=sc(c, 0.65) + (255,))
    d.line([(x1, y0), (x1, y1)], fill=sc(c, 0.65) + (255,))


def bezel_face(col, detail, base=(34, 38, 46)):
    """16x16 head face: dark housing, 2 px bevelled bezel in the identification colour, recessed field, one plain detail."""
    im = Image.new("RGBA", (16, 16), base + (255,))
    px = im.load()
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=sc(base, 0.55) + (255,))
    for i in (1, 2):
        for x in range(i, 16 - i):
            px[x, i] = sc(col, 1.22 if i == 1 else 1.0) + (255,)
            px[x, 15 - i] = sc(col, 0.66 if i == 1 else 0.84) + (255,)
        for y in range(i, 16 - i):
            px[i, y] = sc(col, 1.22 if i == 1 else 1.0) + (255,)
            px[15 - i, y] = sc(col, 0.66 if i == 1 else 0.84) + (255,)
    d.rectangle([3, 3, 12, 12], fill=(22, 24, 30, 255))
    d.line([(3, 3), (12, 3)], fill=(12, 13, 17, 255))
    detail(d)
    return im


ST = (176, 182, 190)
DS = (84, 90, 100)


def _lim(d):
    for x, y in ((3, 3), (11, 3), (3, 11), (11, 11)):
        bev(d, x, y, x + 1, y + 1, (120, 126, 136))
    bev(d, 6, 6, 9, 9, ST)


def _photo(d):
    d.rectangle([4, 4, 11, 11], fill=(10, 12, 18, 255), outline=(70, 78, 90, 255))
    d.rectangle([5, 5, 6, 6], fill=(150, 160, 175, 255))


DETAIL = {
    "inductive_sensor": lambda d: bev(d, 5, 5, 10, 10, ST),
    "capacitive_sensor": lambda d: [bev(d, 4, y, 11, y, DS) for y in (5, 8, 11)],
    "photo_sensor": _photo,
    "hall_sensor": lambda d: (bev(d, 4, 5, 5, 10, (70, 76, 86)), bev(d, 10, 5, 11, 10, (70, 76, 86)), bev(d, 7, 4, 8, 11, (150, 156, 166))),
    "limit_switch": _lim,
    "level_sensor": lambda d: (bev(d, 5, 4, 6, 11, DS), bev(d, 9, 4, 10, 11, DS)),
    "temperature_sensor": lambda d: bev(d, 6, 6, 9, 9, ST),
    "angle_sensor": lambda d: (d.rectangle([4, 4, 11, 11], outline=(120, 126, 136, 255)), bev(d, 6, 6, 9, 9, ST)),
    "rotary_encoder": lambda d: None,
    "linear_encoder": lambda d: bev(d, 4, 7, 11, 8, ST),
}
DEPTH = {"photo_sensor": 4, "level_sensor": 4, "linear_encoder": 4}


class Model:
    def __init__(self):
        self.els, self.tex = [], {}

    def key(self, name):
        for k, v in self.tex.items():
            if v == name:
                return k
        k = "t%d" % len(self.tex)
        self.tex[k] = name
        return k

    def box(self, f, t, mat, **ov):
        dx, dy, dz = t[0] - f[0], t[1] - f[1], t[2] - f[2]
        dims = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy), "up": (dx, dz), "down": (dx, dz)}
        faces = {}
        for fc in FACES:
            m = ov.get(fc, mat)
            if m is False:
                continue
            name = m[1] if isinstance(m, tuple) else tex(m, *dims[fc])
            faces[fc] = {"texture": "#" + self.key(name), "uv": FULL}
        self.els.append({"from": list(f), "to": list(t), "faces": faces})

    def led(self, x, y, z, lit):
        m = "led_on" if lit else "led_off"
        self.box((x - 1.5, y, z - 1.5), (x + 1.5, y + 0.2, z + 1.5), "socket")
        self.box((x - 1, y + 0.2, z - 1), (x + 1, y + 0.5, z + 1), m)

    def save(self, path):
        d = {"parent": "minecraft:block/block", "ambientocclusion": False,
             "textures": dict({k: M + ":block/sensor/" + v for k, v in self.tex.items()}, particle=M + ":block/sensor/" + tex("body", 6, 6)),
             "elements": self.els}
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w") as f:
            json.dump(d, f, indent=1)


def body_model(kind, lit):
    m = Model()
    col = "col_" + kind
    m.box((4, 4, 14), (12, 12, 16), "frame")          # coupler plate (cable / wall side)
    m.box((5, 5, 13), (11, 11, 14), "lil1")           # coupler neck 6 x 6 x 1
    m.box((6, 6, 12), (10, 10, 13), "gland")          # rear cable gland 4 x 4 x 1
    m.box((5, 5, 6), (11, 11, 12), "body")            # main body 6 x 6
    m.box((4.5, 4.5, 8.5), (11.5, 11.5, 10), col)     # thin collar in the standards colour
    hz = 6 - DEPTH.get(kind, 3)
    m.box((4, 4, hz), (12, 12, 6), "head", north=("face", "sf_face_" + kind))   # 8 x 8 bezel head with the face
    m.led(8, 11, 11, lit)
    return m


def rotary_model(lit):
    """Through-shaft block: shaft along z (the blockstate turns it to x / y), housing 10 px, collars in grey, four cable ports + the shaft ends."""
    m = Model()
    m.box((3, 3, 3), (13, 13, 13), "body", north=("axis", "sf_enc_axis"), south=("axis", "sf_enc_axis"),
          east=("port", "sf_enc_port"), west=("port", "sf_enc_port"), up=("port", "sf_enc_port"), down=("port", "sf_enc_port"))
    m.box((6, 6, 0), (10, 10, 16), "steel")
    m.box((5, 5, 2), (11, 11, 3), "col_rotary_encoder")
    m.box((5, 5, 13), (11, 11, 14), "col_rotary_encoder")
    m.led(8, 13, 8, lit)
    return m


def faces():
    os.makedirs(SB, exist_ok=True)
    for k in KINDS:
        bezel_face(ID[k], DETAIL[k]).save(os.path.join(SB, "sf_face_%s.png" % k))
    # rotary encoder block textures
    base = Image.new("RGBA", (16, 16), (60, 64, 72, 255))
    d = ImageDraw.Draw(base)
    d.rectangle([0, 0, 15, 15], outline=(36, 38, 44, 255))
    d.line([(1, 1), (14, 1)], fill=(92, 98, 110, 255))
    d.line([(1, 1), (1, 14)], fill=(92, 98, 110, 255))
    d.line([(1, 14), (14, 14)], fill=(44, 47, 54, 255))
    d.line([(14, 1), (14, 14)], fill=(44, 47, 54, 255))
    bev(d, 4, 4, 11, 11, (150, 156, 166))
    d.rectangle([6, 6, 9, 9], fill=(20, 22, 28, 255))
    base.save(os.path.join(SB, "sf_enc_port.png"))
    bezel_face(ID["rotary_encoder"], lambda dd: None).save(os.path.join(SB, "sf_enc_axis.png"))


def parts():
    pdir = os.path.join(A, "textures", "part")
    bezel_face(ID["digital_input"], lambda d: bev(d, 6, 6, 9, 9, (8, 9, 12))).save(os.path.join(pdir, "input.png"))
    bezel_face(ID["digital_output"], lambda d: (bev(d, 5, 6, 6, 7, ST), bev(d, 9, 6, 10, 7, ST))).save(os.path.join(pdir, "output.png"))
    bezel_face(ID["stock_reader"], _photo).save(os.path.join(pdir, "stock.png"))


def run():
    """Models and textures of the ten sensors (the blockstates and item models are written by gen_assets.py)."""
    for f in os.listdir(SB) if os.path.isdir(SB) else []:
        if f.startswith("sf_"):
            os.remove(os.path.join(SB, f))
    faces()
    for k in KINDS:
        for lit in (False, True):
            mdl = rotary_model(lit) if k == "rotary_encoder" else body_model(k, lit)
            mdl.save(os.path.join(A, "models", "block", "sensor", "%s_%s.json" % (k, "on" if lit else "off")))
    print("sensor family ok")


if __name__ == "__main__":
    run()
    parts()
