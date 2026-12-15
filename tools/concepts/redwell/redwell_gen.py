# Redwell concept previews (NEW file, concept only, no mod asset). ASCII only.
#   . scratchpad/env.sh ; cd <scratch>/redwell ; python3 redwell_gen.py <out_dir>
# Reuses the render pipeline of tools/preview/preview3d.py (imported, not modified) and its palette.
import sys, os, math
OUT = sys.argv[1] if len(sys.argv) > 1 else "out"
os.makedirs(OUT, exist_ok=True)
sys.path.insert(0, "/home/user/minecraft-automation-/tools/preview")
sys.argv = [sys.argv[0], os.path.join(OUT, "_p3d")]   # (preview3d creates that folder; removed at the end)      # preview3d reads argv[1] for its own output dir
import preview3d as P
import textures as TX
from motor import new
from PIL import Image, ImageDraw, ImageFont

# extra colours of the Redwell look: warm graphite body, red band, per-function label colours
EXTRA = {"rwb": (74, 70, 70), "rwbd": (46, 43, 44), "rwband": (196, 38, 34), "rwchs": (92, 88, 86),
         "rwlab_psu": (240, 200, 60), "rwlab_cpu": (236, 236, 232), "rwlab_di": (70, 190, 90),
         "rwlab_do": (230, 140, 50), "rwlab_ai": (70, 150, 220), "rwlab_ao": (170, 110, 220), "rwlab_net": (60, 200, 200),
         "rwglass": (120, 150, 170)}
TX.PALS["mekanism"].update(EXTRA)
for k, v in EXTRA.items(): TX.COL.setdefault(k, v)

PITCH = 4   # px per slot: module 3 px wide + 1 px guide


