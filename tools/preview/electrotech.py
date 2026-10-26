# Nordlogix Automation - "hand-wired electrotechnics" module: design previews (isometric voxel renders, no game needed).
# Re-uses the Mekanism Diesel Generators preview toolkit (pack/src: textures.py render + build_faces, process.new, plant.settle).
# Colours: RAL 7035 light grey cabinets, orange galvanised mounting plates, DIN rails, slotted grey wire ducts.
# Authoring frame: u = left to right seen from the front, y = up, z = depth from the front (0) to the back, 1 unit = 1 px = 1/16 m.
# Usage:  nice -n 19 python3 electrotech.py [sheets] [scene] [only=<model>]       ASCII only.
import os, sys, math, shutil, tempfile

MDG = os.environ.get("MDG_SRC", "/home/user/MekanismDieselGenerators/pack/src")
sys.path.insert(0, MDG)
os.environ.setdefault("MEK_DIRS", "/tmp/claude-0/-home-user-MekanismDieselGenerators/e216ca6a-1b09-52f3-8313-1b18d5c65834/scratchpad/texd")
import genset
from genset import COL
import textures as TX
from process import new
from plant import settle
from PIL import Image, ImageDraw, ImageFont

OUT = os.environ.get("ET_OUT", "/home/user/minecraft-automation-/preview/electrotech")
PAL = {
    "ral": (198, 202, 200), "door": (212, 216, 214), "rald": (150, 156, 158), "plinth": (84, 90, 96), "plate": (226, 164, 50),
    "dinr": (200, 204, 208), "dslot": (70, 74, 80), "duct": (152, 158, 162), "ductl": (180, 186, 188), "ductd": (56, 60, 64),
    "a": (208, 210, 212), "b": (68, 72, 78), "k": (30, 32, 36), "w": (240, 240, 236), "r": (208, 38, 34), "g": (52, 190, 80),
    "y": (244, 196, 28), "o": (244, 150, 24), "u": (44, 112, 214), "s": (214, 220, 226), "t": (214, 214, 208), "n": (132, 136, 142),
    "h": (86, 112, 136), "H": (52, 68, 84), "e": (24, 60, 56), "E": (96, 214, 168), "G": (38, 96, 52), "R": (110, 36, 34),
    "m": (170, 112, 56), "c": (160, 166, 172), "x": (40, 42, 46), "v": (176, 206, 224), "q": (120, 124, 130),
    "wred": (204, 40, 36), "wblue": (36, 84, 210), "wblk": (36, 36, 40), "wbrn": (112, 70, 40), "wgrn": (50, 170, 60),
    "wyel": (240, 200, 30), "wwht": (230, 230, 226), "wgry": (150, 152, 156),
    "ste": (184, 190, 196), "sted": (146, 152, 158), "alu": (178, 184, 190), "chrome": (222, 228, 234), "tube": (40, 128, 230),
    "tank": (36, 92, 158), "mot": (108, 132, 162), "motd": (76, 94, 120), "floor": (132, 136, 138), "wall": (176, 174, 168),
    "brass": (196, 150, 56), "pane": (170, 206, 226), "lamp": (255, 255, 255), "cyl": (206, 210, 214), "oil": (214, 160, 40),
    "table": (150, 112, 70), "tabled": (116, 84, 50),
}
for k, v in PAL.items():
    COL[k] = v
    TX.PALS["mekanism"][k] = v
_ao = TX.ambient_occlusion


def _soft_ao(*a):
    return 0.45 + 0.55 * _ao(*a)


def _post(img, mat, part, w, h, base, fine):
    """Gentler Mekanism edge look: light top / left edge, darker bottom / right edge, no black outlines, no posterize."""
    if mat in ("screen", "e", "E") or w < 5 or h < 5:
        return img
    img[0, :] *= 0.9
    img[h - 1, :] *= 0.8
    img[:, 0] *= 0.92
    img[:, w - 1] *= 0.84
    if w > 4 and h > 4:
        img[1, 1:w - 1] *= 1.06
    return img


_occ = TX.occupancy


def _occ_flat(m):
    """Rotated parts (sloped panels) neither hide nor shade anything: the voxel occupancy test is wrong for thin tilted plates."""
    return _occ(dict(m, parts=[p for p in m["parts"] if not p["axis"]]))


TX.occupancy = _occ_flat
TX.ambient_occlusion = _soft_ao
TX.style_post = _post
LG = {c: c for c in "abkwrgyousthnHhcxvqEGRm"}                   # pixel-art legend: one char = the PAL colour of the same name
LG["e"] = "e"
LG["E"] = "E"


class Mdl:
    """Front-frame model builder (u right, y up, z back) with a 1 block margin left / right / front for open doors."""

    def __init__(s, wb, hb, db, mx=1, mz=1):
        s.m, _, _ = new([wb + 2 * mx, hb, db + 2 * mz])
        s.T, s.ox, s.oz, s.k, s.R = (wb + 2 * mx) * 16, mx * 16, mz * 16, 0, None

    def rot(s, axis, ang, pu, py, pz):
        s.R = (axis, ang, [s.T - (s.ox + pu), py, s.oz + pz])
        return s

    def norot(s):
        s.R = None

    def b(s, u0, y0, z0, u1, y1, z1, col, tag="p"):
        u0, u1 = sorted((u0, u1)); y0, y1 = sorted((y0, y1)); z0, z1 = sorted((z0, z1))
        if u1 - u0 < 1 or y1 - y0 < 1 or z1 - z0 < 1:
            return
        s.k += 1
        ax, an, pv = s.R if s.R else (None, 0, None)
        s.m["parts"].append(dict(group=tag, name="%s%d" % (tag, s.k), f=[s.T - s.ox - u1, y0, s.oz + z0],
                                 t=[s.T - s.ox - u0, y1, s.oz + z1], col=col, axis=ax, ang=an, pivot=pv))

    def px(s, u, y, z0, z1, rows, tag="px", flip=False):
        """Pixel art extruded from z0 to z1; rows top first, ' ' empty; merged into rectangles."""
        n = len(rows)
        cells = {}
        for i, r in enumerate(rows):
            j = 0
            while j < len(r):
                if r[j] == " ":
                    j += 1
                    continue
                k = j
                while k < len(r) and r[k] == r[j]:
                    k += 1
                cells[(i, j, k)] = r[j]
                j = k
        done = set()
        for (i, j, k), ch in sorted(cells.items()):
            if (i, j, k) in done:
                continue
            i2 = i
            while cells.get((i2 + 1, j, k)) == ch:
                i2 += 1
                done.add((i2, j, k))
            s.b(u + j, y + n - 1 - i2, z0, u + k, y + n - i, z1, LG.get(ch, ch), tag)

    def cyl(s, ax, c1, c2, r, a0, a1, col, tag="cy"):
        """Round-ish body (3 crossed boxes) along axis ax (u|y|z) between a0..a1; c1, c2 = centre on the other two axes."""
        a, c = max(1, round(.42 * r)), max(1, round(.8 * r))
        for (p, q) in ((a, r), (c, c), (r, a)):
            if ax == "u":
                s.b(a0, c1 - p, c2 - q, a1, c1 + p, c2 + q, col, tag)      # c1 = y, c2 = z
            elif ax == "y":
                s.b(c1 - p, a0, c2 - q, c1 + p, a1, c2 + q, col, tag)      # c1 = u, c2 = z
            else:
                s.b(c1 - p, c2 - q, a0, c1 + p, c2 + q, a1, col, tag)      # c1 = u, c2 = y


class C:
    """A device on a plate: origin (u, y) lower left, z = plate surface, depth d grows towards the viewer."""

    def __init__(s, M, u, y, z):
        s.M, s.u, s.y, s.z = M, u, y, z

    def b(s, u0, y0, d0, u1, y1, d1, col, tag="c"):
        s.M.b(s.u + u0, s.y + y0, s.z - d1, s.u + u1, s.y + y1, s.z - d0, col, tag)

    def px(s, u, y, d0, d1, rows, tag="c"):
        s.M.px(s.u + u, s.y + y, s.z - d1, s.z - d0, rows, tag)


# ------------------------------------------------------------------------------------------------ DIN-rail components
def terminal(c, rows):
    """Terminal block 2 px wide: rows = body chars top first, e.g. 'tttt' (grey), 'uuuu' (blue), 'ygyg' (earth)."""
    n = len(rows)
    c.px(0, 0, 0, 4, [ch * 2 for ch in rows], "term")
    c.px(0, 0, 4, 5, ["b "] + ["  "] * (n - 3) + [" k"] + ["  "], "term")


TERM = {"grey": "tttt", "blue": "uuuu", "pe": "ygyg", "black": "bbbb"}


def contactor(c, lit=False):
    """4 x 8: 3 power poles top and bottom, A1/A2 coil marks, indicator window."""
    c.px(0, 0, 0, 5, ["aaaa"] * 8, "k_body")
    c.px(0, 0, 5, 6, ["kkkk", "aaaa", "bwwb", "bbbb", "bnnb", "aaaa", "aoaa" if not lit else "agaa", "kkkk"], "k_face")
    c.px(1, 2, 6, 7, ["w", "w"], "k_lbl")


def aux_block(c):
    c.px(0, 0, 0, 5, ["oooo", "obbo", "oooo"], "k_aux")


def overload(c):
    """4 x 4 thermal overload relay."""
    c.px(0, 0, 0, 5, ["aaaa"] * 4, "ol")
    c.px(0, 0, 5, 6, ["kkkk", "bwnb", "bbur", "kkkk"], "ol_f")


def mcb(c, on=True):
    """4 x 8 motor circuit breaker with rotary knob."""
    c.px(0, 0, 0, 5, ["bbbb"] * 8, "q")
    c.px(0, 0, 5, 6, ["kkkk", "bwwb", "bbbb", "bbbb", "bbbb", "bnnb", "bbbb", "kkkk"], "q_f")
    c.px(1, 3, 6, 8, ["kk", "kk"], "q_knob")
    c.px(1 if on else 2, 3, 8, 9, ["g" if on else "r", "g" if on else "r"] if on else ["r", "r"], "q_mark")


def relay(c, lit=True):
    """3 x 6 interface relay with LED."""
    c.px(0, 0, 0, 5, ["aaa"] * 6, "ry")
    c.px(0, 0, 5, 6, ["kkk", "aga" if lit else "aGa", "bbb", "aaa", "bkb", "kkk"], "ry_f")
    if lit:
        c.px(1, 4, 6, 7, ["E"], "ry_led")


def timer(c):
    """4 x 6 timer relay with dial."""
    c.px(0, 0, 0, 5, ["aaaa"] * 6, "tm")
    c.px(0, 0, 5, 6, ["kkgk", "bwwb", "wkkw", "wkkw", "bwwb", "kkkk"], "tm_f")
    c.px(1, 2, 6, 7, ["kk", "kk"], "tm_dial")
    c.px(1, 3, 7, 8, ["w"], "tm_mark")


def fuse(c):
    """2 x 6 fuse holder, hinged lever."""
    c.px(0, 0, 0, 4, ["aa"] * 6, "fu")
    c.px(0, 0, 4, 5, ["kk", "aa", "bb", "aa", "oo", "kk"], "fu_f")


