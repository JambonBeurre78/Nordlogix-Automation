# Coherent family (sensors + cable-attached parts), 1 texel per pixel like the Network Coupler. No glyphs, no text, no decoration. ASCII only.
import sys, os, math, zlib, random
sys.path.insert(0, "/home/user/minecraft-automation-/tools/preview/sensors")
from bld import Bd, save_tex
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from ae2gen import KINDS, STATUS_GREEN

FULL = [0, 0, 16, 16]
FACES = ("north", "south", "east", "west", "up", "down")
# identification colour per sensor = cable jacket / collar (see the colour table)
ID = {"inductive_sensor": (52, 118, 214), "capacitive_sensor": (226, 228, 232), "photo_sensor": (240, 200, 40), "hall_sensor": (150, 96, 56),
      "limit_switch": (246, 136, 28), "level_sensor": (46, 176, 92), "temperature_sensor": (214, 48, 48), "angle_sensor": (96, 206, 238),
      "rotary_encoder": (150, 156, 166), "linear_encoder": (92, 98, 108),
      # cable-attached parts
      "network_adapter": (146, 104, 200), "tunnel": (146, 104, 200), "digital_input": (52, 118, 214), "digital_output": (40, 42, 48),
      "stock_reader": (46, 176, 92), "interface": (246, 136, 28), "import": (226, 228, 232), "export": (226, 228, 232)}
MAT = {"frame": (206, 208, 214), "lil1": (96, 102, 128), "lil2": (70, 72, 98), "lil3": (56, 58, 78),
       "steel": (184, 190, 198), "nickel": (194, 188, 170), "alu": (170, 174, 180), "dalu": (50, 54, 62), "dark": (34, 36, 40),
       "white": (226, 226, 218), "yellow": (240, 200, 40), "cast": (150, 154, 158), "rubber": (28, 30, 34), "glass": (26, 30, 38),
       "socket": (14, 15, 18), "body": (96, 102, 114), "head": (74, 80, 92), "gland": (52, 56, 66), "thread": (172, 178, 186), "thread_n": (184, 178, 160), "plastic_ribs": (226, 226, 218),
       "led_on": STATUS_GREEN, "led_off": (22, 48, 30)}
for k, c in ID.items(): MAT["col_" + k] = c
REG = {}


def clamp(v): return max(0, min(255, int(v)))
def sc(c, k): return tuple(clamp(v * k) for v in c)


def tex(mat, w, h):
    """flat material with the coupler's shading logic: 1 px highlight top / left, 1 px shade bottom / right, soft darkening towards the bottom."""
    w, h = max(1, int(round(w))), max(1, int(round(h)))
    n = "%s_%dx%d" % (mat, w, h)
    if n in REG: return n
    base = MAT[mat]; r = random.Random(zlib.crc32(n.encode()))
    im = Image.new("RGBA", (w, h)); px = im.load()
    for y in range(h):
        for x in range(w):
            k = 1.05 - 0.12 * (y / max(1, h - 1)) + r.uniform(-0.012, 0.012)
            if w > 2 and h > 2:
                if y == 0 or x == 0: k *= 1.16
                elif y == h - 1 or x == w - 1: k *= 0.72
            px[x, y] = sc(base, k) + (255,)
    if mat.startswith("led_") and w > 1:
        for y in range(h):
            for x in range(w): px[x, y] = base + (255,)
        if mat == "led_on": px[0, 0] = tuple(min(255, v + 70) for v in base) + (255,)
    REG[n] = im; return n


def tile(mat):
    """tiling texture (cylinders): vertical gradient only, 16x16 = 1 texel per pixel."""
    n = "t_" + mat
    if n in REG: return n
    base = MAT[mat]; r = random.Random(zlib.crc32(n.encode()))
    im = Image.new("RGBA", (16, 16)); px = im.load()
    for y in range(16):
        for x in range(16):
            k = 1.08 - 0.20 * y / 15 + r.uniform(-0.01, 0.01)
            if mat.startswith("thread") or mat == "plastic_ribs": k *= (1.14, 1.0, 0.8, 0.94)[y % 4]
            px[x, y] = sc(base, k) + (255,)
    REG[n] = im; return n


