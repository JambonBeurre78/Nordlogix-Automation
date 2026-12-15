# Renders for the E/F/G sensor directions (ASCII only). Does not import tools/preview/sensors/scene.py (it writes files on import).
import sys, os, json
sys.path.insert(0, "/home/user/minecraft-automation-/tools/preview/sensors")
from rlib import *
from PIL import Image, ImageDraw, ImageFont
HERE = os.path.dirname(os.path.abspath(__file__))
REPO = "/home/user/minecraft-automation-/src/main/resources/assets/mcautomation/"
PREV = "/home/user/minecraft-automation-/tools/preview/sensors/"
OUT = "/home/user/MekanismDieselGenerators/dist/previews/sensor_ae2/"
sys.path.insert(0, HERE)
from ae2gen import KINDS, COL, STATUS_GREEN
BG = (44, 50, 60, 255)
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
def font(n):
    try: return ImageFont.truetype(FONT, n)
    except Exception: return ImageFont.load_default()
def label(im, text, xy, size=20, fill=(235, 238, 242, 255)): ImageDraw.Draw(im).text(xy, text, font=font(size), fill=fill)


class Src:
    def __init__(s, name, root=None, rel=""):
        s.name, s.root = name, root
    def model(s, kind, lit=True):
        sfx = "on" if lit else "off"
        p = REPO + "models/block/sensor/%s_%s.json" % (kind, sfx) if s.root is None else os.path.join(s.root, "models", "%s_%s.json" % (kind, sfx))
        return json.load(open(p))
    def tex(s, ref):
        n = ref.split(":")[1]
        if s.root is not None:
            p = os.path.join(s.root, "textures", os.path.basename(n) + ".png")
            if os.path.exists(p): return load_tex(p)
        return load_tex(REPO + "textures/" + n + ".png")
    def quads(s, kind, lit=True, **kw):
        m = s.model(kind, lit)
        tm = {k: s.tex(v) for k, v in m["textures"].items() if k != "particle"}
        return model_quads(m, tm, **kw)

SRC = {"cur": Src("cur"), "A": Src("A", PREV + "direction_A"), "B": Src("B", PREV + "direction_B"), "C": Src("C", PREV + "direction_C"),
       "D": Src("D", PREV + "direction_D"), "E": Src("E", HERE + "/E"), "F": Src("F", HERE + "/F"), "G": Src("G", HERE + "/G")}
NAMES = {"cur": "Current", "A": "A  Realistic", "B": "B  Industrial", "C": "C  Panel module", "D": "D  Adapter geometry",
         "E": "E  Slim part", "F": "F  Display terminal", "G": "G  Core capsule"}
SUB = {"E": "stepped gunmetal part, pale frame, dark glass window with white glyph, green status bar, identification colour stripe",
       "F": "flat 12x12 terminal: dark bezel with identification stripe, glass screen, 3 IEC status cells (analog types get a 4-20 mA bar)",
       "G": "chamfered capsule tinted by the identification colour (dense-cable ribs), silver ring, white-glyph core window, green status pip"}


def cube_quads(tex, off):
    m = {"textures": {"t": ""}, "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": {f: {"texture": "#t"} for f in DIRV}}]}
    return model_quads(m, {"t": tex}, off=off)

def floor_tex():
    import random
    r = random.Random(3); im = Image.new("RGBA", (16, 16), (112, 116, 122, 255)); d = ImageDraw.Draw(im)
    for _ in range(40):
        x, y = r.randrange(16), r.randrange(16); v = r.choice((-10, 8, 14)); d.point([(x, y)], fill=(112 + v, 116 + v, 122 + v, 255))
    d.rectangle([0, 0, 15, 15], outline=(88, 92, 98, 255)); return im
def wall_tex():
    im = Image.new("RGBA", (16, 16), (170, 176, 170, 255)); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(140, 146, 140, 255)); d.line([(0, 8), (15, 8)], fill=(150, 156, 150, 255)); return im

def box_quads(f, t, tex, off, faces=None):
    m = {"textures": {"t": ""}, "elements": [{"from": f, "to": t, "faces": {fc: {"texture": "#t"} for fc in DIRV}}]}
    return model_quads(m, {"t": tex}, off=off)