def psu(c):
    """8 x 8 24 V DC power supply."""
    c.px(0, 0, 0, 5, ["a" * 8] * 8, "ps")
    c.px(0, 0, 5, 6, ["kkkkkkkk", "aaaaaaaa", "abbbbbba", "abEEEEba", "abbbbbba", "aaugaaua", "aaaaaaaa", "kkkkkkkk"], "ps_f")


def softstart(c):
    """8 x 12 soft starter, display and 4 keys."""
    c.px(0, 0, 0, 6, ["a" * 8] * 12, "ss")
    c.px(0, 0, 6, 7, ["kkkkkkkk", "aaaaaaaa", "akkkkkka", "akeeeeka", "akeeeeka", "akkkkkka", "aaaaaaaa", "abababab",
                      "aubububa", "aaaaaaaa", "aaaaaaaa", "kkkkkkkk"], "ss_f")
    c.px(2, 7, 7, 8, ["E", "E"], "ss_txt")


def vfd(c):
    """8 x 14 frequency drive: keypad, display, vents."""
    c.px(0, 0, 0, 6, ["a" * 8] * 14, "vf")
    c.px(0, 0, 6, 7, ["kkkkkkkk", "aaaaaaaa", "abbbbbba", "abeEEeba", "abeeeeba", "abbbbbba", "aaaaaaaa", "agarauaa",
                      "aaaaaaaa", "abababab", "aaaaaaaa", "axxxxxxa", "axxxxxxa", "kkkkkkkk"], "vf_f")


def hrule(c, w):
    c.px(0, 0, 0, 1, ["x" * w], "sh")


def rail(M, u, y, w, z):
    """DIN rail (top-hat 35 mm): 3 px, slotted centre; z = plate surface."""
    M.b(u, y, z - 1, u + w, y + 1, z, "dinr", "rail")
    M.b(u, y + 1, z - 1, u + w, y + 2, z, "dslot", "rail")
    M.b(u, y + 2, z - 1, u + w, y + 3, z, "dinr", "rail")


def duct_h(M, u, y, w, h, z):
    """Slotted wire duct, horizontal: dark inner, teeth on the front, slots show wires."""
    M.b(u, y, z - 3, u + w, y + h, z, "ductd", "duct")
    M.b(u, y, z - 4, u + w, y + 1, z - 3, "duct", "duct")
    M.b(u, y + h - 1, z - 4, u + w, y + h, z - 3, "duct", "duct")
    for i in range(0, w - 1, 2):
        M.b(u + i, y + 1, z - 4, u + i + 1, y + h - 1, z - 3, "ductl", "duct")


def duct_v(M, u, y, w, h, z):
    M.b(u, y, z - 3, u + w, y + h, z, "ductd", "duct")
    M.b(u, y, z - 4, u + 1, y + h, z - 3, "duct", "duct")
    M.b(u + w - 1, y, z - 4, u + w, y + h, z - 3, "duct", "duct")
    for i in range(0, h - 1, 2):
        M.b(u + 1, y + i, z - 4, u + w - 1, y + i + 1, z - 3, "ductl", "duct")