class P:
    def __init__(s, b, kind, lit):
        s.b, s.kind, s.lit, s.n = b, kind, lit, 0

    def nm(s, base):
        s.n += 1; return "%s%d" % (base, s.n)

    def fb(s, f, t, mat, **ov):
        dx, dy, dz = t[0] - f[0], t[1] - f[1], t[2] - f[2]
        dims = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy), "up": (dx, dz), "down": (dx, dz)}
        faces = {}
        for fc in FACES:
            m = ov.get(fc, mat)
            if m is False: faces[fc] = False; continue
            if isinstance(m, tuple): faces[fc] = m; continue
            faces[fc] = (tex(m, *dims[fc]), FULL)
        s.b.box(s.nm("b"), list(f), list(t), tile(mat), **faces)

    def cyl(s, axis, c1, c2, D, l0, l1, mat, cap=None, thr=False):
        t = tile(mat); c = tile(cap or mat)
        s.b.octo(s.nm("o"), axis, c1, c2, D, l0, l1, t, cap=c, thread=thr)

    def led(s, x, y, z, face="up"):
        """2 x 2 px IEC status LED on a 1 px dark pad."""
        m = "led_on" if s.lit else "led_off"
        if face == "up": s.fb((x - 1.5, y, z - 1.5), (x + 1.5, y + 0.2, z + 1.5), "socket"); s.fb((x - 1, y + 0.2, z - 1), (x + 1, y + 0.5, z + 1), m)
        elif face == "east": s.fb((x, y - 1.5, z - 1.5), (x + 0.2, y + 1.5, z + 1.5), "socket"); s.fb((x + 0.2, y - 1, z - 1), (x + 0.5, y + 1, z + 1), m)
        else: s.fb((x - 0.2, y - 1.5, z - 1.5), (x, y + 1.5, z + 1.5), "socket"); s.fb((x - 0.5, y - 1, z - 1), (x - 0.2, y + 1, z + 1), m)

    def mount(s):
        """family base: the coupler's frame plate (8 x 8 x 2) and its 6 x 6 neck, here on the wall side."""
        s.fb((4, 4, 14.2), (12, 12, 16), "frame"); s.fb((5, 5, 13.2), (11, 11, 14.2), "lil1")

    def plug_top(s, x, z, y0, D=3.4, gland=False):
        top = y0 + 2.2
        if gland: s.cyl("y", x, z, D, y0, y0 + 1.6, "rubber"); top = y0 + 1.6
        else:
            s.cyl("y", x, z, D, y0, y0 + 2.2, "steel")
            s.cyl("y", x, z, D + 0.5, y0 + 1.4, y0 + 2.2, "col_" + s.kind)
        s.fb((x - 0.8, top, z - 0.8), (x + 0.8, 16, z + 0.8), "col_" + s.kind)

    def plug_side(s, y, z, x0, D=3.4, gland=False):
        top = x0 + 2.2
        if gland: s.cyl("x", y, z, D, x0, x0 + 1.6, "rubber"); top = x0 + 1.6
        else:
            s.cyl("x", y, z, D, x0, x0 + 2.2, "steel")
            s.cyl("x", y, z, D + 0.5, x0 + 1.4, x0 + 2.2, "col_" + s.kind)
        s.fb((top, y - 0.8, z - 0.8), (16, y + 0.8, z + 0.8), "col_" + s.kind)

    def collar(s, D, z0, z1, c1=8, c2=8): s.cyl("z", c1, c2, D, z0, z1, "col_" + s.kind)


