# Nordlogix Automation - "robotics" module: design previews (isometric voxel renders, no game needed).
# Industrial robots (3 sizes), cobot, end effectors, controller + teach pendant, safety cell, scenes.
# Generic design: industrial orange with an "NX" mark, grey / white cobot with blue rings. No real brand names or logos.
# Re-uses tools/preview/electrotech.py (voxel builder Mdl / Off, renderer, sheets) which re-uses MekanismDieselGenerators/pack/src.
# Authoring frame like electrotech: u = left to right seen from the front, y = up, z = depth (0 = front), 1 unit = 1 px = 1/16 m.
# Usage:  nice -n 19 python3 robots.py [only=<view,view>]       ASCII only.
import os, sys, math, shutil
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import electrotech as ET
from electrotech import Mdl, Off, REG, CAP, COL, TX, Image, ImageDraw, ImageFont

OUT = os.environ.get("RB_OUT", "/home/user/minecraft-automation-/preview/robots")
EXTRA_PAL = {
    "ind": (238, 126, 20), "indd": (190, 92, 14), "indl": (252, 160, 56), "cobw": (232, 234, 236), "cobg": (154, 160, 168),
    "cobb": (36, 108, 222), "belt": (52, 50, 54), "beltl": (74, 72, 76), "andes": (138, 136, 128), "andesd": (104, 102, 96),
    "mesh": (118, 124, 130), "pallet": (196, 156, 100), "palletd": (150, 112, 66), "crate": (176, 120, 62), "crated": (140, 92, 44),
    "ytape": (246, 200, 30), "lit_g": (90, 240, 120), "lit_r": (255, 70, 60), "lit_a": (255, 190, 40), "dim_g": (30, 90, 44),
    "dim_r": (96, 28, 26), "dim_a": (110, 80, 18), "ghost": (150, 190, 214), "copper": (200, 112, 60), "steel": (170, 176, 184),
}
for _k, _v in EXTRA_PAL.items():
    COL[_k] = _v
    TX.PALS["mekanism"][_k] = _v
BG = ET.BG


def R(x):
    return int(round(x))


class Plane:
    """Maps a vertical plane (h along direction d, v up, w across) onto u / y / z; supports in-plane rotated boxes."""
    DIRS = {"u+": ("u", 1, "z", -1), "u-": ("u", -1, "z", 1), "z+": ("z", 1, "x", -1), "z-": ("z", -1, "x", 1)}

    def __init__(s, M, ou, oz, d):
        s.M, s.ou, s.oz, s.d = M, ou, oz, d

    def _uz(s, h, w):
        ax, sg = s.DIRS[s.d][0], s.DIRS[s.d][1]
        if ax == "u":
            return s.ou + sg * h, s.oz + w
        return s.ou + w, s.oz + sg * h

    def box(s, h0, v0, w0, h1, v1, w1, col, tag="p"):
        (ua, za), (ub, zb) = s._uz(h0, w0), s._uz(h1, w1)
        s.M.norot()
        s.M.b(R(ua), R(min(v0, v1)), R(za), R(ub), R(max(v0, v1)), R(zb), col, tag)

    def put(s, h, v, sx, sy, w0, w1, col, e=0, tag="p"):
        """Box of size sx x sy (plane) centred on (h, v), rotated by e degrees (elevation) about its centre."""
        n = int(round(e / 90.0))
        e = round((e - 90 * n) / 22.5) * 22.5            # Minecraft model rotations: -45 .. 45 in 22.5 steps
        if n % 2:
            sx, sy = sy, sx
        if e == 0:
            s.box(h - sx / 2, v - sy / 2, w0, h + sx / 2, v + sy / 2, w1, col, tag)
            return
        cu, cz = s._uz(h, (w0 + w1) / 2)
        ax, sg = s.DIRS[s.d][0], s.DIRS[s.d][1]
        axis, asg = ("z", s.DIRS[s.d][3]) if ax == "u" else ("x", s.DIRS[s.d][3])
        hw = abs(w1 - w0) / 2
        if ax == "u":
            f = (cu - sx / 2, v - sy / 2, cz - hw)
            t = (cu + sx / 2, v + sy / 2, cz + hw)
        else:
            f = (cu - hw, v - sy / 2, cz - sx / 2)
            t = (cu + hw, v + sy / 2, cz + sx / 2)
        s.M.rot(axis, asg * e, cu, v, cz)
        s.M.b(f[0], f[1], f[2], t[0], t[1], t[2], col, tag)
        s.M.norot()

    def disc(s, h, v, r, w0, w1, col, e=0, tag="disc"):
        """Round-ish joint cap: a fat plus (two crossed rects, rotated with the link)."""
        s.put(h, v, 2 * r, 1.4 * r, w0, w1, col, e, tag)
        s.put(h, v, 1.4 * r, 2 * r, w0, w1, col, e, tag)


class Fr:
    """Local frame inside a Plane: origin (h0, v0), x axis at elevation e, y 90 degrees left of it; scale k."""

    def __init__(s, P, h0, v0, e, k=1.0):
        s.P, s.h0, s.v0, s.e, s.k = P, h0, v0, round(e / 22.5) * 22.5, k

    def pt(s, x, y):
        a = math.radians(s.e)
        x, y = x * s.k, y * s.k
        return s.h0 + x * math.cos(a) - y * math.sin(a), s.v0 + x * math.sin(a) + y * math.cos(a)

    def b(s, x0, x1, y0, y1, w0, w1, col, tag="p"):
        h, v = s.pt((x0 + x1) / 2, (y0 + y1) / 2)
        k = s.k
        s.P.put(h, v, abs(x1 - x0) * k, abs(y1 - y0) * k, w0 * k, w1 * k, col, s.e, tag)

    def disc(s, x, y, r, w0, w1, col, tag="disc"):
        h, v = s.pt(x, y)
        s.P.disc(h, v, r * s.k, w0 * s.k, w1 * s.k, col, s.e, tag)

    def px(s, x, y, w, rows, flip=False, tag="logo"):
        """Pixel art on the face w..w+1; rows top first (1 px each)."""
        n = len(rows)
        for i, r in enumerate(rows):
            j = 0
            while j < len(r):
                if r[j] == " ":
                    j += 1
                    continue
                k2 = j
                while k2 < len(r) and r[k2] == r[j]:
                    k2 += 1
                a, b_ = (len(r) - k2, len(r) - j) if flip else (j, k2)
                s.b(x + a, x + b_, y + n - 1 - i, y + n - i, w, w + 1, ET.LG.get(r[j], r[j]), tag)
                j = k2


def logo_rows():
    N = ["x..x", "xx.x", "x.xx", "x..x", "x..x"]
    X = ["x.x", "x.x", ".x.", "x.x", "x.x"]
    return [(a + "." + b).replace("x", "w").replace(".", " ") for a, b in zip(N, X)]


LOGO = logo_rows()


# ------------------------------------------------------------------------------------------------ end effectors
# Tool frame: origin on the flange face, x = out of the flange. Sized for the medium robot flange (half width 6).
def tool_plate(f, r=6, col="steel"):
    f.disc(1, 0, r, -r, r, col, "plate") if False else None
    f.b(0, 2, -r + 1, r - 1, -r, r, col, "plate")
    f.b(0, 2, -r, r, -r + 1, r - 1, col, "plate")
    f.b(2, 3, -2, 2, -2, 2, "k", "dowel")


def tool_gripper(f, grip=1):
    """2-finger parallel gripper: body with rails, two sliding fingers (jaws open along y), pads, sensor."""
    tool_plate(f)
    f.b(2, 9, -6, 6, -5, 5, "ind", "g_body")
    f.b(2, 9, -6, 6, -5, -4, "indd", "g_body")
    f.b(2, 3, -7, 7, -2, 2, "k", "g_cap")
    f.b(9, 11, -5, 5, -4, 4, "n", "g_rail")
    gap = 3 if grip else 6
    for sg in (-1, 1):
        y0, y1 = (gap, gap + 3) if sg > 0 else (-gap - 3, -gap)
        f.b(9, 20, y0, y1, -4, 4, "steel", "g_finger")
        y0, y1 = (gap - 1, gap) if sg > 0 else (-gap, -gap + 1)
        f.b(13, 20, y0, y1, -4, 4, "k", "g_pad")
    f.b(4, 6, 6, 8, -1, 1, "g", "g_led")
    f.b(5, 8, -8, -6, 0, 2, "u", "g_air")


def tool_vacuum(f, loaded=False):
    """Vacuum gripper: cross bar with 4 bellows cups and a blue vacuum hose."""
    tool_plate(f)
    f.b(2, 6, -4, 4, -9, 9, "n", "v_bar")
    f.b(2, 4, -4, 4, -9, 9, "ind", "v_bar")
    f.b(4, 6, -2, 2, -9, 9, "steel", "v_bar")
    for yy in (-3, 3):
        for ww in (-7, 7):
            f.b(6, 8, yy - 1, yy + 1, ww - 1, ww + 1, "steel", "v_stem")
            f.b(8, 10, yy - 2, yy + 2, ww - 2, ww + 2, "k", "v_cup")
            f.b(10, 11, yy - 3, yy + 3, ww - 3, ww + 3, "wblk", "v_lip")
    f.b(4, 7, 4, 6, -2, 2, "tube", "v_port")
    f.b(7, 15, 5, 6, -1, 1, "tube", "v_hose")


def tool_magnet(f):
    """Electromagnet: steel pole face, copper coil band, cable gland with red and green lamps."""
    tool_plate(f)
    f.b(2, 4, -7, 7, -7, 7, "ste", "m_flange")
    f.b(4, 12, -6, 6, -6, 6, "sted", "m_body")
    f.b(6, 9, -7, 7, -7, 7, "copper", "m_coil")
    f.b(12, 14, -7, 7, -7, 7, "x", "m_pole")
    f.b(12, 13, -5, 5, -5, 5, "chrome", "m_pole")
    f.b(5, 8, 6, 9, -2, 2, "k", "m_gland")
    f.b(5, 6, 9, 10, -1, 1, "lit_r", "m_led")
    f.b(5, 6, 9, 10, 1, 2, "lit_g", "m_led")