def cable_tex():       # own "dense smart cable" style: lilac-blue sleeve with ribs, NOT an AE2 asset
    im = Image.new("RGBA", (16, 16), (150, 150, 214, 255)); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(96, 96, 158, 255))
    for x in (3, 8, 13): d.line([(x, 1), (x, 14)], fill=(120, 120, 186, 255))
    d.line([(1, 1), (14, 1)], fill=(190, 190, 240, 255)); return im

def mod_model_quads(rel, texfix, off, bx=0, by=0):
    m = json.load(open(REPO + rel)); tm = {}
    for k, v in m["textures"].items():
        if k == "particle": continue
        tm[k] = load_tex(REPO + "textures/" + v.split(":")[1] + ".png")
    return model_quads(m, tm, off=off, bx=bx, by=by)

def scene_ae2(src, kinds=("photo_sensor", "level_sensor", "hall_sensor")):
    """wall with a cabinet, an AE2-style cable run with the Nordlogix network adapter on it, and sensors (back plates on the wall, front -z)."""
    q = []; ft, wt, ct = floor_tex(), wall_tex(), cable_tex()
    for x in range(-1, 8):
        for z in range(0, 4): q += cube_quads(ft, (x, -1, z))
    for x in range(-1, 8):
        for y in range(0, 2): q += cube_quads(wt, (x, y, 4))
    # cabinet (mod models, two stacked sections), against the wall at x = 0
    for r, y in (("section_closed_lr_0_0", 0), ("section_closed_lr_0_1", 0)):
        try: q += mod_model_quads("models/block/section/%s.json" % r, None, (5, y, 3))
        except Exception as e: print("cab", e)
    # sensors on the wall, at x = 2,3,4
    for i, k in enumerate(kinds): q += src.quads(k, True, off=(1 + i, 1, 3))
    # cable: from the wall (z=16 of block z=3) along z to the adapter part, then along x on the floor
    q += box_quads([5, 5, 0], [11, 11, 16], ct, (5, 0, 3)) if False else []
    q += box_quads([5, 5, 0], [11, 11, 16], ct, (3, 0, 3)) + box_quads([5, 5, 5], [11, 11, 16], ct, (3, 0, 2))
    try: q += mod_model_quads("models/block/part/adapter_0_0.json", None, (3, 0, 2), bx=0, by=0)
    except Exception as e: print("adapter", e)
    return q

def wall_scene(src, lit_row, yaw=22, pitch=16):
    q = []; wt = wall_tex(); ft = floor_tex()
    for x in range(-1, 11):
        for y in range(0, 4): q += cube_quads(wt, (x, y, 4))
        for z in range(1, 4): q += cube_quads(ft, (x, -1, z))
    for i, k in enumerate(KINDS):
        q += src.quads(k, True, off=(9 - i, 2, 3))     # ON row (top)
        q += src.quads(k, False, off=(9 - i, 1, 3))    # OFF row
    return q