# ================================================================== H: compact automation sensors
def build_H(kind, lit, out):
    b = Bd(out, kind, lit); p = P(b, kind, lit); p.mount()
    if kind == "inductive_sensor":              # IEC 60947-5-2 M18 cylindrical proximity switch
        p.cyl("z", 8, 8, 7, 4.5, 11.5, "thread", thr=True)
        p.cyl("z", 8, 8, 9.4, 6.0, 7.6, "steel"); p.cyl("z", 8, 8, 9.4, 8.2, 9.8, "steel")
        p.cyl("z", 8, 8, 6.4, 3.4, 4.5, "dark")
        p.cyl("z", 8, 8, 7, 11.5, 13.4, "dark"); p.collar(7.4, 11.5, 12.4)
        p.led(11.5, 8, 12.8, "east"); p.plug_top(8, 12.6, 11.5)
    elif kind == "capacitive_sensor":           # M30 plastic capacitive proximity switch
        p.cyl("z", 8, 8, 9, 4.5, 12.0, "plastic_ribs", thr=True)
        p.cyl("z", 8, 8, 11.4, 6.0, 7.6, "white"); p.cyl("z", 8, 8, 11.4, 8.2, 9.8, "white")
        p.cyl("z", 8, 8, 8.2, 3.4, 4.5, "white")
        p.cyl("z", 8, 8, 9, 12.0, 13.4, "white"); p.collar(9.4, 12.0, 12.8)
        p.led(12.5, 8, 12.8, "east"); p.plug_top(8, 12.6, 12.5)
    elif kind == "photo_sensor":                # rectangular diffuse photoelectric sensor (housing = identification yellow)
        p.fb((4, 3.5, 3.8), (12, 12.5, 13.4), "yellow")
        p.fb((4.8, 7.4, 3.5), (11.2, 11.2, 3.8), "glass")
        p.led(8, 12.5, 7.0, "up"); p.fb((5.2, 12.5, 9.4), (6.8, 12.8, 11.0), "steel")
        p.plug_side(8.2, 10.8, 12.0)
    elif kind == "hall_sensor":                 # threaded Hall speed pick-up with cable gland
        p.cyl("z", 8, 8, 6, 3.6, 8.0, "thread", thr=True)
        p.cyl("z", 8, 8, 8.4, 8.0, 10.6, "steel"); p.cyl("z", 8, 8, 6.4, 10.6, 13.4, "steel"); p.collar(6.8, 10.6, 11.4)
        p.cyl("z", 8, 8, 5.4, 3.0, 3.6, "dark")
        p.led(11.2, 8, 12.4, "east"); p.plug_top(8, 12.2, 11.2, gland=True)
    elif kind == "limit_switch":                # EN 50047 style limit switch with roller lever
        p.fb((4.5, 3, 6), (11.5, 12.6, 14.2), "cast")
        p.fb((5.2, 8, 3.6), (10.8, 12.6, 6), "alu")
        p.cyl("y", 8, 4.8, 2.2, 12.6, 14.0, "steel")
        p.fb((7.1, 13.2, 1.8), (8.9, 14.2, 5.8), "steel")
        p.cyl("x", 13.5, 2.0, 3.6, 6.6, 9.4, "rubber")
        p.led(8, 12.6, 9.6, "up"); p.plug_side(6.6, 11.0, 11.5, gland=True); p.cyl("x", 6.6, 11.0, 3.8, 12.4, 13.2, "col_" + kind)
    elif kind == "level_sensor":                # vibrating fork point level switch
        p.fb((6.1, 5.6, 1.0), (7.3, 10.4, 5.2), "steel"); p.fb((8.7, 5.6, 1.0), (9.9, 10.4, 5.2), "steel")
        p.cyl("z", 8, 8, 5.6, 5.0, 7.6, "thread_n", thr=True)
        p.cyl("z", 8, 8, 7.6, 7.6, 9.6, "steel"); p.cyl("z", 8, 8, 6.4, 9.6, 10.6, "steel"); p.collar(7.0, 9.6, 10.4)
        p.cyl("z", 8, 8, 8.8, 10.6, 13.4, "alu")
        p.led(12.4, 8, 12.0, "east"); p.plug_top(8, 12.2, 12.4, gland=True)
    elif kind == "temperature_sensor":          # RTD thermowell + DIN form B terminal head
        p.cyl("z", 8, 8, 2.6, 0.8, 8.0, "steel")
        p.cyl("z", 8, 8, 6.4, 8.0, 9.8, "steel"); p.cyl("z", 8, 8, 3.6, 9.8, 11.2, "steel"); p.collar(4.2, 10.0, 11.0)
        p.cyl("z", 8, 8, 8.8, 11.2, 13.4, "alu")
        p.led(12.4, 8, 12.4, "east"); p.plug_top(8, 12.4, 12.4, gland=True)
    elif kind == "angle_sensor":                # servo-flange absolute angle sensor
        p.cyl("z", 8, 8, 2.8, 1.4, 5.2, "steel")
        p.cyl("z", 8, 8, 11.2, 5.2, 6.4, "steel")
        p.cyl("z", 8, 8, 9, 6.4, 13.4, "dalu"); p.collar(9.4, 8.6, 9.6)
        p.led(12.5, 8, 11.8, "east"); p.plug_top(8, 12.0, 12.5)
    elif kind == "rotary_encoder":              # incremental encoder with synchro flange (housing = natural aluminium, grey code)
        p.cyl("z", 8, 8, 4.4, 1.2, 5.2, "steel")
        p.cyl("z", 8, 8, 11.2, 5.2, 6.4, "alu"); p.fb((2.6, 7.1, 5.2), (13.4, 8.9, 6.2), "alu")
        p.cyl("z", 8, 8, 10.2, 6.4, 13.4, "alu")
        p.led(8, 13.1, 9.0, "up"); p.plug_top(8, 12.0, 13.1)
    elif kind == "linear_encoder":              # magnetic linear encoder: scale + read head
        p.fb((1.5, 3.2, 11.8), (14.5, 6.8, 14.2), "dalu")
        p.fb((5.5, 2.8, 6.4), (10.5, 10.4, 11.8), "dark"); p.fb((5.5, 2.8, 6.4), (10.5, 10.4, 7.2), "col_" + kind)
        p.led(7.0, 10.4, 9.6, "up"); p.plug_top(8.6, 10.2, 10.4, gland=True)
    b.save(out + "/models", None)


