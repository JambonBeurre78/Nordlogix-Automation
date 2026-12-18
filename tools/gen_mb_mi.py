# Modern Industrialization / GregTech style multiblock set of the Nordlogix machining machines: 16 px textures (painters ported from the approved
# concept dist/previews/nlx_mfg_multiblock/mi_style_gen/tex.py), block models, item models, loot, recipes, lang en + fr, and the new layouts of
# layouts.json. Imported and driven by gen_manufacturing.py (never run alone, never hand-edit what it writes). ASCII only (accents as \u escapes).
import os, math
from PIL import Image

# ---- injected by gen_manufacturing.setup()
CTX = {}


def setup(**kw):
    CTX.update(kw)


# ------------------------------------------------------------------ texture painters (16 x 16)
def h(x, y, s=0):
    n = (x * 374761393 + y * 668265263 + s * 2147483647) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    return ((n ^ (n >> 16)) & 255) / 255.0


class Tile:
    def __init__(s, col=(0, 0, 0)):
        s.im = Image.new("RGBA", (16, 16), col + (255,))
        s.p = s.im.load()

    def P(s, x, y, c):
        if 0 <= x < 16 and 0 <= y < 16: s.p[x, y] = tuple(c[:3]) + (255,)

    def R(s, x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1): s.P(x, y, c)

    def noise(s, amt, seed=0):
        for y in range(16):
            for x in range(16):
                r, g, b, a = s.p[x, y]
                d = int((h(x, y, seed) - .5) * amt)
                s.p[x, y] = (max(0, min(255, r + d)), max(0, min(255, g + d)), max(0, min(255, b + d)), a)


def sh(c, f): return tuple(max(0, min(255, int(v * f))) for v in c)
def fill(c, nz=6, seed=0):
    t = Tile(c)
    t.noise(nz, seed)
    return t


def bevel(t, hi, lo):
    for i in range(16):
        t.P(i, 0, hi); t.P(0, i, hi); t.P(i, 15, lo); t.P(15, i, lo)


STEEL = (92, 112, 138); STEELD = (62, 76, 96); STEELL = (126, 148, 176)


def rivet(t, x, y, c=STEELL):
    t.P(x, y, c); t.P(x + 1, y + 1, sh(c, .45))


def plated_side():
    t = fill(STEEL, 7, 1); bevel(t, STEELL, STEELD)
    t.R(1, 7, 14, 7, STEELD); t.R(1, 8, 14, 8, sh(STEELL, .95))
    for (x, y) in ((2, 2), (12, 2), (2, 11), (12, 11)): rivet(t, x, y)
    t.R(5, 4, 10, 4, sh(STEEL, 1.1)); t.R(5, 11, 10, 11, sh(STEEL, .88))
    return t


def plated_top():
    t = fill(sh(STEEL, 1.05), 7, 2); bevel(t, STEELL, STEELD)
    for i in range(3, 13): t.P(i, 3, STEELD); t.P(i, 12, STEELD); t.P(3, i, STEELD); t.P(12, i, STEELD)
    for (x, y) in ((1, 1), (13, 1), (1, 13), (13, 13)): rivet(t, x, y)
    t.R(6, 6, 9, 9, sh(STEEL, .85)); t.R(7, 7, 8, 8, sh(STEEL, 1.15))
    return t


def stain_side():
    t = Tile((196, 204, 214))
    for y in range(16):
        for x in range(16): t.P(x, y, sh((196, 204, 214), 1.0 + (h(0, y, 3) - .5) * .09 + (h(x, y, 4) - .5) * .03))
    bevel(t, (240, 246, 250), (128, 136, 150))
    t.R(1, 1, 14, 1, (222, 228, 236)); t.R(1, 14, 14, 14, (150, 158, 170))
    t.R(6, 7, 9, 8, (60, 170, 190)); t.R(6, 9, 9, 9, (40, 120, 140))
    for (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)): t.P(x, y, (120, 128, 142))
    return t


