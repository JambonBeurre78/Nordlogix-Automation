# Directions C (panel module on a DIN plate) and D (network-adapter / import-bus geometry). ASCII only.
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bld import *
HERE = os.path.dirname(os.path.abspath(__file__))
REPO = "/home/user/minecraft-automation-/src/main/resources/assets/mcautomation/textures/part/"
full = (0, 0, 16, 16)


# ------------------------------------------------------------------ C
def tex_c():
    T = {}
    ANTH = (58, 62, 68)
    T["galv"] = plate_holes((178, 168, 132), pts=((3, 3), (12, 3), (3, 12), (12, 12)))
    T["rail"] = mat((150, 154, 160), 0.7, 1.3)
    T["slot"] = mat((40, 42, 46), 0.7, 1.4)
    T["anth"] = mat(ANTH, 0.75, 1.25)
    T["steel"] = mat((140, 146, 152))
    T["dark"] = mat((30, 32, 36), 0.7, 1.5)
    T["alu"] = mat((190, 194, 198))
    T["lens"] = mat((70, 14, 16), 0.5, 1.8)
    T["led_on"], T["led_off"] = led(LED_G, True), led(LED_G, False)
    T["pwr_on"] = led((90, 255, 100), True)
    T["scale"] = Image.new("RGBA", (16, 16), rgba((190, 194, 198))); d = ImageDraw.Draw(T["scale"])
    for x in range(0, 16, 2): d.line([(x, 5), (x, 5 + (6 if x % 4 == 0 else 3))], fill=rgba((30, 32, 36)))
    for k in KINDS:
        col = CODE[k]
        T["code_" + k] = mat(col, 0.72, 1.2)
        T["face_" + k] = face_art((24, 26, 30), (245, 245, 245) if k != "capacitive_sensor" else (255, 236, 120), ICONS[k], border=mul(col, 0.9))
        # front of the module: 9 x 10 px region at uv 3.5.. -> drawn in a 16x16 sheet mapped 1:1
        im = Image.new("RGBA", (16, 16), rgba(ANTH)); d = ImageDraw.Draw(im)
        d.rectangle([0, 0, 15, 15], outline=rgba(mul(ANTH, 0.7)))
        d.rectangle([1, 1, 14, 4], fill=rgba(col), outline=rgba(mul(col, 0.7)))      # label plate (top)
        for x in range(3, 13, 3): d.line([(x, 3), (x + 1, 3)], fill=rgba(mul(col, 0.4)))
        d.line([(1, 14), (14, 14)], fill=rgba(mul(ANTH, 1.3)))
        for p in ((2, 12), (13, 12)): d.point([p], fill=rgba(mul(ANTH, 1.6)))
        T["front_" + k] = im
    return T