# ================================================================== J: alternative real forms
def build_J(kind, lit, out):
    b = Bd(out, kind, lit); p = P(b, kind, lit); p.mount()
    if kind == "inductive_sensor":              # rectangular block proximity switch
        p.fb((3, 3, 4.6), (13, 13, 13.4), "dark"); p.fb((3.5, 3.5, 3.6), (12.5, 12.5, 4.6), "white")
        p.fb((3, 3, 11.4), (13, 13, 12.4), "col_" + kind)
        p.led(8, 13, 8, "up"); p.plug_top(10.2, 11.2, 13.0, D=3.0)
    elif kind == "capacitive_sensor":           # capacitive rod probe
        p.cyl("z", 8, 8, 1.6, 0.6, 3.2, "steel"); p.cyl("z", 8, 8, 3.2, 3.2, 7.4, "white")
        p.cyl("z", 8, 8, 7.2, 7.4, 9.2, "steel"); p.cyl("z", 8, 8, 5.2, 9.2, 10.4, "steel")
        p.cyl("z", 8, 8, 8.4, 10.4, 13.4, "alu"); p.collar(8.8, 10.4, 11.2)
        p.led(12.2, 8, 12.2, "east"); p.plug_top(8, 12.4, 12.2, gland=True)
    elif kind == "photo_sensor":                # slot (fork) photoelectric sensor
        p.fb((3, 3.6, 8), (13, 12.4, 13.4), "yellow")
        p.fb((3, 3.6, 2.2), (5.6, 12.4, 8), "yellow"); p.fb((10.4, 3.6, 2.2), (13, 12.4, 8), "yellow")
        p.fb((5.6, 6.0, 3.0), (5.9, 10.0, 6.6), "glass"); p.fb((10.1, 6.0, 3.0), (10.4, 10.0, 6.6), "glass")
        p.led(8, 12.4, 10.6, "up"); p.plug_top(10.8, 11.6, 12.4, D=3.0)
    elif kind == "hall_sensor":                 # magnetic cylinder position sensor with dovetail foot
        p.fb((5, 6.2, 3.0), (11, 10.6, 13.4), "dark"); p.fb((6.4, 4.6, 3.6), (9.6, 6.2, 13.4), "alu"); p.fb((5, 6.2, 3.0), (11, 7.2, 4.2), "col_" + kind)
        p.led(8, 10.6, 8, "up"); p.plug_top(8.6, 11.4, 10.6, D=3.0, gland=True)
    elif kind == "limit_switch":                # plunger type
        p.fb((4, 3.2, 6), (12, 12.8, 14.2), "cast")
        p.cyl("z", 8, 8, 6.2, 4.2, 6.0, "steel"); p.cyl("z", 8, 8, 4.4, 2.6, 4.2, "rubber"); p.cyl("z", 8, 8, 2.8, 1.0, 2.6, "steel")
        p.led(8, 12.8, 10, "up"); p.plug_side(8.0, 11.0, 12.0, gland=True); p.cyl("x", 8.0, 11.0, 3.8, 11.8, 12.6, "col_" + kind)
    elif kind == "level_sensor":                # magnetic float switch
        p.cyl("z", 8, 8, 1.8, 1.0, 11.0, "steel")
        p.cyl("z", 8, 8, 6.4, 3.0, 6.4, "steel"); p.cyl("z", 8, 8, 2.8, 2.2, 3.0, "steel")
        p.cyl("z", 8, 8, 7.2, 9.0, 10.4, "steel"); p.cyl("z", 8, 8, 8.4, 10.4, 13.4, "alu"); p.collar(8.8, 10.4, 11.2)
        p.led(12.2, 8, 12.2, "east"); p.plug_top(8, 12.4, 12.2, gland=True)
    elif kind == "temperature_sensor":          # Pt100 cable probe with compression fitting
        p.cyl("z", 8, 8, 2.4, 0.8, 8.6, "steel")
        p.cyl("z", 8, 8, 5.6, 8.6, 10.6, "steel"); p.cyl("z", 8, 8, 3.2, 10.6, 13.2, "thread", thr=True)
        p.fb((7.2, 7.2, 13.2), (8.8, 8.8, 14.2), "col_" + kind); p.fb((7.2, 8.8, 13.2), (8.8, 12.4, 14.2), "col_" + kind)
        p.led(8.0, 12.4, 12.0, "up") if False else None
    elif kind == "angle_sensor":                # inclinometer with mounting ears
        p.fb((3.5, 5.0, 3.6), (12.5, 11.0, 13.4), "dalu"); p.fb((1.8, 5.0, 8.0), (14.2, 6.4, 12.6), "dalu")
        p.fb((3.5, 8.0, 3.2), (12.5, 8.9, 3.6), "col_" + kind)
        p.led(8, 11.0, 6.0, "up"); p.plug_top(8, 10.2, 11.0)
    elif kind == "rotary_encoder":              # hollow-shaft encoder with torque stop
        p.cyl("z", 8, 8, 11.6, 3.4, 12.6, "alu"); p.cyl("z", 8, 8, 5.0, 3.2, 3.4, "socket")
        p.fb((7.2, 12.0, 3.0), (8.8, 14.2, 7.0), "steel")
        p.led(12.9, 8, 10.2, "east"); p.plug_side(5.0, 11.6, 13.4, D=3.0, gland=True)
    elif kind == "linear_encoder":              # draw-wire encoder
        p.fb((3, 4, 5), (13, 12, 13.4), "dalu"); p.fb((3, 4, 5), (13, 5, 6), "col_" + kind)
        p.fb((7.6, 7.6, 0.8), (8.4, 8.4, 5.0), "steel"); p.cyl("z", 8, 8, 2.6, 0.6, 1.4, "steel")
        p.led(6.0, 12.0, 8.0, "up"); p.plug_top(9.6, 10.6, 12.0, gland=True)
    b.save(out + "/models", None)


