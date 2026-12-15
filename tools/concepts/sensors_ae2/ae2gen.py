# Sensor directions E / F / G: "inspired by AE2" sensor ranges (own pixels, no AE2 assets). ASCII only.
# usage: /usr/bin/python3 ae2gen.py   -> writes E/ F/ G/ (models + textures) next to this file
import sys, os, math, json
sys.path.insert(0, "/home/user/minecraft-automation-/tools/preview/sensors")
from bld import *          # Bd, mat, led, rgba, mul, add, save_tex, ...
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
KINDS = ["inductive_sensor", "capacitive_sensor", "photo_sensor", "hall_sensor", "limit_switch", "level_sensor",
         "temperature_sensor", "angle_sensor", "rotary_encoder", "linear_encoder"]
# one colour per sensor type = the "channel colour" (same code in the three directions)
COL = {"inductive_sensor": (52, 118, 214), "capacitive_sensor": (240, 242, 246), "photo_sensor": (244, 204, 40),
       "hall_sensor": (176, 112, 66), "limit_switch": (248, 138, 28), "level_sensor": (46, 176, 92),
       "temperature_sensor": (222, 52, 52), "angle_sensor": (96, 206, 238), "rotary_encoder": (150, 158, 170),
       "linear_encoder": (160, 124, 232)}
STATUS_GREEN = (84, 232, 110)   # IEC 60073 / EN 60204-1: green = normal / output active
WHITE_N = (232, 240, 246)       # white = neutral information (glyphs)
ANALOG = ("level_sensor", "temperature_sensor", "angle_sensor")
GUN = (52, 56, 62)          # Nordlogix dark housing
STEEL = (122, 128, 136)     # Nordlogix sensor steel


def mix(a, b, t): return tuple(int(a[i] * (1 - t) + b[i] * t) for i in range(3))


# ---------------------------------------------------------------- glyphs (16x16 canvas, ~11 px wide)
def G_inductive(d, c):
    d.ellipse([2, 2, 13, 13], outline=c); d.ellipse([5, 5, 10, 10], outline=c); d.rectangle([7, 7, 8, 8], fill=c)
def G_capacitive(d, c):
    d.rectangle([2, 3, 13, 4], fill=c); d.rectangle([2, 11, 13, 12], fill=c)
    for x in (3, 7, 12): d.line([(x, 6), (x, 9)], fill=c)
def G_photo(d, c):
    d.ellipse([1, 5, 6, 10], fill=c)
    d.line([(9, 6), (14, 2)], fill=c); d.line([(9, 7), (14, 7)], fill=c); d.line([(9, 8), (14, 8)], fill=c); d.line([(9, 9), (14, 13)], fill=c)
def G_hall(d, c):
    d.rectangle([3, 2, 4, 13], fill=c); d.rectangle([11, 2, 12, 13], fill=c); d.rectangle([3, 7, 12, 8], fill=c)
def G_limit(d, c):
    d.line([(3, 11), (10, 5)], fill=c, width=2); d.ellipse([9, 1, 14, 6], outline=c); d.rectangle([1, 11, 6, 14], fill=c)
def G_level(d, c):
    d.rectangle([3, 2, 10, 13], outline=c); d.rectangle([5, 8, 8, 11], fill=c)
    for y in (3, 6, 9, 12): d.line([(12, y), (14, y)], fill=c)
def G_temperature(d, c):
    d.rectangle([7, 2, 8, 9], fill=c); d.ellipse([5, 8, 10, 13], fill=c)
    for y in (3, 5, 7): d.line([(10, y), (12, y)], fill=c)
def G_angle(d, c):
    d.arc([1, 3, 14, 16], 180, 360, fill=c); d.line([(1, 12), (14, 12)], fill=c)
    d.line([(7, 12), (11, 5)], fill=c); d.rectangle([6, 11, 8, 13], fill=c)