def build_c(kind, lit, out):
    b = Bd(out, kind, lit)
    LO = "led_on" if lit else "led_off"
    col = "code_" + kind
    # DIN plate + top-hat rail
    b.box("plate", [1, 1, 15], [15, 15, 16], "galv", south="steel")
    b.box("rail_a", [1, 5.5, 14], [15, 6.8, 15], "rail")
    b.box("rail_b", [1, 9.2, 14], [15, 10.5, 15], "rail")
    b.box("rail_web", [1, 6.8, 14.4], [15, 9.2, 15], "slot")
    b.box("clip", [5, 4.5, 13.2], [11, 11.5, 14], "dark")
    # module body: label plate on top (colour code), status LEDs, sensing nose below
    b.box("module", [3.5, 3, 5], [12.5, 13, 13.2], "anth", north=("front_" + kind, (3.5, 3, 12.5, 13)) if False else "front_" + kind)
    b.box("stripe", [3.5, 13, 5], [12.5, 13.6, 13.2], col)
    b.box("led_pwr", [4.6, 8.9, 4.4], [5.8, 10.1, 5], "led_on" if lit else "led_off")
    b.box("led_out", [10.2, 8.9, 4.4], [11.4, 10.1, 5], LO if lit else "led_off")
    ny = 6.0
    if kind == "inductive_sensor":
        b.octo("nose", "z", 8, ny, 5, 2.4, 5, col, cap=col)
        b.box("tip", [6, ny - 2, 1.8], [10, ny + 2, 2.4], col, north=("face_" + kind, full))
    elif kind == "capacitive_sensor":
        b.box("pad", [4.5, 3.8, 3.2], [11.5, 8.4, 5], col, north=("face_" + kind, full))
    elif kind == "photo_sensor":
        for x in (6, 10):
            b.octo("lens%d" % x, "z", x, ny, 3.2, 2.8, 5, "dark", cap="dark")
            b.box("glass%d" % x, [x - 1.2, ny - 1.2, 2.4], [x + 1.2, ny + 1.2, 2.8], "lens")
    elif kind == "hall_sensor":
        b.box("nose", [6, 4, 3], [10, 8, 5], col, north=("face_" + kind, full))
    elif kind == "limit_switch":
        b.box("head", [6, 4.5, 3.4], [10, 8.5, 5], "steel", north=("face_" + kind, full))
        b.box("arm", [7.4, ny - 0.6, 1], [8.6, ny + 0.6, 3.4], "slot")
        b.octo("roller", "x", ny, 0.9, 3.6, 5.6, 10.4, "dark", cap="steel")
    elif kind == "level_sensor":
        b.octo("hex", "z", 8, ny, 4.4, 3.8, 5, "alu", cap="alu")
        b.box("rod", [7.3, ny - 0.7, 0.8], [8.7, ny + 0.7, 3.8], "alu")
        b.box("tip", [6.8, ny - 1.2, 0], [9.2, ny + 1.2, 0.8], col, north=("face_" + kind, full))
    elif kind == "temperature_sensor":
        b.octo("hex", "z", 8, ny, 5, 3.8, 5, "alu", cap="alu")
        b.octo("pipe", "z", 8, ny, 2.6, 0.5, 3.8, "steel", cap="steel")
        b.box("tip", [6.8, ny - 1.2, 0], [9.2, ny + 1.2, 0.5], col, north=("face_" + kind, full))
    elif kind == "angle_sensor":
        b.octo("knob", "z", 8, ny, 5.6, 2.6, 5, "dark", cap="dark")
        b.box("dial", [5.6, ny - 2.4, 2.0], [10.4, ny + 2.4, 2.6], col, north=("face_" + kind, full))
        b.box("pointer", [7.6, ny, 2.0], [8.4, ny + 2.8, 2.8], "alu")
    elif kind == "rotary_encoder":
        b.octo("collar", "z", 8, ny, 5.6, 3.8, 5, "alu", cap="alu")
        b.octo("shaft", "z", 8, ny, 3, 0.8, 3.8, "steel", cap="alu")
        b.box("tip", [6.8, ny - 0.4, 0.4], [9.2, ny + 0.4, 0.8], col)
    elif kind == "linear_encoder":
        b.box("rail", [0, 4.5, 3.8], [16, 8.4, 5], "alu", north=("scale", None))
        b.box("slider", [5.2, 3.8, 1.8], [10.8, 9, 3.8], "dark", north=("face_" + kind, full))
    b.save(os.path.join(out, "models"), None)


# ------------------------------------------------------------------ D
def recolor(im, hue, sat_k=1.6, v_k=1.0):
    im = im.convert("RGBA"); px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, bl, a = px[x, y]
            if a == 0: continue
            h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, bl / 255)
            if s > 0.08:
                r2, g2, b2 = colorsys.hsv_to_rgb(hue, min(1, s * sat_k), min(1, v * v_k))
                px[x, y] = (int(r2 * 255), int(g2 * 255), int(b2 * 255), a)
    return im


def hue_of(c): return colorsys.rgb_to_hsv(*(v / 255 for v in c))[0]