def stain_top():
    t = Tile((206, 213, 222))
    for y in range(16):
        for x in range(16): t.P(x, y, sh((206, 213, 222), 1.0 + (h(x, 0, 5) - .5) * .08))
    bevel(t, (244, 248, 252), (136, 144, 158)); t.R(3, 3, 12, 12, (190, 198, 208)); t.R(4, 4, 11, 11, (210, 217, 226))
    return t


HEATB = (92, 88, 108)


def heat_side():
    t = fill(HEATB, 6, 6); bevel(t, (128, 124, 150), (58, 55, 72))
    for k in range(0, 16, 4):
        for i in range(8):
            t.P(i, int(k + abs(i - 3.5)), (60, 56, 76)); t.P(15 - i, int(k + abs(i - 3.5)), (60, 56, 76))
    t.R(2, 13, 4, 13, (226, 124, 48)); t.R(11, 13, 13, 13, (226, 124, 48))
    rivet(t, 2, 2, (150, 146, 172)); rivet(t, 12, 2, (150, 146, 172))
    return t


def heat_top():
    t = fill(sh(HEATB, 1.05), 6, 7); bevel(t, (128, 124, 150), (58, 55, 72)); t.R(3, 3, 12, 12, (74, 70, 92)); t.R(4, 4, 11, 11, (100, 96, 120))
    return t


def pipe_side(band=(60, 170, 190)):
    t = fill((70, 82, 100), 5, 8); bevel(t, STEELL, STEELD)
    prof = [(60, 68, 82), (104, 116, 134), (150, 162, 180), (186, 196, 210), (150, 162, 180), (96, 108, 126), (56, 62, 76)]
    for y0 in (2, 9):
        for i, c in enumerate(prof): t.R(1, y0 + i, 14, y0 + i, c)
        t.R(1, y0, 2, y0 + 6, (44, 50, 62)); t.R(13, y0, 14, y0 + 6, (44, 50, 62))
        t.R(7, y0, 8, y0 + 6, band); t.R(7, y0 + 3, 8, y0 + 3, sh(band, 1.3))
        t.P(1, y0 + 3, (190, 196, 206)); t.P(14, y0 + 3, (190, 196, 206))
    return t


def gear_side():
    t = fill((54, 62, 76), 5, 9); bevel(t, (96, 108, 130), (34, 40, 50))
    cx, cy = 7.5, 7.5
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - cx, y - cy); a = math.atan2(y - cy, x - cx)
            tooth = (int((a + math.pi) / (2 * math.pi) * 12) % 2 == 0)
            if r < 2.2: t.P(x, y, (28, 32, 40))
            elif r < 3.4: t.P(x, y, (140, 154, 176))
            elif r < 5.2: t.P(x, y, (92, 104, 126) if (x + y) % 7 else (104, 116, 138))
            elif r < 6.8 and tooth: t.P(x, y, (166, 180, 200))
            elif r < 6.4: t.P(x, y, (118, 130, 152))
    for (x, y) in ((1, 1), (14, 1), (1, 14), (14, 14)): t.P(x, y, (150, 160, 178))
    return t


def gear_top():
    t = fill((60, 68, 82), 5, 10); bevel(t, (96, 108, 130), (34, 40, 50)); t.R(4, 4, 11, 11, (44, 50, 62)); t.R(6, 6, 9, 9, (110, 122, 144))
    return t


def filt_side():
    t = fill((74, 90, 98), 4, 12); bevel(t, (130, 150, 160), (42, 52, 58))
    for y in range(2, 14):
        for x in range(2, 14):
            if (x + y) % 3 == 0: t.P(x, y, (34, 42, 48))
            elif (x - y) % 3 == 0: t.P(x, y, (150, 170, 178))
            else: t.P(x, y, (84, 100, 108))
    return t