def chassis(b, x0, n, oz=0, cover="none", fill=None, names=None, y0=0, mounted=False):
    """Redwell chassis of n slots (4 / 7 / 10 = 1 / 2 / 3 blocks wide, 1 block high, 1 deep). Front towards -z.
    cover: none | closed | open (flap lifted). fill: list of module kinds per slot (None = empty slot)."""
    w = n * PITCH + 2 if mounted else 16 * ((n * PITCH + 15) // 16)
    X = lambda x: x0 + x
    if y0:
        b_ = b
        b = lambda g, nm, f, t, c: b_(g, nm, [f[0], f[1] + y0, f[2]], [t[0], t[1] + y0, t[2]], c)
    b("ch", "back", [X(0), 0, oz + 13], [X(w), 16, oz + 16], "rwbd")           # backplane
    b("ch", "top", [X(0), 15, oz + 2], [X(w), 16, oz + 14], "rwchs")           # top rail with card guides
    b("ch", "bot", [X(0), 0, oz + 2], [X(w), 1, oz + 14], "rwchs")
    b("ch", "end_l", [X(0), 0, oz + 2], [X(1), 16, oz + 14], "rwchs")
    b("ch", "end_r", [X(w - 1), 0, oz + 2], [X(w), 16, oz + 14], "rwchs")
    b("ch", "band", [X(0), 14, oz + 1], [X(w), 15, oz + 2], "rwband")           # the red band, front of top rail
    b("ch", "band2", [X(0), 1, oz + 1], [X(w), 2, oz + 2], "rwband")
    off = (w - n * PITCH) // 2
    for i in range(n):
        xs = X(off + i * PITCH)
        k = fill[i] if fill and i < len(fill) else None
        if k is None:
            b("ch", "guide%d" % i, [xs + 1, 2, oz + 4], [xs + 2, 14, oz + 13], "rwbd")   # empty slot: guide + connector
            b("ch", "conn%d" % i, [xs, 6, oz + 12], [xs + 3, 10, oz + 13], "rwband")
        else:
            module(b, xs, k, oz, "m%d" % i)
    if cover == "closed":
        b("cv", "flap", [X(1), 2, oz], [X(w - 1), 14, oz + 1], "rwb")
        for i in range(n):
            b("cv", "win%d" % i, [X(off + i * PITCH + 1), 5, oz - 1], [X(off + i * PITCH + 2), 12, oz], "rwglass")
        b("cv", "latch", [X(w - 4), 7, oz - 1], [X(w - 2), 9, oz], "rwband")
    elif cover == "open":                                                       # flap hinged at the bottom, laid forward
        b("cv", "flap", [X(1), 1, oz - 12], [X(w - 1), 2, oz + 1], "rwb")
        b("cv", "flap_band", [X(1), 2, oz - 12], [X(w - 1), 3, oz - 11], "rwband")


def module(b, xs, kind, oz, tag):
    """Tall module, 3 px wide, 12 px high, 10 px deep: body, red band on top, label window, status LED, kind detail."""
    lab = {"psu": "rwlab_psu", "cpu1": "rwlab_cpu", "cpu2": "rwlab_cpu", "cpu3": "rwlab_cpu", "di": "rwlab_di", "do": "rwlab_do",
           "ai": "rwlab_ai", "ao": "rwlab_ao", "net": "rwlab_net"}[kind]
    wide = 3
    b("m", tag + "body", [xs, 2, oz + 3], [xs + wide, 14, oz + 13], "rwb")
    b("m", tag + "top", [xs, 12, oz + 1], [xs + wide, 14, oz + 3], "rwband")     # red latch band on top
    b("m", tag + "face", [xs, 3, oz + 2], [xs + wide, 12, oz + 3], "rwbd")
    b("m", tag + "lab", [xs, 9, oz + 1], [xs + wide, 11, oz + 2], lab)           # function colour strip
    b("m", tag + "led", [xs + 1, 7, oz + 1], [xs + 2, 8, oz + 2], "lampy" if kind == "psu" else "lampg")
    if kind in ("di", "do", "ai", "ao"):                                         # channel LEDs column
        for j in range(4):
            b("m", tag + "c%d" % j, [xs + 1, 3 + j, oz + 1], [xs + 2, 4 + j, oz + 2], "lampg" if (j % 2 == 0) else "plinth")
    if kind.startswith("cpu"):
        t = int(kind[3])
        b("m", tag + "key", [xs, 4, oz + 0], [xs + 1, 6, oz + 2], "brk")        # RUN / PROG key
        for j in range(t):                                                       # tier = number of marks
            b("m", tag + "t%d" % j, [xs + 2, 3 + 2 * j, oz + 1], [xs + 3, 4 + 2 * j, oz + 2], "rwlab_cpu")
    if kind == "psu":
        b("m", tag + "sw", [xs, 4, oz + 1], [xs + 2, 6, oz + 2], "plinth")
    if kind == "net":
        b("m", tag + "rj", [xs, 3, oz + 1], [xs + 3, 5, oz + 2], "busg")


def rw_cabinet(b, x0, bays, n, open_=False, fill=None, oz=0):
    """Redwell enclosure: `bays` sections of 1 block (16 px) wide, 2 high, 1 deep, like a Nordlogix cabinet. One chassis of n slots
    is mounted on the plate in the upper zone (y 14..30); lower zone: mains isolator + wiring duct; FE and network ports on the right side.
    Doors have a viewing window over the chassis, a filter-fan grille at the bottom, RUN / FAULT lamps in the red header."""
    w = 16 * bays
    X = lambda x: x0 + x
    b("cab", "plinth", [X(0), 0, oz], [X(w), 2, oz + 16], "plinth")
    b("cab", "back", [X(0), 2, oz + 15], [X(w), 31, oz + 16], "rwbd")
    b("cab", "side_l", [X(0), 2, oz], [X(1), 31, oz + 15], "rwb")
    b("cab", "side_r", [X(w - 1), 2, oz], [X(w), 31, oz + 15], "rwb")
    b("cab", "roof", [X(0), 31, oz], [X(w), 32, oz + 16], "rwbd")
    b("cab", "floor", [X(1), 2, oz], [X(w - 1), 3, oz + 15], "rwbd")
    b("cab", "mplate", [X(1), 3, oz + 14], [X(w - 1), 31, oz + 15], "plate")       # galvanised mounting plate
    b("cab", "red_roof", [X(0), 30, oz - 1], [X(w), 31, oz], "rwband") if False else None
    # lower zone: wiring duct and the mains isolator (red handle on yellow plate)
    b("in", "duct", [X(8), 5, oz + 10], [X(w - 3), 9, oz + 14], "duct")
    b("in", "iso_plate", [X(3), 4, oz + 9], [X(7), 11, oz + 14], "lampy")
    b("in", "iso_handle", [X(4), 6, oz + 8], [X(6), 9, oz + 9], "rwband")
    # ports on the right side: FE (red) and network (green)
    b("port", "fe", [X(w), 5, oz + 4], [X(w + 1), 9, oz + 8], "rs")
    b("port", "net", [X(w), 5, oz + 9], [X(w + 1), 9, oz + 13], "busg")
    # the chassis (mounted: frame = slots x 4 + 2 px), left aligned in the cabinet
    chassis(b, X(1), n, oz=oz, cover="none", fill=fill, y0=14, mounted=True)
    if not open_:
        for k in range(bays):
            x = 16 * k
            lo, hi = (1 if k == 0 else 0), (15 if k == bays - 1 else 16)
            b("door", "bot%d" % k, [X(x + lo), 3, oz - 1], [X(x + hi), 14, oz], "rwb")
            b("door", "grille%d" % k, [X(x + 4), 5, oz - 2], [X(x + 12), 9, oz - 1], "grate")           # filter fan
            b("door", "top%d" % k, [X(x + lo), 29, oz - 1], [X(x + hi), 31, oz], "rwb")
            b("door", "red%d" % k, [X(x + lo), 29, oz - 2], [X(x + hi), 30, oz - 1], "rwband")
            b("door", "barl%d" % k, [X(x + lo), 14, oz - 1], [X(x + lo + 2), 29, oz], "rwb")
            b("door", "barr%d" % k, [X(x + hi - 2), 14, oz - 1], [X(x + hi), 29, oz], "rwb")
            hx = x + (hi - 3 if k % 2 == 0 else lo + 1)
            b("door", "handle%d" % k, [X(hx), 18, oz - 3], [X(hx + 1), 25, oz - 1], "plinth")
        b("door", "lamp_run", [X(w - 7), 29, oz - 3], [X(w - 5), 30, oz - 2], "lampg") if False else None
        b("door", "lamp1", [X(2), 30, oz - 3], [X(4), 31, oz - 2], "lampg")      # RUN
        b("door", "lamp2", [X(5), 30, oz - 3], [X(7), 31, oz - 2], "lampr")      # FAULT
        return
    b("door", "door_l", [X(-1), 3, oz - 13], [X(0), 31, oz + 1], "rwb")
    b("door", "door_r", [X(w), 3, oz - 13], [X(w + 1), 31, oz + 1], "rwb")
    b("door", "door_l_red", [X(-1), 29, oz - 13], [X(0), 30, oz + 1], "rwband")
    b("door", "door_r_red", [X(w), 29, oz - 13], [X(w + 1), 30, oz + 1], "rwband")


def cabinets_sizes(b):
    b("pl", "slab", [-6, -1, -16], [150, 0, 20], "plinth")
    rw_cabinet(b, 0, 2, 4, True, ["psu", "cpu1", "di", "do"])
    rw_cabinet(b, 56, 3, 10, True, ["psu", "cpu3", "di", "di", "do", "do", "ai", "ao", "net", None])


def cab_nlx(b, open_):
    b("pl", "slab", [-6, -1, -16], [96, 0, 20], "plinth")
    P.cabinet(b, 0, open_=open_, bays=2, oz=0)
    rw_cabinet(b, 44, 2, 7, open_, FULL7)


def to_front(yaw=0, pitch=0): return (yaw, pitch)


def render(name, build, views, title, sub, W=1400, H=1000):
    m, b0 = new([4, 2, 1])
    def b(g, n, f, t, col):
        f = [int(math.floor(v)) for v in f]
        t = [max(int(math.ceil(v)), f[i] + 1) for i, v in enumerate(t)]
        b0(g, n, f, t, col)
    build(b)
    D = TX.build("mekanism", {name: m}, tag="rw_" + name, out_root=os.path.join(OUT, "_tex"))
    fa, at = D[name]
    q = TX.face_quads(m, fa, at, [0, 0, 0])
    for yaw, pitch, sfx in views:
        TX.titled(TX.render(q, yaw, pitch, W=W, H=H, top_margin=100), title, sub).save(os.path.join(OUT, "%s_%s.png" % (name, sfx)))
    print(name, "ok")

FULL7 = ["psu", "cpu2", "di", "do", "ai", "ao", "net"]
ISO, FRONT = (-24, -18, "iso"), (0, -2, "front")


def side_by_side(b):
    b("pl", "slab", [-6, -1, -8], [92, 0, 20], "plinth")
    P.cabinet(b, 0, open_=True, bays=2, oz=0)               # Nordlogix cabinet, open (existing look)
    chassis(b, 40, 7, oz=0, cover="none", fill=FULL7)       # Redwell 7 slot chassis next to it


def sizes(b):
    chassis(b, 0, 4, oz=0, fill=["psu", "cpu1", "di", "do"])
    chassis(b, 24, 7, oz=0, fill=FULL7)
    chassis(b, 64, 10, oz=0, fill=["psu", "cpu3", "di", "di", "do", "do", "ai", "ao", "net", None])


def modules_sheet(b):
    kinds = ["psu", "cpu1", "cpu2", "cpu3", "di", "do", "ai", "ao", "net"]
    b("fl", "slab", [-4, -1, -4], [4 * 9 * 3 + 12, 0, 24], "plinth")
    for i, k in enumerate(kinds):
        module(b, 4 + i * 8, k, 6, "s%d" % i)


if __name__ == "__main__":
    render("cabinet_closed", lambda b: rw_cabinet(b, 0, 2, 7, False, FULL7), (ISO, FRONT),
           "Armoire Redwell - porte fermee", "Hublot sur le chassis, voyants RUN / FAULT, grille de ventilation, ports FE (rouge) et reseau (vert)")
    render("cabinet_open", lambda b: rw_cabinet(b, 0, 2, 7, True, FULL7), ((-20, -14, "iso"), FRONT),
           "Armoire Redwell ouverte : chassis 7 fentes monte", "Chassis sur la plaque de montage, sectionneur general (poignee rouge) et goulotte en bas")
    render("cabinet_sizes", cabinets_sizes, ((-22, -18, "iso"), FRONT),
           "Deux tailles d'armoire", "3 travees : chassis 10 fentes ; 2 travees : chassis 4 ou 7 fentes (ici 4)")
    render("cab_vs_nlx_closed", lambda b: cab_nlx(b, False), ((-26, -18, "iso"), FRONT),
           "Armoires Nordlogix (gris clair) et Redwell (graphite) - fermees", "Memes dimensions 2 x 2 x 1 : gris clair a porte pleine / graphite a hublot et bandeau rouge")
    render("cab_vs_nlx_open", lambda b: cab_nlx(b, True), ((-26, -18, "iso"), FRONT),
           "Armoires Nordlogix (gris clair) et Redwell (graphite) - ouvertes", "Nordlogix : cartes etroites sur 2 rails ; Redwell : un chassis a modules hauts sur la plaque")
    render("chassis_closed", lambda b: chassis(b, 0, 7, cover="closed", fill=FULL7), (ISO, FRONT),
           "Chassis Redwell 7 fentes - capot ferme", "2 blocs de large, 1 de haut ; bandeau rouge, fenetres de voyants, verrou rouge")
    render("chassis_open", lambda b: chassis(b, 0, 7, cover="open", fill=FULL7), (ISO, FRONT),
           "Chassis Redwell 7 fentes - capot ouvert", "Alim, CPU, DI, DO, AI, AO, reseau : un module par fente, tous les modules de meme largeur")
    render("chassis_sizes", sizes, ((-20, -16, "iso"), (0, -2, "front")),
           "Les trois chassis : 4 / 7 / 10 fentes", "1, 2 et 3 blocs de large ; la derniere fente du 10 reste libre ; fond de panier rouge a vide")
    render("modules", modules_sheet, ((-16, -20, "iso"), (0, -2, "front")),
           "Modules Redwell", "Alim | CPU R1 R2 R3 (marques = niveau) | DI | DO | AI | AO | Reseau ; bandeau de couleur = fonction")
    render("side_by_side", side_by_side, ((-24, -20, "iso"), (0, -3, "front")),
           "Redwell a cote d'une armoire Nordlogix", "Armoire Nordlogix : modules etroits sur rail, bande petrole ; chassis Redwell : modules hauts, bandeau rouge")