def tex_d():
    T = {}
    sides = Image.open(REPO + "import_bus_sides.png").convert("RGBA")
    status = Image.open(REPO + "monitor_sides_status.png").convert("RGBA")
    back = Image.open(REPO + "monitor_back.png").convert("RGBA")
    T["back"] = back
    T["sides"] = sides
    T["steel"] = mat((150, 152, 168), 0.7, 1.2)
    T["status_on"] = recolor(status, hue_of((80, 255, 100)), 2.5, 1.0)
    T["status_off"] = recolor(status, hue_of((80, 255, 100)), 0.3, 0.55)
    T["dark"] = mat((40, 42, 52), 0.7, 1.4)
    T["alu"] = mat((200, 204, 214), 0.8)
    T["lens"] = mat((70, 14, 16), 0.5, 1.8)
    T["scale"] = Image.new("RGBA", (16, 16), rgba((200, 204, 214))); d = ImageDraw.Draw(T["scale"])
    for x in range(0, 16, 2): d.line([(x, 5), (x, 5 + (6 if x % 4 == 0 else 3))], fill=rgba((50, 52, 66)))
    for k in KINDS:
        col = CODE[k]
        T["sides_" + k] = recolor(sides, hue_of(col), 2.6 if k not in ("rotary_encoder", "linear_encoder") else 0.0, 1.0)
        # front art: dark frame, light field, icon in the colour code (1 texel per pixel in the 4..12 window like the adapter)
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
        d.rectangle([3, 3, 12, 12], fill=(60, 62, 70, 255))
        d.rectangle([4, 4, 11, 11], fill=(236, 238, 242, 255))
        d.rectangle([4, 4, 11, 4], fill=(250, 250, 252, 255))
        gc = col if k not in ("rotary_encoder", "linear_encoder") else (96, 104, 124)
        if k == "photo_sensor":
            d.rectangle([5, 5, 10, 10], fill=(40, 12, 14, 255)); d.rectangle([6, 6, 9, 9], fill=(190, 36, 36, 255)); d.rectangle([7, 7, 8, 8], fill=(255, 170, 150, 255))
        else:
            d.rectangle([5, 5, 10, 10], fill=rgba(mul(gc, 0.55))); d.rectangle([6, 6, 9, 9], fill=rgba(gc)); d.rectangle([6, 6, 9, 6], fill=rgba(add(gc, 50)))
            d.rectangle([7, 7, 8, 8], fill=(240, 242, 246, 255)) if k != "capacitive_sensor" else None
        T["front_" + k] = im
    return T