def vent_top():
    t = fill((50, 56, 66), 4, 13); bevel(t, STEELL, (34, 38, 46))
    for y in range(2, 14):
        if y % 3 == 0: t.R(2, y, 13, y, (14, 16, 20))
        elif y % 3 == 1: t.R(2, y, 13, y, (118, 128, 146))
    for x in (4, 8, 12): t.R(x, 2, x, 13, (40, 44, 52))
    return t


def bed_top():
    t = fill((150, 158, 170), 6, 14); bevel(t, (200, 208, 218), (88, 96, 108))
    for y in (3, 7, 11):
        t.R(2, y, 13, y, (36, 40, 48)); t.R(2, y + 1, 13, y + 1, (112, 120, 132))
    return t


def bed_side():
    t = fill(STEEL, 6, 15); bevel(t, STEELL, STEELD); t.R(1, 1, 14, 3, (170, 178, 190)); t.R(1, 3, 14, 3, (110, 118, 130)); t.R(5, 8, 10, 12, STEELD)
    return t


def coil(c0, glow=None, seed=16):
    t = Tile((36, 40, 48)); t.noise(4, seed)
    prof = [sh(c0, .45), sh(c0, 1.0), sh(c0, 1.35), sh(c0, .8)]
    for y in range(16):
        c = prof[y % 4]
        for x in range(16):
            cc = c
            if x in (0, 15): cc = (28, 32, 38)
            elif x in (1, 14): cc = sh(c, .7)
            t.P(x, y, cc)
    if glow:
        for y in range(2, 16, 4): t.R(4, y, 11, y, glow)
    return t


def plinth_top():
    t = fill((60, 66, 78), 5, 17); bevel(t, (100, 110, 126), (36, 40, 50))
    for i in range(-16, 16, 4):
        for k in range(16):
            x, y = k, k + i
            if 1 <= x <= 14 and 1 <= y <= 14:
                for d in range(2): t.P(x, min(14, y + d), (244, 196, 36))
    return t


def plinth_side():
    t = fill((60, 66, 78), 5, 18); bevel(t, (100, 110, 126), (36, 40, 50)); t.R(1, 5, 14, 6, (244, 196, 36)); t.R(1, 9, 14, 9, (36, 40, 50))
    return t


def solid(c, seed=19, nz=8): return fill(c, nz, seed)


def line(t, x0, y0, x1, y1, c):
    n = max(abs(x1 - x0), abs(y1 - y0), 1)
    for i in range(n + 1): t.P(round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n), c)


def disc(t, cx, cy, r, c, ri=0):
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - cx, y - cy)
            if d <= r + .3 and d >= ri: t.P(x, y, c)