# (kind, ISA 5.1 tag, accent name, S = standard / C = convention, signal / wiring, basis)
TABLE = [
 ("inductive_sensor", "ZS", "blue", "S", "M12 3-wire PNP: BN L+, BU 0 V, BK out", "EN 60204-1 13.2: DC control circuit = blue; IEC 60947-5-2 wire colours"),
 ("capacitive_sensor", "ZS", "white", "C", "M12 3-wire PNP: BN / BU / BK", "IEC 60073 white = neutral (senses any material); IEC 60947-5-2"),
 ("photo_sensor", "ZS", "yellow", "C", "M12 4-wire: + WH = 2nd output / teach", "ISO 3864-1 safety yellow (optical presence / curtains); IEC 60073 yellow"),
 ("hall_sensor", "SE", "brown", "C", "M12 3-wire pulse out, BK; counter on cards", "ISA 5.1 SE = speed element; BN = L+ pin 1 (IEC 60947-5-2)"),
 ("limit_switch", "ZS (ZSC/ZSO)", "orange", "S", "NO/NC contact, interlock loop", "EN 60204-1 13.2.4: interlock circuits (external supply) = orange"),
 ("level_sensor", "LS / LT", "green", "S", "switch out or 4-20 mA loop", "ISO 14726: water = green; ISA 5.1 L = level, S switch, T transmitter"),
 ("temperature_sensor", "TS / TT", "red", "S", "Pt100: RD, RD, WH (3-wire) ; 4-20 mA", "IEC 60751 RTD lead colours; IEC 60584-3 TC colours kept for K=green, J=black"),
 ("angle_sensor", "ZT", "light blue", "S", "4-20 mA loop, live zero (NAMUR NE 43)", "IEC 60079-14 light blue = loop / IS circuit; NE 43: 3.8-20.5 mA valid"),
 ("rotary_encoder", "ST / ZT", "silver grey", "C", "A / B / Z pulse to HSC card", "ISA 5.1 S = speed; neutral steel grey (shaft equipment)"),
 ("linear_encoder", "ZT", "lilac", "C", "A / B pulse to HSC card", "ISA 5.1 Z = position; spare hue (no standard), echoes the ME cable lilac"),
]
STATUS = [("green", STATUS_GREEN, "output active / normal (IEC 60073, EN 60204-1)"), ("white", (240, 244, 255), "powered, ready, neutral info"),
          ("amber", (250, 190, 40), "abnormal / NE 43 out of range (not lit in these previews)"), ("red", (230, 60, 60), "fault / emergency only, never an identification colour on the indicator")]
SOURCES = ("Sources (standards, from the published texts; this session had no live web check): IEC 60947-5-2 (proximity switches, M12 wire colours) | EN 60204-1 / IEC 60204-1 13.2 and 10.3 (conductor and indicator colours) | "
           "IEC 60073 (indicator colour meaning) | IEC 60751 (Pt100 RTD) | IEC 60584-3 (thermocouple cable colours) | IEC 60079-14 (light blue = intrinsically safe) | "
           "NAMUR NE 43 (3.8-20.5 mA, fault < 3.6 / > 21 mA) | ANSI/ISA-5.1 (tag letters) | ISO 14726 (pipe contents) | ISO 3864-1 (safety colours). S = taken from a standard, C = convention.")

def code_table(W=1690):
    rowh = 34; H = 70 + rowh * (len(TABLE) + 1) + 40 + 26 * len(STATUS) + 70
    im = Image.new("RGBA", (W, H), BG); d = ImageDraw.Draw(im)
    label(im, "Colour language: real instrumentation codes (accent band on every sensor = identification colour; glyph = white; LED = IEC 60073 status)", (10, 8), 18)
    cols = [10, 230, 330, 500, 560, 1000]; heads = ["sensor", "ISA 5.1 tag", "accent", "std", "signal / wiring", "basis"]
    y = 40
    for x, h in zip(cols, heads): label(im, h, (x, y), 15, (255, 230, 150, 255))
    for k, tag, name, std, wire, basis in TABLE:
        y += rowh
        c = COL[k]; d.rectangle([cols[2], y - 2, cols[2] + 34, y + 20], fill=c + (255,), outline=(20, 22, 26, 255))
        label(im, k.replace("_", " "), (cols[0], y), 14); label(im, tag, (cols[1], y), 14); label(im, name, (cols[2] + 42, y), 14)
        label(im, std, (cols[3], y), 14); label(im, wire, (cols[4], y), 13); label(im, basis, (cols[5], y), 13)
    y += rowh + 6
    label(im, "Status LED / indicator colours", (10, y), 15, (255, 230, 150, 255))
    for n, c, txt in STATUS:
        y += 26; d.rectangle([10, y, 40, y + 16], fill=tuple(c) + (255,), outline=(20, 22, 26, 255)); label(im, n + ": " + txt, (50, y - 2), 14)
    y += 34
    # wrap the sources
    words = SOURCES.split(" "); line = ""
    for w_ in words:
        if len(line) + len(w_) > 215: label(im, line, (10, y), 12, (190, 198, 208, 255)); y += 16; line = ""
        line += w_ + " "
    label(im, line, (10, y), 12, (190, 198, 208, 255))
    return im.crop((0, 0, W, y + 24))