# ================================================================== cable-attached parts, coupler logic (outer plate at z 0, neck towards the cable)
PARTS = ["digital_input", "digital_output", "stock_reader", "interface", "import", "export", "tunnel"]


def build_part(name, lit, out):
    b = Bd(out, name, lit); p = P(b, name, lit)
    col = "col_" + name
    # base shared by every part (the coupler's own proportions: 8x8x2 plate, 6x6x1, 4x4x1, 4x4x1)
    p.fb((4, 4, 0.6), (12, 12, 2), "frame")
    if name == "tunnel": p.fb((3, 3, 2), (13, 13, 3), "lil2"); p.fb((5, 5, 3), (11, 11, 4), "lil1")
    else: p.fb((5, 5, 2), (11, 11, 3), "lil1")
    p.fb((6, 6, 3 if name != "tunnel" else 4), (10, 10, 4 if name != "tunnel" else 5), "lil2"); p.fb((6, 6, 4 if name != "tunnel" else 5), (10, 10, 5 if name != "tunnel" else 5.5), "lil3")
    p.led(8, 12, 1.3, "up")
    ring = lambda f, t: [p.fb((5, 5, f), (11, 7, t), col), p.fb((5, 9, f), (11, 11, t), col), p.fb((5, 7, f), (7, 9, t), col), p.fb((9, 7, f), (11, 9, t), col)]
    if name == "digital_input":                 # a socket: receives a signal
        ring(0, 0.6); p.fb((7, 7, 0.5), (9, 9, 0.62), "socket")
    elif name == "digital_output":              # two pins: drives a signal
        p.fb((5, 5, 0), (11, 11, 0.6), col); p.fb((6.4, 7.0, -1.2), (7.6, 8.4, 0), "steel"); p.fb((8.4, 7.0, -1.2), (9.6, 8.4, 0), "steel")
    elif name == "stock_reader":                # a plain probe lens: reads
        p.fb((5, 5, 0), (11, 11, 0.6), col); p.fb((6.8, 6.8, -0.8), (9.2, 9.2, 0), "glass")
    elif name == "interface":                   # two machine ports
        p.fb((5, 5, 0), (11, 11, 0.6), col); p.fb((5.8, 7, -0.0), (7.8, 9, 0.0), "socket") if False else None
        p.fb((5.8, 7, -0.1), (7.8, 9, 0.62), "socket"); p.fb((8.2, 7, -0.1), (10.2, 9, 0.62), "socket")
    elif name == "import":                      # an open mouth: takes things in
        ring(0, 0.6); p.fb((6, 6, 0.5), (10, 10, 0.62), "socket") if False else None
        p.fb((6.5, 6.5, 0.5), (9.5, 9.5, 0.62), "socket")
    elif name == "export":                      # a nozzle: puts things out
        p.fb((5, 5, 0), (11, 11, 0.6), col); p.fb((6, 6, -1.6), (10, 10, 0), "steel"); p.fb((7, 7, -1.7), (9, 9, -1.6), "socket")
    elif name == "tunnel":                      # two frames: a link
        p.fb((5, 5, 0), (11, 11, 0.6), col)
    b.save(out + "/models", None)