def pic_draw(t, pic, W, Y, A):
    if pic == "vmc":
        t.R(11, 3, 12, 11, W); t.R(5, 3, 12, 4, W); t.R(7, 5, 8, 8, sh(W, .8)); t.R(7, 9, 8, 9, Y); t.R(5, 10, 10, 10, A); t.R(3, 11, 13, 12, W)
    elif pic == "turn":
        t.R(3, 4, 5, 10, W); t.R(6, 5, 6, 5, Y); t.R(6, 9, 6, 9, Y); t.R(6, 6, 11, 8, A); t.R(10, 3, 12, 4, Y); t.R(11, 5, 11, 5, Y)
        t.R(9, 9, 13, 10, W); t.R(3, 12, 13, 12, W)
    elif pic == "laser":
        t.R(3, 3, 12, 4, W); t.R(7, 5, 8, 6, sh(W, .8)); t.R(7, 7, 8, 9, Y); t.P(6, 10, A); t.P(9, 10, A); t.P(7, 10, (255, 240, 180)); t.P(8, 10, (255, 240, 180)); t.R(3, 11, 12, 12, W)
    elif pic == "fdm":
        t.R(3, 11, 7, 12, W); t.R(4, 6, 5, 10, W); line(t, 5, 5, 9, 3, W); line(t, 5, 6, 9, 4, W); t.R(10, 4, 10, 6, Y)
        t.R(9, 7, 13, 7, A); t.R(9, 8, 13, 8, sh(A, .7)); t.R(9, 9, 13, 9, A); t.R(9, 10, 13, 10, sh(A, .7)); t.R(8, 11, 13, 12, W)
    elif pic == "sls":
        t.R(6, 3, 9, 4, W); line(t, 7, 5, 4, 9, Y); line(t, 8, 5, 11, 9, Y); t.R(3, 10, 12, 12, W); t.R(4, 9, 11, 9, A); t.R(6, 8, 9, 8, A)
    elif pic == "brake":
        t.R(5, 3, 10, 4, W); t.R(6, 5, 9, 5, W); t.R(7, 6, 8, 7, Y); t.R(2, 8, 5, 8, A); t.R(10, 8, 13, 8, A); t.R(6, 9, 6, 9, A); t.R(9, 9, 9, 9, A)
        t.R(3, 9, 5, 12, W); t.R(10, 9, 12, 12, W); t.R(6, 10, 9, 12, W); t.P(7, 10, (30, 36, 46)); t.P(8, 10, (30, 36, 46))
    elif pic == "wire":
        disc(t, 4, 7, 2.7, W); disc(t, 4, 7, 1.8, A); t.P(4, 7, (30, 36, 46)); disc(t, 11, 7, 2.7, W); disc(t, 11, 7, 1.8, A); t.P(11, 7, (30, 36, 46))
        t.R(6, 7, 9, 7, A); t.R(7, 6, 8, 8, Y); t.R(7, 7, 8, 7, (30, 36, 46)); t.R(3, 11, 12, 12, W)
    elif pic == "inject":
        t.R(2, 3, 5, 3, W); t.R(3, 4, 4, 5, W); t.R(2, 6, 9, 8, W); t.R(4, 5, 4, 9, Y); t.R(6, 5, 6, 9, Y); t.R(10, 4, 13, 10, A); t.R(11, 4, 11, 10, sh(A, .6)); t.R(10, 7, 10, 7, W); t.R(2, 11, 13, 12, W)


ACC = {"vmc": (60, 120, 220), "turn": (60, 120, 220), "laser": (240, 120, 40), "fdm": (240, 130, 40), "sls": (222, 216, 200),
       "brake": (60, 120, 220), "wire": (214, 130, 76), "inject": (240, 130, 40)}


def controller(pic, on):
    bgc = (16, 52, 64) if on else (22, 28, 36)
    t = fill(STEEL, 6, 20); bevel(t, STEELL, STEELD)
    t.R(1, 1, 14, 14, (30, 36, 46)); t.R(2, 2, 13, 13, bgc)
    if on:
        for i in range(2, 14): t.P(i, 2, (20, 90, 104)); t.P(2, i, (20, 90, 104))
    W = (222, 230, 240) if on else (110, 118, 130)
    Y = (250, 204, 40) if on else (120, 100, 40)
    A = ACC[pic] if on else sh(ACC[pic], .5)
    pic_draw(t, pic, W, Y, A)
    t.R(3, 13, 4, 13, (70, 220, 110) if on else (60, 36, 34)); t.R(6, 13, 12, 13, (30, 120, 140) if on else (36, 44, 54))
    return t


