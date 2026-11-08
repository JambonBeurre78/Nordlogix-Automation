# Nordlogix Automation - AMR (autonomous mobile robot) concept previews (isometric voxel renders, no game needed).
# Generic industrial look: white shells, NX orange bumpers, grey chassis, yellow/black floor tape. No real brand names or logos.
# Re-uses tools/preview/robots.py + electrotech.py (voxel builder Mdl / Off, renderer, sheets).
# Frame as electrotech: u right, y up, z depth, 1 unit = 1 px = 1/16 m. 1 block = 1 m.
# Usage:  nice -n 19 python3 amr.py [only=<view,view>]       ASCII only.
import os, sys, shutil
_LIB = "/tmp/claude-0/s/lib"
if os.path.isdir(_LIB):
    sys.path.insert(0, _LIB)
os.environ.setdefault("MEK_DIRS", ":".join([
    "/tmp/claude-0/s/x/assets/mekanism/textures/block",
    "/home/user/MekanismDieselGenerators/src/main/resources/assets/mekanismdieselgenerators/textures/block/itemtube",
    "/home/user/MekanismDieselGenerators/src/main/resources/assets/mekanismdieselgenerators/textures/block"]))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import electrotech as ET
import robots as RB
from electrotech import Mdl, Off, REG, CAP, COL, TX, Image

OUT = os.environ.get("AMR_OUT", "/home/user/minecraft-automation-/preview/amr")
for _k, _v in {"lit_c": (80, 220, 255), "dim_c": (30, 90, 110), "path": (156, 162, 168), "tile": (92, 96, 102), "tiled": (66, 70, 76),
               "amrw": (236, 238, 238), "amrg": (150, 156, 162), "rubber": (36, 36, 40), "rack": (60, 100, 150)}.items():
    COL[_k] = _v
    TX.PALS["mekanism"][_k] = _v


class L:
    """Oriented local frame: a = forward, b = sideways, y = up. face in u+ u- z+ z-."""
    def __init__(s, M, cu, cz, face="u+"):
        s.M, s.cu, s.cz, s.f = M, cu, cz, face

    def pt(s, a, b):
        return {"u+": (s.cu + a, s.cz + b), "u-": (s.cu - a, s.cz - b), "z+": (s.cu - b, s.cz + a), "z-": (s.cu + b, s.cz - a)}[s.f]

    def b(s, a0, y0, b0, a1, y1, b1, col, tag="p"):
        (u0, z0), (u1, z1) = s.pt(a0, b0), s.pt(a1, b1)
        s.M.b(u0, y0, z0, u1, y1, z1, col, tag)