def gen_family():
    for name, bf, items in (("H", build_H, KINDS), ("J", build_J, KINDS), ("P", build_part, PARTS)):
        REG.clear(); out = os.path.join(HERE, name)
        for k in items:
            for lit in (False, True): bf(k, lit, out)
        save_tex(out, REG)


if __name__ == "__main__":
    gen_family(); print("ok", len(REG))


# ================================================================== V: flat tile body only (coupler plate + neck), colour + one square nub
RANGE = {"inductive_sensor": 3, "capacitive_sensor": 3, "photo_sensor": 6, "hall_sensor": 2, "limit_switch": 1, "level_sensor": 1,
         "temperature_sensor": 1, "angle_sensor": 1, "rotary_encoder": 1, "linear_encoder": 1}


def build_V(kind, lit, out):
    b = Bd(out, kind, lit); p = P(b, kind, lit); col = "col_" + kind
    p.fb((5, 5, 13), (11, 11, 14), "lil1"); p.fb((6, 6, 14), (10, 10, 15), "lil2"); p.fb((6, 6, 15), (10, 10, 16), "lil3")
    p.fb((4, 4, 11.6), (12, 12, 13), "frame")
    p.fb((5, 5, 11), (11, 11, 11.6), col)
    p.fb((6, 6, 11 - RANGE[kind]), (10, 10, 11), "steel")          # the only extra: one 4 x 4 nub, length = detection range class
    p.led(8, 12, 12.3, "up")
    b.save(out + "/models", None)