# ------------------------------------------------------------------ the blocks
# key -> (block id, side tile, top tile, name en, name fr, tip en, tip fr)
STRUCT = {
    "plated": ("mfg_plated_casing", "plated", "plated_t", "Plated Steel Casing", "Carcasse en acier plaqu\u00e9",
               "Basic wall of the machining multiblocks (tier 1). A hatch may replace it", "Paroi de base des multiblocs d'usinage (niveau 1). Une trappe peut la remplacer"),
    "frame": ("mfg_frame_column", "casing_corner", "casing_corner", "Frame Column", "Colonne de ch\u00e2ssis",
              "Corner column of the machining multiblocks. A hatch may replace it", "Colonne d'angle des multiblocs d'usinage. Une trappe peut la remplacer"),
    "stain": ("mfg_stainless_casing", "stain", "stain_t", "Stainless Casing", "Carcasse inox",
              "Stainless plating (tier 2): roof row of the machining multiblocks. A hatch may replace it", "Rev\u00eatement inox (niveau 2) : rang\u00e9e du toit des multiblocs d'usinage. Une trappe peut la remplacer"),
    "heat": ("mfg_heatproof_casing", "heat", "heat_t", "Heat-proof Casing", "Carcasse r\u00e9fractaire",
             "Heat-proof casing (tier 3) around hot processes: printing, sintering, moulding", "Carcasse r\u00e9fractaire (niveau 3) autour des proc\u00e9d\u00e9s chauds : impression, frittage, moulage"),
    "pipe": ("mfg_pipe_casing", "pipe", "plated_t", "Pipe Casing", "Carcasse \u00e0 tuyauterie",
             "Coolant and lubricant piping of a machining multiblock", "Tuyauterie de refroidissement et de lubrifiant d'un multibloc d'usinage"),
    "gear": ("mfg_gearbox_casing", "gear", "gear_t", "Gearbox Casing", "Carcasse de bo\u00eete d'engrenages",
             "Drive train of a machining multiblock", "Cha\u00eene cin\u00e9matique d'un multibloc d'usinage"),
    "filt": ("mfg_filter_casing", "filt", "filt", "Filter Casing", "Carcasse filtrante",
             "Chip and fume filter of a machining multiblock", "Filtre \u00e0 copeaux et fum\u00e9es d'un multibloc d'usinage"),
    "vent": ("mfg_vent_casing", "stain", "vent_t", "Muffler Vent Casing", "Carcasse \u00e0 \u00e9vent silencieux",
             "Exhaust vent in the roof of a machining multiblock", "\u00c9vent d'extraction dans le toit d'un multibloc d'usinage"),
    "glass": ("mfg_glass", "glass", "glass", "Machine Window Glass", "Vitre de machine",
              "See-through window of a machining multiblock", "Fen\u00eatre transparente d'un multibloc d'usinage"),
    "bed": ("mfg_bed_block", "bed", "bed_t", "T-slot Bed Block", "Bloc de table \u00e0 rainures en T",
            "Work table of a machining multiblock", "Table de travail d'un multibloc d'usinage"),
    "coilc": ("mfg_copper_coil", "coilc", "coilc", "Copper Coil Block", "Bloc de bobine de cuivre",
              "Copper winding (wire drawing machine)", "Bobinage de cuivre (machine de tr\u00e9filage)"),
    "coilh": ("mfg_heating_coil", "coilh", "coilh", "Heating Coil Block", "Bloc de r\u00e9sistance chauffante",
              "Heating coil (sintering, moulding)", "R\u00e9sistance chauffante (frittage, moulage)"),
    "coill": ("mfg_optics_coil", "coill", "coill", "Optics Coil Block", "Bloc de bobine optique",
              "Optics coil of the fibre laser", "Bobine optique du laser \u00e0 fibre"),
    "plinth": ("mfg_robot_plinth", "plinth", "plinth_t", "Robot Plinth", "Socle de robot",
               "Floor plate under the robot arm of the FDM cell", "Plaque de sol sous le bras robot de la cellule FDM"),
    "arm": ("mfg_robot_arm", None, None, "Robot Arm Display", "Bras robot d\u00e9coratif",
            "Static RA-6 style robot arm of the FDM cell: a decorative model, the printing itself is done by the machine logic", "Bras robot fa\u00e7on RA-6 immobile de la cellule FDM : un mod\u00e8le d\u00e9coratif, l'impression est faite par la logique de la machine"),
}
PICS = {"vmc": "vmc", "turning": "turn", "laser": "laser", "fdm": "fdm", "sls": "sls", "brake": "brake", "wire": "wire", "inject": "inject"}