def tool_weld(f):
    """Welding torch: breakaway collar, bent neck, ceramic-looking gas nozzle, wire, black hose."""
    tool_plate(f)
    f.b(2, 5, -6, 6, -6, 6, "ind", "w_collar")
    f.b(2, 3, -7, 7, -7, 7, "k", "w_collar")
    f.b(5, 8, -4, 4, -4, 4, "sted", "w_mount")
    g = Fr(f.P, *f.pt(8, 0), f.e - 45, f.k)
    g.b(0, 12, -2, 2, -2, 2, "copper", "w_neck")
    g.b(2, 4, -3, 3, -3, 3, "k", "w_ring")
    g.b(12, 19, -3, 3, -3, 3, "chrome", "w_nozzle")
    g.b(19, 20, -2, 2, -2, 2, "sted", "w_nozzle")
    g.b(20, 25, -1, 0, 0, 1, "ste", "w_wire")
    f.b(5, 10, 4, 7, -2, 2, "k", "w_hose")
    f.b(8, 11, 6, 10, -2, 2, "k", "w_hose")


def tool_spray(f):
    """Paint spray gun: body, side-mounted paint cup, chrome nozzle, air hose (black) and paint hose (red)."""
    tool_plate(f)
    f.b(2, 14, -3, 3, -4, 4, "alu", "s_body")
    f.b(2, 14, -3, -2, -4, 4, "sted", "s_body")
    f.b(14, 16, -2, 2, -3, 3, "chrome", "s_cap")
    f.b(16, 19, -1, 1, -2, 2, "chrome", "s_nozzle")
    f.b(6, 12, 3, 10, -4, 4, "wblue", "s_cup")
    f.b(6, 12, 10, 11, -3, 3, "x", "s_lid")
    f.b(4, 6, -6, -3, -1, 1, "wred", "s_hose")
    f.b(3, 5, -6, -3, 1, 3, "k", "s_hose")
    f.b(11, 13, -4, -3, -2, 2, "lit_g", "s_ctl")


def tool_changer(f):
    """Tool changer: robot-side master plate, locking balls, pneumatic couplers, separated tool-side plate."""
    f.b(0, 2, -7, 7, -7, 7, "steel", "tc_flange")
    f.b(2, 6, -6, 6, -6, 6, "ind", "tc_master")
    f.b(2, 6, -6, 6, -6, -5, "indd", "tc_master")
    f.b(6, 8, -5, 5, -5, 5, "n", "tc_ring")
    for yy, ww in ((-4, -4), (4, -4), (-4, 4), (4, 4)):
        f.b(8, 10, yy - 1, yy + 1, ww - 1, ww + 1, "tube", "tc_port")
    f.b(8, 10, -1, 1, -1, 1, "ytape", "tc_pin")
    f.b(11, 13, -6, 6, -6, 6, "n", "tc_tool")
    f.b(13, 16, -6, 6, -6, 6, "steel", "tc_tool")
    for yy, ww in ((-4, -4), (4, -4), (-4, 4), (4, 4)):
        f.b(10, 11, yy - 1, yy + 1, ww - 1, ww + 1, "k", "tc_port")
    f.b(10, 11, -1, 1, -1, 1, "k", "tc_pin")
    f.b(4, 5, -7, -6, -2, 2, "lit_g", "tc_led")


TOOLS = {"gripper": tool_gripper, "vacuum": tool_vacuum, "magnet": tool_magnet, "weld": tool_weld, "spray": tool_spray,
         "changer": tool_changer, "none": lambda f: tool_plate(f)}


# ------------------------------------------------------------------------------------------------ 6-axis industrial robots
SPECS = {
    "small": dict(pl=7, plh=2, bh=3, cw=5, sy=19, r2=5, L1=11, L2=10, L3=4, t1=3, w1=3, t2=2.5, w2=2.5, wr=3, mw=3, ms=4),
    "medium": dict(pl=14, plh=3, bh=5, cw=10, sy=34, r2=9, L1=26, L2=22, L3=7, t1=7, w1=7, t2=5, w2=5, wr=5, mw=5, ms=7),
}


def ik(L1, L2, qh, qv):
    D = max(1e-6, min(math.hypot(qh, qv), L1 + L2 - 0.5))
    a = math.atan2(qv, qh)
    c = (L1 * L1 + D * D - L2 * L2) / (2 * L1 * D)
    e1 = a + math.acos(max(-1, min(1, c)))
    h, v = L1 * math.cos(e1), L1 * math.sin(e1)
    th, tv = D * math.cos(a), D * math.sin(a)
    e2 = math.atan2(tv - v, th - h)
    return math.degrees(e1), math.degrees(e2)