def gen_v():
    REG.clear(); out = os.path.join(HERE, "V")
    for k in KINDS:
        for lit in (False, True): build_V(k, lit, out)
    save_tex(out, REG)


# ================================================================== W: chunky blocky family (v3): coupler plate + neck, thick colour block, one chunky feature
def build_W(kind, lit, out):
    b = Bd(out, kind, lit); p = P(b, kind, lit); col = "col_" + kind
    p.fb((5, 5, 13), (11, 11, 14), "lil1"); p.fb((6, 6, 14), (10, 10, 16), "lil2")
    p.fb((4, 4, 11), (12, 12, 13), "frame")                 # coupler frame plate
    p.fb((5, 5, 9), (11, 11, 11), col)                      # thick identification-colour block
    p.led(8, 12, 12, "up")
    S = "steel"
    F = {"inductive_sensor": [((6, 6, 6), (10, 10, 9))],                       # square nub
         "capacitive_sensor": [((5, 5, 7), (11, 11, 9))],                      # wide flat nub
         "photo_sensor": [((6, 6, 3), (10, 10, 9))],                           # long nub
         "hall_sensor": [((6, 6, 7), (10, 10, 9))],                            # short nub
         "limit_switch": [((4, 7, 5), (12, 9, 9))],                            # short bar (lever)
         "level_sensor": [((5, 5, 5), (7, 11, 9)), ((9, 5, 5), (11, 11, 9))],  # two bars (fork)
         "linear_encoder": [((3, 7, 7), (13, 9, 9))],                          # long low bar
         "temperature_sensor": [((6, 6, 7), (10, 10, 9)), ((7, 7, 3), (9, 9, 7))],   # step + probe
         "angle_sensor": [((6, 6, 7), (10, 10, 9)), ((7, 7, 5), (9, 9, 7))],         # step + short pin
         "rotary_encoder": [((5, 5, 7), (11, 11, 9)), ((6, 6, 5), (10, 10, 7))]}     # two steps
    for f, t in F[kind]: p.fb(f, t, S)
    b.save(out + "/models", None)


def gen_w():
    REG.clear(); out = os.path.join(HERE, "W")
    for k in KINDS:
        for lit in (False, True): build_W(k, lit, out)
    save_tex(out, REG)


# ================================================================== Z (v6): one common stepped square-section body
DEPTH = {"photo_sensor": 4, "level_sensor": 4, "linear_encoder": 4}


def build_Z(kind, lit, out):
    b = Bd(out, kind, lit); p = P(b, kind, lit); col = "col_" + kind
    p.fb((4, 4, 14), (12, 12, 16), "frame")                 # coupler plate (cable / wall side)
    p.fb((5, 5, 13), (11, 11, 14), "lil1")                  # coupler neck 6 x 6 x 1
    p.fb((6, 6, 12), (10, 10, 13), "gland")                 # rear cable gland 4 x 4 x 1
    p.fb((5, 5, 6), (11, 11, 12), "body")                   # main body 6 x 6
    p.fb((4.5, 4.5, 8.5), (11.5, 11.5, 10), col)            # thin standards-colour collar band
    hz = 6 - DEPTH.get(kind, 3)
    p.fb((4, 4, hz), (12, 12, 6), "head", north=("face_" + kind, FULL))     # 8 x 8 bezel head with the detailed face
    p.led(8, 11, 11, "up")                                  # IEC LED on the main body
    b.save(out + "/models", None)


def gen_z():
    REG.clear(); out = os.path.join(HERE, "Z")
    for k in KINDS:
        if k == "rotary_encoder": continue
        for lit in (False, True): build_Z(k, lit, out)
    save_tex(out, REG)
    import shutil
    for k in KINDS: shutil.copy(os.path.join(HERE, "Y/textures/%s_head.png" % k), os.path.join(out, "textures/face_%s.png" % k))