def block_id(key): return STRUCT[key][0]


def all_tiles():
    D = {}
    for k, t in (("plated", plated_side()), ("plated_t", plated_top()), ("stain", stain_side()), ("stain_t", stain_top()),
                 ("heat", heat_side()), ("heat_t", heat_top()), ("pipe", pipe_side()), ("gear", gear_side()), ("gear_t", gear_top()),
                 ("filt", filt_side()), ("vent_t", vent_top()), ("bed", bed_side()), ("bed_t", bed_top()),
                 ("coilc", coil((196, 120, 70))), ("coilh", coil((226, 96, 40), (255, 190, 90), 17)), ("coill", coil((40, 150, 170), (150, 240, 250), 18)),
                 ("plinth", plinth_side()), ("plinth_t", plinth_top()),
                 ("p_dark", solid((52, 58, 68))), ("p_yel", solid((244, 196, 36))), ("p_white", solid((226, 232, 240))), ("p_plas", solid((240, 130, 40)))):
        D[k] = t.im
    for m, pic in PICS.items():
        D["ctl_" + m] = controller(pic, False).im
        D["ctl_" + m + "_on"] = controller(pic, True).im
    return D


# ------------------------------------------------------------------ models
def cube(side, top, glass=False):
    m = {"parent": "minecraft:block/cube_bottom_top",
         "textures": {"top": top, "bottom": top, "side": side, "particle": side}}
    if glass:
        m = {"parent": "minecraft:block/cube_all", "textures": {"all": side, "particle": side}, "render_type": "minecraft:translucent"}
    return m


def box(f, t, tex):
    return {"from": f, "to": t, "faces": {fc: {"texture": "#" + tex} for fc in ("north", "south", "east", "west", "up", "down")}}


def write_all():
    W, A, D, M, L, ing, RES = (CTX[k] for k in ("write", "A", "D", "M", "L", "ing", "RES"))
    tdir = os.path.join(A, "textures", "block", "mfg", "mb")
    os.makedirs(tdir, exist_ok=True)
    for k, im in all_tiles().items(): im.save(os.path.join(tdir, "mi_%s.png" % k))
    T = lambda n: M + ":block/mfg/mb/mi_" + n
    mdir = os.path.join(A, "models", "block", "mb")
    blocks = []
    for key, (bid, side, top, en, fr, ten, tfr) in STRUCT.items():
        if key == "arm":
            tex = {"base": M + ":block/robot_arm", "dark": T("p_dark"), "white": T("p_white"), "yel": T("p_yel"), "plas": T("p_plas"), "particle": M + ":block/robot_arm"}
            els = arm_full()
            W(os.path.join(mdir, "mi_" + key + ".json"), {"parent": "minecraft:block/block", "textures": tex, "elements": els})
        elif key == "glass":
            W(os.path.join(mdir, "mi_" + key + ".json"), cube(M + ":block/mfg/mb_glass", None, True))
        elif key == "frame":
            W(os.path.join(mdir, "mi_" + key + ".json"), cube(M + ":block/mfg/mb/casing_corner", M + ":block/mfg/mb/casing_corner"))
        else:
            W(os.path.join(mdir, "mi_" + key + ".json"), cube(T(side), T(top)))
        W(os.path.join(A, "blockstates", bid + ".json"), {"multipart": [{"apply": {"model": M + ":block/mb/mi_" + key}}]})
        W(os.path.join(A, "models", "item", bid + ".json"), {"parent": M + ":block/mb/mi_" + key})
        blocks.append(bid)
        L("block.mcautomation." + bid, en, fr)
        L("tip.mcautomation.%s.what" % bid, ten, tfr)
        L("tip.mcautomation.%s.power" % bid, "Needs no power", "Aucune alimentation")
        L("tip.mcautomation.%s.channels" % bid, "Structure block: place it where the plan says", "Bloc de structure : \u00e0 poser l\u00e0 o\u00f9 le plan l'indique")
        L("gui.mcautomation.plan.kind." + key, en, fr)
    L("gui.mcautomation.plan.kind.air", "Empty (air)", "Vide (air)")
    return blocks