def robot6(M, cu, cz, kind, d, pose, tool="none", labels=True, mk=1.0):
    s = SPECS[kind]
    P = Plane(M, cu, cz, d)
    pl, cw, sy, r2, L1, L2, L3 = s["pl"], s["cw"], s["sy"], s["r2"], s["L1"], s["L2"], s["L3"]
    t1, w1, t2, w2, wr, mw, ms = s["t1"], s["w1"], s["t2"], s["w2"], s["wr"], s["mw"], s["ms"]
    # fixed base: plinth with bolts, dark J1 base, rotating turret with a seam
    M.b(cu - pl, 0, cz - pl, cu + pl, s["plh"], cz + pl, "n", "plinth")
    M.b(cu - pl, s["plh"] - 1, cz - pl, cu + pl, s["plh"], cz + pl, "andesd", "plinth")
    for sx in (-1, 1):
        for sz in (-1, 1):
            M.b(cu + sx * (pl - 2) - 1, s["plh"], cz + sz * (pl - 2) - 1, cu + sx * (pl - 2) + 1, s["plh"] + 1, cz + sz * (pl - 2) + 1, "chrome", "bolt")
    y0 = s["plh"]
    M.cyl("y", cu, cz, cw, y0, y0 + s["bh"], "b", "j1base")
    y1 = y0 + s["bh"]
    M.cyl("y", cu, cz, cw - 1, y1, y1 + 1, "n", "j1ring")
    M.cyl("y", cu, cz, cw - 1, y1 + 1, sy - r2 + 1, "ind", "turret")
    # shoulder yoke: orange block behind and under the J2 axis, grey caps on both sides, J2 motor on the +w side
    P.box(-(cw - 1), sy - r2 + 1 - 1, -(w1 + 2), r2 - 1, sy + r2, w1 + 2, "ind", "yoke")
    P.box(-(cw - 1), sy - r2 + 1 - 1, -(w1 + 2), -(cw - 1) + 1, sy + r2, w1 + 2, "indd", "yoke")
    for sg in (-1, 1):
        w0, w1_ = (w1 + 2, w1 + 3) if sg > 0 else (-w1 - 3, -w1 - 2)
        P.disc(0, sy, r2, w0, w1_, "b", 0, "j2cap")
        P.disc(0, sy, max(2, r2 - 3), w0 - 0 if sg < 0 else w0, w1_ + (1 if sg > 0 else 0) if False else w1_, "n", 0, "j2hub")
    P.box(-ms - r2 + 2, sy - 3 * ms // 4, w1 + 3, -r2 + 2, sy + 3 * ms // 4 + 1, w1 + 3 + mw, "mot", "j2motor")
    P.box(-ms - r2 + 2, sy - 3 * ms // 4, w1 + 3 + mw, -ms - r2 + 4, sy + 3 * ms // 4 + 1, w1 + 4 + mw, "motd", "j2motor")
    e1, e2, e3 = pose
    S = (0.0, float(sy))
    A = Fr(P, S[0], S[1], e1)
    # upper arm + cast shape
    A.b(0, L1, -t1, t1, -w1, w1, "ind", "upper")
    A.b(0, L1, -t1, -t1 + 1, -w1, w1, "indd", "upper")
    A.b(2, L1 - 2, t1, t1 + 1, -w1 + 1, w1 - 1, "indl", "upper")
    A.disc(0, 0, r2 - 1, -w1 - 1, w1 + 1, "ind", "shoulder")
    if kind == "medium":                          # NX mark on the yoke side (flat face, reads left to right on the -w side)
        Fr(P, 0, 0, 0).px(-(cw - 1) + 2, sy - 3, -(w1 + 3), LOGO, flip=d.endswith("-"), tag="logo")
    E = A.pt(L1 / s.get("k", 1), 0)
    Fe = Fr(P, E[0] / 1.0, E[1], e2)
    # elbow housing + caps + J3 motor + J4 motor
    r3 = max(3, t1 - 1)
    for sg in (-1, 1):
        w0, w1_ = (w2 + 1, w2 + 2) if sg > 0 else (-w2 - 2, -w2 - 1)
        P.disc(E[0], E[1], r3, w0, w1_, "b", e2, "j3cap")
    Fe.b(-r3, r3, -r3, r3, -w2 - 1, w2 + 1, "ind", "elbow")
    Fe.b(-r3 - ms, -r3 + 1, -t2 - 1, t2 + 1, -w2, w2, "mot", "j4motor")
    Fe.b(-r3 - ms, -r3 - ms + 1, -t2 - 1, t2 + 1, -w2, w2, "motd", "j4motor")
    Fe.b(-2, 3, -r3 + 1, r3 - 1, w2 + 2, w2 + 2 + mw, "mot", "j3motor")
    # forearm with roll housing, then the wrist
    Fe.b(2, L2, -t2, t2, -w2, w2, "ind", "forearm")
    Fe.b(2, L2, -t2, -t2 + 1, -w2, w2, "indd", "forearm")
    Fe.b(2, 2 + L2 // 3, -t2 - 1, t2 + 1, -w2 - 1, w2 + 1, "indl", "roll")
    Fe.b(2 + L2 // 3, 3 + L2 // 3, -t2 - 1, t2 + 1, -w2 - 1, w2 + 1, "n", "roll_seam")
    W = Fe.pt(L2, 0)
    for sg in (-1, 1):
        w0, w1_ = (wr, wr + 1) if sg > 0 else (-wr - 1, -wr)
        P.disc(W[0], W[1], wr, w0, w1_, "b", e2, "j5cap")
    Fe.b(L2 - wr, L2 + 1, -wr + 1, wr - 1, -wr + 1, wr - 1, "ind", "wrist")
    Fe.b(L2 - 2, L2 + 3, -wr, wr, -wr + 2, wr - 2, "motd", "j5housing") if False else None
    Fw = Fr(P, W[0], W[1], e3)
    Fw.b(0, L3, -wr + 1, wr - 1, -wr + 1, wr - 1, "ind", "j6")
    Fw.b(L3, L3 + 1, -wr, wr, -wr, wr, "b", "j6seam")
    Fw.b(-wr + 1, 1, -wr + 2, wr - 2, wr - 1, wr + 2, "mot", "j5motor")
    T = Fw.pt(L3 + 1, 0)
    Ft = Fr(P, T[0], T[1], e3, k=mk)
    TOOLS[tool](Ft)
    # cable harness: along the top of the upper arm, loop at the elbow, under the forearm to the wrist
    A.b(2, L1 - 1, t1 + 1, t1 + 3, -1, 1, "wblk", "cable")
    A.b(L1 - 1, L1 + 1, t1 + 1, t1 + 3, -1, 1, "wblk", "cable")
    Fe.b(-r3 - 1, -r3 + 2, r3 - 1, r3 + 3, -1, 1, "wblk", "cable")
    Fe.b(0, L2 - wr, -t2 - 3, -t2 - 1, -1, 1, "wblk", "cable")
    Fe.b(L2 - wr, L2 - wr + 2, -t2 - 3, 1, -1, 1, "wblk", "cable")
    Fw.b(-1, L3, wr, wr + 2, -1, 1, "wblk", "cable")
    if labels:
        def at(txt, h, v, w):
            u, z = P._uz(h, w)
            M.lab(txt, u, v, z)
        at("J1 base", 0, y0 + 2, -cw)
        at("J2 shoulder", 0, sy, -w1 - 3)
        at("J3 elbow", E[0], E[1], -w2 - 2)
        at("J4 forearm roll", Fe.pt(2 + L2 // 6, 0)[0], Fe.pt(2 + L2 // 6, 0)[1], -w2 - 1)
        at("J5 wrist", W[0], W[1], -wr - 1)
        at("J6 flange", T[0], T[1], 0)
        at("cable harness", *A.pt(L1 / 2, t1 + 2), 0)
        at("joint motor", -ms - r2 + 4, sy, w1 + 3 + mw)
    return dict(S=S, E=E, W=W, T=T)


def pose_ik(kind, qh, qv, e3):
    s = SPECS[kind]
    e1, e2 = ik(s["L1"], s["L2"], qh, qv)
    return (e1, e2, e3)


def pose_set(kind):
    s = SPECS[kind]
    L1, L2 = s["L1"], s["L2"]
    return {
        "home": (90, 0, -90),
        "down": pose_ik(kind, L1 + L2 * 0.55, -L1 * 0.15, -90),
        "up": pose_ik(kind, L1 * 0.45, L1 + L2 * 0.8, 90),
    }


# ------------------------------------------------------------------------------------------------ models and views
def reg(name, title, sub):
    def deco(fn):
        REG[name] = fn
        CAP[name] = (title, sub)
        return fn
    return deco


def floor(M, u0, z0, u1, z1, col="floor"):
    M.b(u0, -2, z0, u1, 0, z1, col, "floor")


def conveyor(M, u0, z0, length, along="u", w=14, h=14, dirsign=1):
    """Create-like belt conveyor on andesite casing: dark belt with lighter ribs, brass shafts at both ends, legs."""
    for i in range(0, length, 16):
        n = min(16, length - i)
        if along == "u":
            a0, a1, b0, b1 = u0 + i, u0 + i + n, z0, z0 + w
        else:
            a0, a1, b0, b1 = z0 + i, z0 + i + n, u0, u0 + w

        def bx(x0, y0, y1, z0_, x1, z1_, col, tag):
            if along == "u":
                M.b(x0, y0, z0_, x1, y1, z1_, col, tag)
            else:
                M.b(z0_, y0, x0, z1_, y1, x1, col, tag)
        bx(a0, h - 8, h - 2, b0, a1, b0 + 2, "andes", "casing")
        bx(a0, h - 8, h - 2, b1 - 2, a1, b1, "andes", "casing")
        bx(a0, h - 8, h - 7, b0, a1, b1, "andesd", "casing")
        bx(a0, h - 2, h, b0 + 2, a1, b1 - 2, "belt", "belt")
        for r in range(a0 + 2, a1, 4):
            bx(r, h - 2, h - 1, b0 + 2, r + 1, b1 - 2, "beltl", "rib")
        bx(a0 + 1, 0, h - 8, b0, a0 + 3, b0 + 2, "andesd", "leg")
        bx(a0 + 1, 0, h - 8, b1 - 2, a0 + 3, b1, "andesd", "leg")
    bx_end = (u0, z0)
    for e in (0, length - 3):
        if along == "u":
            M.b(u0 + e, h - 5, z0 - 1, u0 + e + 3, h - 3, z0 + w + 1, "brass", "shaft")
        else:
            M.b(u0 - 1, h - 5, z0 + e, u0 + w + 1, h - 3, z0 + e + 3, "brass", "shaft")


def crate(M, u, y, z, s=8, col="crate"):
    M.b(u, y, z, u + s, y + s * 3 // 4, z + s, col, "crate")
    M.b(u, y + s * 3 // 4 - 1, z, u + s, y + s * 3 // 4, z + s, "crated", "crate")
    M.b(u + s // 2 - 1, y, z - 1, u + s // 2 + 1, y + s * 3 // 4, z, "ytape", "crate")


def mannequin(M, u, z, h=30):
    """Player-sized outline figure (Steve proportions), pale blue."""
    c = "ghost"
    M.b(u - 2, 0, z - 1, u, 12, z + 1, c, "man")
    M.b(u, 0, z - 1, u + 2, 12, z + 1, c, "man")
    M.b(u - 2, 12, z - 1, u + 2, 22, z + 1, c, "man")
    M.b(u - 4, 12, z - 1, u - 2, 22, z + 1, c, "man")
    M.b(u + 2, 12, z - 1, u + 4, 22, z + 1, c, "man")
    M.b(u - 2, 22, z - 1, u + 2, 28, z + 1, c, "man")
    M.b(u - 2, 22, z - 1, u + 2, 23, z + 1, "wgry", "man")


def robot_model(kind, pose_name, tool="none", extra=None, wb=None):
    def fn():
        s = SPECS[kind]
        W = 4 if kind == "small" else 7
        M = Mdl(W, 4 if kind == "small" else 6, 3 if kind == "small" else 5, 0 if False else 1, 1)
        cu, cz = (W * 16) // 2 - (24 if kind == "medium" else 8) if pose_name != "up" else (W * 16) // 2 - 8, (3 if kind == "small" else 5) * 16 // 2
        floor(M, cu - 24, cz - 24, cu + (56 if kind == "small" else 100), cz + 24) if kind == "small" else floor(M, cu - 32, cz - 32, cu + 100, cz + 32)
        if pose_name == "down":
            cv_h = 16
            sp = SPECS[kind]
            reach = sp["L1"] + sp["L2"] * 0.55
            cu0 = cu + int(reach) + sp["L3"] // 2 - (6 if kind == "medium" else 3)
            if kind == "medium":
                conveyor(M, cu + 20, cz - 10, 56, "u", 16, 14)
                crate(M, cu + 40, 14, cz - 4, 9)
                crate(M, cu + 64, 14, cz - 4, 9)
            else:
                conveyor(M, cu + 8, cz - 6, 40, "u", 12, 10)
                crate(M, cu + 18, 10, cz - 3, 6)
        robot6(M, cu, cz, kind, "u+", pose_set(kind)[pose_name], tool, labels=True)
        return M
    return fn


for _k in ("small", "medium"):
    for _p, _t in (("home", "gripper"), ("down", "vacuum"), ("up", "gripper")):
        n = "robot_%s_%s" % (_k, _p)
        REG[n] = robot_model(_k, _p, _t)
        CAP[n] = ("%s 6-axis robot - %s pose" % (_k.capitalize(), _p), "")

# ---- heavy palletising robot (4 axes, parallel-link) ---------------------------------------------------------------
def robot_heavy(M, cu, cz, d, e1, tool="vacuum", labels=True, mk=1.5):
    """3 x 3 base. Turret J1, lower arm J2 and a parallel rod keep the boom horizontal (J3), J4 rotates the tool."""
    P = Plane(M, cu, cz, d)
    pl, plh, cw, sy, L1, L2 = 22, 4, 14, 40, 40, 38
    M.b(cu - pl, 0, cz - pl, cu + pl, plh, cz + pl, "n", "plinth")
    M.b(cu - pl, plh - 1, cz - pl, cu + pl, plh, cz + pl, "andesd", "plinth")
    for sx in (-1, 1):
        for sz in (-1, 1):
            M.b(cu + sx * 19 - 1, plh, cz + sz * 19 - 1, cu + sx * 19 + 1, plh + 2, cz + sz * 19 + 1, "chrome", "bolt")
    M.cyl("y", cu, cz, cw + 2, plh, plh + 8, "b", "j1base")
    M.cyl("y", cu, cz, cw, plh + 8, plh + 9, "n", "j1ring")
    M.cyl("y", cu, cz, cw, plh + 9, sy - 8, "ind", "turret")
    # yoke: two side plates, back tower carrying the rod pivot
    for sg in (-1, 1):
        w0, w1 = (8, 12) if sg > 0 else (-12, -8)
        P.box(-22, sy - 10, w0, 10, sy + 14, w1, "ind", "yoke")
        P.disc(0, sy, 9, w0 - (0 if sg > 0 else 1), w1 + (1 if sg > 0 else 0), "b", 0, "j2cap")
        P.disc(0, sy, 5, w0 - (0 if sg > 0 else 1), w1 + (1 if sg > 0 else 0), "n", 0, "j2hub")
    P.box(-22, sy - 10, -12, 10, sy - 4, 12, "ind", "yoke")
    P.box(-22, sy - 10, -12, -20, sy + 14, 12, "indd", "yoke")
    P.box(-12, sy + 14, -12, 0, sy + 22, 12, "ind", "tower") if False else None
    P.box(-24, sy - 6, 12, -6, sy + 10, 20, "mot", "j2motor")
    P.box(-24, sy - 6, 20, -22, sy + 10, 21, "motd", "j2motor")
    P.box(-20, sy + 14, -6, -8, sy + 24, 6, "mot", "j3motor")
    P.box(-20, sy + 24, -6, -8, sy + 25, 6, "motd", "j3motor")
    # lower arm (between the plates) and rod (outside, parallel)
    A = Fr(P, 0, sy, e1)
    A.b(0, L1, -6, 6, -7, 7, "ind", "lower")
    A.b(0, L1, -6, -5, -7, 7, "indd", "lower")
    A.b(3, L1 - 3, 6, 7, -6, 6, "indl", "lower")
    A.b(8, 24, -2, 2, -7.5 if False else -8, -7, "k", "lower")
    E = A.pt(L1, 0)
    kx = 16
    Rr = Fr(P, -kx, sy, e1)
    for sg in (-1, 1):
        w0, w1 = (12, 14) if sg > 0 else (-14, -12)
        Rr.b(0, L1, -2.5, 2.5, w0, w1, "sted", "rod")
        Rr.b(0, L1, 1, 2.5, w0, w1, "ste", "rod")
        for fr_ in (Rr, Fr(P, -kx + (E[0]), E[1] if False else sy + L1 * math.sin(math.radians(round(e1 / 22.5) * 22.5)), 0)):
            pass
        P.disc(-kx, sy, 3, w0, w1, "b", 0, "rodpin")
        P.disc(Rr.pt(L1, 0)[0], Rr.pt(L1, 0)[1], 3, w0, w1, "b", 0, "rodpin")
    # boom: horizontal, passes through the elbow, rear housing takes the rod
    B = Fr(P, E[0], E[1], 0)
    B.b(-kx - 4, L2, -5, 5, -7, 7, "ind", "boom")
    B.b(-kx - 4, L2, -5, -4, -7, 7, "indd", "boom")
    B.b(-kx - 4, -kx + 6, -8, 8, -14, 14, "ind", "boom_rear")
    B.b(-kx - 4, -kx + 6, -8, -7, -14, 14, "indd", "boom_rear")
    for sg in (-1, 1):
        w0, w1 = (7, 9) if sg > 0 else (-9, -7)
        P.disc(E[0], E[1], 8, w0, w1, "b", 0, "j3cap")
        P.disc(E[0], E[1], 4, w0, w1, "n", 0, "j3hub")
    B.b(L2 - 8, L2, -5, 12, -5, 5, "mot", "j4motor")
    B.b(L2 - 8, L2, 12, 13, -5, 5, "motd", "j4motor")
    B.b(L2 - 6, L2, -17, -5, -6, 6, "ind", "drop")
    B.b(L2 - 6, L2, -17, -16, -6, 6, "n", "drop")
    tipx = L2 - 3
    Ft = Fr(P, E[0] + tipx, E[1] - 17, -90, k=mk)
    TOOLS[tool](Ft)
    # harness along the lower arm top
    A.b(4, L1 - 4, 7, 9, -1.5, 1.5, "wblk", "cable")
    A.b(L1 - 4, L1 - 2, 7, 9, -1.5, 1.5, "wblk", "cable")
    B.b(-2, L2 - 4, 5, 7, -1.5, 1.5, "wblk", "cable")
    if labels:
        def at(txt, h, v, w):
            u, z = P._uz(h, w)
            M.lab(txt, u, v, z)
        at("J1 turret", 0, plh + 5, -cw)
        at("J2 lower arm", 0, sy, -14)
        at("parallel rod", Rr.pt(L1 / 2, 0)[0], Rr.pt(L1 / 2, 0)[1], -14)
        at("J3 boom (kept level)", E[0], E[1], -9)
        at("J4 tool rotation", E[0] + L2 - 4, E[1] + 12, 0)
        at("joint motor", -15, sy + 2, 21)


def heavy_model(e1, tool, pallet=False):
    def fn():
        M = Mdl(8, 7, 5, 1, 1)
        cu, cz = 56, 40
        floor(M, -16, -16, 8 * 16 + 16, 5 * 16 + 16)
        if pallet:
            for i in range(3):
                M.b(cu + 52 - 14, 0, cz - 14, cu + 52 + 14, 0, cz + 14, "pallet", "pallet") if False else None
        robot_heavy(M, cu, cz, "u+", e1, tool)
        if pallet:
            pallet_stack(M, cu + 52, cz - 11, 3)
            crate(M, cu + 58, 27, cz - 5, 10)
        return M
    return fn


def pallet_stack(M, u, z, layers, w=22, cs=10):
    """Euro-ish pallet (boards + feet) with layers of crates."""
    for i in range(3):
        M.b(u + i * (w // 2 - 2), 0, z, u + i * (w // 2 - 2) + 4, 4, z + w, "palletd", "pallet")
    for i in range(3):
        M.b(u, 4, z + i * (w // 2 - 2), u + w, 5, z + i * (w // 2 - 2) + 4, "pallet", "pallet")
    for L in range(layers):
        for a in range(2):
            for b in range(2):
                crate(M, u + 1 + a * cs, 5 + L * (cs * 3 // 4), z + 1 + b * cs, cs)


for _p, (_e, _t) in (("home", (67.5, "vacuum")), ("down", (45, "vacuum")), ("up", (90, "vacuum"))):
    REG["robot_heavy_%s" % _p] = heavy_model(_e, _t, _p == "down")
    CAP["robot_heavy_%s" % _p] = ("", "")


# ---- cobot -------------------------------------------------------------------------------------------------------
def cobot(M, cu, cz, d, pose, tool="gripper", labels=True, ring="lit_g"):
    """6-axis collaborative robot: white tubes, grey caps, blue joint rings, status light ring on the wrist."""
    P = Plane(M, cu, cz, d)
    sy, L1, L2, L3 = 22, 22, 20, 5
    e1, e2, e3 = pose
    M.b(cu - 7, 0, cz - 7, cu + 7, 2, cz + 7, "cobg", "base")
    M.cyl("y", cu, cz, 5, 2, 6, "cobg", "j1base")
    M.b(cu - 4, 6, cz - 4, cu + 4, 7, cz + 4, "cobb", "ring")
    M.cyl("y", cu, cz, 4, 7, sy - 4, "cobw", "j1")
    # shoulder
    P.disc(0, sy, 5, -5, 5, "cobw", 0, "j2")
    for sg in (-1, 1):
        w0, w1 = (5, 6) if sg > 0 else (-6, -5)
        P.disc(0, sy, 5.5, w0, w1, "cobb", 0, "ring")
        w0, w1 = (6, 7) if sg > 0 else (-7, -6)
        P.disc(0, sy, 3.5, w0, w1, "cobg", 0, "cap")
    A = Fr(P, 0, sy, e1)
    A.b(0, L1, -3, 3, -3, 3, "cobw", "upper")
    A.b(3, 6, -3.5, 3.5, -3.5, 3.5, "cobb", "ring")
    A.b(L1 - 6, L1 - 3, -3.5, 3.5, -3.5, 3.5, "cobb", "ring")
    E = A.pt(L1, 0)
    P.disc(E[0], E[1], 4.5, -4, 4, "cobw", e2, "j3")
    for sg in (-1, 1):
        w0, w1 = (4, 5) if sg > 0 else (-5, -4)
        P.disc(E[0], E[1], 5, w0, w1, "cobb", e2, "ring")
        w0, w1 = (5, 6) if sg > 0 else (-6, -5)
        P.disc(E[0], E[1], 3, w0, w1, "cobg", e2, "cap")
    Fe = Fr(P, E[0], E[1], e2)
    Fe.b(0, L2, -2.5, 2.5, -2.5, 2.5, "cobw", "fore")
    Fe.b(L2 - 6, L2 - 4, -3, 3, -3, 3, "cobb", "ring")
    W = Fe.pt(L2, 0)
    P.disc(W[0], W[1], 3.5, -3, 3, "cobw", e2, "j4")
    for sg in (-1, 1):
        w0, w1 = (3, 4) if sg > 0 else (-4, -3)
        P.disc(W[0], W[1], 4, w0, w1, "cobb", e2, "ring")
    Fw = Fr(P, W[0], W[1], e3)
    Fw.b(0, 6, -3, 3, -3, 3, "cobw", "j5")
    Fw.b(3, 4, -3.5, 3.5, -3.5, 3.5, "cobb", "ring")
    Fw.b(6, 8, -3, 3, -3, 3, "cobg", "j6")
    Fw.b(8, 9, -3.5, 3.5, -3.5, 3.5, ring, "status")          # status light ring (green = ok)
    Fw.b(9, 11, -3, 3, -3, 3, "steel", "flange")
    T = Fw.pt(11, 0)
    Ft = Fr(P, T[0], T[1], e3, k=0.55)
    TOOLS[tool](Ft)
    Fe.b(2, L2 - 2, -4.5, -2.5, -1, 1, "wblk", "cable")
    if labels:
        def at(txt, h, v, w):
            u, z = P._uz(h, w)
            M.lab(txt, u, v, z)
        at("J1 base", 0, 5, -5)
        at("J2 shoulder", 0, sy, -7)
        at("J3 elbow", E[0], E[1], -6)
        at("J4 wrist 1", W[0], W[1], -4)
        at("blue joint ring", *A.pt(L1 - 4, 0), -4)
        at("status light ring", *Fw.pt(8.5, 0), -4)
        at("2-finger gripper", *Ft.pt(12, 0), 0)


COBPOSE = {"ready": (90, 0, -90), "reach": None}


def cobot_model(pose_name):
    def fn():
        M = Mdl(4, 3, 3, 1, 1)
        cu, cz = 24, 24
        floor(M, -4, -4, 72, 52)
        if pose_name == "ready":
            pose = (90, 0, -90)
            cobot(M, cu, cz, "u+", pose)
        else:
            e1, e2 = ik(22, 20, 26, -2)
            M.b(cu + 22, 0, cz - 12, cu + 54, 10, cz + 12, "table", "table")
            crate(M, cu + 28, 10, cz - 3, 6)
            cobot(M, cu, cz, "u+", (e1, e2, -90))
        return M
    return fn


for _p in ("ready", "reach"):
    REG["cobot_%s" % _p] = cobot_model(_p)
    CAP["cobot_%s" % _p] = ("", "")


def tool_model(kind):
    def fn():
        M = Mdl(2, 3, 2, 1, 1)
        floor(M, 0, 0, 32, 32)
        P = Plane(M, 16, 16, "u+")
        k = 1.0
        # wrist stub above, tool pointing down
        P.box(-5, 36, -5, 5, 44, 5, "ind", "stub")
        P.box(-5, 35, -5, 5, 36, 5, "b", "stub")
        f = Fr(P, 0, 35, -90)
        if kind == "weld":
            pass
        TOOLS[kind](f)
        return M
    return fn


for _t in ("gripper", "vacuum", "magnet", "weld", "spray", "changer"):
    REG["tool_%s" % _t] = tool_model(_t)
    CAP["tool_%s" % _t] = ("", "")


# ---- teach pendant and robot controller ---------------------------------------------------------------------------
def pendant(o, u, y, z):
    """Teach pendant 12 x 14 x 3 (same grey-blue family as the HMI): screen, keys, E-stop, mode key, enabling switch on the back."""
    o.b(u, y, z, u + 12, y + 14, z + 3, "h", "pend")
    o.px(u, y, z - 1, z, ET.HMI_ROWS, "pend_f")
    o.b(u + 1, y + 14, z, u + 5, y + 15, z + 3, "y", "es_collar")
    o.b(u, y + 15, z - 1, u + 6, y + 17, z + 4, "r", "es_head")
    o.b(u + 8, y + 14, z + 1, u + 11, y + 15, z + 2, "q", "mode_key")
    o.b(u + 9, y + 15, z + 1, u + 11, y + 17, z + 2, "y", "mode_key")
    o.b(u + 3, y + 2, z + 3, u + 9, y + 11, z + 5, "k", "enable")                       # 3-position enabling switch (back)
    o.b(u + 3, y + 2, z + 5, u + 9, y + 3, z + 6, "b", "enable")
    o.b(u + 5, y + 7, z + 5, u + 7, y + 9, z + 6, "g", "enable_led")
    o.b(u, y + 2, z + 3, u + 2, y + 12, z + 5, "b", "strap")
    o.b(u + 10, y + 2, z + 3, u + 12, y + 12, z + 5, "b", "strap")


@reg("pendant", "Robot teach pendant 12 x 14 px (3/4 block)", "HMI family: screen, function keys, red E-stop, mode key on top; 3-position enabling switch and straps on the back")
def m_pendant():
    M = Mdl(1, 2, 1)
    o = Off(M)
    o.b(2, 0, 7, 14, 1, 14, "rald", "stand")
    o.rot("x", 22.5, 0, 1, 5)
    pendant(o, 2, 1, 5)
    o.norot()
    o.b(5, 0, 12, 11, 4, 14, "rald", "stand")
    M.lab("screen", 8, 11, 4)
    M.lab("E-STOP", 5, 19, 5)
    M.lab("mode key", 12, 17, 5)
    M.lab("function keys", 8, 6, 4)
    return M


def pxs(M, z, y, u0, u1, rows, tag="pxs"):
    """Pixel art on a +u facing side: rows top first, columns run towards +z."""
    n = len(rows)
    for i, r in enumerate(rows):
        j = 0
        while j < len(r):
            if r[j] == " ":
                j += 1
                continue
            k = j
            while k < len(r) and r[k] == r[j]:
                k += 1
            M.b(u0, y + n - 1 - i, z + j, u1, y + n - i, z + k, ET.LG.get(r[j], r[j]), tag)
            j = k


def controller(o, cable="down", pend=True):
    """Robot controller 1 x 2 x 1 (local origin u0 = 0, z0 = 0, door faces -z)."""
    M = o
    o.b(0, 0, 0, 16, 2, 16, "plinth", "plinth")
    o.b(0, 2, 0, 16, 32, 16, "ral", "body")
    o.b(1, 3, -1, 15, 31, 0, "door", "door")
    o.px(2, 28, -2, -1, ["kkkkkkkkkkkk", "rrrrrrrrrrrr", "kkkkkkkkkkkk"], "louvre")
    o.b(2, 22, -2, 14, 27, -1, "ind", "plate")
    o.px(4, 23, -3, -2, LOGO, "logo")
    o.px(3, 15, -2, -1, ["kkkkkkkkkkkk", "keeeeeeeeeek", "keEEEEEeEEek", "keeeeeeeeeek", "keEEEeEEEeek", "keeeeeeeeeek", "kkkkkkkkkkkk"][:7], "screen")
    ET.estop(o, 2, 8, -1, 6)
    ET.keyswitch(o, 10, 9, -1)
    o.px(2, 2 if False else 3, -2, -1, ["yyyyyy"] * 5, "mainsw_plate")
    o.b(3, 4, -4, 7, 6, -2, "r", "mainsw")
    # network port panel: two LEDs (link green, activity amber), RJ45 socket
    o.px(9, 3, -2, -1, ["ssssss", "sgsoss", "skkkks", "skwwks", "skkkks", "ssssss"], "netport")
    o.b(10, 4, -3, 14, 5, -2, "k", "netport") if False else None
    o.b(9, 3, -2, 15, 4, -1, "rald", "netport_rim")
    # cable gland plate on the left side + robot cable
    o.b(-2, 4, 4, 0, 10, 12, "k", "gland")
    o.b(-4, 6, 6, -2, 8, 10, "wblk", "robot_cable")
    o.b(-4, 0, 6, -3, 8, 10, "wblk", "robot_cable")
    # Ethernet plug and cable
    o.b(11, 4, -5, 13, 6, -3, "k", "plug")
    if cable == "down":
        o.b(11, 0, -6, 12, 5, -4, "tube", "eth")
        o.b(11, 0, -22, 12, 1, -4, "tube", "eth")
    else:
        o.b(11, 4, -6, 12, 34, -4, "tube", "eth")
    if pend:
        o.b(16, 24, 5, 18, 28, 11, "q", "hook")
        o.b(16, 20, 7, 20, 24, 9, "q", "hook")
        o.b(18, 11, 2, 21, 25, 14, "h", "pend")
        pxs(M.M if hasattr(M, "M") else M, 2 + (M.z if hasattr(M, "z") else 0), 11 + (M.y if hasattr(M, "y") else 0), 21 + (M.u if hasattr(M, "u") else 0), 22 + (M.u if hasattr(M, "u") else 0), ET.HMI_ROWS[::-1][::-1][:14])
        o.b(19, 25, 3, 22, 26, 7, "y", "es_collar")
        o.b(18, 26, 2, 22, 28, 8, "r", "es_head")
        o.b(19, 4, 7, 20, 11, 8, "wblk", "pend_cable")
        o.b(16, 4, 7, 20, 5, 8, "wblk", "pend_cable")


@reg("controller", "Robot controller 1 x 2 x 1", "own enclosure: main switch, E-stop, mode key, screen, network port (RJ45) to the PLC, teach pendant on its hook, robot cable")
def m_controller():
    M = Mdl(1, 2, 1, 1, 1)
    controller(Off(M))
    M.lab("network port (to PLC)", 12, 6, -3)
    M.lab("teach pendant", 19, 18, 8)
    M.lab("main switch", 5, 6, -4)
    M.lab("E-STOP", 5, 11, -3)
    M.lab("robot cable", -3, 8, 8)
    return M


# ---- safety ------------------------------------------------------------------------------------------------------
class Fence:
    """Fence geometry along u or z. a runs along the fence, b across (b < 0 = viewer side of the line for 'u')."""

    def __init__(s, M, along="u"):
        s.M, s.al = M, along

    def b(s, a0, y0, b0, a1, y1, b1, col, tag="fence"):
        if s.al == "u":
            s.M.b(a0, y0, b0, a1, y1, b1, col, tag)
        else:
            s.M.b(b0, y0, a0, b1, y1, a1, col, tag)


def fpost(F, a, b, h=32, interlock=False):
    F.b(a - 3, 0, b - 3, a + 3, 1, b + 3, "n", "post_base")
    F.b(a - 1, 1, b - 1, a + 1, h, b + 1, "y", "post")
    F.b(a - 1, h, b - 1, a + 1, h + 1, b + 1, "ytape", "post")


def fmesh(F, a0, a1, y0, y1, b, step=4):
    """Welded grey mesh 1 px thick with open cells."""
    for y in range(y0, y1 + 1, step):
        F.b(a0, y, b, a1, y + 1, b + 1, "mesh", "mesh")
    for a in range(a0, a1 + 1, step):
        F.b(a, y0, b, a + 1, y1 + 1, b + 1, "mesh", "mesh")


def fbay(F, a, b, kind="mesh", h=32):
    """Bay between posts at a and a + 32."""
    a0, a1 = a + 1, a + 31
    F.b(a0, h - 3, b - 1, a1, h - 1, b + 1, "y", "rail")
    if kind == "tunnel":
        F.b(a0, 20, b - 1, a1, 22, b + 1, "y", "rail")
        fmesh(F, a0, a1 - 1, 22, h - 4, b)
        return
    F.b(a0, 1, b - 1, a1, 7, b + 1, "y", "kick")
    F.b(a0 + 1, 3, b - 2, a1 - 1, 4, b - 1, "k", "kick") if False else None
    fmesh(F, a0, a1 - 1, 7, h - 4, b)


def fdoor(M, a, b, along="u", state="closed", h=32):
    """Hinged door in a bay (hinge at a, free edge at a + 32): yellow frame, mesh, handle, safety interlock switch on the free post."""
    F = Fence(M, along)
    a0, a1 = a + 2, a + 30
    if state == "closed":
        L = F
        c0, c1 = a0, a1
        bb = b
    else:
        L = Fence(M, "z" if along == "u" else "u")
        bb = a + 1
        c0, c1 = b, b + 28
    ba = bb if state != "closed" else b
    if state == "closed":
        L.b(c0, 1, ba - 1, c1, 3, ba + 1, "y", "leaf")
        L.b(c0, h - 4, ba - 1, c1, h - 2, ba + 1, "y", "leaf")
        L.b(c0, 1, ba - 1, c0 + 2, h - 2, ba + 1, "y", "leaf")
        L.b(c1 - 2, 1, ba - 1, c1, h - 2, ba + 1, "y", "leaf")
        L.b(c0 + 2, 3, ba - 1, c1 - 2, 9, ba + 1, "y", "leaf")
        fmesh(L, c0 + 2, c1 - 3, 9, h - 5, ba)
        L.b(c1 - 5, 14, ba - 3, c1 - 3, 22, ba - 1, "k", "handle")
        L.b(c1 - 5, 14, ba - 3, c1 - 3, 15, ba, "k", "handle")
        L.b(c1 - 5, 21, ba - 3, c1 - 3, 22, ba, "k", "handle")
        for yy in (6, 24):
            L.b(c0 - 1, yy, ba - 2, c0 + 1, yy + 3, ba + 2, "sted", "hinge")
    else:
        # open leaf swings towards the viewer-opposite side (inside the cell), seen edge-on along its length
        for yy in (6, 24):
            F.b(a0 - 1, yy, b - 2, a0 + 1, yy + 3, b + 2, "sted", "hinge")
        L.b(c0, 1, bb - 1, c1, 3, bb + 1, "y", "leaf")
        L.b(c0, h - 4, bb - 1, c1, h - 2, bb + 1, "y", "leaf")
        L.b(c0, 1, bb - 1, c0 + 2, h - 2, bb + 1, "y", "leaf")
        L.b(c1 - 2, 1, bb - 1, c1, h - 2, bb + 1, "y", "leaf")
        L.b(c0 + 2, 3, bb - 1, c1 - 2, 9, bb + 1, "y", "leaf")
        fmesh(L, c0 + 2, c1 - 3, 9, h - 5, bb)
    # safety interlock: switch body on the free post (front), actuator tongue on the door
    F.b(a + 29, 12, b - 5, a + 35, 24, b - 1, "wred", "interlock")
    F.b(a + 29, 12, b - 5, a + 35, 13, b - 1, "k", "interlock")
    F.b(a + 31, 20, b - 6, a + 33, 22, b - 5, "lit_g" if state == "closed" else "lit_r", "interlock_led")
    if state == "closed":
        F.b(a + 27, 15, b - 4, a + 29, 21, b - 2, "steel", "tongue")


def light_curtain(M, u, z, along="z", span=32, h=30, y0=2):
    """Emitter and receiver columns facing each other across `span`; thin red beam lines between."""
    def col(uu, zz, face, lens, led):
        M.b(uu - 2, 0, zz - 2, uu + 2, 1, zz + 2, "n", "foot")
        M.b(uu - 1, y0, zz - 1, uu + 2 if along == "u" else uu + 1, y0 + h, zz + 2 if along == "z" else zz + 1, "x", "lc")
        M.b(uu - 1, y0 + h, zz - 1, uu + 2, y0 + h + 2, zz + 2, "steel", "lc_cap") if False else None
    if along == "z":
        for zz, lens, led, nm in ((z, "R", "lit_a", "emitter"), (z + span, "u", "lit_g", "receiver")):
            M.b(u - 2, 0, zz - 2, u + 2, 1, zz + 2, "n", "foot")
            M.b(u - 2, y0, zz - 2, u + 2, y0 + h, zz + 2, "x", "lc")
            M.b(u - 2, y0 + h, zz - 2, u + 2, y0 + h + 2, zz + 2, "steel", "lc_cap")
            M.b(u - 2, y0 - 2, zz - 2, u + 2, y0, zz + 2, "steel", "lc_cap")
            lz0, lz1 = (zz + 2, zz + 3) if zz == z else (zz - 3, zz - 2)
            M.b(u - 1, y0 + 2, lz0, u + 1, y0 + h - 2, lz1, lens if False else ("R" if nm == "emitter" else "u"), "lens")
            M.b(u - 1, y0 + h + 2, zz - 1, u + 1, y0 + h + 3, zz + 1, led, "led")
        for k in range(6):
            M.b(u, y0 + 3 + k * 5, z + 3, u + 1, y0 + 4 + k * 5, z + span - 3, "lit_r", "beam")
    else:
        pass


def stack_light(M, u, z, y0, lit="g", pole=4):
    M.b(u - 3, y0, z - 3, u + 3, y0 + 1, z + 3, "n", "mount")
    M.b(u - 1, y0 + 1, z - 1, u + 1, y0 + 1 + pole, z + 1, "sted", "pole")
    y = y0 + 1 + pole
    for ch, on, off in (("g", "lit_g", "dim_g"), ("a", "lit_a", "dim_a"), ("r", "lit_r", "dim_r")):
        M.cyl("y", u, z, 4, y, y + 5, on if lit == ch else off, "lamp")
        M.b(u - 3, y + 5, z - 3, u + 3, y + 6, z + 3, "k", "lamp_sep")
        y += 6
    M.b(u - 2, y, z - 2, u + 2, y + 1, z + 2, "k", "lamp_top")


def op_panel(o, u, z):
    """Operator panel on a pedestal at the door: START, RESET, key switch, status lamp, E-stop."""
    o.b(u + 4, 0, z + 2, u + 8, 14, z + 6, "ral", "pedestal")
    o.b(u + 1, 0, z + 1, u + 11, 1, z + 7, "n", "pedestal")
    ET.box_wall(o, u, u + 12, 14, 30, z, 6)
    ET.pushbutton(o, u + 2, 24, z, "g")
    ET.pushbutton(o, u + 7, 24, z, "u")
    ET.keyswitch(o, u + 2, 17, z)
    ET.lamp(o, u + 8, 17, z, "g", True)
    ET.estop(o, u + 3, 29 if False else 15, z - 1, 6) if False else None


@reg("fence_panel", "Fence panels 2 x 2 blocks", "yellow posts with base plates, yellow frame and kick plate, grey welded mesh (open cells)")
def m_fence():
    M = Mdl(5, 3, 1, 1, 1)
    floor(M, -16, -16, 96, 32)
    F = Fence(M, "u")
    for a in (8, 40, 72):
        fpost(F, a, 8)
    fbay(F, 8, 8)
    fbay(F, 40, 8)
    M.lab("post + base plate", 8, 20, 4)
    M.lab("mesh", 24, 18, 6)
    M.lab("kick plate", 24, 4, 6)
    return M


def door_model(state):
    def fn():
        M = Mdl(5, 3, 2, 1, 1)
        floor(M, -16, -16, 96, 40)
        F = Fence(M, "u")
        for a in (8, 40, 72):
            fpost(F, a, 8)
        fbay(F, 8, 8)
        fdoor(M, 40, 8, "u", state)
        M.lab("safety interlock switch", 73, 22, 3)
        M.lab("door leaf + handle", 52, 20, 6)
        return M
    return fn


REG["fence_door_closed"] = door_model("closed")
REG["fence_door_open"] = door_model("open")
CAP["fence_door_closed"] = CAP["fence_door_open"] = ("", "")


@reg("lightcurtain", "Light curtain pair 3 blocks span", "emitter (amber LED) and receiver (green LED) columns on foot plates, red beams across the opening")
def m_lc():
    M = Mdl(2, 2, 3, 1, 1)
    floor(M, -16, -16, 48, 64)
    light_curtain(M, 16, 8, "z", 32, 28)
    M.lab("emitter", 16, 34, 8)
    M.lab("receiver", 16, 34, 40)
    M.lab("beams", 16, 18, 24)
    return M


@reg("stack_light", "Stack light tower (red / amber / green)", "left: running (green lit), right: fault (red lit); pole mount, black separators")
def m_stack():
    M = Mdl(2, 2, 1, 1, 1)
    floor(M, -16, -16, 48, 32)
    stack_light(M, 8, 8, 0, "g")
    stack_light(M, 24, 8, 0, "r")
    M.lab("green = run", 8, 14, 8)
    M.lab("amber = warning", 8, 20, 8)
    M.lab("red = fault", 24, 26, 8)
    return M


@reg("floor_marking", "Floor marking", "yellow / black hatched cell border, robot keep-out ring round the base, pallet and walkway lines")
def m_floor():
    M = Mdl(5, 1, 5, 1, 1)
    floor(M, -16, -16, 96, 96)
    for i in range(0, 80, 4):
        c = "ytape" if (i // 4) % 2 == 0 else "k"
        M.b(i, 0, 0, i + 4, 1, 3, c, "hatch")
        M.b(i, 0, 77, i + 4, 1, 80, c, "hatch")
        M.b(0, 0, i, 3, 1, i + 4, c, "hatch") if 0 < i < 76 else None
        M.b(77, 0, i, 80, 1, i + 4, c, "hatch") if 0 < i < 76 else None
    M.b(28, 0, 28, 52, 1, 52, "n", "plinth")
    M.b(24, 0, 24, 56, 1, 26, "lit_r", "ring")
    M.b(24, 0, 54, 56, 1, 56, "lit_r", "ring")
    M.b(24, 0, 26, 26, 1, 54, "lit_r", "ring")
    M.b(54, 0, 26, 56, 1, 54, "lit_r", "ring")
    M.b(8, 0, 40, 22, 1, 41, "w", "line")
    M.b(8, 0, 40, 9, 1, 66, "w", "line")
    M.b(8, 0, 65, 22, 1, 66, "w", "line")
    M.b(60, 0, 20, 76, 1, 21, "lit_g", "walkway")
    M.b(60, 0, 59, 76, 1, 60, "lit_g", "walkway")
    M.lab("keep-out ring", 40, 1, 25)
    M.lab("hatched border", 20, 1, 1)
    return M


# ---- tool lineup -------------------------------------------------------------------------------------------------
@reg("tools_lineup", "End effectors on a tool rack", "gripper, vacuum, electromagnet, welding torch, spray gun and a tool changer pair (master plate + tool plate)")
def m_tools():
    M = Mdl(5, 3, 4, 1, 1)
    floor(M, -4, -4, 84, 68)
    names = [["gripper", "vacuum", "magnet"], ["weld", "spray", "changer"]]
    texts = {"gripper": "2-finger gripper", "vacuum": "vacuum cups", "magnet": "electromagnet", "weld": "welding torch", "spray": "paint spray gun", "changer": "tool changer"}
    for r, row in enumerate(names):
        z = 14 + r * 36
        M.b(0, 48, z - 4, 80, 54, z + 4, "n", "rack")
        M.b(2, 0, z - 2, 6, 48, z + 2, "sted", "rack")
        M.b(74, 0, z - 2, 78, 48, z + 2, "sted", "rack")
        for i, nm in enumerate(row):
            cu = 16 + i * 24
            P = Plane(M, cu, z, "u+")
            P.box(-4, 46, -4, 4, 48, 4, "ind", "stub")
            f = Fr(P, 0, 46, -90)
            TOOLS[nm](f)
            M.lab(texts[nm], cu, 30, z - 4)
    return M


# ---- cell scene ---------------------------------------------------------------------------------------------------
def hatch_border(M, u0, z0, u1, z1, w=3):
    for i in range(u0, u1, 4):
        c = "ytape" if ((i - u0) // 4) % 2 == 0 else "k"
        M.b(i, 0, z0, min(i + 4, u1), 1, z0 + w, c, "hatch")
        M.b(i, 0, z1 - w, min(i + 4, u1), 1, z1, c, "hatch")
    for i in range(z0 + w, z1 - w, 4):
        c = "ytape" if ((i - z0) // 4) % 2 == 0 else "k"
        M.b(u0, 0, i, u0 + w, 1, min(i + 4, z1 - w), c, "hatch")
        M.b(u1 - w, 0, i, u1, 1, min(i + 4, z1 - w), c, "hatch")


def cable_tray(M, u0, u1, z, y, w=8):
    M.b(u0, y, z, u1, y + 1, z + w, "steel", "tray")
    M.b(u0, y + 1, z, u1, y + 3, z + 1, "steel", "tray")
    M.b(u0, y + 1, z + w - 1, u1, y + 3, z + w, "steel", "tray")
    for a in range(u0 + 2, u1, 6):
        M.b(a, y + 1, z + 1, a + 1, y + 2, z + w - 1, "sted", "rung")
    M.b(u0, y + 1, z + 2, u1, y + 2, z + 3, "tube", "eth_cable")
    M.b(u0, y + 1, z + 4, u1, y + 2, z + 6, "wblk", "cable")
    for a in (u0 + 2, u1 - 4):
        M.b(a, y - 4, z + 3, a + 2, y, z + 5, "sted", "tray_post")


def cell_scene():
    M = Mdl(11, 5, 9, 1, 1)
    floor(M, -16, -16, 192, 160)
    hatch_border(M, 6, 6, 154, 122)
    # conveyor from outside into the cell (belt along u, centre z = 52), ends at the pick position
    conveyor(M, -44, 45, 112, "u", 14, 14)
    crate(M, 58, 14, 46, 12)
    crate(M, 24, 14, 46, 12)
    # fence: front (door bay 80..112) and back along u, sides along z (left tunnel bay for the conveyor)
    Ff, Fz = Fence(M, "u"), Fence(M, "z")
    for a in (16, 48, 80, 112, 144):
        fpost(Ff, a, 16)
        fpost(Ff, a, 112)
    fbay(Ff, 16, 16)
    fbay(Ff, 48, 16)
    fdoor(M, 80, 16, "u", "closed")
    fbay(Ff, 112, 16)
    for a in (16, 48, 80, 112):
        fbay(Ff, a, 112)
    for a in (48, 80):
        fpost(Fz, a, 16)
        fpost(Fz, a, 144)
    fbay(Fz, 16, 16)
    fbay(Fz, 48, 16, "tunnel")
    fbay(Fz, 80, 16)
    for a in (16, 48, 80):
        fbay(Fz, a, 144)
    light_curtain(M, 20, 40, "z", 24, 20, 2)
    # robot (medium) faces -u, picking from the belt end, pallet to its +z side
    cu, cz = 100, 52
    sp = SPECS["medium"]
    e1, e2 = ik(sp["L1"], sp["L2"], 38, 8)
    robot6(M, cu, cz, "medium", "u-", (e1, e2, -90), "vacuum", labels=False)
    for a in (-1, 1):
        M.b(cu - 18, 0, cz + a * 18 - 1, cu + 18, 1, cz + a * 18 + 1, "lit_r", "keepout")
        M.b(cu + a * 18 - 1, 0, cz - 18, cu + a * 18 + 1, 1, cz + 18, "lit_r", "keepout")
    pallet_stack(M, 86, 82, 3, 26, 12)
    crate(M, 86 + 1 + 13 * 0, 5 + 27, 82 + 1, 12) if False else None
    # controller + PLC cabinet outside the back fence, tray between them, robot cable duct
    controller(Off(M, 24, 0, 124), cable="up")
    ET.cabinet(Off(M, 64, 0, 124), 0, 32, 32, 16, 1, "closed", window=True)
    cable_tray(M, 30, 80, 128, 38)
    M.b(30, 32, 128, 32, 38, 130, "tube", "riser") if False else None
    M.b(33, 0, 66, 39, 2, 122, "ytape", "duct")
    M.b(33, 0, 60, 90, 2, 66, "ytape", "duct")
    for a in range(36, 90, 6):
        M.b(a, 2, 60, a + 1, 3, 66, "k", "duct_mark") if False else None
    # operator panel at the door, stack light on the door post
    op_panel(Off(M, 0, 0, 0), 120, 4)
    stack_light(M, 144, 16, 33, "g")
    M.lab("medium robot", 100, 56, 40)
    M.lab("belt conveyor", -10, 16, 52)
    M.lab("light curtain", 20, 24, 40)
    M.lab("safety fence + door", 96, 32, 12)
    M.lab("interlock switch", 113, 22, 11)
    M.lab("operator panel", 126, 30, 6)
    M.lab("stack light", 144, 52, 16)
    M.lab("pallet", 99, 20, 95)
    M.lab("robot controller", 32, 34, 124)
    M.lab("PLC cabinet", 80, 34, 124)
    M.lab("cable tray (Ethernet)", 56, 42, 132)
    M.lab("robot cable duct", 36, 3, 90)
    M.lab("hatched floor border", 150, 1, 70)
    return M


REG["cell_scene"] = cell_scene
CAP["cell_scene"] = ("", "")


def mannequin2(M, u, z):
    mannequin(M, u, z)


def cobot_scene():
    M = Mdl(7, 3, 4, 1, 1)
    floor(M, -16, -16, 128, 80)
    # table 3 x 2 blocks, top at 14
    M.b(16, 12, 16, 64, 14, 48, "table", "table")
    M.b(16, 11, 16, 64, 12, 48, "tabled", "table")
    for a in (18, 60):
        for b in (18, 44):
            M.b(a, 0, b, a + 3, 11, b + 3, "tabled", "leg")
    o = Off(M, 0, 14, 0)
    e1, e2 = ik(22, 20, 24, -2)
    cobot(o, 30, 32, "u+", (e1, e2, -90))
    crate(M, 50, 14, 29, 6)
    crate(M, 38, 14, 40, 6)
    M.b(52, 14, 18, 62, 15, 26, "h", "tablet")
    M.b(53, 15, 19, 61, 16, 25, "e", "tablet") if False else None
    # control box under the table + ethernet
    M.b(40, 1, 22, 56, 11, 38, "ral", "ctrlbox")
    M.b(41, 4, 21, 55, 5, 22, "lit_g", "led") if False else None
    M.b(48, 3, 21, 52, 7, 22, "k", "port")
    mannequin(M, 90, 30)
    mannequin(M, 90, 30)
    M.lab("cobot (no fence)", 30, 62, 32)
    M.lab("player-sized mannequin 2 blocks", 90, 30, 30)
    M.lab("work table 3 x 2", 56, 12, 16)
    M.lab("cobot controller box", 48, 8, 21)
    return M


REG["cobot_scene"] = cobot_scene
CAP["cobot_scene"] = ("", "")


# ---- views, captions and sheets ----------------------------------------------------------------------------------
VIEWS = {}
TXT = {}


def V(key, name, yaw, pitch, title, sub, W=1400, H=1100, labels=False, focus=None):
    VIEWS[key] = (name, yaw, pitch, W, H, labels, focus)
    TXT[key] = (title, sub)


for _k, _bs, _reach in (("small", "1 x 1 base", "reach ~ 2 blocks"), ("medium", "2 x 2 base", "reach ~ 4 blocks")):
    for _p, _d in (("home", "folded, tool down"), ("down", "reaching down to a conveyor, vacuum gripper"), ("up", "reaching up, gripper")):
        V("%s_%s" % (_k, _p), "robot_%s_%s" % (_k, _p), -28 if _p != "down" else -20, -20,
          "%s 6-axis robot - %s" % (_k.capitalize(), _p), "%s, %s; %s. J1 base, J2 shoulder, J3 elbow, J4-J6 wrist, motors on the joints, black harness" % (_bs, _reach, _d),
          labels=(_p == "home"))
V("heavy_home", "robot_heavy_home", -28, -20, "Heavy palletising robot - home", "3 x 3 base, ~5 blocks reach, 4 axes with parallel rod keeping the boom level; vacuum layer gripper", W=1600, labels=True)
V("heavy_down", "robot_heavy_down", -28, -20, "Heavy palletising robot - placing on a pallet", "boom stays horizontal while the lower arm tilts; crate on vacuum cups over the pallet (3 layers)", W=1600)
V("heavy_up", "robot_heavy_up", -28, -20, "Heavy palletising robot - reaching up", "lower arm vertical, boom at maximum height (~6 blocks)", W=1600)
V("medium_close", "robot_medium_home", -35, -12, "Medium robot - wrist and elbow close-up", "joint caps, motors, harness; NX mark on the shoulder yoke", W=2200, H=1700,
  focus=((6, 26, 0), (72, 92, 30)))
V("cobot_ready", "cobot_ready", -28, -20, "Cobot - ready pose", "1 x 1 base, 6 axes, white tubes, grey caps, blue joint rings, green status light ring on the wrist", labels=True)
V("cobot_reach", "cobot_reach", -28, -20, "Cobot - picking from a table", "same cobot reaching over a work table, small 2-finger gripper", W=1600)
V("cobot_wrist", "cobot_reach", -20, -14, "Cobot - wrist close-up", "J4, J5 and J6 with blue rings, status light ring (green = OK) and the gripper", W=2400, H=1800,
  focus=((36, 8, 0), (62, 40, 30)))
for _t, _tt, _s in (("gripper", "2-finger parallel gripper", "body with rails, two sliding fingers with black pads, sensor LED, air port"),
                    ("vacuum", "Vacuum gripper", "cross bar with four bellows cups, blue vacuum hose"),
                    ("magnet", "Electromagnet", "steel pole face, copper coil band, cable gland with red / green lamps"),
                    ("weld", "Welding torch", "breakaway collar, bent copper neck, nozzle, wire, black hose"),
                    ("spray", "Paint spray gun", "body, side paint cup (blue), chrome nozzle, air + paint hoses"),
                    ("changer", "Tool changer plate", "master plate with locking collar, pneumatic couplers; tool-side plate shown separated")):
    V("tool_" + _t, "tool_" + _t, -32, -18, _tt, _s, W=1000, H=900)
V("tools_lineup", "tools_lineup", -18, -36, "End effectors on a tool rack", "gripper, vacuum, electromagnet, welding torch, spray gun, tool changer (two racks, 5 x 4 blocks)", W=1600, H=1300, labels=True)
V("controller_front", "controller", -22, -16, "Robot controller 1 x 2 x 1", "own enclosure with network port (RJ45), main switch, E-stop, mode key, screen; pendant on hook, robot cable out the side", W=1600, labels=True)
V("controller_side", "controller", 38, -14, "Robot controller - pendant side", "teach pendant hangs on its hook (coiled cable to the side connector)", W=1500)
V("controller_front_close", "controller", -8, -8, "Robot controller - front panel", "network port with link (green) and activity (amber) LEDs; Ethernet plug", W=2200, H=1600, focus=((0, 2, -8), (16, 32, 0)))
V("pendant_front", "pendant", -22, -18, "Teach pendant", "screen, function keys, E-stop, mode key", W=1400, labels=True)
V("pendant_back", "pendant", 155, -20, "Teach pendant - back", "black 3-position enabling switch (green dot), grip straps", W=1400)
V("fence_panel", "fence_panel", -25, -18, "Fence panels", "yellow posts + base plates, grey mesh, kick plate: 2 blocks wide, 2 high", W=1500, labels=True)
V("fence_door_closed", "fence_door_closed", -25, -18, "Cell door - closed", "hinged mesh door with handle and safety interlock switch (green LED = closed and locked)", W=1500, labels=True)
V("fence_door_open", "fence_door_open", -28, -22, "Cell door - open", "leaf swung in, interlock LED red: the robot cannot run", W=1500)
V("lightcurtain", "lightcurtain", -35, -16, "Light curtain pair", "emitter and receiver columns, red beams across the opening", W=1300, labels=True)
V("stack_light", "stack_light", -22, -14, "Stack light", "red / amber / green tower, two states", W=1300, labels=True)
V("floor_marking", "floor_marking", -25, -32, "Floor marking", "hatched border, keep-out ring, pallet and walkway lines", W=1500, labels=True)
V("scene_cell", "cell_scene", 18, -30, "Scene: robot cell", "medium robot picks crates from a Create-style belt, stacks them on a pallet; fence 8 x 6 blocks with door + interlock, light curtain at the belt entry, stack light, operator panel; controller (network port) and PLC cabinet outside, Ethernet cable tray between them",
  W=2600, H=1700, labels=True)
V("scene_cell_back", "cell_scene", -150, -28, "Scene: robot cell - from behind", "controller and PLC cabinet outside the fence, Ethernet tray, robot cable duct to the base", W=2400, H=1600)
V("scene_cobot", "cobot_scene", -30, -24, "Scene: cobot on a table, no fence", "cobot next to a player-sized mannequin (2 blocks); force-limited, light status ring, control box under the table", W=2200, H=1400, labels=True)
V("size_small_med_heavy", "size_compare", -25, -18, "Size comparison", "small (1 x 1), medium (2 x 2), heavy palletiser (3 x 3) next to a 2-block player outline", W=2600, H=1300)


def size_compare():
    M = Mdl(11, 7, 4, 1, 1)
    floor(M, -16, -16, 192, 80)
    robot6(M, 22, 32, "small", "u+", pose_set("small")["home"], "gripper", labels=False)
    robot6(M, 74, 32, "medium", "u+", pose_set("medium")["home"], "gripper", labels=False)
    robot_heavy(M, 140, 32, "u+", 90, "vacuum", labels=False)
    mannequin(M, 4, 56)
    M.lab("small 1x1", 22, 40, 32)
    M.lab("medium 2x2", 74, 76, 32)
    M.lab("heavy 3x3", 140, 112, 32)
    M.lab("player", 4, 30, 56)
    return M


REG["size_compare"] = size_compare
CAP["size_compare"] = ("", "")

SHEETS = [
    ("sheet_1_small_medium", "Industrial 6-axis robots - small (1x1) and medium (2x2)",
     ["small_home", "small_down", "small_up", "medium_home", "medium_down", "medium_up", "medium_close"], 3, 520),
    ("sheet_2_heavy", "Heavy palletising robot (3x3) and size comparison",
     ["heavy_home", "heavy_down", "heavy_up", "size_small_med_heavy"], 2, 640),
    ("sheet_3_cobot_tools", "Cobot and end effectors",
     ["cobot_ready", "cobot_reach", "cobot_wrist", "tools_lineup", "tool_gripper", "tool_vacuum", "tool_magnet", "tool_weld", "tool_spray", "tool_changer"], 3, 560),
    ("sheet_4_controller_safety", "Controller, teach pendant and cell safety",
     ["controller_front", "controller_side", "controller_front_close", "pendant_front", "pendant_back", "fence_panel", "fence_door_closed", "fence_door_open",
      "lightcurtain", "stack_light", "floor_marking"], 3, 520),
    ("sheet_5_scenes", "Scenes: robot cell and cobot workstation", ["scene_cell", "scene_cell_back", "scene_cobot"], 1, 1250),
]


def save_small(im, path):
    im.convert("RGB").quantize(colors=256, method=Image.Quantize.MEDIANCUT).save(path, optimize=True)


def main(args):
    os.makedirs(OUT, exist_ok=True)
    only = [a[5:] for a in args if a.startswith("only=")]
    keys = only[0].split(",") if only else list(VIEWS)
    names = sorted({VIEWS[k][0] for k in keys})
    mods, D = ET.build(names)
    ims = {}
    for k in keys:
        n, yaw, pit, W, H, lab, foc = VIEWS[k]
        im = ET.shot(mods, D, n, yaw, pit, W=W, H=H, labels=lab, focus=foc)
        ims[k] = im
        t, sub = TXT[k]
        save_small(ET.headed(im, t, sub), "%s/%s.png" % (OUT, k))
        print(k, im.size)
    if not only:
        for fn, heading, ks, cols, th in SHEETS:
            tiles = [(ims[k],) + TXT[k] for k in ks]
            tmp = "%s/_tmp.png" % OUT
            S = ET.sheet(tmp, heading, tiles, cols=cols, W=2600, th=th)
            save_small(S, "%s/%s.png" % (OUT, fn))
            os.remove(tmp)
            print(fn)
    shutil.rmtree(ET.SCR, ignore_errors=True)


if __name__ == "__main__":
    main(sys.argv[1:])
