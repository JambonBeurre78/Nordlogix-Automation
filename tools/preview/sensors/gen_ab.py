# Directions A (realistic) and B (industrial stylised). Same part vocabulary, different proportions and materials.
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bld import *
HERE = os.path.dirname(os.path.abspath(__file__))


def textures(style):
    A = style == "A"
    T = {}
    T["steel"] = mat((150, 154, 158) if A else (128, 134, 142))
    T["plate"] = plate_holes((156, 158, 156) if A else (120, 126, 136), rivet=not A)
    T["bevel"] = mat((98, 104, 112), 0.7, 1.3)
    T["dark"] = mat((34, 36, 40), 0.7, 1.5)
    T["knurl"] = knurl((30, 32, 36))
    T["nut"] = mat((170, 176, 182) if A else (110, 116, 126), 0.65, 1.2)
    T["alu"] = mat((190, 194, 198), 0.8)
    T["cable"] = mat((24, 24, 28), 0.7, 1.4)
    T["pins"] = Image.new("RGBA", (16, 16), rgba((150, 154, 160))); d = ImageDraw.Draw(T["pins"])
    for p in ((5, 5), (10, 5), (5, 10), (10, 10)): d.rectangle([p[0], p[1], p[0] + 1, p[1] + 1], fill=rgba((30, 30, 34)))
    T["led_on"], T["led_off"] = led(LED_G, True), led(LED_G, False)
    T["yel_on"], T["yel_off"] = led((255, 210, 60), True), led((255, 210, 60), False)
    T["lens"] = mat((70, 14, 16), 0.5, 1.8)
    for k in KINDS:
        col = CODE[k]
        if A:
            body = {"inductive_sensor": (186, 192, 198), "capacitive_sensor": (232, 222, 180), "photo_sensor": (150, 166, 188),
                    "hall_sensor": (70, 140, 92), "limit_switch": (236, 160, 40), "level_sensor": (120, 190, 214),
                    "temperature_sensor": (186, 190, 194), "angle_sensor": (62, 64, 72), "rotary_encoder": (58, 60, 66),
                    "linear_encoder": (178, 182, 188)}[k]
            bg = {"inductive_sensor": (236, 206, 70), "capacitive_sensor": (250, 246, 220), "photo_sensor": (30, 32, 36),
                  "hall_sensor": (30, 34, 32), "limit_switch": (36, 36, 40), "level_sensor": (230, 240, 244),
                  "temperature_sensor": (60, 64, 70), "angle_sensor": (34, 34, 40), "rotary_encoder": (190, 194, 198),
                  "linear_encoder": (30, 32, 38)}[k]
            fg = {"inductive_sensor": (150, 120, 20), "capacitive_sensor": (170, 150, 90), "photo_sensor": (200, 40, 40),
                  "hall_sensor": (230, 236, 230), "limit_switch": (210, 214, 218), "level_sensor": (60, 120, 150),
                  "temperature_sensor": (255, 120, 90), "angle_sensor": (200, 170, 255), "rotary_encoder": (40, 42, 46),
                  "linear_encoder": (230, 234, 238)}[k]
            T["face_" + k] = face_art(bg, fg, ICONS[k], border=mul(bg, 0.7))
        else:
            body = col if k not in ("rotary_encoder", "linear_encoder") else {"rotary_encoder": (64, 68, 76), "linear_encoder": (84, 94, 112)}[k]
            T["face_" + k] = face_art((26, 28, 32), (250, 250, 250) if k != "capacitive_sensor" else (255, 236, 120), ICONS[k], border=mul(col, 0.9))
        T["body_" + k] = mat(body, 0.72 if not A else 0.82, 1.18)
        T["thr_" + k] = stripes(body, 0.78, 2)
        if not A: T["band_" + k] = mat(add(col, 10), 0.7, 1.25)
    T["thr_nut"] = stripes((170, 176, 182), 0.8, 2)
    T["probe"] = stripes((226, 228, 230), 0.6, 3)
    T["scale"] = Image.new("RGBA", (16, 16), rgba((190, 194, 198))); d = ImageDraw.Draw(T["scale"])
    for x in range(0, 16, 2): d.line([(x, 5), (x, 5 + (6 if x % 4 == 0 else 3))], fill=rgba((30, 32, 36)))
    return T