def arm_full():
    return [box([1, 0, 1], [15, 3, 15], "base"), box([3, 3, 3], [13, 8, 13], "base"),          # RA-6 plinth + column
            box([4, 8, 4], [12, 10, 12], "dark"), box([6, 10, 6], [10, 15, 10], "white"),       # shoulder + upper arm
            box([5, 14, 5], [11, 16, 11], "dark"),                                                 # elbow (reaches the cell top)
            box([6.5, 10, 6.5], [9.5, 13, 9.5], "white"),
            box([9.5, 12, 6.5], [14, 14, 9.5], "white"), box([13, 10, 7], [15, 14, 9], "dark"),   # forearm out to the side, wrist
            box([13.5, 6, 7.5], [14.5, 10, 8.5], "yel"), box([12.5, 5, 6.5], [15.5, 6, 9.5], "plas")]   # tool head (extruder) with a plastic bead


def controllers(uvs_unused=None):
    """Controller models: plated cube with the machine overlay on the front (north); off / on."""
    W, A, M = CTX["write"], CTX["A"], CTX["M"]
    T = lambda n: M + ":block/mfg/mb/mi_" + n
    mdir = os.path.join(A, "models", "block", "mb")
    for m in PICS:
        for on in (False, True):
            name = "mi_%s_controller%s" % (m, "_on" if on else "")
            W(os.path.join(mdir, name + ".json"), {"parent": "minecraft:block/orientable", "textures": {
                "top": T("plated_t"), "side": T("plated"), "front": T("ctl_" + m + ("_on" if on else "")), "particle": T("plated")}})


# ------------------------------------------------------------------ manual, tutorials and docs text (from the layout data: nothing is written down twice)
import re, unicodedata

HAT = {"item_in": ("Item Input Bus", "Bus d'entree d'objets"), "item_out": ("Item Output Bus", "Bus de sortie d'objets"),
       "fluid": ("Coolant Hatch", "Trappe de refroidissement"), "fluid_in": ("Fluid Input Hatch", "Trappe d'entree de fluide"),
       "fe": ("Energy Hatch", "Trappe d'energie"), "net": ("Network Hatch", "Trappe reseau")}
OLD_SIZE = {"vmc": "3 x 2 x 3", "turning": "3 x 2 x 2", "laser": "3 x 3 x 2", "fdm": "3 x 2 x 2", "sls": "3 x 2 x 2", "brake": "3 x 2 x 2", "wire": "3 x 2 x 2", "inject": "3 x 2 x 2"}
SHELL = ("plated", "frame", "stain")


def ascii_(s):
    return unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode("ascii")