def wire(M, col, pts, z, th=1):
    """Manhattan polyline of 1 px wires in the plane z-th..z (towards the viewer); col 'pe' = green-yellow stripes."""
    for (u0, y0), (u1, y1) in zip(pts[:-1], pts[1:]):
        ua, ub = sorted((u0, u1)); ya, yb = sorted((y0, y1))
        if ya == yb:
            yb = ya + th
            ub += th if ub == ua else 0
        else:
            ub = ua + th
        if col == "pe":
            horiz = (yb - ya) == th
            a0, a1 = (ua, ub) if horiz else (ya, yb)
            for i in range(a0, a1, 2):
                c_ = "wyel" if ((i - a0) // 2) % 2 == 0 else "wgrn"
                j = min(i + 2, a1)
                if horiz:
                    M.b(i, ya, z - th, j, yb, z, c_, "wire")
                else:
                    M.b(ua, i, z - th, ub, j, z, c_, "wire")
        else:
            M.b(ua, ya, z - th, ub, yb, z, col, "wire")


# ------------------------------------------------------------------------------------------------ enclosures
def shell(M, u0, w, h, d, p=2, col="ral", z0=0, plate=True):
    """Sheet-steel box without front: walls, top, bottom, back, plinth; mounting plate on the back. Front lip at z0+1."""
    M.b(u0, p, z0 + 1, u0 + 1, h, z0 + d, col, "body")
    M.b(u0 + w - 1, p, z0 + 1, u0 + w, h, z0 + d, col, "body")
    M.b(u0 + 1, h - 1, z0 + 1, u0 + w - 1, h, z0 + d, col, "body")
    M.b(u0 + 1, p, z0 + 1, u0 + w - 1, p + 1, z0 + d, col, "body")
    M.b(u0 + 1, p + 1, z0 + d - 1, u0 + w - 1, h - 1, z0 + d, col, "body")
    if p:
        M.b(u0 + 1, 0, z0 + 2, u0 + w - 1, p, z0 + d - 1, "plinth", "plinth")
    if plate:
        M.b(u0 + 1, p + 1, z0 + d - 2, u0 + w - 1, h - 1, z0 + d - 1, "plate", "plate")


def door(M, u0, w, y0, y1, z0=0, state="closed", hinge="L", handle=True, window=None, col="door", lock=True, louvre=False):
    """One door leaf. closed: slab with raised frame, hinges, lever handle; open: swung 90 degrees toward the viewer.
    window = (du0, dy0, du1, dy1) opening in leaf coordinates (pane drawn as pale glass)."""
    h = y1 - y0
    if state == "closed":
        def leaf(a0, b0, a1, b1, zz0, zz1, c=col):
            M.b(u0 + a0, y0 + b0, z0 + zz0, u0 + a1, y0 + b1, z0 + zz1, c, "door")
        if window:
            wu0, wy0, wu1, wy1 = window
            leaf(0, 0, wu0, h, 0, 1)
            leaf(wu1, 0, w, h, 0, 1)
            leaf(wu0, 0, wu1, wy0, 0, 1)
            leaf(wu0, wy1, wu1, h, 0, 1)
            M.b(u0 + wu0, y0 + wy0, z0 + 0, u0 + wu1, y0 + wy1, z0 + 1, "pane", "pane")
            for i in range(3):
                M.b(u0 + wu0 + 2 + 3 * i, y0 + wy1 - 3 - 3 * i, z0 - 1, u0 + wu0 + 4 + 3 * i, y0 + wy1 - 2 - 3 * i, z0, "w", "pane")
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
            M.b(hx, yy, z0, hx + 1, yy + 3, z0 + 1, "plinth", "hinge")
        if handle:
            gx = u0 + w - 6 if hinge == "L" else u0 + 3
            gy = y0 + h // 2 - (0 if window else 2)
            if window:
                gy = y0 + 4
            M.b(gx, gy, z0 - 2, gx + 3, gy + 8, z0 - 1, "b", "handle")
            M.b(gx + 1, gy + 1, z0 - 3, gx + 2, gy + 7, z0 - 2, "k", "handle")
            if lock:
                M.b(gx, gy + 9, z0 - 2, gx + 3, gy + 11, z0 - 1, "chrome", "lock")
                M.b(gx + 1, gy + 9, z0 - 3, gx + 2, gy + 10, z0 - 2, "k", "lock")
    else:                                                                   # open leaf, hinged left (or right)
        hu = u0 - 1 if hinge == "L" else u0 + w
        zz = z0 - w
        M.b(hu, y0, zz, hu + 1, y1, z0 + 1, col, "door")
        side = hu + 1 if hinge == "L" else hu - 1
        sd = 1 if hinge == "L" else -1
        M.b(min(side, side + sd), y0 + 1, zz + 1, max(side, side + sd), y1 - 1, zz + 2, col, "door")
        M.b(min(side, side + sd), y0 + 1, z0 - 2, max(side, side + sd), y1 - 1, z0 - 1, col, "door")
        M.b(min(side, side + sd), y0 + 1, zz + 2, max(side, side + sd), y0 + 2, z0 - 2, col, "door")
        M.b(min(side, side + sd), y1 - 2, zz + 2, max(side, side + sd), y1 - 1, z0 - 2, col, "door")
        # document pocket (white) on the inner face, schematic holder
        pu0, pu1 = (hu + 1, hu + 2) if hinge == "L" else (hu - 2, hu - 1)
        M.b(pu0, y0 + h // 2 - 4, zz + 5, pu1, y0 + h // 2 + 6, zz + 13, "w", "pocket")
        M.b(pu0, y0 + h // 2 - 4, zz + 5, pu1, y0 + h // 2 - 3, zz + 13, "wgry", "pocket")


def top_trim(M, u0, w, h, d, z0=0, kind="flat", col="ral"):
    if kind == "flat":
        M.b(u0, h, z0 + 1, u0 + w, h + 1, z0 + d + 0, "rald", "roof")


# ------------------------------------------------------------------------------------------------ inside a cabinet
def strip(M, U, y, zp, n, u0=2, kinds=None):
    """Terminal strip on its own rail: n terminals of 2 px, kinds cycle grey grey grey blue blue pe."""
    kinds = kinds or ["grey", "grey", "grey", "blue", "blue", "pe"]
    h = 4
    rail(M, U + u0, y + 1, 2 * n, zp)
    for i in range(n):
        terminal(C(M, U + u0 + 2 * i, y, zp), (TERM[kinds[i % len(kinds)]] * 2)[:h])


def base_rows(M, U, zp, w, nterm=None, mid=True):
    duct_h(M, U + 2, 28, w - 4, 3, zp)
    if mid:
        duct_h(M, U + 2, 9, w - 4, 3, zp)
    strip(M, U, 3, zp, nterm or (w - 4) // 2)


def stubs(M, U, zp, w, nterm=None):
    """Colour stubs of wires coming out of the ducts to the terminal strip (black power, blue control, earth)."""
    n = nterm or (w - 4) // 2
    for i in range(n):
        col = ["wblk", "wblk", "wblk", "wblue", "wblue", "pe"][i % 6]
        wire(M, col, [(U + 2 + 2 * i, 7), (U + 2 + 2 * i, 9)], zp - 3)


def lay_generic(M, U, zp, w=16, variant=0):
    base_rows(M, U, zp, w)
    stubs(M, U, zp, w)
    rail(M, U + 2, 21, w - 4, zp)
    mcb(C(M, U + 2, 18, zp))
    contactor(C(M, U + 6, 18, zp), lit=True)
    overload(C(M, U + 6, 14, zp))
    if w == 16:
        relay(C(M, U + 11, 20, zp))
        timer(C(M, U + 10, 14, zp))
    wire(M, "wblk", [(U + 3, 26), (U + 3, 28)], zp - 3)
    wire(M, "wblk", [(U + 4, 26), (U + 4, 28)], zp - 3)
    wire(M, "wblk", [(U + 5, 26), (U + 5, 28)], zp - 3)
    wire(M, "wblue", [(U + 9, 26), (U + 9, 28)], zp - 3)
    wire(M, "wblue", [(U + 12, 26), (U + 12, 28)], zp - 3)
    for k in (7, 8, 9):
        wire(M, "wblk", [(U + k, 12), (U + k, 14)], zp - 3)
    wire(M, "wblue", [(U + 11, 12), (U + 11, 14)], zp - 3)
    wire(M, "wred", [(U + 13, 12), (U + 13, 14)], zp - 3)
    wire(M, "pe", [(U + 2, 12), (U + 2, 14)], zp - 3)


def lay_wide(M, U, zp, w=32):
    """Wide cabinet: PSU, two relay banks, contactor with overload, fuses, timer, terminal strip and ducts."""
    base_rows(M, U, zp, w)
    stubs(M, U, zp, w, 12)
    rail(M, U + 2, 21, w - 4, zp)
    mcb(C(M, U + 2, 18, zp))
    contactor(C(M, U + 6, 18, zp), lit=True)
    contactor(C(M, U + 10, 18, zp))
    overload(C(M, U + 6, 14, zp))
    overload(C(M, U + 10, 14, zp))
    psu(C(M, U + 16, 18, zp))
    timer(C(M, U + 25, 18, zp))
    for i in range(2):
        fuse(C(M, U + 16 + 2 * i, 13, zp))
    for i in range(3):
        relay(C(M, U + 21 + 3 * i, 12 + 1, zp), lit=(i != 1))
    for k in (3, 4, 5, 7, 8, 9, 11, 12, 13):
        wire(M, "wblk", [(U + k, 26), (U + k, 28)], zp - 3)
    for k in (17, 19, 22, 26):
        wire(M, "wblue", [(U + k, 26), (U + k, 28)], zp - 3)
    wire(M, "wred", [(U + 18, 26), (U + 18, 28)], zp - 3)
    for k in (7, 8, 9, 11, 12, 13):
        wire(M, "wblk", [(U + k, 12), (U + k, 14)], zp - 3)
    wire(M, "pe", [(U + 27, 12), (U + 27, 14)], zp - 3)


def lay_dol(M, U, zp, w=16):
    """Direct on line: MCB, one contactor, overload under it, fuse for the control circuit."""
    base_rows(M, U, zp, w)
    stubs(M, U, zp, w)
    rail(M, U + 2, 21, w - 4, zp)
    mcb(C(M, U + 2, 18, zp))
    contactor(C(M, U + 7, 18, zp), lit=True)
    overload(C(M, U + 7, 14, zp))
    fuse(C(M, U + 12, 20, zp))
    for k in (3, 4, 5):
        wire(M, "wblk", [(U + k, 26), (U + k, 28)], zp - 3)
    wire(M, "wblue", [(U + 10, 26), (U + 10, 28)], zp - 3)
    wire(M, "wblue", [(U + 12, 26), (U + 12, 28)], zp - 3)
    for k in (8, 9, 10):
        wire(M, "wblk", [(U + k, 12), (U + k, 14)], zp - 3)


def lay_stardelta(M, U, zp, w=32):
    """Star-delta: line K1 (+ overload), delta K3, star K2, timer KT, MCB; star point jumper in red."""
    base_rows(M, U, zp, w)
    stubs(M, U, zp, w, 12)
    rail(M, U + 2, 21, w - 4, zp)
    mcb(C(M, U + 2, 18, zp))
    contactor(C(M, U + 8, 18, zp), lit=True)          # K1 line
    overload(C(M, U + 8, 14, zp))
    contactor(C(M, U + 13, 18, zp), lit=False)        # K3 delta
    contactor(C(M, U + 18, 18, zp), lit=True)         # K2 star
    timer(C(M, U + 24, 18, zp))
    relay(C(M, U + 24, 12, zp), lit=True)
    for k in (3, 4, 5, 9, 10, 11, 14, 15, 16, 19, 20, 21):
        wire(M, "wblk", [(U + k, 26), (U + k, 28)], zp - 3)
    # control wires (blue): coil bus across the top gap of K1, K3, K2 and the timer
    wire(M, "wblue", [(U + 12, 27), (U + 25, 27)], zp - 4)
    for k in (12, 17, 22, 25):
        wire(M, "wblue", [(U + k, 26), (U + k, 28)], zp - 4)
    # star point jumper (red) under K3 / K2
    wire(M, "wred", [(U + 14, 18), (U + 14, 16), (U + 20, 16), (U + 20, 18)], zp - 3)
    wire(M, "wred", [(U + 15, 18), (U + 15, 17), (U + 19, 17), (U + 19, 18)], zp - 4)
    for k in (9, 10, 11):
        wire(M, "wblk", [(U + k, 12), (U + k, 14)], zp - 3)


def lay_reversing(M, U, zp, w=32):
    """Reversing: forward K1 and reverse K2 side by side, amber mechanical interlock, phases swapped by red / black jumpers."""
    base_rows(M, U, zp, w)
    stubs(M, U, zp, w, 12)
    rail(M, U + 2, 21, w - 4, zp)
    mcb(C(M, U + 2, 18, zp))
    contactor(C(M, U + 8, 18, zp), lit=True)          # K1 forward
    contactor(C(M, U + 13, 18, zp), lit=False)        # K2 reverse
    c = C(M, U + 11, 22, zp)
    c.b(0, 0, 0, 6, 2, 7, "o", "ilock")                # mechanical interlock clip bridging K1 / K2
    overload(C(M, U + 8, 14, zp))
    overload(C(M, U + 13, 14, zp))
    relay(C(M, U + 18, 18, zp), lit=True)
    relay(C(M, U + 22, 18, zp), lit=False)
    fuse(C(M, U + 26, 20, zp))
    for k in (3, 4, 5, 9, 10, 11, 14, 15, 16):
        wire(M, "wblk", [(U + k, 26), (U + k, 28)], zp - 3)
    wire(M, "wblue", [(U + 19, 26), (U + 19, 28)], zp - 3)
    wire(M, "wblue", [(U + 23, 26), (U + 23, 28)], zp - 3)
    # phase swap between K1 and K2 outputs (two crossed jumpers)
    wire(M, "wblk", [(U + 9, 14), (U + 9, 13), (U + 15, 13), (U + 15, 14)], zp - 3)
    wire(M, "wred", [(U + 10, 14), (U + 10, 12), (U + 14, 12), (U + 14, 14)], zp - 4)


def lay_soft(M, U, zp, w=16):
    base_rows(M, U, zp, w)
    stubs(M, U, zp, w)
    rail(M, U + 2, 21, w - 4, zp)
    softstart(C(M, U + 2, 14, zp))
    relay(C(M, U + 11, 18, zp), lit=True)
    for k in (3, 5, 7):
        wire(M, "wblk", [(U + k, 26), (U + k, 28)], zp - 3)
    wire(M, "wblue", [(U + 12, 24), (U + 12, 28)], zp - 3)
    for k in (3, 5, 7):
        wire(M, "wblk", [(U + k, 12), (U + k, 14)], zp - 3)
    wire(M, "wblue", [(U + 9, 12), (U + 9, 14)], zp - 3)


def lay_vfd(M, U, zp, w=16):
    base_rows(M, U, zp, w)
    stubs(M, U, zp, w)
    rail(M, U + 2, 21, w - 4, zp)
    vfd(C(M, U + 2, 13, zp))
    fuse(C(M, U + 12, 20, zp))
    for k in (3, 5, 7):
        wire(M, "wblk", [(U + k, 27), (U + k, 28)], zp - 3)
    wire(M, "wblue", [(U + 12, 26), (U + 12, 28)], zp - 3)
    for k in (3, 5, 7):
        wire(M, "wblk", [(U + k, 12), (U + k, 13)], zp - 3)
    wire(M, "pe", [(U + 11, 12), (U + 11, 13)], zp - 3)


def lay_wallbox(M, U, zp, w=14, y0=2):
    """Small wall box: one rail, a relay and a few terminals."""
    rail(M, U + 2, y0 + 3, w - 4, zp)
    relay(C(M, U + 2, y0 + 2, zp))
    for i, k in enumerate(("grey", "grey", "blue", "pe")):
        terminal(C(M, U + 6 + 2 * i, y0 + 2, zp), (TERM[k] * 2)[:5])
    wire(M, "wblue", [(U + 3, y0 + 8), (U + 3, y0 + 9)], zp - 3)
    wire(M, "wblk", [(U + 7, y0 + 7), (U + 7, y0 + 10)], zp - 3)
    wire(M, "pe", [(U + 13, y0 + 7), (U + 13, y0 + 10)], zp - 3) if w > 14 else None


def cabinet(M, u0, w, h, d, nd=1, state="closed", layout=None, p=2, z0=0, window=False, louvre=False, col="ral", roof=True):
    """Floor / wall cabinet: shell + plate, optional layout (inside), doors (nd leaves) closed or open."""
    shell(M, u0, w, h, d, p, col, z0)
    if state in ("open", "none") and layout:
        layout(M, u0, z0 + d - 2, w)
    elif layout:
        pass
    lw = w // nd
    for i in range(nd if state != "none" else 0):
        hinge = "L" if (nd == 1 or i == 0) else "R"
        win = (3, 5, lw - 3, h - p - 5) if window else None
        door(M, u0 + i * lw, lw, p, h, z0, state, hinge, handle=(nd == 1 or i == nd - 1), window=win, louvre=louvre and not window,
             col="door" if col == "ral" else col)




class Off:
    """Same drawing API as Mdl, shifted by (u, y, z): lets every builder be placed anywhere (scenes)."""

    def __init__(s, M, u=0, y=0, z=0):
        s.M, s.u, s.y, s.z = M, u, y, z

    def b(s, u0, y0, z0, u1, y1, z1, col, tag="p"):
        s.M.b(s.u + u0, s.y + y0, s.z + z0, s.u + u1, s.y + y1, s.z + z1, col, tag)

    def px(s, u, y, z0, z1, rows, tag="px"):
        s.M.px(s.u + u, s.y + y, s.z + z0, s.z + z1, rows, tag)

    def cyl(s, ax, c1, c2, r, a0, a1, col, tag="cy"):
        if ax == "u":
            s.M.cyl(ax, s.y + c1, s.z + c2, r, s.u + a0, s.u + a1, col, tag)
        elif ax == "y":
            s.M.cyl(ax, s.u + c1, s.z + c2, r, s.y + a0, s.y + a1, col, tag)
        else:
            s.M.cyl(ax, s.u + c1, s.y + c2, r, s.z + a0, s.z + a1, col, tag)

    def lab(s, text, u, y, z):
        s.M.lab(text, s.u + u, s.y + y, s.z + z)

    def rot(s, axis, ang, pu, py, pz):
        return s.M.rot(axis, ang, s.u + pu, s.y + py, s.z + pz)

    def norot(s):
        s.M.norot()


def _lab(s, text, u, y, z):
    s.labels.append((text, (u, y, z)))


Mdl.lab = _lab
_old_init = Mdl.__init__


def _init(s, *a, **k):
    _old_init(s, *a, **k)
    s.labels = []


Mdl.__init__ = _init


# ------------------------------------------------------------------------------------------------ enclosure models
REG = {}
CAP = {}


def model(title, sub=""):
    def deco(fn):
        REG[fn.__name__] = fn
        CAP[fn.__name__] = (title, sub)
        return fn
    return deco


def wall(M, u0, u1, y1, z, t=2):
    M.b(u0, 0, z, u1, y1, z + t, "wall", "wall")


@model("Wall box 1 x 1 (closed)", "hinged door, lever lock; a few terminals and a relay inside")
def wallbox_closed():
    M = Mdl(1, 1, 1)
    wall(M, -8, 24, 16, 14)
    cabinet(M, 1, 14, 15, 6, 1, "closed", lay_wallbox, p=0, z0=8)
    return M


@model("Wall box 1 x 1 (open)", "DIN rail, relay with LED, terminal blocks (grey, blue, green-yellow)")
def wallbox_open():
    M = Mdl(1, 1, 1)
    wall(M, -8, 24, 16, 14)
    cabinet(M, 1, 14, 15, 6, 1, "open", lay_wallbox, p=0, z0=8)
    M.lab("relay", 3, 9, 8)
    M.lab("terminals", 10, 6, 8)
    return M


def lay_wallcab(M, U, zp, w=16):
    strip(M, U, 2, zp, 6, 2, ["grey", "grey", "grey", "blue", "blue", "pe"])
    rail(M, U + 2, 9, w - 4, zp)
    psu(C(M, U + 2, 8, zp))
    relay(C(M, U + 11, 9, zp), lit=True)
    for k in (3, 5, 7):
        wire(M, "wblk", [(U + k, 6), (U + k, 8)], zp - 3)
    wire(M, "wblue", [(U + 11, 6), (U + 11, 9)], zp - 3)
    wire(M, "pe", [(U + 13, 6), (U + 13, 9)], zp - 3)


@model("Wall cabinet 1 x 1 x 0.5 (window door)", "pale window, quarter-turn lock; the PSU and relays are visible from outside")
def wallcab_closed():
    M = Mdl(1, 1, 2)
    wall(M, -8, 24, 16, 32)
    cabinet(M, 0, 16, 16, 8, 1, "closed", lay_wallcab, p=0, z0=24, window=True)
    return M


@model("Wall cabinet 1 x 1 x 0.5 (open)", "24 V power supply, relay, terminal strip on a mounting plate")
def wallcab_open():
    M = Mdl(1, 1, 2)
    wall(M, -8, 24, 16, 32)
    cabinet(M, 0, 16, 16, 8, 1, "open", lay_wallcab, p=0, z0=24, window=True)
    M.lab("24 V PSU", 6, 11, 24)
    return M


@model("Floor cabinet 1 x 2 x 1 (closed)", "single door, framed panel, lever handle and lock, plinth, hinges")
def floor_closed():
    M = Mdl(1, 2, 1)
    cabinet(M, 0, 16, 32, 16, 1, "closed", lay_generic)
    return M


@model("Floor cabinet 1 x 2 x 1 (open)", "2 DIN rails, wire ducts, terminal strip at the bottom, wires in blue / black / red / earth")
def floor_open():
    M = Mdl(1, 2, 1)
    cabinet(M, 0, 16, 32, 16, 1, "open", lay_generic)
    M.lab("wire duct", 12, 29, 14)
    M.lab("motor breaker", 4, 22, 14)
    M.lab("contactor", 8, 22, 14)
    M.lab("overload", 8, 15, 14)
    M.lab("timer relay", 12, 16, 14)
    M.lab("terminal strip", 8, 5, 14)
    return M


@model("Double-door floor cabinet 2 x 2 x 1 (closed)", "two leaves, handle on the meeting edge, louvres, plinth")
def dbl_closed():
    M = Mdl(2, 2, 1)
    cabinet(M, 0, 32, 32, 16, 2, "closed", lay_wide, louvre=True)
    return M


@model("Double-door floor cabinet 2 x 2 x 1 (open)", "PSU, relays, two contactors with overloads, fuses, timer; ducts and terminals")
def dbl_open():
    M = Mdl(2, 2, 1)
    cabinet(M, 0, 32, 32, 16, 2, "open", lay_wide)
    return M


@model("Cabinet suite 3 x 2 x 1 (closed)", "three bays joined: plain, window door, louvred door; bay plates")
def suite_closed():
    M = Mdl(3, 2, 1)
    for i in range(3):
        cabinet(M, 16 * i, 16, 32, 16, 1, "closed", lay_generic, window=(i == 1), louvre=(i == 2))
        M.b(16 * i + 4, 27, -1, 16 * i + 12, 29, 0, "w", "label")
    return M


@model("Cabinet suite 3 x 2 x 1 (bay 2 open)", "motor starter bay open; neighbouring bays stay closed")
def suite_open():
    M = Mdl(3, 2, 1)
    cabinet(M, 0, 16, 32, 16, 1, "closed", lay_generic)
    cabinet(M, 16, 16, 32, 16, 1, "open", lay_dol)
    cabinet(M, 32, 16, 32, 16, 1, "closed", lay_generic, louvre=True)
    for i in (0, 2):
        M.b(16 * i + 4, 27, -1, 16 * i + 12, 29, 0, "w", "label")
    return M


def lay_stainless(M, U, zp, w=16):
    lay_dol(M, U, zp, w)


@model("Stainless outdoor cabinet 1 x 2 x 1 (closed)", "stainless steel, rain roof, hasp with padlock, gland plate")
def stainless_closed():
    M = Mdl(1, 3, 1)
    o = Off(M, 0, 0, 0)
    stainless(o, "closed")
    return M


@model("Stainless outdoor cabinet 1 x 2 x 1 (open)", "same starter inside; the hood keeps rain off the opening")
def stainless_open():
    M = Mdl(1, 3, 1)
    stainless(Off(M, 0, 0, 0), "open")
    return M


def stainless(o, state):
    cabinet(o, 0, 16, 29, 16, 1, state, lay_stainless, col="ste")
    # rain hood: sloped sheet with overhang, side cheeks
    o.rot("x", -22.5, 8, 30, -3)
    o.b(-2, 30, -3, 18, 31, 19, "sted", "roof")
    o.b(-2, 31, 18, 18, 32, 19, "ste", "roof")
    o.norot()
    for z in range(0, 16, 2):
        h_ = 30 + int(0.41 * (z + 3)) - 1
        o.b(-1, 29, z, 0, h_, z + 2, "sted", "roof")
        o.b(16, 29, z, 17, h_, z + 2, "sted", "roof")
    if state == "closed":
        o.b(13, 12, -3, 15, 18, -2, "chrome", "hasp")
        o.b(12, 5, -4, 15, 9, -2, "y", "padlock")
        o.b(13, 9, -4, 14, 12, -3, "chrome", "padlock")
    o.b(2, 0, 1, 14, 2, 15, "sted", "plinth")
    o.lab("rain hood", 8, 36, 8) if hasattr(o, "lab") else None


# ------------------------------------------------------------------------------------------------ front-panel devices
OCT = {5: [" ccc ", "ccccc", "ccccc", "ccccc", " ccc "], 6: [" cccc ", "cccccc", "cccccc", "cccccc", "cccccc", " cccc "],
       8: [" cccccc ", "cccccccc", "cccccccc", "cccccccc", "cccccccc", "cccccccc", "cccccccc", " cccccc "], 4: [" cc ", "cccc", "cccc", " cc "],
       3: ["ccc", "ccc", "ccc"], 2: ["cc", "cc"]}


def oct_(n, ch):
    return [r.replace("c", ch) for r in OCT[n]]


def pushbutton(o, u, y, zf, col, lit=False):
    """5 x 5 chrome bezel, 3 x 3 button."""
    o.px(u, y, zf - 1, zf, oct_(5, "s"), "pb_ring")
    o.px(u + 1, y + 1, zf - 3, zf - 1, oct_(3, col), "pb_cap")


def lamp(o, u, y, zf, col, lit=True):
    o.px(u, y, zf - 1, zf, oct_(5, "b"), "pl_ring")
    o.px(u + 1, y + 1, zf - 2, zf - 1, oct_(3, col), "pl_lens")
    if lit:
        o.px(u + 2, y + 2, zf - 3, zf - 2, ["E" if col == "g" else "w"], "pl_glow")


def estop(o, u, y, zf, big=8):
    """Red mushroom head on a yellow collar."""
    o.px(u, y, zf - 1, zf, oct_(big, "y"), "es_collar")
    o.px(u + 1, y + 1, zf - 2, zf - 1, oct_(big - 2, "b"), "es_ring")
    o.px(u + 1, y + 1, zf - 3, zf - 2, oct_(big - 2, "r"), "es_head")
    o.px(u + 2, y + 2, zf - 4, zf - 3, oct_(big - 4, "r"), "es_top")


def selector(o, u, y, zf, three=True):
    """Selector switch: chrome bezel, black knob with a lever; 3 positions get a middle mark on the plate."""
    o.px(u, y, zf - 1, zf, oct_(5, "s"), "sel_ring")
    o.px(u + 1, y + 1, zf - 2, zf - 1, oct_(3, "k"), "sel_base")
    o.px(u + 2, y + 1, zf - 4, zf - 2, ["k", "k", "k"], "sel_lever")
    o.px(u, y - 1, zf - 1, zf, ["w", " ", "w", " ", "w"] if three else ["w", " ", " ", " ", "w"], "sel_marks")


def keyswitch(o, u, y, zf):
    o.px(u, y, zf - 1, zf, oct_(5, "s"), "key_ring")
    o.px(u + 1, y + 1, zf - 2, zf - 1, oct_(3, "k"), "key_lock")
    o.px(u + 2, y + 1, zf - 4, zf - 2, ["y", "y", "y"], "key_blade")
    o.px(u + 1, y + 3, zf - 5, zf - 4, ["yyy"], "key_head")


def ammeter(o, u, y, zf):
    o.px(u, y, zf - 1, zf, ["k" * 6] * 6, "am_bezel")
    o.px(u + 1, y + 1, zf - 2, zf - 1, ["wwww", "wwrw", "wrww", "kkkk"], "am_face")


def plate(o, u, y, zf, n=3):
    o.px(u, y, zf - 1, zf, ["w" * n], "label")


def box_wall(o, u0, u1, y0, y1, zf, d, col="ral"):
    """Wall-mounted box: front at zf, depth d, with a darker rim."""
    o.b(u0, y0, zf, u1, y1, zf + d, col, "box")
    o.b(u0, y0, zf - 1, u1, y0 + 1, zf, "rald", "rim")
    o.b(u0, y1 - 1, zf - 1, u1, y1, zf, "rald", "rim")
    o.b(u0, y0 + 1, zf - 1, u0 + 1, y1 - 1, zf, "rald", "rim")
    o.b(u1 - 1, y0 + 1, zf - 1, u1, y1 - 1, zf, "rald", "rim")
    for (a, b_) in ((u0 + 2, y0 + 2), (u1 - 3, y0 + 2), (u0 + 2, y1 - 3), (u1 - 3, y1 - 3)):
        o.b(a, b_, zf - 2, a + 1, b_ + 1, zf - 1, "chrome", "screw")


def pb_station(o, wallz=14):
    """Pushbutton station 14 x 16 x 5: start (green), stop (red), emergency stop."""
    zf = wallz - 5
    box_wall(o, 1, 15, 0, 16, zf, 5)
    pushbutton(o, 3, 10, zf, "g")
    pushbutton(o, 9, 10, zf, "r")
    estop(o, 4, 1, zf - 1)


@model("Pushbutton station 1 x 1", "wall box: green START, red STOP, red mushroom E-STOP on a yellow collar")
def pbstation():
    M = Mdl(1, 1, 1)
    wall(M, -8, 24, 16, 14)
    pb_station(Off(M))
    M.lab("START", 5, 12, 6)
    M.lab("STOP", 11, 12, 6)
    M.lab("E-STOP", 8, 5, 4)
    return M


def ctrl_panel(o, wallz=14):
    """Control panel 3 x 1: 4 pilot lamps, key switch, door ammeter, start / stop / reset, 2 selectors, E-stop."""
    zf = wallz - 5
    box_wall(o, 0, 48, 0, 16, zf, 5)
    for i, c in enumerate("grow"):
        lamp(o, 3 + 6 * i, 10, zf, c, lit=(c in "gw"))
    keyswitch(o, 28, 10, zf)
    ammeter(o, 36, 9, zf)
    pushbutton(o, 3, 3, zf, "g")
    pushbutton(o, 9, 3, zf, "r")
    selector(o, 15, 3, zf, True)
    selector(o, 21, 3, zf, False)
    pushbutton(o, 28, 3, zf, "u")
    estop(o, 36, 0, zf - 1, 8)
    o.lab("pilot lamps", 12, 12, zf - 3)
    o.lab("key switch", 30, 12, zf - 5)
    o.lab("ammeter", 38, 12, zf - 2)
    o.lab("3-pos selector", 17, 5, zf - 4)
    o.lab("E-STOP", 40, 4, zf - 5)


@model("Control panel 3 x 1", "pilot lamps (green, red, amber, white), key switch, door ammeter, start / stop / reset, 2- and 3-position selectors, E-stop")
def ctrlpanel():
    M = Mdl(3, 1, 1)
    wall(M, -8, 56, 16, 14)
    o = Off(M)
    ctrl_panel(o)
    return M


# ------------------------------------------------------------------------------------------------ control desk
def desk(o, state="closed"):
    """Operator desk / pulpit 2 x 2 x 1: lower cabinet with two doors, 45 degree sloped panel (screen, lamps, buttons), back riser."""
    o.b(1, 0, 1, 31, 2, 15, "plinth", "plinth")
    o.b(0, 2, 1, 32, 16, 16, "ral", "body")
    for i in range(2):
        door(o, 16 * i, 16, 2, 16, 0, "closed" if state == "closed" else "open", "L" if i == 0 else "R", handle=(i == 1),
             louvre=False)
    o.b(0, 16, 10, 32, 26, 16, "ral", "riser")
    o.b(0, 26, 9, 32, 27, 16, "rald", "riser")
    for i in range(9):                                                  # side cheeks under the slope
        o.b(0, 16, 2 + i, 2, 17 + i, 3 + i, "ral", "cheek")
        o.b(30, 16, 2 + i, 32, 17 + i, 3 + i, "ral", "cheek")
    o.rot("x", 45, 0, 16, 2)
    o.b(1, 16, 2, 31, 30, 3, "rald", "slope")
    zf = 2
    o.b(8, 22, zf - 1, 26, 30, zf, "k", "bezel")
    o.b(9, 23, zf - 1, 25, 29, zf, "e", "screen")
    o.px(10, 26, zf - 1, zf, ["EEEEE EEEEE", "E E EEEEEEE", "EEEEE E E E"][:3], "scr_txt")
    lamp(o, 2, 25, zf, "g")
    lamp(o, 27, 25, zf, "o", lit=False)
    estop(o, 2, 17, zf, 6)
    pushbutton(o, 9, 17, zf, "g")
    pushbutton(o, 14, 17, zf, "r")
    selector(o, 19, 17, zf, True)
    keyswitch(o, 27, 18, zf)
    o.norot()


@model("Control desk (pulpit) 2 x 2 x 1", "operator console: 45 degree sloped panel with screen, lamps, start / stop, selector, key, E-stop; lockable doors below")
def desk_closed():
    M = Mdl(2, 2, 1)
    desk(Off(M))
    return M


# ------------------------------------------------------------------------------------------------ motor and its terminal box
def motor(o, tb="closed", cz=8):
    """Induction motor along u (shaft left), cast terminal box on top: closed with lid, or open with the 6 posts and star links."""
    cy = 8
    o.b(8, 0, cz - 7, 22, 3, cz + 7, "motd", "feet")
    o.b(7, 2, cz - 7, 9, 4, cz + 7, "motd", "feet")
    o.b(21, 2, cz - 7, 23, 4, cz + 7, "motd", "feet")
    o.b(0, cy - 1, cz - 1, 4, cy + 1, cz + 1, "chrome", "shaft")
    o.cyl("u", cy, cz, 5, 3, 6, "motd", "shield")
    o.cyl("u", cy, cz, 6, 6, 25, "mot", "stator")
    for u in (8, 11, 14, 17, 20):
        o.cyl("u", cy, cz, 7, u, u + 1, "motd", "fin")
    o.cyl("u", cy, cz, 5, 25, 30, "b", "fan")
    for i in (0, 2, 4):
        o.b(26 + i, cy - 4, cz - 6, 27 + i, cy + 4, cz - 5, "x", "grille")
    o.b(12, 4, cz - 7, 16, 7, cz - 6, "chrome", "nameplate")
    o.b(13, 5, cz - 7, 15, 6, cz - 6 + 0, "k", "nameplate")
    # terminal box
    o.b(11, 14, cz - 4, 21, 15, cz + 6, "motd", "tb")
    for (a, b_, c_, d_) in ((11, cz - 4, 21, cz - 3), (11, cz + 5, 21, cz + 6), (11, cz - 3, 12, cz + 5), (20, cz - 3, 21, cz + 5)):
        o.b(a, 15, b_, c_, 19, d_, "motd", "tb")
    if tb == "closed":
        o.b(10, 19, cz - 5, 22, 20, cz + 7, "mot", "lid")
        for (a, b_) in ((11, cz - 4), (20, cz - 4), (11, cz + 6), (20, cz + 6)):
            o.b(a, 20, b_, a + 1, 21, b_ + 1, "chrome", "screw")
    else:
        o.b(12, 15, cz - 3, 20, 16, cz + 5, "q", "board")
        for k in range(3):
            for zz in (cz - 1, cz + 3):
                o.b(13 + 3 * k, 16, zz, 15 + 3 * k, 18, zz + 2, "brass", "post")
        o.b(12, 18, cz - 1, 20, 19, cz + 1, "brass", "link")                 # star point link W2 U2 V2
        for k in range(3):
            o.b(13 + 3 * k, 18, cz + 3, 15 + 3 * k, 19, cz + 5, "chrome", "nut")
            o.b(13 + 3 * k, 16, cz + 5, 15 + 3 * k, 17, cz + 7, "wblk", "lug")
    o.b(14, 15, cz + 6, 18, 19, cz + 8, "b", "gland")
    o.b(15, 16, cz + 8, 17, 18, cz + 12, "wblk", "cable")


@model("Motor terminal box (closed)", "cast terminal box with lid and cable gland on a W22 style motor")
def motor_closed():
    M = Mdl(2, 2, 1)
    motor(Off(M), "closed")
    M.lab("terminal box", 16, 19, 8)
    return M


@model("Motor terminal box (open)", "6 posts: U1 V1 W1 / W2 U2 V2; brass link bar = star connection, 3 cable lugs")
def motor_open():
    M = Mdl(2, 2, 1)
    motor(Off(M), "open")
    M.lab("star link", 16, 19, 8)
    return M


# ------------------------------------------------------------------------------------------------ component display and starters
def lay_components(M, U, zp, w=32):
    # R1: PSU, motor breaker, timer, relay, fuse holders
    rail(M, U + 2, 23, w - 4, zp)
    psu(C(M, U + 2, 21, zp))
    mcb(C(M, U + 11, 21, zp))
    timer(C(M, U + 16, 21, zp))
    relay(C(M, U + 21, 21, zp), lit=True)
    fuse(C(M, U + 25, 21, zp))
    fuse(C(M, U + 27, 21, zp))
    # R2: contactor + overload, contactor with aux block, soft starter, VFD
    rail(M, U + 2, 12, w - 4, zp)
    contactor(C(M, U + 2, 10, zp), lit=True)
    overload(C(M, U + 2, 6, zp))
    contactor(C(M, U + 7, 10, zp))
    softstart(C(M, U + 12, 6, zp))
    vfd(C(M, U + 21, 6, zp))
    # R3: terminal strip, all kinds
    strip(M, U, 1, zp, 14, 2, ["grey", "grey", "grey", "blue", "blue", "pe", "black"])


@model("DIN-rail components", "R1: 24 V PSU, motor breaker, timer relay, relay with LED, fuse holders - R2: contactor + overload, contactor, soft starter, drive - R3: terminals")
def components():
    M = Mdl(2, 2, 1)
    cabinet(M, 0, 32, 32, 16, 1, "none", lay_components, p=0)
    zp = 14
    for t, u, y in (("24 V PSU", 6, 29), ("motor breaker", 13, 29), ("timer relay", 18, 27), ("relay + LED", 22, 27),
                    ("fuse holders", 27, 27), ("contactor", 4, 19), ("overload", 4, 6), ("soft starter", 16, 18),
                    ("frequency drive", 25, 20), ("terminal blocks", 14, 4)):
        M.lab(t, u, y, zp - 5)
    return M


def starter(name, w, layout, labels):
    M = Mdl(w // 16, 2, 1)
    cabinet(M, 0, w, 32, 16, 1, "none", layout)
    for t, u, y in labels:
        M.lab(t, u, y, 10)
    return M


@model("Starter: direct on line (DOL)", "motor breaker + 1 contactor + overload relay; the simplest starter, 1 x 2 x 1 cabinet")
def st_dol():
    return starter("dol", 16, lay_dol, [("Q1 motor breaker", 4, 24), ("K1 contactor", 9, 24), ("F2 overload", 9, 15), ("terminals", 8, 5)])


@model("Starter: star-delta", "line K1 + overload, delta K3, star K2, timer KT; star point jumper in red")
def st_stardelta():
    return starter("sd", 32, lay_stardelta, [("Q1", 4, 24), ("K1 line", 10, 24), ("K3 delta", 15, 24), ("K2 star", 20, 24), ("KT timer", 26, 24),
                                           ("star jumper", 17, 16)])


@model("Starter: reversing", "forward K1 and reverse K2 with a mechanical interlock clip (amber) and swapped phases")
def st_reversing():
    return starter("rev", 32, lay_reversing, [("Q1", 4, 24), ("K1 forward", 10, 24), ("K2 reverse", 14, 24), ("interlock", 12, 25),
                                              ("phase swap", 12, 13)])


@model("Starter: soft starter", "compact unit with display and keys, relay for the bypass / run signal")
def st_soft():
    return starter("soft", 16, lay_soft, [("soft starter", 6, 22), ("relay", 12, 22), ("terminals", 8, 5)])


@model("Starter: variable frequency drive", "unit with keypad and display; breaker upstream, fuse for the control voltage")
def st_vfd():
    return starter("vfd", 16, lay_vfd, [("VFD", 6, 22), ("fuse", 13, 24), ("terminals", 8, 5)])


# ------------------------------------------------------------------------------------------------ build + render
SCR = os.environ.get("ET_TMP", "/tmp/claude-0/-home-user-MekanismDieselGenerators/e216ca6a-1b09-52f3-8313-1b18d5c65834/scratchpad/et_tmp")
BG = (214, 222, 232)
FB = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FR = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
_MODELS = {}


def build(names):
    mods = {}
    for n in names:
        M = REG[n]()
        _MODELS[n] = M
        mods[n] = M.m                                   # no settle(): it grows 3-box cylinders; no coplanar clean-up needed here
    shutil.rmtree(SCR, ignore_errors=True)
    os.makedirs(SCR, exist_ok=True)
    cwd = os.getcwd()
    os.chdir(SCR)
    try:
        D = TX.build("mekanism", mods, tag="et", out_root=SCR)
    finally:
        os.chdir(cwd)
    return mods, D


def quads(mods, D, items):
    q = []
    for name, off in items:
        fa, at = D[name]
        q += TX.face_quads(mods[name], fa, at, off)
    return q


def projector(qs, yaw, pitch, W, H, top=40):
    cy_, sy_ = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
    cp, sp = math.cos(math.radians(pitch)), math.sin(math.radians(pitch))

    def view(v):
        v = TX.np.asarray(v, float)
        x, y, z = v[..., 0], v[..., 1], v[..., 2]
        x, z = x * cy_ - z * sy_, x * sy_ + z * cy_
        y, z = y * cp - z * sp, y * sp + z * cp
        return TX.np.stack([x, y, z], -1)
    vis = [view(q[0]) for q in qs if view(q[1])[2] < -1e-6]
    allp = TX.np.concatenate(vis)
    S = min((W - 120) / TX.np.ptp(allp[:, 0]), (H - top - 50) / TX.np.ptp(allp[:, 1]))
    cx, cy = (allp[:, 0].max() + allp[:, 0].min()) / 2, (allp[:, 1].max() + allp[:, 1].min()) / 2

    def pr(p):
        v = view(p)
        return (W / 2 - (v[0] - cx) * S, (top + H) / 2 - (v[1] - cy) * S, S)
    return pr


def callouts(im, pts, W):
    """pts: [(text, (x, y))]; texts stacked in a left and a right column with leader lines."""
    d = ImageDraw.Draw(im)
    f = ImageFont.truetype(FB, int(24 + W / 200))
    left = sorted([p for p in pts if p[1][0] < W / 2], key=lambda p: p[1][1])
    right = sorted([p for p in pts if p[1][0] >= W / 2], key=lambda p: p[1][1])
    for col, side in ((left, 0), (right, 1)):
        y_prev = -999
        for t, (x, y) in col:
            tw = d.textlength(t, font=f)
            ty = max(y - 14, y_prev + f.size + 14)
            y_prev = ty
            bx0 = 14 if side == 0 else W - 14 - tw - 16
            box = [bx0, ty, bx0 + tw + 16, ty + f.size + 10]
            ex = box[2] if side == 0 else box[0]
            d.line([ex, ty + f.size // 2 + 5, x, y], fill=(30, 30, 30), width=2)
            d.ellipse([x - 5, y - 5, x + 5, y + 5], fill=(255, 210, 40), outline=(30, 30, 30), width=2)
            d.rectangle(box, fill=(255, 255, 255), outline=(30, 30, 30), width=2)
            d.text((box[0] + 8, ty + 3), t, fill=(20, 20, 20), font=f)


def shot(mods, D, name, yaw, pitch, W=1400, H=1100, labels=False, focus=None, items=None):
    M = _MODELS[name]
    items = items or [(name, [0, 0, 0])]
    qs = quads(mods, D, items)
    im = TX.render(qs, yaw, pitch, W=W, H=H, top_margin=40, bg=BG)
    pr = projector(qs, yaw, pitch, W, H)

    def world(u, y, z):
        return (M.T - M.ox - u, y, M.oz + z)
    if focus:
        (u0, y0, z0), (u1, y1, z1) = focus
        ps = [pr(world(u, y, z))[:2] for u in (u0, u1) for y in (y0, y1) for z in (z0, z1)]
        xs, ys = [p[0] for p in ps], [p[1] for p in ps]
        pad = 90
        box = (max(0, int(min(xs) - pad)), max(0, int(min(ys) - pad)), min(W, int(max(xs) + pad)), min(H, int(max(ys) + pad)))
        if labels:
            pts = [(t, pr(world(*p))[:2]) for t, p in M.labels]
            callouts(im, pts, W)
        return im.crop(box)
    if labels and M.labels:
        callouts(im, [(t, pr(world(*p))[:2]) for t, p in M.labels], W)
    return trim(im)


def trim(im, pad=36):
    """Crop the flat background around the picture."""
    import numpy as np
    a = np.asarray(im.convert("RGB")).astype(int)
    m = (np.abs(a - np.array(BG)).sum(-1) > 12)
    ys, xs = np.where(m)
    return im.crop((max(0, xs.min() - pad), max(0, ys.min() - pad), min(im.width, xs.max() + pad), min(im.height, ys.max() + pad)))


def headed(im, title, sub=""):
    w, h = im.size
    out = Image.new("RGB", (w, h + 96), (236, 240, 244))
    out.paste(im, (0, 96))
    d = ImageDraw.Draw(out)
    d.text((28, 16), title, fill=(20, 24, 30), font=ImageFont.truetype(FB, 34))
    d.text((28, 60), sub, fill=(80, 86, 94), font=ImageFont.truetype(FR, 21))
    return out


def sheet(path, heading, tiles, cols=3, W=2600, th=700):
    """tiles: [(img, title, sub)] -> contact sheet, image scaled into each tile, caption below."""
    tw = W // cols
    rows = (len(tiles) + cols - 1) // cols
    cap = 92
    S = Image.new("RGB", (W, 86 + rows * (th + cap)), (22, 26, 32))
    d = ImageDraw.Draw(S)
    d.text((28, 20), heading, fill=(240, 242, 245), font=ImageFont.truetype(FB, 42))
    fb, fr = ImageFont.truetype(FB, 25), ImageFont.truetype(FR, 19)
    for i, (im, t, sub) in enumerate(tiles):
        x, y = (i % cols) * tw, 86 + (i // cols) * (th + cap)
        im = im.copy()
        im.thumbnail((tw - 12, th - 8), Image.LANCZOS)
        S.paste(im, (x + 6 + (tw - 12 - im.width) // 2, y + 4))
        d.text((x + 14, y + th + 2), t, fill=(255, 255, 255), font=fb)
        words, line, ly = sub.split(" "), "", y + th + 34
        for wd in words:
            if d.textlength(line + wd, font=fr) > tw - 28:
                d.text((x + 14, ly), line, fill=(170, 180, 192), font=fr)
                line, ly = "", ly + 23
            line += wd + " "
        d.text((x + 14, ly), line, fill=(170, 180, 192), font=fr)
    S.save(path, optimize=True)
    return S


# ------------------------------------------------------------------------------------------------ wires and tools
def spool(o, u, y, z, col):
    """Wire spool: 8 px discs, 6 px drum of coloured insulation. col 'pe' = green-yellow stripes."""
    o.cyl("y", u, z, 4, y, y + 1, "n", "spool")
    if col == "pe":
        for i in range(4):
            o.cyl("y", u, z, 3, y + 1 + i, y + 2 + i, "wyel" if i % 2 == 0 else "wgrn", "wirecoil")
    else:
        o.cyl("y", u, z, 3, y + 1, y + 5, col, "wirecoil")
    o.cyl("y", u, z, 4, y + 5, y + 6, "n", "spool")


def wires_tools(o):
    o.b(0, 0, 0, 32, 1, 16, "tabled", "table")
    o.b(0, 1, 0, 32, 2, 16, "table", "table")
    for i, c in enumerate(("wblue", "wred", "wblk", "pe")):
        spool(o, 4 + 8 * i, 2, 11, c)
        cc = c if c != "pe" else "wyel"
        o.b(4 + 8 * i - 1, 2, 5, 4 + 8 * i, 3, 7, cc, "wireend")
        o.b(4 + 8 * i - 1, 2, 3, 4 + 8 * i, 3, 5, "wgrn" if c == "pe" else cc, "wireend")
    # side cutter: chrome jaws, red handles with black grips
    o.b(1, 2, 1, 5, 4, 3, "chrome", "cutter")
    o.b(1, 2, 4, 5, 4, 6, "chrome", "cutter")
    o.b(4, 4, 2, 5, 5, 5, "b", "cutter")
    o.b(5, 2, 1, 10, 4, 3, "r", "cutter")
    o.b(5, 2, 4, 10, 4, 6, "r", "cutter")
    o.b(10, 2, 1, 15, 4, 3, "k", "grip")
    o.b(10, 2, 4, 15, 4, 6, "k", "grip")
    # crimping pliers: black die head, yellow handles
    o.b(17, 2, 1, 22, 5, 6, "b", "crimper")
    o.b(18, 5, 2, 21, 6, 5, "chrome", "crimper")
    o.b(19, 2, 2, 20, 5, 5, "k", "crimper")
    o.b(22, 2, 1, 26, 4, 3, "y", "crimper")
    o.b(22, 2, 4, 26, 4, 6, "y", "crimper")
    o.b(26, 2, 1, 31, 4, 3, "k", "grip")
    o.b(26, 2, 4, 31, 4, 6, "k", "grip")
    o.lab("wire cutter", 8, 4, 2)
    o.lab("crimper", 25, 4, 2)
    o.lab("blue 24 V", 4, 8, 11)
    o.lab("black power", 20, 8, 11)


@model("Wires and hand tools", "spools: blue 24 V control, red, black power, green-yellow earth; wire cutter and crimping pliers (tool items)")
def wiretools():
    M = Mdl(2, 1, 1)
    wires_tools(Off(M))
    return M


# ------------------------------------------------------------------------------------------------ handheld HMI
HMI_ROWS = ["HHhhhhhhhhHH", "HhHHHHHHHHhH", "hkHeeeeeeHkh", "hkHeEEEEeHkh", "hhHeeeeeeHhh", "hkHeEEeEeHkh", "hkHeeeeeeHkh",
            "hhHHHHHHHHhh", "hhhhhhhhhhhh", "hhkwkwkwkwhh", "hhhhhhhhhhhh", "hhhghhrhuhhh", "HhhhhhhhhhhH", "HHhhhhhhhhHH"]


def hmi(o, u, y, z, back=True):
    """Handheld HMI (Mobile Panel style): 12 x 14 x 3 grey-blue body, 6 x 4 screen, side and function keys, E-stop on top."""
    o.b(u, y, z, u + 12, y + 14, z + 3, "h", "hmi")
    o.px(u, y, z - 1, z, HMI_ROWS, "hmi_f")
    o.b(u + 12, y + 6, z, u + 14, y + 10, z + 3, "k", "enable")                 # enabling switch on the right edge
    o.b(u + 1, y + 14, z, u + 5, y + 15, z + 3, "y", "es_collar")
    o.b(u, y + 15, z - 1, u + 6, y + 17, z + 4, "r", "es_head")
    if back:
        o.b(u + 2, y + 3, z + 3, u + 4, y + 12, z + 4, "b", "strap")
        o.b(u + 8, y + 3, z + 3, u + 10, y + 12, z + 4, "b", "strap")


def dock(o, u, y, zf):
    """Wall access point for the handheld: grey box, round socket with blue ring, status LEDs, label strip."""
    o.b(u, y, zf, u + 10, y + 12, zf + 4, "ral", "box")
    rows = ["aaaaaaaaaa", "aagaaoaara", "aaaaaaaaaa", "aaassssaaa", "aasssssssa", "aasssssssa", "aasssssssa", "aasssssssa", "aaassssaaa",
            "aaaaaaaaaa", "awwwwwwwwa", "aaaaaaaaaa"]
    o.px(u, y, zf - 1, zf, rows, "dock_f")
    o.px(u + 2, y + 3, zf - 2, zf - 1, [" uuuu ", "ukkkku", "ukwkku", "ukkwku", "ukkkku", " uuuu "], "socket")
    o.b(u + 1, y + 11, zf - 1, u + 9, y + 12, zf, "rald", "rim")
    o.b(u + 1, y, zf - 1, u + 9, y + 1, zf, "rald", "rim")


def plug_cable(o, u0, y0, u1, y1, z):
    """Coiled cable from (u0, y0) to (u1, y1): zig-zag along u then up."""
    n = int((u1 - u0) / 2)
    for i in range(n):
        o.b(u0 + 2 * i, y0 + (i % 2), z, u0 + 2 * i + 3, y0 + (i % 2) + 1, z + 1, "k", "cable")
    o.b(u1 - 1, y0, z, u1 + 1, y1, z + 1, "k", "cable")


@model("Handheld HMI", "grey-blue Mobile Panel style: screen, function keys, side keys, enabling switch, yellow/red E-stop on top, straps at the back")
def hmi_handheld():
    M = Mdl(1, 2, 1)
    o = Off(M)
    o.b(2, 0, 7, 14, 1, 14, "rald", "stand")
    o.rot("x", 22.5, 0, 1, 5)
    hmi(o, 2, 1, 5)
    o.norot()
    o.b(5, 0, 12, 11, 4, 14, "rald", "stand")
    M.lab("screen", 8, 11, 4)
    M.lab("E-STOP", 5, 19, 5)
    M.lab("function keys", 8, 6, 4)
    return M


@model("HMI wall access point", "junction box with a round multi-pin socket (blue ring), link / warning / alarm LEDs and label strip")
def hmi_dock():
    M = Mdl(1, 1, 1)
    wall(M, -8, 24, 16, 14)
    dock(Off(M), 3, 2, 10)
    return M


@model("HMI set on the wall", "handheld hung on its holder (cable coiled) next to the wall access point")
def hmi_set():
    M = Mdl(2, 1, 1)
    wall(M, -8, 40, 16, 14)
    o = Off(M)
    o.b(3, 1, 10, 15, 2, 14, "rald", "holder")
    o.b(2, 1, 10, 3, 14, 14, "rald", "holder")
    o.b(15, 1, 10, 16, 14, 14, "rald", "holder")
    hmi(o, 3, 2, 8, back=False)
    dock(o, 20, 2, 10)
    plug_cable(o, 9, 1, 25, 7, 6)
    o.b(23, 6, 5, 27, 10, 8, "k", "plug")
    o.lab("handheld", 8, 10, 7)
    o.lab("access point", 25, 11, 9)
    return M


# ------------------------------------------------------------------------------------------------ pneumatics
GAUGE = ["kkkk", "kwwk", "kwrk", "kkkk"]


def compressor(o):
    """Piston compressor on a horizontal receiver: pump head with fins, motor and belt guard on top, gauge, pressure switch, drain."""
    o.b(4, 0, 2, 10, 2, 14, "motd", "foot")
    o.b(22, 0, 2, 28, 2, 14, "motd", "foot")
    o.cyl("u", 9, 8, 7, 3, 29, "tank", "receiver")
    o.cyl("u", 9, 8, 6, 1, 3, "tank", "dome")
    o.cyl("u", 9, 8, 6, 29, 31, "tank", "dome")
    o.b(14, 8, 0, 19, 10, 1, "w", "nameplate")
    o.cyl("y", 10, 8, 4, 16, 26, "alu", "pump")
    for y in (18, 20, 22, 24):
        o.cyl("y", 10, 8, 5, y, y + 1, "alu", "pumpfin")
    o.cyl("y", 10, 8, 2, 26, 28, "k", "filter")
    o.b(18, 16, 5, 28, 18, 11, "motd", "motorbase")
    o.cyl("u", 22, 8, 4, 18, 28, "mot", "motor")
    o.cyl("u", 22, 8, 3, 28, 30, "b", "fan")
    o.b(12, 19, 5, 19, 27, 11, "rald", "beltguard")
    o.b(1, 16, 5, 6, 20, 11, "a", "switch")
    o.px(1, 16, 4, 5, GAUGE, "gauge")
    o.b(15, 0, 3, 17, 2, 5, "brass", "drain")
    o.b(31, 7, 6, 33, 11, 10, "brass", "valve")
    o.b(33, 8, 7, 36, 10, 9, "tube", "outlet")
    o.lab("receiver tank", 20, 6, 0)
    o.lab("pump head", 10, 24, 5)
    o.lab("motor", 24, 25, 5)
    o.lab("pressure gauge", 3, 18, 3)


@model("Compressor with receiver", "piston pump + motor with belt guard on a 2 x 2 block receiver: gauge, pressure switch, drain, outlet valve")
def pneu_compressor():
    M = Mdl(2, 2, 1)
    compressor(Off(M))
    return M


def frl(o, flow=1):
    """Filter - regulator - lubricator with gauge; clear bowl, adjusting knob, amber oil bowl; blue tubes in and out."""
    o.b(-1, 9, 12, 16, 14, 14, "rald", "mount")
    for i in range(3):
        ux = 5 * i
        o.b(ux, 9, 4, ux + 5, 14, 12, "alu", "head")
        if i == 0:                                                      # filter
            o.cyl("y", ux + 2, 8, 2, 1, 9, "v", "bowl")
            o.b(ux + 1, 0, 7, ux + 3, 1, 9, "brass", "drain")
            o.b(ux + 1, 14, 6, ux + 4, 15, 10, "sted", "cap")
        elif i == 1:                                                    # regulator
            o.b(ux, 14, 5, ux + 5, 15, 11, "k", "knobring")
            o.b(ux + 1, 15, 6, ux + 4, 18, 10, "u", "knob")
            o.px(ux, 10, 3, 4, GAUGE, "gauge")
            o.cyl("y", ux + 2, 8, 2, 4, 9, "sted", "bonnet")
        else:                                                           # lubricator
            o.cyl("y", ux + 2, 8, 2, 1, 9, "oil", "bowl")
            o.b(ux + 1, 14, 6, ux + 4, 16, 10, "v", "sight")
    o.b(-5, 10, 7, 0, 12, 9, "tube", "tube_in")
    o.b(15, 10, 7, 20, 12, 9, "tube", "tube_out")
    o.lab("filter", 2, 5, 6)
    o.lab("regulator + gauge", 7, 12, 3)
    o.lab("lubricator", 12, 5, 6)


@model("FRL unit (filter - regulator - lubricator)", "1 block: clear filter bowl, pressure regulator with gauge and blue knob, amber oil bowl; push-in tubes")
def pneu_frl():
    M = Mdl(1, 2, 1)
    frl(Off(M))
    return M


def valves(o, side=-1):
    """Valve island: 5/2 double solenoid, 3/2 single solenoid with spring, 5/2 single, on a manifold; LED coils, blue tubes out."""
    o.b(0, 0, 13, 32, 18, 15, "rald", "backplate")
    o.b(0, 2, 5, 32, 6, 13, "alu", "manifold")
    o.b(-4, 3, 8, 0, 5, 10, "tube", "tube_p")
    o.b(31, 3, 7, 33, 5, 11, "brass", "silencer")
    spec = [(2, "d"), (14, "s3"), (24, "s")]
    for ux, kind in spec:
        if kind == "d":                                                 # 5/2 double solenoid
            o.b(ux, 6, 6, ux + 3, 15, 12, "k", "coil")
            o.b(ux + 3, 6, 5, ux + 8, 13, 13, "alu", "valve")
            o.b(ux + 8, 6, 6, ux + 11, 15, 12, "k", "coil")
            o.px(ux + 1, 11, 5, 6, ["E"], "led")
            o.px(ux + 9, 11, 5, 6, ["E"], "led")
            o.b(ux + 1, 15, 7, ux + 3, 17, 11, "b", "plug")
            o.b(ux + 9, 15, 7, ux + 11, 17, 11, "b", "plug")
        elif kind == "s3":                                              # 3/2 single solenoid, spring return
            o.b(ux, 6, 6, ux + 3, 15, 12, "k", "coil")
            o.b(ux + 3, 6, 5, ux + 7, 13, 13, "alu", "valve")
            o.b(ux + 7, 6, 6, ux + 9, 12, 12, "n", "spring")
            o.px(ux + 1, 11, 5, 6, ["g"], "led")
            o.b(ux + 1, 15, 7, ux + 3, 17, 11, "b", "plug")
        else:                                                           # 5/2 single
            o.b(ux, 6, 6, ux + 3, 15, 12, "k", "coil")
            o.b(ux + 3, 6, 5, ux + 7, 13, 13, "alu", "valve")
            o.px(ux + 1, 11, 5, 6, ["E"], "led")
            o.b(ux + 1, 15, 7, ux + 3, 17, 11, "b", "plug")
    ports = [5, 8, 17, 27, 29]
    for i, pu in enumerate(ports):
        yl = 18 + 3 * i
        o.b(pu, 13, 7, pu + 2, yl, 9, "tube", "riser")
        o.b(-6, yl, 7, pu + 2, yl + 2, 9, "tube", "run")
    o.lab("5/2 double solenoid", 7, 10, 5)
    o.lab("3/2 spring return", 17, 8, 5)
    o.lab("manifold", 22, 4, 5)
    o.lab("solenoid coil + LED", 4, 12, 5)


@model("Solenoid valve island", "5/2 (two coils) and 3/2 (spring) solenoid valves on a manifold, LED coils, plug connectors, blue pneumatic tubes")
def pneu_valves():
    M = Mdl(2, 2, 1)
    valves(Off(M))
    return M


def cylinder(o, ext, y=8, z=8, led_rear=None, led_front=None):
    """Double-acting cylinder, 33 px retracted / 47 px extended: eyes, caps, barrel, chrome rod, reed sensors, blue tubes."""
    rod = 18 if ext else 4
    o.b(0, y - 3, z - 3, 3, y + 3, z + 3, "b", "eye")
    o.b(1, y - 4, z - 1, 2, y + 4, z + 1, "k", "pin")
    o.cyl("u", y, z, 5, 3, 5, "b", "cap")
    o.cyl("u", y, z, 4, 5, 23, "cyl", "barrel")
    o.cyl("u", y, z, 5, 23, 25, "b", "cap")
    o.b(25, y - 1, z - 1, 25 + rod, y + 1, z + 1, "chrome", "rod")
    o.b(25 + rod, y - 3, z - 3, 29 + rod, y + 3, z + 3, "b", "eye")
    o.b(26 + rod, y - 4, z - 1, 27 + rod, y + 4, z + 1, "k", "pin")
    for (su, on) in ((7, not ext), (18, ext)):                          # reed sensors on the barrel
        o.b(su, y - 2, z - 6, su + 5, y + 2, z - 4, "k", "reed")
        o.px(su + 2, y, z - 7, z - 6, ["E" if on else "R"], "reed_led")
        o.b(su + 4, y - 5, z - 6, su + 5, y - 2, z - 5, "wblk", "reed_cable")
    o.b(3, y + 5, z - 2, 5, y + 7, z, "tube", "port")
    o.b(3, y + 6, z - 2, 36, y + 8, z, "tube", "tube")
    o.b(23, y + 5, z + 1, 25, y + 7, z + 3, "tube", "port")
    o.b(23, y + 6, z + 1, 36, y + 8, z + 3, "tube", "tube")


@model("Double-acting cylinders (retracted / extended)", "bottom: retracted, rear reed sensor lit - top: extended, front reed sensor lit; blue tubes on both ports")
def pneu_cylinders():
    M = Mdl(3, 2, 1)
    o = Off(M)
    cylinder(Off(M, 0, 0, 0), False, y=8)
    cylinder(Off(M, 0, 16, 0), True, y=8)
    M.lab("retracted", 14, 8, 2)
    M.lab("extended", 30, 24, 2)
    M.lab("reed sensor", 9, 10, 2)
    M.lab("chrome rod", 28, 24, 8)
    return M


@model("Limit switch and reed sensor", "left: reed sensor with LED on a cylinder barrel - right: roller-lever limit switch on a bracket, cable gland")
def pneu_limit():
    M = Mdl(2, 2, 1)
    o = Off(M)
    o.b(0, 5, 5, 3, 11, 11, "b", "eye")
    o.cyl("u", 8, 8, 5, 3, 5, "b", "cap")
    o.cyl("u", 8, 8, 4, 5, 15, "cyl", "barrel")
    o.b(7, 6, 2, 12, 10, 4, "k", "reed")
    o.px(9, 8, 1, 2, ["E"], "reed_led")
    o.b(11, 3, 2, 12, 6, 3, "wblk", "reed_cable")
    o.b(18, 0, 4, 30, 2, 12, "rald", "bracket")
    o.b(21, 2, 5, 27, 10, 11, "b", "switch")
    o.b(21, 10, 5, 27, 14, 11, "a", "head")
    o.px(22, 4, 4, 5, ["yyyy"], "label")
    o.b(27, 5, 7, 31, 6, 8, "wblk", "cable")
    o.rot("z", 22.5, 24, 14, 8)
    o.b(23, 14, 7, 25, 23, 9, "k", "lever")
    o.b(21, 21, 6, 27, 26, 10, "k", "roller")
    o.b(23, 23, 5, 25, 24, 6, "n", "hub")
    o.norot()
    M.lab("reed sensor", 9, 8, 1)
    M.lab("roller lever", 28, 20, 6)
    M.lab("limit switch", 24, 6, 4)
    return M


# ------------------------------------------------------------------------------------------------ the scene
@model("Scene: star-delta starter, pushbutton station, motor", "")
def scene():
    M = Mdl(7, 3, 2)
    M.b(-10, 0, -8, 118, 1, 34, "floor", "floor")
    cab = Off(M, 8, 1, 6)
    cabinet(cab, 0, 32, 32, 16, 1, "open", lay_stardelta)
    # pushbutton station on a pedestal
    M.b(52, 1, 7, 64, 2, 15, "plinth", "base")
    M.b(55, 2, 9, 61, 13, 14, "rald", "pedestal")
    pb_station(Off(M, 50, 13, 0))
    # motor with its terminal box
    motor(Off(M, 74, 1, 4), "closed")
    # power cable (black) from the cabinet gland to the motor terminal box, control cable (grey) to the station
    for a in ((40, 1, 15, 44, 3, 17), (42, 1, 15, 44, 3, 24), (42, 1, 22, 91, 3, 24), (89, 3, 22, 91, 19, 24)):
        M.b(a[0], a[1], a[2], a[3], a[4], a[5], "wblk", "cable")
    M.b(44, 1, 18, 58, 2, 19, "wgry", "cable")
    M.b(57, 1, 14, 58, 14, 15, "wgry", "cable")
    M.b(57, 1, 14, 58, 2, 19, "wgry", "cable")
    M.lab("star-delta starter (wired)", 16, 24, 8)
    M.lab("pushbutton station", 58, 26, 9)
    M.lab("motor + terminal box", 90, 20, 8)
    M.lab("power cable", 66, 3, 23)
    M.lab("DIN-rail components", 36, 15, 11)
    return M


# ------------------------------------------------------------------------------------------------ views and sheets
VIEWS = {}      # file key -> (model, yaw, pitch, W, H, labels, focus)


def V(key, name, yaw, pitch, W=1400, H=1100, labels=False, focus=None):
    VIEWS[key] = (name, yaw, pitch, W, H, labels, focus)


def fo(u0, y0, u1, y1, z=10):
    return ((u0, y0, z), (u1, y1, z))


V("wallbox_closed", "wallbox_closed", -28, -18)
V("wallbox_open", "wallbox_open", 12, -12, labels=True)
V("wallcab_closed", "wallcab_closed", -28, -18)
V("wallcab_open", "wallcab_open", 12, -12, labels=True)
V("floor_closed", "floor_closed", -30, -16)
V("floor_open", "floor_open", 12, -10, labels=True)
V("floor_open_close", "floor_open", 4, -6, W=2200, H=1700, labels=True, focus=fo(0, 3, 16, 32, 10))
V("dbl_closed", "dbl_closed", -28, -16)
V("dbl_open", "dbl_open", 12, -12)
V("suite_closed", "suite_closed", -26, -14)
V("suite_open", "suite_open", 14, -12)
V("stainless_closed", "stainless_closed", -30, -18)
V("stainless_open", "stainless_open", 14, -14)
V("desk_34", "desk_closed", -28, -22)
V("desk_close", "desk_closed", -10, -34, W=2200, H=1700, focus=((0, 15, 2), (32, 28, 12)))
V("motor_closed", "motor_closed", -35, -26)
V("motor_open", "motor_open", -30, -42, labels=True)
V("components", "components", 8, -8, W=1600, H=1300, labels=True)
V("components_top", "components", 4, -4, W=2600, H=2000, focus=fo(0, 18, 32, 32, 11))
V("components_mid", "components", 4, -4, W=2600, H=2000, focus=fo(0, 3, 32, 22, 11))
V("components_term", "components", 4, -10, W=2600, H=2000, focus=fo(0, 0, 32, 8, 11))
V("wiretools", "wiretools", -22, -28, labels=True)
V("pbstation", "pbstation", -28, -18, labels=True)
V("pbstation_front", "pbstation", -4, -6, W=1800, H=1400)
V("ctrlpanel", "ctrlpanel", -24, -22, W=1800, H=1200, labels=True)
V("ctrlpanel_front", "ctrlpanel", -3, -6, W=2400, H=1200)
V("st_dol", "st_dol", 8, -8, W=1100, H=1100, labels=True)
V("st_stardelta", "st_stardelta", 8, -8, W=1500, H=1100, labels=True)
V("st_reversing", "st_reversing", 8, -8, W=1500, H=1100, labels=True)
V("st_soft", "st_soft", 8, -8, W=1100, H=1100, labels=True)
V("st_vfd", "st_vfd", 8, -8, W=1100, H=1100, labels=True)
V("st_stardelta_close", "st_stardelta", 2, -4, W=2600, H=2000, focus=fo(0, 3, 32, 31, 11))
V("pneu_compressor", "pneu_compressor", -30, -24, labels=True)
V("pneu_frl", "pneu_frl", -26, -22, labels=True)
V("pneu_valves", "pneu_valves", -26, -22, labels=True)
V("pneu_valves_front", "pneu_valves", -4, -4, W=1800, H=1500, labels=True)
V("pneu_cylinders", "pneu_cylinders", -28, -22, labels=True)
V("pneu_limit", "pneu_limit", -26, -22, labels=True)
V("hmi_front", "hmi_handheld", -22, -18, labels=True)
V("hmi_flat", "hmi_handheld", -2, -4, W=1500, H=1500)
V("hmi_back", "hmi_handheld", 155, -20)
V("hmi_dock", "hmi_dock", -26, -18)
V("hmi_set", "hmi_set", -22, -16, W=1800, H=1200, labels=True)
V("scene", "scene", 16, -24, W=2600, H=1500, labels=True)

SHEETS = [
    ("sheet_1_cabinets", "Hand-wired electrotechnics - enclosure family (1 block = 1 m, RAL 7035)",
     ["wallbox_closed", "wallbox_open", "wallcab_closed", "wallcab_open", "floor_closed", "floor_open", "dbl_closed", "dbl_open",
      "suite_closed", "suite_open", "stainless_closed", "stainless_open"]),
    ("sheet_2_desk_motor_parts", "Control desk, motor terminal box, DIN-rail components, wires and tools, panels",
     ["desk_34", "desk_close", "motor_closed", "motor_open", "components", "components_top", "components_mid", "components_term",
      "wiretools", "pbstation", "ctrlpanel", "ctrlpanel_front"]),
    ("sheet_3_starters", "Hand-wired motor starters (cabinet layouts)",
     ["st_dol", "st_stardelta", "st_reversing", "st_soft", "st_vfd", "st_stardelta_close"]),
    ("sheet_4_pneumatics", "Industrial pneumatics",
     ["pneu_compressor", "pneu_frl", "pneu_valves", "pneu_valves_front", "pneu_cylinders", "pneu_limit"]),
    ("sheet_5_hmi", "Handheld HMI and wall access point",
     ["hmi_front", "hmi_flat", "hmi_back", "hmi_dock", "hmi_set"]),
]
EXTRA = {"pneu_valves_front": ("Solenoid valve island - front", "coils with LEDs, bodies, manifold with supply (P) and exhaust silencer"),
         "hmi_flat": ("Handheld HMI - front", "screen, side keys, function keys, start / stop / ack keys"),
         "desk_close": ("Control desk - sloped panel close-up", "screen, lamps, E-stop, start / stop, 3-position selector, key switch"),
         "components_top": ("DIN components - upper rail", "24 V PSU, motor breaker, timer relay, relay with LED, 2 fuse holders"),
         "components_mid": ("DIN components - middle rail", "contactor + overload, contactor, soft starter, frequency drive"),
         "components_term": ("DIN components - terminal strip", "grey, blue, green-yellow (PE) and black terminal blocks"),
         "floor_open_close": ("Floor cabinet - inside, close-up", "wires run out of the ducts to the devices"),
         "pbstation_front": ("Pushbutton station - front", ""), "ctrlpanel_front": ("Control panel - front", ""),
         "st_stardelta_close": ("Star-delta starter - close-up", "K1 line + overload, K3 delta, K2 star, timer; coil bus (blue) and star jumper (red)"),
         "hmi_back": ("Handheld HMI - back", "grips / straps"), "desk_34": ("Control desk (pulpit) 2 x 2 x 1", "45 degree sloped panel, lockable doors"),
         "scene": ("Scene: star-delta starter, pushbutton station, motor", "")}
MODEL_OF = {k: v[0] for k, v in VIEWS.items()}


def caption(key):
    if key in EXTRA:
        return EXTRA[key]
    n = VIEWS[key][0]
    return CAP[n]


def render_all(keys, mods, D):
    out = {}
    for k in keys:
        n, yaw, pit, W, H, lab, foc = VIEWS[k]
        im = shot(mods, D, n, yaw, pit, W=W, H=H, labels=lab, focus=foc)
        t, sub = caption(k)
        out[k] = im
        headed(im, t, sub).save("%s/%s.png" % (OUT, k), optimize=True)
        print(k, im.size)
    return out


def main(args):
    os.makedirs(OUT, exist_ok=True)
    only = [a[5:] for a in args if a.startswith("only=")]
    keys = only[0].split(",") if only else list(VIEWS)
    names = sorted({VIEWS[k][0] for k in keys})
    mods, D = build(names)
    ims = render_all(keys, mods, D)
    if not only:
        for fn, heading, ks in SHEETS:
            sheet("%s/%s.png" % (OUT, fn), heading, [(ims[k],) + caption(k) for k in ks])
            print(fn)
    shutil.rmtree(SCR, ignore_errors=True)


if __name__ == "__main__":
    main(sys.argv[1:])