def bracket(b, A, k):
    if A:
        b.box("plate", [2, 2, 14.5], [14, 14, 16], "steel", north="plate", south="steel")
        b.box("collar", [4.5, 4.5, 12.5], [11.5, 11.5, 14.5], "bevel")
    else:
        b.box("plate", [1, 1, 14], [15, 15, 16], "plate", south="steel")          # bevelled plate (two steps)
        b.box("plate2", [2, 2, 13], [14, 14, 14], "bevel", north="bevel")
        b.box("collar", [4, 4, 11.5], [12, 12, 13], "steel")


def led_top(b, x, y, z, tex, w=1, l=2, h=1):
    b.box("led", [x, y, z], [x + w, y + h, z + l], tex)


def build(style, kind, lit, outdir):
    A = style == "A"
    b = Bd(outdir, kind, lit)
    LO = "led_on" if lit else "led_off"
    YO = "yel_on" if lit else "yel_off"
    body, thr, face = "body_" + kind, "thr_" + kind, "face_" + kind
    bracket(b, A, kind)
    big = 1.0 if A else 1.25
    full = (0, 0, 16, 16)
    if kind in ("inductive_sensor", "capacitive_sensor", "hall_sensor"):
        D = {"inductive_sensor": 8, "capacitive_sensor": 8.5, "hall_sensor": 6}[kind] * big
        thread = kind != "capacitive_sensor" if A else False
        b.octo("barrel", "z", 8, 8, D, 3, 13, thr if (thread and A) else body, thread=(thread and A), cap=body)
        if kind == "inductive_sensor":
            for z in (6, 9):
                b.octo("nut%d" % z, "z", 8, 8, D + 2.2, z, z + 1.5, "nut", cap="nut")
        elif kind == "capacitive_sensor":
            b.octo("nut", "z", 8, 8, D + 2, 10, 11.5, "nut")
            b.box("trim", [7, D / 2 + 8 - 0.2, 4], [9, D / 2 + 8 + 0.4, 6], "dark")
        else:
            b.octo("nut", "z", 8, 8, D + 2, 9, 10.5, "nut")
        if A:
            b.octo("ring", "z", 8, 8, D + 1, 3, 4.5, LO, cap=LO)       # status ring
        else:
            b.octo("ring", "z", 8, 8, D + 1.4, 3, 4.6, "band_" + kind, cap="band_" + kind)
        h = D / 2 - 0.3
        b.box("cap", [8 - h, 8 - h, 1.5], [8 + h, 8 + h, 3.2], body, north=(face, full))
        if A:
            b.octo("conn", "y", 8, 12, 4.2, 8 + D / 2 - 0.6, 15, "knurl", cap="pins")
        else:
            led_top(b, 6.5, 8 + D / 2, 6, LO, 3, 3, 1.2)
        if A: led_top(b, 11.3, 8 + D / 2 - 0.5, 6, YO, 1, 1.5)
    elif kind == "photo_sensor":
        w, hh = (3.5, 5) if A else (4.2, 5.4)
        b.box("housing", [8 - w, 8 - hh, 4], [8 + w, 8 + hh, 14.5], body, north=(face, full))
        b.box("ears", [3, 6, 11], [13, 10, 14.5], "bevel")
        b.box("front", [8 - w + 0.5, 8 - hh + 0.5, 3.4], [8 + w - 0.5, 8 + hh - 0.5, 4], "lens") if False else None
        if A:
            led_top(b, 5.2, 8 + hh, 5.5, LO, 1.6, 1.6)
            led_top(b, 9.2, 8 + hh, 5.5, YO, 1.6, 1.6)
            b.octo("conn", "y", 8, 11.5, 3.6, 8 + hh, 14.5, "knurl", cap="pins")
        else:
            b.box("topband", [8 - w, 8 + hh, 4], [8 + w, 8 + hh + 0.8, 14.5], "band_" + kind)
            led_top(b, 6.5, 8 + hh + 0.8, 6, LO, 3, 3, 1.2)
    elif kind == "limit_switch":
        b.box("body", [4, 3, 7], [12, 12, 14.5], body)
        b.box("head", [5, 5, 3.5], [11, 12, 7], "steel" if A else "bevel", north=(face, full))
        b.box("arm", [7.4, 7.4, 0.5], [8.6, 8.6, 3.5], "bevel")
        b.octo("roller", "x", 8, 0.8, 4.2 if A else 5, 5.6, 10.4, "dark", cap="steel")
        led_top(b, 7, 12, 8, LO, 2, 2, 1.0 if A else 1.5)
        if A: b.octo("gland", "y", 8, 11, 3.6, 12, 14.5, "nut", cap="pins")
    elif kind == "level_sensor":
        D = 8.5 * big
        b.octo("hous", "z", 8, 8, D, 9, 14.5, body, cap=body)
        b.octo("hexnut", "z", 8, 8, D + 1.2, 7.4, 9, "nut", cap="nut")
        b.box("rod", [7, 7, 0.5], [9, 9, 7.4], "probe")
        b.box("tip", [6.6, 6.6, 0], [9.4, 9.4, 1], "dark", north=(face, full))
        led_top(b, 7.5, 8 + D / 2, 11, LO, 1, 2, 1.0 if A else 1.5)
        if A: b.octo("conn", "y", 8, 12.5, 3.8, 8 + D / 2 - 0.5, 15, "knurl", cap="pins")
    elif kind == "temperature_sensor":
        b.octo("head", "y", 8, 10.2, 8.4 * big, 3, 10.5 if A else 11, body, cap="steel")
        b.octo("lid", "y", 8, 10.2, 6.6 * big, 10.5 if A else 11, 12.3, body if not A else "alu", cap="steel")
        b.octo("gland", "z", 7.0, 10.2, 3, 3, 5.4, "dark", cap="dark") if False else None
        b.octo("pipe", "z", 8, 6.8, 2.8, 0.5, 6, "steel", cap="steel")
        b.octo("hexnut", "z", 8, 6.8, 5.4, 5, 6.8, "nut", cap="nut")
        b.box("tip", [6.6, 5.4, 0], [9.4, 8.2, 0.7], "dark", north=(face, full))
        if not A: b.box("band", [4, 6.2, 5.2], [12, 7.4, 6.4], "band_" + kind) if False else None
    elif kind in ("angle_sensor", "rotary_encoder"):
        if kind == "angle_sensor":
            b.octo("body", "z", 8, 8, 10.5 * big, 8, 14.5, body, cap=body)
            b.octo("band", "z", 8, 8, 11.2 * big, 7, 8.2, "band_" + kind if not A else "steel", cap="steel")
            b.box("dial", [4.4, 4.4, 5.2], [11.6, 11.6, 7], "dark", north=(face, full))
            led_top(b, 7.4, 8 + 5.3 * big, 9, LO, 1.2, 2, 1.0)
        else:
            b.box("flange", [3, 3, 8], [13, 13, 9.6], "steel", north="plate", south="steel")
            b.octo("body", "z", 8, 8, 9 * big, 9.6, 14.5, body, cap=body)
            if not A: b.octo("band", "z", 8, 8, 9.8 * big, 11, 12.2, "band_" + kind, cap="steel")
            b.octo("shaft", "z", 8, 8, 3.2, 1, 8, "alu" if A else "nut", cap="nut")
            b.box("key", [7.4, 9, 1.5], [8.6, 9.8, 6], "steel")
            led_top(b, 7.4, 13, 8.5, LO, 1.2, 1.6, 1.0)
    elif kind == "linear_encoder":
        b.box("profile", [0, 4.5, 9], [16, 11.5, 14.5], body, north=("scale", None), up=body)
        b.box("slider", [5, 3.5, 4], [11, 12.5, 14.5], "dark", north=(face, full))
        b.box("cover", [5.4, 12.5, 5], [10.6, 13.1, 14], "bevel")
        led_top(b, 7.4, 13.1, 6, LO, 1.2, 2, 1.0)
        if not A: b.box("stripe", [0, 11.5, 9], [16, 12.2, 14.5], "band_" + kind)
    b.save(os.path.join(outdir, "models"), None)


def gen(style):
    out = os.path.join(HERE, "direction_" + style)
    save_tex(out, textures(style))
    for k in KINDS:
        for lit in (False, True): build(style, k, lit, out)
    return out


if __name__ == "__main__":
    for s in "AB": gen(s)