def structure_line(m, lang):
    """One paragraph of a machine chapter: size, working blocks and default hatches of the new layout (lang 0 = en, 1 = fr)."""
    from collections import Counter
    cnt = Counter(k for k in m.c.values() if k not in SHELL)
    air = m.W * m.D * m.H - len(m.c) - 0
    names = lambda k: STRUCT[k][3 + lang] if lang == 0 else ascii_(STRUCT[k][4])
    work = ", ".join("%d x %s" % (n, names(k)) for k, n in sorted(cnt.items(), key=lambda kv: -kv[1]))
    hs = ", ".join("%s (%d, %d, %d)" % (HAT[t][lang], c[0], c[1], c[2]) for (t, f, c, io, b) in m.hat)
    if lang == 0:
        return ("Structure: %d x %d x %d blocks, hollow inside (%d empty cells), controller in the middle of the front face one block above the floor. Walls of Plated Steel Casing, Frame Columns on the edges, Stainless Casing roof. "
                "Working blocks: %s. Default hatches (x left to right seen from the front, y depth, z up): %s; any plated, frame or stainless cell may hold a hatch. "
                "Machines built with the old %s layout keep working." % (m.W, m.D, m.H, air, work, hs, OLD_SIZE[m.key]))
    return ("Structure : %d x %d x %d blocs, creux a l'interieur (%d cellules vides), controleur au milieu de la face avant, un bloc au-dessus du sol. Murs en carcasse d'acier plaque, colonnes de chassis aux aretes, toit en carcasse inox. "
            "Blocs de travail : %s. Trappes par defaut (x de gauche a droite vu de face, y profondeur, z hauteur) : %s ; toute cellule plaquee, de chassis ou inox peut recevoir une trappe. "
            "Les machines construites avec l'ancien plan %s continuent de fonctionner." % (m.W, m.D, m.H, air, work, hs, OLD_SIZE[m.key]))


def patch_body(body, line, lang):
    """Replaces the 'Ports' paragraph (or an earlier 'Structure' one) of a chapter body by the structure paragraph."""
    out, done = [], False
    for ln in body.split("\n"):
        if re.match(r"^(Ports|Structure)\s?:", ln):
            out.append(line)
            done = True
        else:
            out.append(ln)
    assert done, body[:60]
    return "\n".join(out)


def patch_lang(d, idx, MI):
    for m in MI:
        k = "manual.mcautomation.%s.body" % m.key
        d[k] = patch_body(d[k], structure_line(m, idx), idx)


def patch_docs(path, titles, MI, lang):
    """docs/TUTORIALS_MACHINES(_fr).md: the same paragraph under each machine chapter (titles = chapter title of each machine id)."""
    lines = open(path).read().split("\n")
    cur = None
    by_title = {titles[m.key]: m for m in MI}
    for i, ln in enumerate(lines):
        if ln.startswith("## "): cur = by_title.get(ln[3:].strip())
        elif cur is not None and re.match(r"^(Ports|Structure)\s?:", ln): lines[i] = structure_line(cur, lang)
    open(path, "w").write("\n".join(lines))


def layouts_table(MI):
    """Markdown block of docs/MANUFACTURING.md (between the mb-layouts markers)."""
    out = ["| Machine (`id`) | Size x, y, z | Controller | Working blocks | Default hatches (x, y, z) |", "|---|---|---|---|---|"]
    from collections import Counter
    for m in MI:
        cnt = Counter(k for k in m.c.values() if k not in SHELL)
        work = ", ".join("%d %s" % (n, STRUCT[k][3]) for k, n in sorted(cnt.items(), key=lambda kv: -kv[1]))
        hs = ", ".join("%s (%d, %d, %d)" % (HAT[t][0], c[0], c[1], c[2]) for (t, f, c, io, b) in m.hat)
        out.append("| %s (`%s`) | %d x %d x %d | (%d, %d, %d) | %s | %s |" % (m.name, m.key, m.W, m.D, m.H, m.ctrl[0], m.ctrl[1], m.ctrl[2], work, hs))
    return "\n".join(out)


def patch_sections(path, sections):
    """Rewrites whole chapters of a tutorial md from the lang text: sections = [(title, body, after_title or None)]; a missing chapter is inserted after another."""
    text = open(path).read()
    for title, body, after in sections:
        txt = "## " + title + "\n\n" + "\n\n".join(l for l in body.split("\n") if l.strip()) + "\n\n"
        parts = re.split(r"(?m)^(?=## )", text)
        idx = next((i for i, q in enumerate(parts) if q.startswith("## " + title + "\n")), None)
        if idx is not None:
            parts[idx] = txt
        else:
            j = next(i for i, q in enumerate(parts) if q.startswith("## " + after + "\n"))
            parts.insert(j + 1, txt)
        text = "".join(parts)
    open(path, "w").write(text)