def crate_l(o, a, y, b, sa=8, sb=8, h=6):
    o.b(a - sa // 2, y, b - sb // 2, a + sa // 2, y + h, b + sb // 2, "crate", "crate")
    o.b(a - sa // 2, y + h - 1, b - sb // 2, a + sa // 2, y + h, b + sb // 2, "crated", "crate")
    o.b(a - 1, y, b - sb // 2 - 1, a + 1, y + h, b + sb // 2 + 1, "ytape", "crate")


def tote_l(o, a, y, b, col="rack"):
    o.b(a - 4, y, b - 3, a + 4, y + 4, b + 3, col, "tote")
    o.b(a - 3, y + 3, b - 2, a + 3, y + 4, b + 2, "k", "tote")


def amr(M, cu, cz, face="u+", top="roller", load=None, status="lit_g", wide=False):
    """1 x 1 AMR cart, ~9 px tall. Wheels, casters under the shell, orange bumpers, scanners on the front corners."""
    o = L(M, cu, cz, face)
    for sa in (-1, 1):
        for sb in (-1, 1):
            o.b(sa * 5 - 1, 0, sb * 3.5 - 1, sa * 5 + 1, 3, sb * 3.5 + 1, "rubber", "caster")
    for sb in (-1, 1):                                    # drive wheels: tread + hub, visible at the sides below the shell
        b0, b1 = (5, 7) if sb > 0 else (-7, -5)
        o.b(-2, 0, b0, 2, 5, b1, "rubber", "wheel")
        o.b(-3, 1, b0, 3, 4, b1, "rubber", "wheel")
        h0, h1 = (7, 8) if sb > 0 else (-8, -7)
        o.b(-1, 2, h0, 1, 3, h1, "steel", "hub")
    o.b(-6, 3, -5, 6, 4, 5, "amrg", "skirt")
    o.b(-6, 4, -5, 6, 7, 5, "amrw", "shell")
    o.b(-3, 3, -4, 3, 4, 4, "k", "under")
    for sa in (-1, 1):                                    # rounded orange bumpers
        a0, a1 = (6, 7) if sa > 0 else (-7, -6)
        o.b(a0, 3, -6, a1, 6, 6, "ind", "bumper")
        a0, a1 = (7, 8) if sa > 0 else (-8, -7)
        o.b(a0, 3, -4, a1, 6, 4, "ind", "bumper")
        o.b(a0 if sa > 0 else a0, 6, -3, a1, 7, 3, "indd", "bumper")
    for sb in (-1, 1):                                    # status strip on both flanks + front
        b0, b1 = (5, 6) if sb > 0 else (-6, -5)
        o.b(-4, 5, b0, 4, 6, b1, status, "strip")
        o.b(-6, 4, b0, -4, 7, b1, "ind", "side_rail")
        o.b(4, 4, b0, 6, 7, b1, "ind", "side_rail")
    for sb in (-1, 1):                                    # safety laser scanners on the front corners
        b0, b1 = (3, 6) if sb > 0 else (-6, -3)
        o.b(3, 7, b0, 7, 9, b1, "k", "scanner")
        o.b(7, 7, b0, 8, 9, b1, "lit_c", "scanner_window")
        o.b(3, 9, b0, 6, 10, b1, "amrg", "scanner_cap")
    if top == "roller":
        o.b(-6, 7, -5, 6, 8, 5, "indd", "deck")
        for a in (-5, -2, 1, 4):
            o.b(a, 8, -5, a + 2, 10, 5, "steel", "roller")
            o.b(a, 9, -5, a + 2, 10, 5, "amrg", "roller")
        for sb in (-1, 1):
            b0, b1 = (4, 5) if sb > 0 else (-5, -4)
            o.b(-6, 8, b0, -3, 10, b1, "ind", "roller_frame")
    elif top == "flat":
        o.b(-6, 7, -5, 3, 8, 5, "indl", "deck")
    if load == "crate":
        crate_l(o, 0, 10, 0)
    elif load == "tote":
        tote_l(o, 0, 10, 0)
    return o


def mini_arm(M, cu, cz, d, e1, e2, e3=0, ring="lit_g"):
    """Small 6-axis arm (RA-6 style, ~0.8 m reach): white tubes, blue rings, grey caps, 2-finger gripper."""
    P = RB.Plane(M, cu, cz, d)
    sy, L1, L2 = 12, 13, 11
    M.b(cu - 5, 0, cz - 5, cu + 5, 2, cz + 5, "cobg", "base")
    M.cyl("y", cu, cz, 3, 2, sy - 2, "cobw", "j1")
    M.b(cu - 3, 4, cz - 3, cu + 3, 5, cz + 3, "cobb", "ring")
    P.disc(0, sy, 3.5, -3, 3, "cobw", 0, "j2")
    for sg in (-1, 1):
        P.disc(0, sy, 3.5, 3 if sg > 0 else -4, 4 if sg > 0 else -3, "cobb", 0, "ring")
        P.disc(0, sy, 2, 4 if sg > 0 else -5, 5 if sg > 0 else -4, "cobg", 0, "cap")
    A = RB.Fr(P, 0, sy, e1)
    A.b(0, L1, -2, 2, -2, 2, "cobw", "upper")
    A.b(L1 - 5, L1 - 3, -2.5, 2.5, -2.5, 2.5, "cobb", "ring")
    E = A.pt(L1, 0)
    P.disc(E[0], E[1], 3, -2.5, 2.5, "cobw", e2, "j3")
    for sg in (-1, 1):
        P.disc(E[0], E[1], 3, 2.5 if sg > 0 else -3.5, 3.5 if sg > 0 else -2.5, "cobb", e2, "ring")
        P.disc(E[0], E[1], 1.8, 3.5 if sg > 0 else -4.5, 4.5 if sg > 0 else -3.5, "cobg", e2, "cap")
    Fe = RB.Fr(P, E[0], E[1], e2)
    Fe.b(0, L2, -1.5, 1.5, -1.5, 1.5, "cobw", "fore")
    Fe.b(L2 - 4, L2 - 2, -2, 2, -2, 2, "cobb", "ring")
    W = Fe.pt(L2, 0)
    P.disc(W[0], W[1], 2.5, -2, 2, "cobw", e2, "j4")
    Fw = RB.Fr(P, W[0], W[1], e3)
    Fw.b(0, 4, -2, 2, -2, 2, "cobw", "j5")
    Fw.b(4, 5, -2.5, 2.5, -2.5, 2.5, ring, "status")
    Fw.b(5, 6, -2, 2, -2, 2, "steel", "flange")
    Fw.b(6, 9, -3, 3, -1.5, 1.5, "ind", "gripper")
    for sy_ in (-1, 1):
        y0, y1 = (2, 3) if sy_ > 0 else (-3, -2)
        Fw.b(9, 12, y0, y1, -1.5, 1.5, "k", "finger")


def amr_arm(M, cu, cz, face="u-", reach=(15, 1), status="lit_g"):
    """Mobile manipulator: same cart, flat deck with rails, mini arm on the rear half."""
    o = amr(M, cu, cz, face, "flat", None, status)
    for sb in (-1, 1):
        b0, b1 = (5, 6) if sb > 0 else (-6, -5)
        o.b(-6, 7, b0, 3, 8, b1, "ind", "deck_rail")
    u, z = o.pt(-1, 0)
    e1, e2 = RB.ik(13, 11, reach[0], reach[1])
    mini_arm(Off(M, 0, 8, 0), u, z, face, e1, e2)
    return o


def tugger(M, cu, cz, face="u+", trailers=2, load=True):
    o = L(M, cu, cz, face)
    for sa in (-1, 1):
        for sb in (-1, 1):
            o.b(sa * 5 - 1, 0, sb * 3.5 - 1, sa * 5 + 1, 3, sb * 3.5 + 1, "rubber", "caster")
    for sb in (-1, 1):
        b0, b1 = (5, 7) if sb > 0 else (-7, -5)
        o.b(-3, 0, b0, 3, 6, b1, "rubber", "wheel")
        o.b(-4, 1, b0, 4, 5, b1, "rubber", "wheel")
        h0, h1 = (7, 8) if sb > 0 else (-8, -7)
        o.b(-1, 2, h0, 1, 4, h1, "steel", "hub")
    o.b(-8, 3, -5, 7, 4, 5, "amrg", "skirt")
    o.b(-8, 4, -5, 6, 9, 5, "amrw", "shell")
    o.b(-8, 9, -5, 6, 10, 5, "indd", "top")
    o.b(-8, 3, -6, 6, 5, -5, "ind", "side_rail")
    o.b(-8, 3, 5, 6, 5, 6, "ind", "side_rail")
    for sb in (-1, 1):
        b0, b1 = (5, 6) if sb > 0 else (-6, -5)
        o.b(-6, 5, b0, 4, 6, b1, "lit_g", "strip")
    o.b(6, 3, -5, 7, 8, 5, "ind", "bumper")
    o.b(7, 3, -3, 8, 7, 3, "ind", "bumper")
    for sb in (-1, 1):
        b0, b1 = (3, 6) if sb > 0 else (-6, -3)
        o.b(3, 10, b0, 7, 12, b1, "k", "scanner")
        o.b(7, 10, b0, 8, 12, b1, "lit_c", "scanner_window")
        o.b(3, 12, b0, 6, 13, b1, "amrg", "scanner_cap")
    o.b(-7, 10, -2, -3, 18, 2, "amrw", "mast")                     # beacon mast
    o.b(-7, 18, -2, -3, 19, 2, "k", "mast_cap")
    o.b(-6, 19, -1, -4, 22, 1, "lit_a", "beacon")
    o.b(-3, 10, -4, 4, 11, 4, "ind", "pad")
    # hitch: plate + pin at the rear
    o.b(-12, 4, -2, -8, 6, 2, "steel", "hitch")
    o.b(-11, 6, -1, -9, 8, 1, "k", "hitch_pin")
    a = -12
    for i in range(trailers):
        o.b(a - 6, 4, -1, a, 5, 1, "steel", "drawbar")
        a0 = a - 6
        o.b(a0 - 16, 3, -5, a0, 5, 5, "amrg", "trailer_deck")
        o.b(a0 - 16, 5, -5, a0, 6, -4, "ind", "trailer_rail")
        o.b(a0 - 16, 5, 4, a0, 6, 5, "ind", "trailer_rail")
        o.b(a0 - 16, 5, -5, a0 - 15, 6, 5, "ind", "trailer_rail")
        for wa in (a0 - 4, a0 - 12):
            for sb in (-1, 1):
                b0, b1 = (5, 7) if sb > 0 else (-7, -5)
                o.b(wa - 2, 0, b0, wa + 2, 4, b1, "rubber", "wheel")
                o.b(wa - 1, 1, b0, wa + 1, 3, b1, "rubber", "wheel")
        o.b(a0 - 16, 1, -5, a0 - 14, 3, 5, "rubber", "axle") if False else None
        if load:
            if i == 0:
                crate_l(o, a0 - 8, 5, -2, 7, 7, 6)
                crate_l(o, a0 - 8, 5, 3, 6, 6, 5) if False else None
            else:
                tote_l(o, a0 - 8, 5, 0)
                tote_l(o, a0 - 8, 9, 0, "ind")
        a = a0 - 16
    return o


# ------------------------------------------------------------------------------------------------ infrastructure
def node_tile(M, cu, cz, kind="cross", lit=False):
    """Navigation node: 12 x 12 dark tile with yellow tape and a QR-like code patch (flat, 2 px cells)."""
    M.b(cu - 6, 0, cz - 6, cu + 6, 1, cz + 6, "tile", "node")
    M.b(cu - 6, 0, cz - 6, cu + 6, 1, cz - 5, "tiled", "node")
    T = lambda u0, z0, u1, z1, c="ytape": M.b(cu + u0, 1, cz + z0, cu + u1, 2, cz + z1, c, "tape")
    if kind == "cross":
        T(-5, -1, 5, 1)
        T(-1, -5, 1, 5)
    elif kind == "tee":
        T(-5, -1, 5, 1)
        T(-1, -5, 1, 0)
    elif kind == "end":
        T(-5, -1, 0, 1)
        T(1, -5, 3, 5, "k")
        T(1, -5, 3, -3)
        T(1, 3, 3, 5)
    elif kind == "dock":
        for sx in (-1, 1):
            for sz in (-1, 1):
                T(4 if sx > 0 else -5, 4 if sz > 0 else -5, 5 if sx > 0 else -4, 5 if sz > 0 else -4)
        T(-3, -1, 3, 1)
    pat = ["wkkw", "kwwk", "wkwk", "kkww"] if not lit else ["kwkw", "wwkk", "kwwk", "wkwk"]
    cu0, cz0 = {"cross": (1, 1), "tee": (2, 1), "end": (-5, 1), "dock": (-2, 2)}[kind]
    for i, r in enumerate(pat):
        for j, ch in enumerate(r):
            M.b(cu + cu0 + j * 1, 1, cz + cz0 + i * 1, cu + cu0 + j * 1 + 1, 2, cz + cz0 + i * 1 + 1, "w" if ch == "w" else "k", "code")


def hazard_edge(M, u0, z0, u1, z1, w=2):
    for i in range(u0, u1, 4):
        c = "ytape" if ((i - u0) // 4) % 2 == 0 else "k"
        M.b(i, 0, z0, min(i + 4, u1), 1, z0 + w, c, "hatch")
        M.b(i, 0, z1 - w, min(i + 4, u1), 1, z1, c, "hatch")


def charger(M, cu, cz, face="u+", docked=None):
    """Docking / charging station: floor plates under the AMR, ramp strip, wall cabinet with screen and status lights."""
    o = L(M, cu, cz, face)
    o.b(-9, 0, -8, 9, 1, 8, "tiled", "pad")
    hazard_edge(M, 0, 0, 0, 0) if False else None
    o.b(-9, 0, -8, 9, 1, -7, "ytape", "pad_edge")
    o.b(-9, 0, 7, 9, 1, 8, "ytape", "pad_edge")
    for sb in (-1, 1):                                     # charger plates (copper contacts) at the rear of the bay
        b0, b1 = (2, 5) if sb > 0 else (-5, -2)
        o.b(-8, 1, b0, -4, 2, b1, "copper", "plate")
        o.b(-8, 1, b0, -7, 2, b1, "brass", "plate")
    o.b(-5, 1, -1, 7, 2, 1, "ytape", "guide")
    # cabinet behind the plates
    o.b(-16, 0, -8, -10, 30, 8, "wall", "cab_base") if False else None
    o.b(-18, 0, -8, -10, 28, 8, "amrg", "cabinet")
    o.b(-18, 26, -8, -10, 28, 8, "ind", "cab_top")
    o.b(-18, 0, -8, -10, 3, 8, "k", "cab_plinth")
    o.b(-10, 15, -6, -9, 24, 6, "k", "screen_frame")
    o.b(-9, 17, -4, -8, 22, 4, "e", "screen")
    o.b(-9, 19, -3, -8, 20, 0, "E", "screen_bar")
    o.b(-10, 8, -6, -9, 14, 6, "amrw", "door")
    o.b(-10, 5, -5, -9, 6, -2, "lit_g", "led")
    o.b(-10, 5, -1, -9, 6, 2, "dim_a", "led")
    o.b(-10, 5, 2, -9, 6, 5, "dim_r", "led")
    o.b(-10, 9, 4, -9, 12, 5, "steel", "handle")
    o.b(-10, 25, -4, -9, 26, 4, "lit_g", "state_strip")
    # contact blades on the cabinet face (meet the AMR rear bumper) + cable
    o.b(-10, 2, -3, -8, 4, -1, "copper", "blade")
    o.b(-10, 2, 1, -8, 4, 3, "copper", "blade")
    o.b(-10, 1, 6, -8, 3, 8, "k", "cable")
    return o


def roller_table(M, o, a0, a1, y=8, w=11, legs=True):
    """Roller conveyor end in oriented frame: rails, rollers, legs; top of rollers at y + 1."""
    o.b(a0, y - 2, -w, a1, y, -w + 2, "ind", "rail")
    o.b(a0, y - 2, w - 2, a1, y, w, "ind", "rail")
    a = a0 + 1
    while a + 2 <= a1:
        o.b(a, y - 1, -w + 2, a + 2, y + 1, w - 2, "steel", "roller")
        o.b(a, y, -w + 2, a + 2, y + 1, w - 2, "amrg", "roller")
        a += 4
    if legs:
        for sb in (-1, 1):
            for aa in (a0 + 1, a1 - 3):
                b0, b1 = (w - 2, w) if sb > 0 else (-w, -w + 2)
                o.b(aa, 0, b0, aa + 2, y - 2, b1, "andesd", "leg")
    o.b(a1 - 1, y - 2, -w, a1, y + 3, w, "k", "stop")                 # end stop


def rack(M, cu, cz, face="z-", bays=2, levels=3, loads=True):
    """Pallet rack: blue uprights, orange beams, crates on the shelves; opening toward `face` direction (front = a+)."""
    o = L(M, cu, cz, face)
    w, d, lv = bays * 16, 12, 14
    h = levels * lv + 2
    for i in range(bays + 1):
        for sa in (-1, 1):
            b = -w // 2 + 16 * i
            a0 = sa * (d // 2) - (1 if sa > 0 else 0) - (0 if sa > 0 else 0)
            o.b(sa * d // 2 - (2 if sa > 0 else 0), 0, b - (0 if i == 0 else 1), sa * d // 2 + (0 if sa > 0 else 2), h, b + (2 if i == 0 else 1), "rack", "upright")
    for l in range(levels):
        y = 4 + l * lv
        for sa in (-1, 1):
            o.b(sa * d // 2 - (2 if sa > 0 else 0), y, -w // 2, sa * d // 2 + (0 if sa > 0 else 2), y + 2, w // 2, "ind", "beam")
        o.b(-d // 2, y + 1, -w // 2, d // 2, y + 2, w // 2, "mesh", "shelf")
        if loads:
            for i in range(bays):
                bc = -w // 2 + 8 + 16 * i
                if (i + l) % 3 == 0:
                    continue
                if (i + l) % 2 == 0:
                    crate_l(o, 0, y + 2, bc, 9, 10, 8)
                else:
                    tote_l(o, 0, y + 2, bc)
                    tote_l(o, 0, y + 6, bc, "ind")
    return o


# ------------------------------------------------------------------------------------------------ models
def reg(name, fn):
    REG[name] = fn
    CAP[name] = ("", "")


def m_small():
    M = Mdl(2, 1, 2, 1, 1)
    RB.floor(M, -4, -4, 36, 36)
    node_tile(M, 16, 16, "cross")
    amr(M, 16, 16, "u-", "roller", "crate")
    return M


def m_arm():
    M = Mdl(2, 3, 2, 1, 1)
    RB.floor(M, -4, -4, 36, 36)
    node_tile(M, 16, 16, "cross")
    amr_arm(M, 16, 16, "u-", (15, 1))
    return M


def m_tugger():
    M = Mdl(5, 2, 2, 1, 1)
    RB.floor(M, -4, -4, 84, 36)
    tugger(M, 16, 16, "u-")
    return M


def m_family():
    M = Mdl(8, 3, 2, 1, 1)
    RB.floor(M, -4, -4, 132, 36)
    amr(M, 16, 16, "u-", "roller", "crate")
    amr_arm(M, 48, 16, "u-", (15, 1))
    tugger(M, 84, 16, "u-")
    RB.mannequin(M, 120, 16)
    return M


def m_markers():
    M = Mdl(4, 1, 3, 1, 1)
    RB.floor(M, -4, -4, 68, 52)
    kinds = ["cross", "tee", "end", "dock", "cross", "tee"]
    for i, k in enumerate(kinds):
        node_tile(M, 12 + 20 * (i % 3), 12 + 20 * (i // 3), k, lit=(i % 2 == 1))
    hazard_edge(M, 2, 40, 62, 46, 2)
    M.b(2, 0, 34, 62, 1, 35, "path", "path")
    return M


def m_charger():
    M = Mdl(3, 2, 2, 1, 1)
    RB.floor(M, -4, -4, 52, 36)
    charger(M, 24, 16, "u-")
    return M


def m_charger_docked():
    M = Mdl(3, 2, 2, 1, 1)
    RB.floor(M, -4, -4, 52, 36)
    charger(M, 24, 16, "u-")
    amr(M, 24, 16, "u-", "flat", None, "lit_a")
    return M


def m_station():
    """Pick / drop station: roller conveyor end + docked AMR + rack + stack light."""
    M = Mdl(7, 3, 4, 1, 1)
    RB.floor(M, -4, -4, 116, 76)
    node_tile(M, 76, 24, "dock")
    hazard_edge(M, 60, 6, 100, 42, 2)
    amr(M, 76, 24, "u-", "roller", "crate")
    o = L(M, 62, 24, "u-")                                # conveyor end touches the AMR front, rollers at deck height
    roller_table(M, o, 0, 36, 9, 9)
    crate_l(o, 14, 10, 0, 10, 10, 7)
    rack(M, 40, 62, "z-", 2, 3)
    RB.stack_light(M, 8, 44, 0, "g", 10)
    return M


def m_scene():
    M = Mdl(13, 6, 9, 1, 1)
    RB.floor(M, -16, -16, 224, 160)
    nu, nz = [88, 120, 152, 184], [24, 56, 88, 120]
    for z in nz:                                           # faint path lines between nodes
        for a, b in zip(nu[:-1], nu[1:]):
            M.b(a + 7, 0, z - 1, b - 7, 1, z + 1, "path", "path")
    for u in nu:
        for a, b in zip(nz[:-1], nz[1:]):
            M.b(u - 1, 0, a + 7, u + 1, 1, b - 7, "path", "path")
    for i, u in enumerate(nu):
        for j, z in enumerate(nz):
            node_tile(M, u, z, "dock" if (u, z) in ((88, 88), (184, 120)) else ("tee" if i in (0, 3) and j not in (0, 3) else "cross"), lit=(i + j) % 2 == 1)
    # robot cell (left): hatched border, medium robot, roller table, crates
    RB.hatch_border(M, 4, 48, 76, 128, 3)
    RB.robot6(M, 28, 88, "medium", "u+", RB.pose_set("medium")["down"], "gripper", labels=False)
    o = L(M, 80, 88, "u-")
    roller_table(M, o, 0, 44, 9, 9)
    crate_l(o, 20, 10, 0, 10, 10, 7)
    crate_l(o, 34, 10, 0, 10, 10, 7)
    RB.stack_light(M, 12, 56, 0, "g", 8)
    # carrier AMR docked at the roller table, node (88, 88)
    amr(M, 90, 88, "u-", "roller", "crate")
    # rack with the mobile manipulator in front of it
    rack(M, 136, 146, "z-", 3, 3)
    amr_arm(M, 152, 118, "z+", (15, 1))
    # charger bay (back right) with a docked AMR
    charger(M, 184, 120, "z-")
    amr(M, 184, 120, "z-", "flat", None, "lit_a")
    RB.mannequin(M, 196, 24)
    return M


reg("amr_small", m_small)
reg("amr_arm", m_arm)
reg("amr_tugger", m_tugger)
reg("amr_family", m_family)
reg("infra_markers", m_markers)
reg("infra_charger", m_charger)
reg("infra_charger_docked", m_charger_docked)
reg("infra_station", m_station)
reg("scene_amr", m_scene)

VIEWS, TXT = {}, {}


def V(key, name, yaw, pitch, title, sub, W=1400, H=1100, focus=None):
    VIEWS[key] = (name, yaw, pitch, W, H, False, focus)
    TXT[key] = (title, sub)


V("small_34", "amr_small", -30, -24, "AMR small - 3/4 view", "1 x 1 block cart, ~10 px (0.6 m) tall with rollers + crate; white shell, orange bumpers, scanners on the front corners", W=1400, H=1000)
V("small_back", "amr_small", 150, -24, "AMR small - rear 3/4", "rear bumper, side status strips (green = ok / amber = charging / red = fault), drive wheels under the shell", W=1400, H=1000)
V("small_close", "amr_small", -38, -18, "AMR small - front corner close-up", "safety laser scanner (cyan window) over the bumper, status strip, drive wheel + caster below", W=2200, H=1600, focus=((0, 0, 0), (32, 22, 32)))
V("arm_34", "amr_arm", -30, -24, "AMR with mini arm - 3/4 view", "same cart with a flat deck and a small RA-6 style 6-axis arm (~0.8 m reach) on the rear half", W=1500, H=1200)
V("arm_close", "amr_arm", -26, -14, "AMR with mini arm - close-up", "arm base on the deck, blue joint rings, status ring, 2-finger gripper; cart bumper + scanner", W=2200, H=1700, focus=((-14, 0, 0), (34, 44, 32)))
V("tug_34", "amr_tugger", -30, -24, "AMR tugger with 2 trailers - 3/4 view", "taller cart with beacon mast and hitch pulling two 1-block trailers (crate / totes); ~4.5 blocks long", W=1700, H=1100)
V("tug_close", "amr_tugger", -34, -16, "AMR tugger - hitch close-up", "hitch plate + pin, drawbar, trailer deck with orange rails", W=2200, H=1500, focus=((0, 0, 0), (50, 26, 32)))
V("family", "amr_family", -28, -24, "AMR family with a 2-block player outline", "small carrier, mobile manipulator and tugger", W=2000, H=1100)
V("markers_34", "infra_markers", -30, -34, "Floor marker blocks", "navigation nodes with yellow tape: crossing, T, end stop, docking; QR-like code patch; hazard edge + stop line", W=1500, H=1100)
V("markers_close", "infra_markers", -22, -26, "Floor marker blocks - close-up", "dark tile 12 x 12 px with tape cross and code patch", W=2200, H=1500, focus=((0, 0, 0), (50, 4, 30)))
V("charger_34", "infra_charger", -30, -24, "Charging station", "floor pad with copper charger plates, guide tape and a cabinet (screen, 3 status LEDs, state strip)", W=1500, H=1100)
V("charger_docked", "infra_charger_docked", -30, -24, "Charging station - AMR docked", "AMR backs onto the plates, strip turns amber while charging", W=1500, H=1100)
V("charger_close", "infra_charger_docked", -38, -14, "Charging station - cabinet close-up", "screen, status LEDs, door handle, contact blades on the AMR rear bumper", W=2200, H=1600, focus=((10, 0, 4), (44, 30, 28)))
V("station_34", "infra_station", -30, -24, "Pick / drop station", "roller conveyor end at deck height, docked AMR passes a crate across, pallet rack behind, stack light", W=1800, H=1200)
V("station_close", "infra_station", -34, -16, "Pick / drop station - transfer close-up", "AMR rollers meet the conveyor rollers; end stop and dock marker", W=2200, H=1500, focus=((24, 0, 4), (92, 24, 44)))
V("scene_34", "scene_amr", -30, -32, "Scene: AMR floor", "3 AMRs on a 4 x 4 node grid between a robot cell with roller table, a pallet rack and a charger; faint path lines on the floor", W=2600, H=1700)
V("scene_back", "scene_amr", -62, -26, "Scene: AMR floor - other side", "mobile manipulator at the rack, carrier docking at the cell, charging AMR in its bay", W=2600, H=1700)
V("scene_close", "scene_amr", -32, -26, "Scene: AMR floor - cell and rack close-up", "robot cell with the roller table and hatched border; rack and charger", W=2400, H=1700, focus=((0, 0, 40), (110, 40, 130)))

SHEETS = [
    ("sheet_1_amr", "AMRs - small carrier, mini-arm mobile manipulator, tugger",
     ["small_34", "small_back", "small_close", "arm_34", "arm_close", "tug_34", "tug_close", "family"], 3, 520),
    ("sheet_2_infra", "AMR infrastructure - floor markers, charging station, pick / drop station",
     ["markers_34", "markers_close", "charger_34", "charger_docked", "charger_close", "station_34", "station_close"], 3, 520),
    ("sheet_3_scene", "Scene: AMR floor between robot cell, rack and charger", ["scene_34", "scene_back", "scene_close"], 1, 1250),
]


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
        RB.save_small(ET.headed(im, t, sub), "%s/%s.png" % (OUT, k))
        print(k, im.size)
    if not only:
        for fn, heading, ks, cols, th in SHEETS:
            tiles = [(ims[k],) + TXT[k] for k in ks]
            tmp = "%s/_tmp.png" % OUT
            S = ET.sheet(tmp, heading, tiles, cols=cols, W=2600, th=th)
            RB.save_small(S, "%s/%s.png" % (OUT, fn))
            os.remove(tmp)
            print(fn)
    shutil.rmtree(ET.SCR, ignore_errors=True)


if __name__ == "__main__":
    main(sys.argv[1:])
