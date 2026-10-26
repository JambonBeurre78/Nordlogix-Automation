# Hand-wired electrotechnics module: block models of the wiring cabinets (closed / open, one model per block of a big cabinet),
# models of the DIN-rail devices (drawn by the block entity renderer), blockstates, item models and icons, loot tables.
# The cabinet and device geometry follows tools/preview/electrotech.py (units: 1 px = 1/16 block; u right seen from the front,
# y up, z depth from the front plane). Device sizes and terminals are read from ComponentType.java. ASCII only.
import os, re, json

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
A = os.path.join(RES, "assets", "mcautomation")
D = os.path.join(RES, "data", "mcautomation")
JAVA = os.path.join(ROOT, "src", "main", "java", "com", "jambonbeurre78", "automation", "electrotech")
M = "mcautomation"
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}

PAL = {
    "ral": (198, 202, 200), "door": (212, 216, 214), "rald": (150, 156, 158), "plinth": (84, 90, 96), "plate": (226, 164, 50),
    "dinr": (200, 204, 208), "dslot": (70, 74, 80), "duct": (152, 158, 162), "ductl": (180, 186, 188), "ductd": (56, 60, 64),
    "a": (208, 210, 212), "b": (68, 72, 78), "k": (30, 32, 36), "w": (240, 240, 236), "r": (208, 38, 34), "g": (52, 190, 80),
    "y": (244, 196, 28), "o": (244, 150, 24), "u": (44, 112, 214), "s": (214, 220, 226), "t": (214, 214, 208), "n": (132, 136, 142),
    "e": (24, 60, 56), "E": (96, 214, 168), "G": (38, 96, 52), "R": (110, 36, 34), "x": (40, 42, 46), "c": (160, 166, 172),
    "pane": (170, 206, 226), "chrome": (222, 228, 234), "wall": (176, 174, 168), "m": (108, 132, 162), "md": (76, 94, 120),
    "lred": (255, 70, 60), "lgrn": (70, 235, 100), "lyel": (255, 214, 50), "lwht": (255, 255, 240), "lblu": (80, 140, 255),
    "dred": (110, 24, 22), "dgrn": (24, 90, 40), "dyel": (120, 96, 16), "dwht": (150, 150, 146), "dblu": (24, 50, 120),
    "wblue": (36, 84, 210), "wred": (204, 40, 36), "wblk": (36, 36, 40), "wgrn": (50, 170, 60), "wyel": (240, 200, 30),
}
NAMES = list(PAL)


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=1)


def cell(col):
    i = NAMES.index(col)
    return i % 16, i // 16