def G_rotary(d, c):
    for a in range(50, 330, 5):
        d.point([(int(round(7.5 + 5.6 * math.cos(math.radians(a)))), int(round(7.5 + 5.6 * math.sin(math.radians(a)))))], fill=c)
    d.polygon([(9, 0), (14, 2), (10, 5)], fill=c)
    d.rectangle([7, 7, 8, 8], fill=c); d.point([(6, 7), (9, 7), (7, 6), (7, 9)], fill=c)
def G_linear(d, c):
    d.line([(1, 9), (14, 9)], fill=c)
    for x in range(2, 14, 2): d.line([(x, 10), (x, 12 if x % 4 == 0 else 11)], fill=c)
    d.polygon([(5, 1), (11, 1), (8, 6)], fill=c)
GLYPH = {"inductive_sensor": G_inductive, "capacitive_sensor": G_capacitive, "photo_sensor": G_photo, "hall_sensor": G_hall,
         "limit_switch": G_limit, "level_sensor": G_level, "temperature_sensor": G_temperature, "angle_sensor": G_angle,
         "rotary_encoder": G_rotary, "linear_encoder": G_linear}


def glyph_img(kind, c, size=16, bg=None):
    im = Image.new("RGBA", (16, 16), rgba(bg) if bg else (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    GLYPH[kind](d, rgba(c)); return im


# ---------------------------------------------------------------- texture helpers
def panel(base, edge=0.72, hi=1.22, rivets=None):
    im = Image.new("RGBA", (16, 16), rgba(base)); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=rgba(mul(base, edge)))
    d.line([(1, 1), (14, 1)], fill=rgba(mul(base, hi))); d.line([(1, 1), (1, 14)], fill=rgba(mul(base, hi)))
    if rivets:
        for p in ((2, 2), (13, 2), (2, 13), (13, 13)): d.point(p, fill=rgba(rivets))
    return im


def glass(kind, lit, accent_bg=True, border=None, gloss=True, bar=False, scan=False):
    c = COL[kind]
    bg = (16, 22, 32) if lit else (12, 14, 18)
    im = Image.new("RGBA", (16, 16), rgba(bg)); d = ImageDraw.Draw(im)
    if scan and lit:
        for y in range(0, 16, 2): d.line([(0, y), (15, y)], fill=rgba((20, 28, 40)))
    im.alpha_composite(glyph_img(kind, WHITE_N if lit else (62, 70, 82)))
    if bar:   # analog: 4..20 mA bar graph with the NE 43 live zero at 4 mA (20 %)
        d.rectangle([1, 14, 14, 14], fill=rgba((34, 40, 50)))
        d.rectangle([1, 14, 10 if lit else 4, 14], fill=rgba(WHITE_N if lit else (62, 70, 82)))
        d.point([(4, 13)], fill=rgba(STATUS_GREEN if lit else (40, 70, 50)))
    if gloss: d.point([(1, 1), (2, 1), (1, 2)], fill=rgba((150, 160, 175) if lit else (70, 78, 90)))
    d.rectangle([0, 0, 15, 15], outline=rgba(mix(bg, c, 0.8 if lit else 0.7)))    # identification colour band round the window
    return im


def nuv(f, t, R):
    X0, Y0, X1, Y1 = R; W, H = X1 - X0, Y1 - Y0
    return [(X1 - t[0]) / W * 16, (Y1 - t[1]) / H * 16, (X1 - f[0]) / W * 16, (Y1 - f[1]) / H * 16]


def chamf(b, name, x0, y0, x1, y1, z0, z1, c, tex, north=None, region=None, south=None, **extra):
    """Box with stepped (pixel-circle) 45 degree chamfered corners, c px. north: texture of the front face, mapped over `region`."""
    parts = [((x0 + c, y0, z0), (x1 - c, y1, z1), "c")]
    for i in range(c):
        k = c - i
        parts.append(((x0 + i, y0 + k, z0), (x0 + i + 1, y1 - k, z1), "l"))
        parts.append(((x1 - i - 1, y0 + k, z0), (x1 - i, y1 - k, z1), "r"))
    R = region or (x0, y0, x1, y1)
    for n, (f, t, role) in enumerate(parts):
        fc = {}
        if north: fc["north"] = (north, nuv(f, t, R))
        if south: fc["south"] = (south, nuv(f, t, (x1, y0, x0, y1)) if False else None)
        if role == "c": fc["east"] = False; fc["west"] = False
        # inner faces of the bars are hidden; centre box top/bottom shared with nothing
        fc.update(extra)
        b.box(name + str(n), list(f), list(t), tex, **fc)


def led_tex(c, on):
    im = Image.new("RGBA", (16, 16), rgba(mix((20, 22, 26), c, 0.30 if not on else 1.0))); d = ImageDraw.Draw(im)
    if on: d.rectangle([4, 4, 11, 11], fill=rgba(add(c, 80)))
    return im


# ================================================================ E : slim part (stepped gunmetal body, glass window, light bar)
def tex_E():
    T = {}
    T["e_gun"] = panel(GUN, 0.62, 1.3)
    T["e_back"] = panel(mul(GUN, 0.8), 0.6, 1.2, rivets=(130, 136, 146))
    T["e_frame"] = panel((172, 178, 190), 0.62, 1.12)
    T["e_dark"] = panel((24, 26, 32), 0.7, 1.4)
    for k in KINDS:
        for lit in (False, True):
            s = "on" if lit else "off"; c = COL[k]
            T["e_glass_%s_%s" % (k, s)] = glass(k, lit)
            # body side with a colour-coded channel stripe
            im = panel(GUN, 0.62, 1.3); d = ImageDraw.Draw(im)
            sc = c
            d.rectangle([4, 7, 13, 8], fill=rgba(sc))
            for x in (4, 6, 8, 10, 12): d.point([(x, 5)], fill=rgba(mul(GUN, 0.5)))
            im.putpixel((13, 7), rgba(mul(sc, 0.8)))
            T["e_side_%s_%s" % (k, s)] = im
    T["e_bar_on"] = led_tex((70, 190, 190), True); T["e_bar_off"] = led_tex((120, 236, 230), False)
    return T


def build_E(kind, lit, out):
    b = Bd(out, kind, lit); s = "on" if lit else "off"
    chamf(b, "flange", 3, 3, 13, 13, 15, 16, 1, "e_back")
    b.box("neck", [5, 5, 13], [11, 11, 15], "e_dark")
    chamf(b, "body", 4, 4, 12, 12, 5, 13, 1, "e_side_%s_%s" % (kind, s))
    chamf(b, "plate", 3, 3, 13, 13, 2, 5, 1, "e_frame")
    b.box("pane", [4.5, 4.5, 1.5], [11.5, 11.5, 2], "e_frame", north=("e_glass_%s_%s" % (kind, s), [0, 0, 16, 16]))
    b.box("bar", [6.5, 11.8, 7], [9.5, 12.25, 11], "e_bar_" + s)
    b.save(out + "/models", None)


# ================================================================ F : display terminal (flat panel, glass screen, 3 status cells)
def tex_F():
    T = {}
    T["f_gun"] = panel(GUN, 0.62, 1.3)
    T["f_back"] = panel(mul(GUN, 0.8), 0.6, 1.2, rivets=(130, 136, 146))
    T["f_dark"] = panel((24, 26, 32), 0.7, 1.4)
    for k in KINDS:
        for lit in (False, True):
            s = "on" if lit else "off"; c = COL[k]
            T["f_glass_%s_%s" % (k, s)] = glass(k, lit, bar=(k in ANALOG), scan=True)
            # bezel (12 x 12 px region, the glass sits at 3..13 x 3..11 of the 16 grid): dark frame + lilac rim + status cells
            im = Image.new("RGBA", (16, 16), rgba((40, 43, 50))); d = ImageDraw.Draw(im)
            d.rectangle([0, 0, 15, 15], outline=rgba((22, 24, 29)))
            d.rectangle([1, 1, 14, 14], outline=rgba((92, 98, 118)))                      # light inner rim
            lil = (176, 132, 250)
            d.line([(2, 2), (13, 2)], fill=rgba(c)); d.line([(2, 3), (13, 3)], fill=rgba(mul(c, 0.55)))
            # IEC 60073: green = output active (only when ON), white = powered / ready (always), amber = abnormal (never lit here)
            on_cols = [STATUS_GREEN, (240, 244, 255), (250, 190, 40)]
            for i, x in enumerate((3, 6, 9)):
                cc = on_cols[i] if ((i == 0 and lit) or i == 1) else mul(on_cols[i], 0.2)
                d.rectangle([x, 13, x + 1, 13], fill=rgba(cc))
            T["f_bezel_%s_%s" % (k, s)] = im
    return T


def build_F(kind, lit, out):
    b = Bd(out, kind, lit); s = "on" if lit else "off"
    b.box("stud", [5, 5, 11], [11, 11, 16], "f_back")
    chamf(b, "flange", 3, 3, 13, 13, 14, 16, 1, "f_back")
    chamf(b, "housing", 3, 3, 13, 13, 8, 14, 1, "f_gun")
    chamf(b, "bezel", 2, 2, 14, 14, 4, 8, 1, "f_gun", north="f_bezel_%s_%s" % (kind, s))
    b.box("screen", [4, 4.5, 3.5], [12, 12, 4], "f_dark", north=("f_glass_%s_%s" % (kind, s), [0, 0, 16, 16]))
    b.save(out + "/models", None)


# ================================================================ G : core capsule (coloured dense-cable body, silver ring, glowing core window)
def tex_G():
    T = {}
    T["g_ring"] = panel((176, 182, 196), 0.6, 1.12)
    T["g_back"] = panel(mul(GUN, 0.8), 0.6, 1.2, rivets=(130, 136, 146))
    T["g_dark"] = panel((24, 26, 32), 0.7, 1.4)
    for k in KINDS:
        c = COL[k]
        for lit in (False, True):
            s = "on" if lit else "off"
            T["g_glass_%s_%s" % (k, s)] = glass(k, lit)
            body = mix((38, 42, 50), c, 0.34)
            im = Image.new("RGBA", (16, 16), rgba(body)); d = ImageDraw.Draw(im)
            d.rectangle([0, 0, 15, 15], outline=rgba(mul(body, 0.62)))
            for x in (3, 7, 11):          # dense-cable style ribs across the length (u runs along z on the sides)
                d.line([(x, 0), (x, 15)], fill=rgba(mul(body, 0.7))); d.line([(x + 1, 1), (x + 1, 14)], fill=rgba(mul(body, 1.3)))
            d.line([(0, 1), (15, 1)], fill=rgba(mul(body, 1.25)))
            T["g_body_%s_%s" % (k, s)] = im
            T["g_pip_%s_%s" % (k, s)] = led_tex(STATUS_GREEN, lit)
    return T


def build_G(kind, lit, out):
    b = Bd(out, kind, lit); s = "on" if lit else "off"
    chamf(b, "flange", 3, 3, 13, 13, 15, 16, 1, "g_back")
    chamf(b, "neck", 5, 5, 11, 11, 12, 15, 1, "g_dark")
    chamf(b, "body", 3.0, 3.0, 13.0, 13.0, 4, 12, 2, "g_body_%s_%s" % (kind, s))
    chamf(b, "ring", 2, 2, 14, 14, 2, 4, 2, "g_ring")
    chamf(b, "core", 3.5, 3.5, 12.5, 12.5, 1.5, 2, 2, "g_dark", north="g_glass_%s_%s" % (kind, s), region=(3.5, 3.5, 12.5, 12.5))
    b.box("pip", [7, 13.0, 7], [9, 13.4, 9], "g_pip_%s_%s" % (kind, s))
    b.save(out + "/models", None)


def tex_gen(name, tf, bf):
    out = os.path.join(HERE, name)
    T = tf(); save_tex(out, T)
    for k in KINDS:
        for lit in (False, True): bf(k, lit, out)


if __name__ == "__main__":
    for n, tf, bf in (("E", tex_E, build_E), ("F", tex_F, build_F), ("G", tex_G, build_G)): tex_gen(n, tf, bf)
    print("ok")