def build_d(kind, lit, out):
    b = Bd(out, kind, lit)
    sides, st = "sides_" + kind, "status_on" if lit else "status_off"
    front = "front_" + kind
    z = 4   # shift of the adapter body so the sensing parts fit in front of it
    def Z(a): return a + z
    # the four elements of part/adapter_0_0.json, shifted
    b.box("plate", [4, 4, Z(0)], [12, 12, Z(2)], sides, north=(front, (4, 4, 12, 12)), south=(sides, (4, 4, 12, 12)),
          east=(sides, (14, 4, 16, 12)), west=(sides, (0, 4, 2, 12)), up=(sides, (4, 0, 12, 2)), down=(sides, (4, 14, 12, 16)))
    b.box("step1", [5, 5, Z(2)], [11, 11, Z(3)], sides, east=(sides, (13, 5, 14, 11)), west=(sides, (2, 5, 3, 11)),
          up=(sides, (5, 2, 11, 3)), down=(sides, (5, 13, 11, 14)))
    b.box("step2", [6, 6, Z(3)], [10, 10, Z(4)], sides, south=("back", (6, 6, 10, 10)), east=(sides, (12, 6, 13, 10)),
          west=(sides, (3, 6, 4, 10)), up=(sides, (6, 3, 10, 4)), down=(sides, (6, 12, 10, 13)))
    b.box("status", [6, 6, Z(4)], [10, 10, Z(5)], st, south=("back", (6, 6, 10, 10)))
    # neck + foot (the adapter mirrored) to reach the wall
    b.box("neck", [6.5, 6.5, Z(5)], [9.5, 9.5, 12.5], "dark")
    b.box("foot2", [5, 5, 12.5], [11, 11, 13.5], sides, east=(sides, (13, 5, 14, 11)), west=(sides, (2, 5, 3, 11)),
          up=(sides, (5, 2, 11, 3)), down=(sides, (5, 13, 11, 14)))
    b.box("foot", [4, 4, 13.5], [12, 12, 16], sides, east=(sides, (14, 4, 16, 12)), west=(sides, (0, 4, 2, 12)),
          up=(sides, (4, 0, 12, 2)), down=(sides, (4, 14, 12, 16)), north=(sides, (4, 4, 12, 12)))
    code = "sides_" + kind
    # per-kind relief on the front plate (all inside z 0..4)
    if kind == "inductive_sensor":
        b.octo("coil", "z", 8, 8, 4.4, 1.2, 4, code, cap=code)
    elif kind == "capacitive_sensor":
        b.box("pad", [4.5, 4.5, 2.4], [11.5, 11.5, 4], code, north=(front, (4, 4, 12, 12)))
    elif kind == "photo_sensor":
        for x in (5.3, 8.7 + 0.0):
            pass
        b.octo("lensL", "z", 6.2, 8, 3.2, 1.8, 4, "dark", cap="dark")
        b.octo("lensR", "z", 9.8, 8, 3.2, 1.8, 4, "dark", cap="dark")
        b.box("glassL", [5.2, 7, 1.4], [7.2, 9, 1.8], "lens"); b.box("glassR", [8.8, 7, 1.4], [10.8, 9, 1.8], "lens")
    elif kind == "hall_sensor":
        b.box("nose", [6, 6, 2.4], [10, 10, 4], code, north=(front, (6, 6, 10, 10)))
    elif kind == "limit_switch":
        b.box("arm", [7.4, 7.4, 1], [8.6, 8.6, 4], "dark")
        b.octo("roller", "x", 8, 0.8, 3.8, 5.6, 10.4, "dark", cap="steel")
    elif kind == "level_sensor":
        b.box("rod", [7.2, 7.2, 0.6], [8.8, 8.8, 4], "alu")
        b.box("tip", [6.7, 6.7, 0], [9.3, 9.3, 0.6], code)
    elif kind == "temperature_sensor":
        b.octo("hex", "z", 8, 8, 5, 3, 4, "alu", cap="alu")
        b.octo("pipe", "z", 8, 8, 2.6, 0.4, 3, "steel", cap="steel")
    elif kind == "angle_sensor":
        b.octo("knob", "z", 8, 8, 5.8, 1.8, 4, "dark", cap="dark")
        b.box("pointer", [7.6, 8, 1.2], [8.4, 11, 2.0], code)
    elif kind == "rotary_encoder":
        b.octo("collar", "z", 8, 8, 5.4, 3, 4, "alu", cap="alu")
        b.octo("shaft", "z", 8, 8, 3, 0.4, 3, "steel", cap="alu")
    elif kind == "linear_encoder":
        b.box("rail", [0, 6.2, 3], [16, 9.8, 4], "alu", north=("scale", None))
        b.box("slider", [5, 5.4, 0.8], [11, 10.6, 3], "dark", north=(front, (4, 4, 12, 12)))
    b.save(os.path.join(out, "models"), None)


def gen(style):
    out = os.path.join(HERE, "direction_" + style)
    T = tex_c() if style == "C" else tex_d()
    save_tex(out, T)
    for k in KINDS:
        for lit in (False, True):
            (build_c if style == "C" else build_d)(k, lit, out)


if __name__ == "__main__":
    for s in "CD": gen(s)