def sheet():
    cell, lw, top = 150, 190, 54
    rows = [("cur", True), ("A", True), ("B", True), ("C", True), ("D", True), ("E", True), ("F", True), ("G", True),
            ("E", False), ("F", False), ("G", False)]
    sh = Image.new("RGBA", (lw + cell * 10, top + cell * len(rows) + 8), BG)
    label(sh, "Nordlogix sensors - AE2-inspired directions E / F / G vs. current and old A-D  (3/4 view; rows 1-8 output ON, last 3 rows E/F/G OFF)", (10, 12), 18)
    for r, (key, lit) in enumerate(rows):
        label(sh, (NAMES[key] if lit else NAMES[key].split("  ")[0] + "  off"), (8, top + r * cell + cell // 2 - 10), 17, (255, 230, 150, 255) if key in "EFG" else (235, 238, 242, 255))
        for i, k in enumerate(KINDS):
            c = render(SRC[key].quads(k, lit), size=(cell, cell), scale=6.3, center=(8, 8, 8), bg=BG)
            sh.paste(c, (lw + i * cell, top + r * cell))
            if r == 0: label(sh, k.replace("_", " "), (lw + i * cell + 6, top - 18), 12)
    tb = code_table(sh.width); code_img = tb.convert("RGB"); code_img.save(OUT + "colour_code_table.png")
    full = Image.new("RGBA", (sh.width, sh.height + tb.height), BG); full.paste(sh, (0, 0)); full.paste(tb, (0, sh.height))
    full.convert("RGB").save(OUT + "sheet.jpg", quality=92)

def direction_png(key, close_kind="photo_sensor"):
    src = SRC[key]; cell = 280; cols = 5
    g = Image.new("RGBA", (cols * cell, 4 * cell), BG)
    for row, lit in ((0, True), (2, False)):
        for i, k in enumerate(KINDS):
            c = render(src.quads(k, lit), size=(cell, cell), scale=11.5, center=(8, 8, 8), bg=BG)
            g.paste(c, ((i % cols) * cell, (row + i // cols) * cell))
            label(g, k.replace("_", " ") + (" ON" if lit else " off"), ((i % cols) * cell + 8, (row + i // cols) * cell + cell - 26), 15)
    W = cols * cell
    wall = render(wall_scene(src, True), size=(W, 560), scale=8.0, yaw=18, pitch=14, bg=BG, center=(80, 36, 56))
    ae = render(scene_ae2(src), size=(W // 2, 560), scale=7.4, yaw=32, pitch=22, bg=BG, center=(58, 14, 52))
    cl = render(src.quads(close_kind, True), size=(W // 4, 560), scale=24, yaw=30, pitch=18, center=(8, 8, 8), bg=BG)
    cl2 = render(src.quads(close_kind, False), size=(W // 4, 560), scale=24, yaw=30, pitch=18, center=(8, 8, 8), bg=BG)
    H = 80 + g.height + 560 + 560
    im = Image.new("RGBA", (W, H), BG)
    label(im, NAMES[key], (14, 8), 30); label(im, SUB[key], (14, 46), 15, (190, 198, 208, 255))
    im.paste(g, (0, 80)); y = 80 + g.height
    im.paste(wall, (0, y)); label(im, "wall of 10: top row ON, bottom row off", (10, y + 4), 15)
    y2 = y + 560
    im.paste(ae, (0, y2)); label(im, "beside a cabinet, an ME-style cable and the Nordlogix network adapter", (10, y2 + 4), 15)
    im.paste(cl, (W // 2, y2)); im.paste(cl2, (W // 2 + W // 4, y2)); label(im, "close-up ON / off", (W // 2 + 10, y2 + 4), 15)
    im.convert("RGB").save(OUT + "direction_%s.png" % key)

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    what = sys.argv[1:] or ["sheet", "E", "F", "G"]
    for w in what:
        if w == "sheet": sheet()
        else: direction_png(w)
    print("done")