def palette_png():
    from PIL import Image
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
    for i, n in enumerate(NAMES):
        im.putpixel((i % 16, i // 16), PAL[n] + (255,))
    p = os.path.join(A, "textures", "block", "electrotech", "palette.png")
    os.makedirs(os.path.dirname(p), exist_ok=True)
    im.save(p)
    g = Image.new("RGBA", (16, 16), PAL["pane"] + (110,))
    g.save(os.path.join(A, "textures", "block", "electrotech", "glass.png"))


# ------------------------------------------------------------------------------------------------ device table (from Java)
def read_types():
    src = open(os.path.join(JAVA, "core", "ComponentType.java")).read()
    body = src[src.index("TERMINAL("):src.index("/** What a device does")]
    out = {}
    pat = re.compile(r'(\w+)\("(\w+)", Kind\.(\w+), (\d+), (\d+), (\d+), (true|false),\s*t\((.*?)\)(?:, "(\w+)")?\)[,;]', re.S)
    for m in pat.finditer(body):
        enum, id_, kind, w, h, st, panel, terms, rack = m.groups()
        toks = [t.strip() for t in re.split(r',(?![^"]*"[^"]*(?:"[^"]*"[^"]*)*$)', terms)]
        toks = re.findall(r'"([^"]+)"\s*,\s*([0-9.]+)f?\s*,\s*([0-9.]+)f?', terms)
        out[id_] = dict(kind=kind, w=int(w), h=int(h), states=int(st), panel=panel == "true",
                        terms=[(n, float(u), float(v)) for n, u, v in toks], rack=rack)
    return out


# ------------------------------------------------------------------------------------------------ boxes
class Boxes:
    def __init__(s):
        s.l = []

    def b(s, u0, y0, z0, u1, y1, z1, col, tag="p"):
        u0, u1 = sorted((u0, u1)); y0, y1 = sorted((y0, y1)); z0, z1 = sorted((z0, z1))
        if u1 - u0 <= 0 or y1 - y0 <= 0 or z1 - z0 <= 0:
            return
        s.l.append((u0, y0, z0, u1, y1, z1, col))


def rail(M_, u, y, w, z):
    M_.b(u, y, z - 1, u + w, y + 1, z, "dinr")
    M_.b(u, y + 1, z - 1, u + w, y + 2, z, "dslot")
    M_.b(u, y + 2, z - 1, u + w, y + 3, z, "dinr")


def shell(M_, u0, w, h, d, p=2, col="ral", z0=0):
    M_.b(u0, p, z0 + 1, u0 + 1, h, z0 + d, col)
    M_.b(u0 + w - 1, p, z0 + 1, u0 + w, h, z0 + d, col)
    M_.b(u0 + 1, h - 1, z0 + 1, u0 + w - 1, h, z0 + d, col)
    M_.b(u0 + 1, p, z0 + 1, u0 + w - 1, p + 1, z0 + d, col)
    M_.b(u0 + 1, p + 1, z0 + d - 1, u0 + w - 1, h - 1, z0 + d, col)
    if p:
        M_.b(u0 + 1, 0, z0 + 2, u0 + w - 1, p, z0 + d - 1, "plinth")
    M_.b(u0 + 1, p + 1, z0 + d - 2, u0 + w - 1, h - 1, z0 + d - 1, "plate")


def door(M_, u0, w, y0, y1, z0=0, state="closed", hinge="L", handle=True, window=None, col="door", louvre=False):
    h = y1 - y0
    if state == "closed":
        def leaf(a0, b0, a1, b1, zz0, zz1, c=col):
            M_.b(u0 + a0, y0 + b0, z0 + zz0, u0 + a1, y0 + b1, z0 + zz1, c)
        if window:
            wu0, wy0, wu1, wy1 = window
            leaf(0, 0, wu0, h, 0, 1)
            leaf(wu1, 0, w, h, 0, 1)
            leaf(wu0, 0, wu1, wy0, 0, 1)
            leaf(wu0, wy1, wu1, h, 0, 1)
            M_.b(u0 + wu0, y0 + wy0, z0, u0 + wu1, y0 + wy1, z0 + 1, "GLASS")
            leaf(wu0 - 1, wy0 - 1, wu1 + 1, wy0, -1, 0)
            leaf(wu0 - 1, wy1, wu1 + 1, wy1 + 1, -1, 0)
            leaf(wu0 - 1, wy0, wu0, wy1, -1, 0)
            leaf(wu1, wy0, wu1 + 1, wy1, -1, 0)
        else:
            leaf(0, 0, w, h, 0, 1)
        leaf(0, 0, w, 1, -1, 0)
        leaf(0, h - 1, w, h, -1, 0)
        leaf(0, 1, 1, h - 1, -1, 0)
        leaf(w - 1, 1, w, h - 1, -1, 0)
        if louvre:
            for i in range(4):
                leaf(3, 3 + 2 * i, w - 3, 4 + 2 * i, -1, 0, "dslot")
        hx = u0 - 1 if hinge == "L" else u0 + w
        for yy in (y0 + 3, y0 + h // 2 - 1, y0 + h - 5):
            M_.b(hx, yy, z0, hx + 1, yy + 3, z0 + 1, "plinth")
        if handle:
            gx = u0 + w - 6 if hinge == "L" else u0 + 3
            gy = y0 + 4 if window else y0 + h // 2 - 2
            M_.b(gx, gy, z0 - 2, gx + 3, gy + 8, z0 - 1, "b")
            M_.b(gx + 1, gy + 1, z0 - 3, gx + 2, gy + 7, z0 - 2, "k")
            M_.b(gx, gy + 9, z0 - 2, gx + 3, gy + 11, z0 - 1, "chrome")
    else:
        hu = u0 - 1 if hinge == "L" else u0 + w
        zz = z0 - w
        M_.b(hu, y0, zz, hu + 1, y1, z0 + 1, col)
        side = hu + 1 if hinge == "L" else hu - 1
        sd = 1 if hinge == "L" else -1
        a, b_ = min(side, side + sd), max(side, side + sd)
        M_.b(a, y0 + 1, zz + 1, b_, y1 - 1, zz + 2, col)
        M_.b(a, y0 + 1, z0 - 2, b_, y1 - 1, z0 - 1, col)
        M_.b(a, y0 + 1, zz + 2, b_, y0 + 2, z0 - 2, col)
        M_.b(a, y1 - 2, zz + 2, b_, y1 - 1, z0 - 2, col)


# kind: id -> (u0, w, h, d, p, nd, window, louvre, uBase, cells, vBase, levels, bw, bh)
KINDS = {
    "wall_box": (1, 14, 15, 8, 0, 1, False, False, 2, 6, 2, 2, 1, 1),
    "wall_cabinet": (0, 16, 16, 8, 0, 1, True, False, 1, 7, 2, 2, 1, 1),
    "floor_cabinet": (0, 16, 32, 16, 2, 1, False, False, 1, 7, 4, 4, 1, 2),
    "double_cabinet": (0, 32, 32, 16, 2, 2, False, True, 1, 15, 4, 4, 2, 2),
}


def cabinet(kind, state):
    u0, w, h, d, p, nd, window, louvre, ub, cells, vb, levels, bw, bh = KINDS[kind]
    B = Boxes()
    shell(B, u0, w, h, d, p, "ral")
    B.b(u0, h, 1, u0 + w, h + 1, d, "rald")
    if state == "open":
        for lv in range(levels):
            rail(B, ub, vb + 6 * lv + 2, cells * 2, d - 2)
    lw = w // nd
    for i in range(nd):
        hinge = "L" if (nd == 1 or i == 0) else "R"
        win = (3, 5, lw - 3, h - p - 5) if window else None
        door(B, u0 + i * lw, lw, p, h, 0, state, hinge, handle=(nd == 1 or i == nd - 1), window=win, louvre=louvre and not window)
    return B


def elements(B, dx, dy, bw, bh, d, clip=True, shift=(0, 0)):
    out = []
    ulo = -16 if dx == 0 else 16 * dx
    uhi = 16 * dx + 16 if dx < bw - 1 else 16 * dx + 32
    ylo = 0
    yhi = 16 * dy + 16 if dy < bh - 1 else 16 * dy + 32
    ylo = 16 * dy
    if not clip:
        ulo, uhi, ylo, yhi = -64, 64, -64, 64
    for (u0, y0, z0, u1, y1, z1, col) in B.l:
        a0, a1, b0, b1 = max(u0, ulo), min(u1, uhi), max(y0, ylo), min(y1, yhi)
        if a1 - a0 <= 0 or b1 - b0 <= 0:
            continue
        base = 16 * (dx + 1) if clip else 16 * bw
        X0, X1 = base - a1 - shift[0], base - a0 - shift[0]
        Y0, Y1 = b0 - (16 * dy if clip else 0) - shift[1], b1 - (16 * dy if clip else 0) - shift[1]
        Z0, Z1 = max(-16, 16 - d + z0), min(32, 16 - d + z1)
        out.append(el(X0, Y0, Z0, X1, Y1, Z1, col))
    return out


def el(x0, y0, z0, x1, y1, z1, col):
    glass = col == "GLASS"
    cx, cy = (0, 0) if glass else cell(col)
    uv = [cx, cy, cx + 1, cy + 1]
    f = {k: {"uv": uv, "texture": "#g" if glass else "#p"} for k in ("north", "south", "east", "west", "up", "down")}
    return {"from": [round(x0, 3), round(y0, 3), round(z0, 3)], "to": [round(x1, 3), round(y1, 3), round(z1, 3)], "faces": f}


def textures(window=False):
    t = {"p": "%s:block/electrotech/palette" % M, "particle": "%s:block/electrotech/palette" % M}
    if window:
        t["g"] = "%s:block/electrotech/glass" % M
    return t


def block_models():
    for kind, k in KINDS.items():
        bw, bh, d, window = k[12], k[13], k[3], k[6]
        for state in ("closed", "open"):
            B = cabinet(kind, state)
            for dx in range(2):
                for dy in range(2):
                    name = "electrotech/%s_%s_%d_%d" % (kind, state, dx, dy)
                    if dx >= bw or dy >= bh:
                        m = {"textures": textures()}
                        m["elements"] = []
                    else:
                        m = {"textures": textures(window and state == "closed"), "elements": elements(B, dx, dy, bw, bh, d)}
                        if window and state == "closed":
                            m["render_type"] = "minecraft:translucent"
                    write(os.path.join(A, "models", "block", name + ".json"), m)
        # blockstate
        v = {}
        for f, r in ROT.items():
            for op in (False, True):
                for dx in range(2):
                    for dy in range(2):
                        e = {"model": "%s:block/electrotech/%s_%s_%d_%d" % (M, kind, "open" if op else "closed", dx, dy)}
                        if r:
                            e["y"] = r
                        v["facing=%s,open=%s,dx=%d,dy=%d" % (f, str(op).lower(), dx, dy)] = e
        write(os.path.join(A, "blockstates", "electrotech_%s.json" % kind), {"variants": v})
        # item: the whole closed cabinet, centred
        B = cabinet(kind, "closed")
        sh = (16 * bw / 2 - 8, 16 * bh / 2 - 8)
        els = elements(B, 0, 0, bw, bh, d, clip=False, shift=sh)
        s = 0.8 if bw == 1 and bh == 1 else 0.5
        im = {"textures": textures(window), "elements": els, "display": {
            "gui": {"rotation": [30, 225, 0], "scale": [s, s, s]},
            "ground": {"scale": [s * .5, s * .5, s * .5]},
            "fixed": {"rotation": [0, 180, 0], "scale": [s, s, s]},
            "thirdperson_righthand": {"rotation": [0, 0, 0], "scale": [s * .6, s * .6, s * .6]},
            "firstperson_righthand": {"rotation": [0, 160, 0], "scale": [s * .6, s * .6, s * .6]}}}
        if window:
            im["render_type"] = "minecraft:translucent"
        write(os.path.join(A, "models", "item", "electrotech_%s.json" % kind), im)
        # loot: only the origin part drops the cabinet
        write(os.path.join(D, "loot_table", "blocks", "electrotech_%s.json" % kind), {
            "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "%s:electrotech_%s" % (M, kind)}],
                                                   "conditions": [{"condition": "minecraft:block_state_property", "block": "%s:electrotech_%s" % (M, kind),
                                                                   "properties": {"dx": "0", "dy": "0"}}, {"condition": "minecraft:survives_explosion"}]}]})


# ------------------------------------------------------------------------------------------------ devices
LAMP = {"lamp_red": ("lred", "dred"), "lamp_green": ("lgrn", "dgrn"), "lamp_yellow": ("lyel", "dyel"), "lamp_white": ("lwht", "dwht"),
        "lamp_blue": ("lblu", "dblu")}
DEPTH = 5


class Dev:
    """Boxes of a device in its own frame: x = u, y = v (px from its lower left), z = height above the plate."""

    def __init__(s):
        s.l = []

    def b(s, x0, y0, z0, x1, y1, z1, col):
        s.l.append((x0, y0, z0, x1, y1, z1, col))


def device(id_, t, variant):
    W, H = 2 * t["w"], 6 * t["h"]
    D_ = Dev()
    kind = t["kind"]
    def body(col="a", z=DEPTH):
        D_.b(0, 0, 0, W, H, z, col)
    if kind == "TERMINAL":
        body("t")
        D_.b(0, 0, 0, W, 1, DEPTH, "n")
    elif kind == "FUSE":
        body("a")
        D_.b(0.3, 1, DEPTH, W - 0.3, H - 1, DEPTH + 0.8, "r" if variant else "o")
    elif kind == "PSU":
        body("a")
        D_.b(0.5, H - 3.5, DEPTH, W - 0.5, H - 0.5, DEPTH + 0.4, "e")
        D_.b(1, H - 3, DEPTH + 0.4, W - 1, H - 1, DEPTH + 0.6, "E" if variant else "G")
        D_.b(0.5, 0.2, 0, 1.4, 2.6, DEPTH + 0.2, "u")
    elif kind == "MAINS":
        body("R")
        D_.b(0.5, 2.5, DEPTH, W - 0.5, H - 0.5, DEPTH + 0.3, "k")
    elif kind in ("MOTOR", "MOTOR6"):
        body("m")
        D_.b(0.5, 2.5, DEPTH, W - 0.5, H - 0.5, DEPTH + 0.3, "md")
    elif kind in ("PB_NO", "PB_NC", "ESTOP", "SEL2", "SEL3", "KEY", "LAMP"):
        D_.b(0.5, 2.2, 0, W - 0.5, H - 0.2, DEPTH, "b")
        D_.b(1.0, 2.5, DEPTH, W - 1.0, H - 0.5, DEPTH + 0.8, "chrome")      # bezel, seen from behind when the door is open
        hx = W / 2
        z0 = DEPTH + 0.8
        # operator head pointing out of the door (towards +z), 2 px of it show outside when the door is closed
        def head(col, r, h_):
            D_.b(hx - r, 3.2 if False else 3.4 - 0.0, z0, hx + r, 3.4 + 2 * r, z0 + h_, col)
        if kind == "PB_NO":
            head("g", 1.6, 1.2 if not variant else 0.5)
        elif kind == "PB_NC":
            head("r", 1.6, 1.2 if not variant else 0.5)
        elif kind == "ESTOP":
            D_.b(hx - 2.2, 3.2, z0, hx + 2.2, 7.6, z0 + (0.6 if variant else 1.6), "y")
            D_.b(hx - 1.8, 3.6, z0 + 0.6, hx + 1.8, 7.2, z0 + (1.2 if variant else 2.2), "r")
        elif kind == "LAMP":
            lit, dark = LAMP[id_]
            head(lit if variant else dark, 1.6, 1.0)
        elif kind == "KEY":
            D_.b(hx - 1.6, 3.4, z0, hx + 1.6, 6.6, z0 + 1.0, "chrome")
            D_.b(hx - 0.3, 3.6, z0 + 1.0, hx + 0.3, 6.4, z0 + 1.6, "y") if not variant else D_.b(hx - 1.2, 4.7, z0 + 1.0, hx + 1.2, 5.3, z0 + 1.6, "y")
        else:
            D_.b(hx - 1.6, 3.4, z0, hx + 1.6, 6.6, z0 + 1.2, "k")
            if kind == "SEL2":
                (D_.b(hx - 0.3, 4.2, z0 + 1.2, hx + 0.3, 6.4, z0 + 1.6, "w") if variant == 0 else D_.b(hx - 0.3, 3.6, z0 + 1.2, hx + 1.9, 4.2, z0 + 1.6, "w"))
            else:
                if variant == 0:
                    D_.b(hx - 1.9, 4.8, z0 + 1.2, hx - 0.2, 5.4, z0 + 1.6, "w")
                elif variant == 1:
                    D_.b(hx - 0.3, 4.2, z0 + 1.2, hx + 0.3, 6.4, z0 + 1.6, "w")
                else:
                    D_.b(hx + 0.2, 4.8, z0 + 1.2, hx + 1.9, 5.4, z0 + 1.6, "w")
    elif kind == "RELAY":
        body("a")
        D_.b(0, H - 1.5, DEPTH, W, H, DEPTH + 0.3, "k")
        D_.b(0.5, 2.0, DEPTH, W - 0.5, 4.0, DEPTH + 0.3, "b")
        D_.b(W / 2 - 0.7, 2.4, DEPTH + 0.3, W / 2 + 0.7, 3.6, DEPTH + 0.6, "E" if variant else "G")
    elif kind == "CONTACTOR":
        body("a")
        D_.b(0, 0, 0, W, 2.2, DEPTH + 0.2, "k")
        D_.b(0, H - 2.2, 0, W, H, DEPTH + 0.2, "k")
        D_.b(2.2, 5.5, DEPTH, W - 2.2, 7.5, DEPTH + 0.4, "w")
        D_.b(W - 2.2, 5.0, DEPTH, W - 0.4, 7.0, DEPTH + 0.6, "lgrn" if variant else "dgrn")
    elif kind == "OVERLOAD":
        body("a")
        D_.b(0, 0, 0, W, 2.2, DEPTH + 0.2, "k")
        D_.b(0, H - 2.2, 0, W, H, DEPTH + 0.2, "k")
        D_.b(2.6, 4.6, DEPTH, 5.4, 7.4, DEPTH + 0.5, "u")
        D_.b(W - 2.2, 4.4, DEPTH, W - 0.6, 7.6, DEPTH + (1.4 if variant else 0.5), "y" if variant else "r")
    elif kind == "MCB":
        body("b")
        D_.b(0, 0, 0, W, 2.2, DEPTH + 0.2, "k")
        D_.b(0, H - 2.2, 0, W, H, DEPTH + 0.2, "k")
        D_.b(2.6, 4.2, DEPTH, 5.4, 7.8, DEPTH + 0.5, "k")
        mark = ("r", "g", "y")[variant]
        if variant == 1:
            D_.b(3.2, 6.0, DEPTH + 0.5, 4.8, 7.6, DEPTH + 1.4, mark)
        else:
            D_.b(3.2, 4.4, DEPTH + 0.5, 4.8, 6.0, DEPTH + 1.4, mark)
    elif kind == "TIMER":
        body("a")
        D_.b(0, H - 1.5, DEPTH, W, H, DEPTH + 0.3, "k")
        D_.b(1.0, 1.8, DEPTH, 4.0, 4.4, DEPTH + 0.5, "k")
        D_.b(2.2, 3.0, DEPTH + 0.5, 2.8, 4.4, DEPTH + 0.7, "w")
        D_.b(W - 2.2, 2.0, DEPTH, W - 0.8, 3.4, DEPTH + 0.4, "E" if variant else "G")
    elif kind == "POT":
        body("a")
        D_.b(1.0, 2.2, DEPTH, W - 1.0, H - 0.4, DEPTH + 0.4, "k")
        D_.b(W / 2 - 0.3, 3.0, DEPTH + 0.4, W / 2 + 0.3, 5.4, DEPTH + 0.8, "w")
    elif kind in ("CPU", "DI", "DQ", "AI", "AQ"):
        body("a" if kind != "CPU" else "n")
        D_.b(0, H - 1.5, DEPTH, W, H, DEPTH + 0.3, "k")
        stripe = {"CPU": "u", "DI": "y", "DQ": "r", "AI": "o", "AQ": "g"}[kind]
        D_.b(0, H / 2 - 0.6, DEPTH, W, H / 2 + 0.6, DEPTH + 0.3, stripe)
        D_.b(0.6, H / 2 + 1.2, DEPTH, W - 0.6, H / 2 + 2.6, DEPTH + 0.3, "e")
        D_.b(W - 1.6, 0.6, DEPTH, W - 0.6, 1.4, DEPTH + 0.4, "E" if variant else "G") if kind == "CPU" else None
    else:
        body("a")
    # terminal screws
    for (n, u, v) in t["terms"]:
        D_.b(u - 0.6, v - 0.6, DEPTH, u + 0.6, v + 0.6, DEPTH + 0.5, "k")
        D_.b(u - 0.2, v - 0.2, DEPTH + 0.5, u + 0.2, v + 0.2, DEPTH + 0.6, "chrome")
    return D_


def device_models(types):
    for id_, t in types.items():
        for var in range(t["states"]):
            D_ = device(id_, t, var)
            els = []
            for (x0, y0, z0, x1, y1, z1, col) in D_.l:
                els.append(el(x0, y0, z0, x1, y1, z1, col))
            name = "electrotech/comp/%s_%d" % (id_, var)
            write(os.path.join(A, "models", "block", name + ".json"), {"textures": textures(), "elements": els})


# ------------------------------------------------------------------------------------------------ item icons
def icons(types):
    from PIL import Image, ImageDraw
    d = os.path.join(A, "textures", "item", "electrotech")
    os.makedirs(d, exist_ok=True)
    for id_, t in types.items():
        if t["rack"]:
            continue
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        g = ImageDraw.Draw(im)
        w, h = min(14, 2 * t["w"] + 2), min(14, 6 * t["h"] + 2)
        x0, y0 = (16 - w) // 2, (16 - h) // 2
        kind = t["kind"]
        body = {"MAINS": "R", "MOTOR": "m", "TERMINAL": "t", "MCB": "b"}.get(kind, "a")
        g.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=PAL[body] + (255,), outline=PAL["k"] + (255,))
        accent = {"PB_NO": "g", "PB_NC": "r", "ESTOP": "r", "SEL2": "k", "SEL3": "k", "KEY": "chrome", "PSU": "E", "RELAY": "g", "CONTACTOR": "dgrn",
                  "OVERLOAD": "r", "MCB": "g", "TIMER": "k", "FUSE": "o", "POT": "k"}.get(kind)
        if kind == "LAMP":
            accent = LAMP[id_][0]
        if accent:
            g.rectangle([x0 + w // 2 - 2, y0 + h // 2 - 2, x0 + w // 2 + 1, y0 + h // 2 + 1], fill=PAL[accent] + (255,))
        for (n, u, v) in t["terms"]:
            px, py = x0 + int(u * w / (2 * t["w"])), y0 + h - 1 - int(v * h / (6 * t["h"]))
            if 0 <= px < 16 and 0 <= py < 16:
                g.point((px, py), fill=PAL["k"] + (255,))
        im.save(os.path.join(d, id_ + ".png"))
        write(os.path.join(A, "models", "item", "electrotech_%s.json" % id_), {"parent": "minecraft:item/generated", "textures": {"layer0": "%s:item/electrotech/%s" % (M, id_)}})
    # wires: a coil of wire in the colour; the tool: pliers
    for name, col in (("blue", "wblue"), ("red", "wred"), ("black", "wblk"), ("earth", None)):
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        g = ImageDraw.Draw(im)
        for r in (3, 5):
            for a in range(0, 360, 6):
                import math
                x, y = 8 + r * math.cos(math.radians(a)), 8 + r * math.sin(math.radians(a))
                c = PAL[col] if col else (PAL["wyel"] if (a // 30) % 2 == 0 else PAL["wgrn"])
                g.point((int(round(x)), int(round(y))), fill=c + (255,))
        g.rectangle([8, 1, 9, 3], fill=PAL["chrome"] + (255,))
        im.save(os.path.join(d, "wire_%s.png" % name))
        write(os.path.join(A, "models", "item", "electrotech_wire_%s.json" % name), {"parent": "minecraft:item/generated", "textures": {"layer0": "%s:item/electrotech/wire_%s" % (M, name)}})
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    g = ImageDraw.Draw(im)
    for i in range(8):
        g.line([(3 + i, 13 - i), (5 + i, 13 - i)], fill=PAL["r"] + (255,))
    g.line([(2, 3), (7, 8)], fill=PAL["chrome"] + (255,), width=2)
    g.line([(13, 3), (8, 8)], fill=PAL["chrome"] + (255,), width=2)
    g.line([(7, 9), (4, 14)], fill=PAL["r"] + (255,), width=2)
    g.line([(8, 9), (12, 14)], fill=PAL["u"] + (255,), width=2)
    im.save(os.path.join(d, "wiring_tool.png"))
    write(os.path.join(A, "models", "item", "electrotech_wiring_tool.json"), {"parent": "minecraft:item/handheld", "textures": {"layer0": "%s:item/electrotech/wiring_tool" % M}})


# ------------------------------------------------------------------------------------------------ recipes and tags
RECIPES = {
    "cores": (["NCN", "CNC"], {"N": "minecraft:iron_nugget", "C": "minecraft:copper_ingot"}, 1),
    "configurator": (["NC", "IR"], {"N": "minecraft:iron_nugget", "C": "minecraft:copper_ingot", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"}, 1),
    "control_cable": (["CCC", "GGG"], {"C": "minecraft:copper_ingot", "G": "minecraft:light_gray_dye"}, 8),
    "power_cable": (["III", "CCC"], {"C": "minecraft:copper_ingot", "I": "minecraft:iron_ingot"}, 4),
    "wall_box": (["III", "ITI", "III"], {"I": "minecraft:iron_ingot", "T": "minecraft:iron_trapdoor"}, 1),
    "wall_cabinet": (["III", "IGI", "III"], {"I": "minecraft:iron_ingot", "G": "minecraft:glass_pane"}, 1),
    "floor_cabinet": (["IDI", "III", "III"], {"I": "minecraft:iron_ingot", "D": "minecraft:iron_door"}, 1),
    "double_cabinet": (["FF"], {"F": "mcautomation:electrotech_floor_cabinet"}, 1),
    "terminal": (["NCN", "III"], {"N": "minecraft:iron_nugget", "C": "minecraft:copper_ingot", "I": "minecraft:iron_ingot"}, 4),
    "fuse": (["IGI", "NCN"], {"I": "minecraft:iron_ingot", "G": "minecraft:glass_pane", "N": "minecraft:iron_nugget", "C": "minecraft:copper_ingot"}, 2),
    "psu24": (["IFI", "CRC", "III"], {"I": "minecraft:iron_ingot", "F": "ae2:fluix_crystal", "C": "minecraft:copper_ingot", "R": "minecraft:redstone"}, 1),
    "motor6": (["IRI", "CMC"], {"C": "minecraft:copper_ingot", "I": "minecraft:iron_ingot", "R": "minecraft:redstone", "M": "minecraft:iron_block"}, 1),
    "mains": (["CCC", "IRI"], {"C": "minecraft:copper_ingot", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"}, 1),
    "motor": (["IRI", "CCC"], {"C": "minecraft:copper_ingot", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"}, 1),
    "pb_start": (["D", "B", "I"], {"D": "minecraft:green_dye", "B": "minecraft:stone_button", "I": "minecraft:iron_ingot"}, 1),
    "pb_stop": (["D", "B", "I"], {"D": "minecraft:red_dye", "B": "minecraft:stone_button", "I": "minecraft:iron_ingot"}, 1),
    "estop": (["RBR", "III"], {"R": "minecraft:red_dye", "B": "minecraft:stone_button", "I": "minecraft:iron_ingot"}, 1),
    "sel2": (["L", "I"], {"L": "minecraft:lever", "I": "minecraft:iron_ingot"}, 1),
    "sel3": (["LIL"], {"L": "minecraft:lever", "I": "minecraft:iron_ingot"}, 1),
    "key": (["T", "I", "I"], {"T": "minecraft:tripwire_hook", "I": "minecraft:iron_ingot"}, 1),
    "relay": (["ICI", "NRN"], {"I": "minecraft:iron_ingot", "C": "minecraft:copper_ingot", "N": "minecraft:iron_nugget", "R": "minecraft:redstone"}, 1),
    "contactor": (["ICI", "RRR", "III"], {"I": "minecraft:iron_ingot", "C": "minecraft:copper_ingot", "R": "minecraft:redstone"}, 1),
    "overload": (["III", "CRC", "INI"], {"I": "minecraft:iron_ingot", "C": "minecraft:copper_ingot", "R": "minecraft:redstone", "N": "minecraft:iron_nugget"}, 1),
    "mcb": (["III", "ILI", "CRC"], {"I": "minecraft:iron_ingot", "L": "minecraft:lever", "C": "minecraft:copper_ingot", "R": "minecraft:redstone"}, 1),
    "timer": (["ICI", "RKR"], {"I": "minecraft:iron_ingot", "C": "minecraft:copper_ingot", "R": "minecraft:redstone", "K": "minecraft:clock"}, 1),
    "pot": (["RIR", "NCN"], {"I": "minecraft:iron_ingot", "C": "minecraft:copper_ingot", "R": "minecraft:redstone", "N": "minecraft:iron_nugget"}, 1),
    "wire_blue": (["CC", "CD"], {"C": "minecraft:copper_ingot", "D": "minecraft:blue_dye"}, 8),
    "wire_red": (["CC", "CD"], {"C": "minecraft:copper_ingot", "D": "minecraft:red_dye"}, 8),
    "wire_black": (["CC", "CD"], {"C": "minecraft:copper_ingot", "D": "minecraft:black_dye"}, 8),
    "wire_earth": (["CC", "YG"], {"C": "minecraft:copper_ingot", "Y": "minecraft:yellow_dye", "G": "minecraft:green_dye"}, 8),
    "wiring_tool": (["N N", " C ", "I I"], {"N": "minecraft:iron_nugget", "C": "minecraft:copper_ingot", "I": "minecraft:iron_ingot"}, 1),
}
for _c in ("red", "green", "yellow", "white", "blue"):
    RECIPES["lamp_" + _c] = (["P", "D", "I"], {"P": "minecraft:glass_pane", "D": "minecraft:%s_dye" % _c, "I": "minecraft:iron_ingot"}, 2)


# ------------------------------------------------------------------------------------------------ cable blocks
CABLES = {"control_cable": (3, "c", "u"), "power_cable": (4, "wblk", "k")}
DIRS = {"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}


def cables():
    for name, (t, arm, core) in CABLES.items():
        lo, hi = 8 - t / 2.0, 8 + t / 2.0
        write(os.path.join(A, "models", "block", "electrotech", name + "_core.json"), {"textures": textures(), "elements": [el(lo, lo, lo, hi, hi, hi, core)]})
        parts = [{"apply": {"model": "%s:block/electrotech/%s_core" % (M, name)}}]
        for d, (x, y, z) in DIRS.items():
            f = [lo, lo, lo]
            to = [hi, hi, hi]
            for i, v in enumerate((x, y, z)):
                if v < 0:
                    f[i] = 0
                if v > 0:
                    to[i] = 16
            write(os.path.join(A, "models", "block", "electrotech", "%s_arm_%s.json" % (name, d)), {"textures": textures(), "elements": [el(f[0], f[1], f[2], to[0], to[1], to[2], arm)]})
            parts.append({"when": {d: "true"}, "apply": {"model": "%s:block/electrotech/%s_arm_%s" % (M, name, d)}})
        write(os.path.join(A, "blockstates", "electrotech_%s.json" % name), {"multipart": parts})
        write(os.path.join(D, "loot_table", "blocks", "electrotech_%s.json" % name), {
            "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "%s:electrotech_%s" % (M, name)}],
                                                   "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
        write(os.path.join(A, "models", "item", "electrotech_%s.json" % name), {"parent": "minecraft:item/generated", "textures": {"layer0": "%s:item/electrotech/%s" % (M, name)}})
    from PIL import Image, ImageDraw
    d = os.path.join(A, "textures", "item", "electrotech")
    for name, (t, arm, core) in CABLES.items():
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        g = ImageDraw.Draw(im)
        for i in range(12):
            g.rectangle([2 + i, 12 - i - 1, 3 + i, 12 - i + 1], fill=PAL[arm] + (255,))
        g.rectangle([2, 11, 3, 13], fill=PAL[core] + (255,))
        g.rectangle([12, 1, 13, 3], fill=PAL[core] + (255,))
        im.save(os.path.join(d, name + ".png"))
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    g = ImageDraw.Draw(im)
    g.rectangle([3, 3, 12, 12], fill=PAL["b"] + (255,), outline=PAL["k"] + (255,))
    for i, mcol in enumerate(("lred", "lgrn", "lblu", "lyel")):
        g.rectangle([4 + 4 * (i % 2), 4 + 4 * (i // 2), 6 + 4 * (i % 2), 6 + 4 * (i // 2)], fill=PAL[mcol] + (255,))
    im.save(os.path.join(d, "configurator.png"))
    write(os.path.join(A, "models", "item", "electrotech_configurator.json"), {"parent": "minecraft:item/handheld", "textures": {"layer0": "%s:item/electrotech/configurator" % M}})


def recipes():
    for id_, (pat, key, n) in RECIPES.items():
        write(os.path.join(D, "recipe", "electrotech_%s.json" % id_), {
            "type": "minecraft:crafting_shaped", "category": "redstone", "pattern": pat,
            "key": {k: {"item": v} for k, v in key.items()}, "result": {"id": "%s:electrotech_%s" % (M, id_), "count": n}}
              | ({"neoforge:conditions": [{"type": "%s:electrotech_cable" % M, "cable": id_.split("_")[0]}]} if id_ in ("control_cable", "power_cable") else {}))


def tags():
    p = os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json")
    t = json.load(open(p))
    vals = [v for v in t["values"] if not v.startswith("%s:electrotech_" % M)]
    vals += ["%s:electrotech_%s" % (M, k) for k in KINDS]
    t["values"] = vals
    write(p, t)


if __name__ == "__main__":
    types = read_types()
    assert len(types) >= 28, len(types)
    palette_png()
    block_models()
    device_models(types)
    icons(types)
    cables()
    recipes()
    tags()
    print("electrotech assets: %d device types" % len(types))
