# Preview renders of the automation blocks (concept stage, nothing in a mod yet).
# Reuses the voxel texture / render pipeline of Mekanism Diesel Generators (pack/src of that repo):
#   PYTHONPATH=<MDG>/pack/src MEK_DIRS=... python3 preview3d.py [out_dir]
# 1 px = 1/16 block, front of every block towards -z (north). ASCII only.
import sys, os, math
import textures as TX
from motor import new

OUT = sys.argv[1] if len(sys.argv) > 1 else "preview"
os.makedirs(OUT, exist_ok=True)

# palette of this mod (painted steel cabinets, two fictional PLC families)
PAL = {
    "ral": (196, 199, 192),      # RAL 7035 light grey: cabinets, AC units
    "rald": (150, 153, 148),     # cabinet shadow parts (frame, hinges)
    "plinth": (52, 54, 58),
    "plate": (178, 168, 132),    # galvanised mounting plate
    "duct": (128, 132, 136),     # slotted wiring duct
    "nl": (58, 62, 68),          # Nordlogik module body (anthracite)
    "teal": (0, 150, 160),       # Nordlogik stripe
    "rw": (86, 88, 92),          # Redwell module body
    "rwred": (190, 40, 36),      # Redwell latch / bar
    "term": (150, 154, 160),     # terminal block
    "termb": (60, 110, 200),     # blue terminal (0 V)
    "brk": (226, 226, 220),      # breaker body
    "busg": (40, 160, 70),       # FieldNet cable (green, like a real fieldbus cable)
    "pwr": (30, 30, 34),         # power cable
    "rs": (200, 20, 20),         # redstone
    "wood": (120, 86, 52),
    "lampg": (60, 230, 90), "lampr": (240, 50, 40), "lampy": (250, 200, 40),
    "screen": (14, 24, 40),
}
TX.PALS["mekanism"].update(PAL)
for _k, _v in TX.PALS["mekanism"].items():   # textures.col_of looks the colour up in COL too
    TX.COL.setdefault(_k, _v)


def cabinet(b, x0, open_=False, bays=2, ox=0, oz=0):
    """Cabinet of `bays` bays (16 px each), 2 blocks high, 1 deep, from x0. Front at z = oz."""
    w = 16 * bays
    X = lambda x: x0 + x
    b("cab", "plinth", [X(0), 0, oz + 1], [X(w), 2, oz + 16], "plinth")
    b("cab", "back", [X(0), 2, oz + 15], [X(w), 31, oz + 16], "ral")
    b("cab", "side_l", [X(0), 2, oz + 1], [X(1), 31, oz + 15], "ral")
    b("cab", "side_r", [X(w - 1), 2, oz + 1], [X(w), 31, oz + 15], "ral")
    b("cab", "roof", [X(0), 31, oz], [X(w), 32, oz + 16], "rald")
    b("cab", "floor", [X(1), 2, oz + 1], [X(w - 1), 3, oz + 15], "rald")
    for k in range(1, bays):
        b("cab", "post%d" % k, [X(16 * k - 1), 2, oz + 1], [X(16 * k), 31, oz + 2], "rald")
    if not open_:
        for k in range(bays):
            b("door", "door%d" % k, [X(16 * k + 1), 3, oz], [X(16 * k + 15), 31, oz + 1], "ral")
            hx = 16 * k + (13 if k % 2 == 0 else 2)
            b("door", "handle%d" % k, [X(hx), 15, oz - 1], [X(hx + 1), 20, oz], "plinth")
            b("door", "grille%d" % k, [X(16 * k + 4), 4, oz - 0.5], [X(16 * k + 12), 8, oz], "grate")
        b("door", "plate", [X(3), 24, oz - 0.5], [X(9), 27, oz], "brk")
        b("door", "warn", [X(10), 24, oz - 0.5], [X(13), 27, oz], "lampy")
        return
    # open: doors swung out to the sides, interior on its mounting plate
    b("door", "door_l", [X(-1), 3, oz - 13], [X(0), 31, oz + 1], "ral")
    b("door", "door_r", [X(w), 3, oz - 13], [X(w + 1), 31, oz + 1], "ral")
    b("in", "mplate", [X(1), 3, oz + 14], [X(w - 1), 31, oz + 15], "plate")
    for y in (27, 15, 3):                                   # horizontal wiring ducts
        b("in", "duct_%d" % y, [X(2), y, oz + 10], [X(w - 2), y + 2, oz + 14], "duct")
    b("in", "vduct_l", [X(2), 5, oz + 10], [X(4), 27, oz + 14], "duct")
    # rail 1: power supply, CPU, cards (Nordlogik) ; rail 2: terminals + breakers
    b("in", "rail1", [X(4), 20, oz + 13], [X(w - 2), 22, oz + 14], "steel")
    b("in", "rail2", [X(4), 9, oz + 13], [X(w - 2), 11, oz + 14], "steel")
    x = 5
    b("in", "psu", [X(x), 17, oz + 8], [X(x + 4), 26, oz + 13], "nl")
    b("in", "psu_lamp", [X(x + 1), 24, oz + 7.5], [X(x + 2), 25, oz + 8], "lampg")
    x += 5
    b("in", "cpu", [X(x), 17, oz + 7], [X(x + 5), 26, oz + 13], "nl")
    b("in", "cpu_stripe", [X(x), 25, oz + 6.5], [X(x + 5), 26, oz + 7], "teal")
    for i, c in enumerate(("lampg", "lampg", "lampy")):
        b("in", "cpu_led%d" % i, [X(x + 1), 23 - 2 * i, oz + 6.5], [X(x + 2), 24 - 2 * i, oz + 7], c)
    b("in", "cpu_card", [X(x + 3), 18, oz + 6.5], [X(x + 4), 21, oz + 7], "brk")
    x += 6
    n = 0
    while x + 2 <= w - 3:
        b("in", "card%d" % n, [X(x), 18, oz + 8], [X(x + 2), 25, oz + 13], "nl")
        b("in", "card%d_stripe" % n, [X(x), 24, oz + 7.5], [X(x + 2), 25, oz + 8], "teal")
        for j in range(3):
            b("in", "card%d_led%d" % (n, j), [X(x), 19 + 2 * j, oz + 7.5], [X(x + 1), 20 + 2 * j, oz + 8],
              "lampg" if (n + j) % 3 else "plinth")
        x += 3
        n += 1
    for i in range(16):                                      # terminal blocks
        b("in", "term%d" % i, [X(5 + i), 7, oz + 10], [X(6 + i), 13, oz + 14], "termb" if i % 4 == 3 else "term")
    xb = 22
    while xb + 2 <= w - 3:                                   # breakers with their levers
        b("in", "brk%d" % xb, [X(xb), 7, oz + 9], [X(xb + 2), 13, oz + 14], "brk")
        b("in", "brkl%d" % xb, [X(xb), 10, oz + 8], [X(xb + 1), 11, oz + 9], "orange")
        xb += 3


def aircon(b, x0, water=False, oz=0):
    """Side mounted cooling unit (air conditioner, or air / water heat exchanger), against the cabinet side at x0."""
    col = "ral"
    b("ac", "body", [x0, 5, oz + 2], [x0 + 9, 30, oz + 14], col)
    for y in range(8, 27, 2):
        b("ac", "slat%d" % y, [x0 + 9, y, oz + 3], [x0 + 10, y + 1, oz + 13], "rald")
    b("ac", "panel", [x0 + 2, 25, oz + 1], [x0 + 7, 28, oz + 2], "screen")
    b("ac", "lamp", [x0 + 2, 23, oz + 1.5], [x0 + 3, 24, oz + 2], "lampg")
    b("ac", "fan_hub", [x0 + 3, 12, oz + 1.5], [x0 + 6, 15, oz + 2], "plinth")
    if water:
        b("ac", "cold", [x0 + 2, 1, oz + 5], [x0 + 4, 6, oz + 7], "pipe")
        b("ac", "hot", [x0 + 5, 1, oz + 5], [x0 + 7, 6, oz + 7], "pipeh")
        b("ac", "badge", [x0 + 2, 19, oz + 1.5], [x0 + 7, 21, oz + 2], "pipe")
    else:
        b("ac", "fe", [x0 + 3, 2, oz + 6], [x0 + 6, 5, oz + 9], "copper")


def station(b, x0, oz=0):
    """Engineering station: desk, tower PC, monitor showing the ladder editor, keyboard. 2 x 1 x 1 blocks."""
    b("pc", "top", [x0, 12, oz + 1], [x0 + 32, 13, oz + 15], "wood")
    for lx in (1, 29):
        for lz in (2, 12):
            b("pc", "leg%d_%d" % (lx, lz), [x0 + lx, 0, oz + lz], [x0 + lx + 2, 12, oz + lz + 2], "rald")
    b("pc", "tower", [x0 + 22, 0, oz + 4], [x0 + 28, 11, oz + 14], "plinth")
    b("pc", "tower_led", [x0 + 23, 9, oz + 3.5], [x0 + 24, 10, oz + 4], "lampg")
    b("pc", "stand", [x0 + 13, 13, oz + 10], [x0 + 17, 15, oz + 13], "plinth")
    b("pc", "neck", [x0 + 14, 15, oz + 11], [x0 + 16, 18, oz + 12], "plinth")
    b("pc", "bezel", [x0 + 4, 17, oz + 9], [x0 + 26, 30, oz + 11], "plinth")
    b("pc", "screen", [x0 + 5, 18, oz + 8], [x0 + 25, 29, oz + 9], "plinth")
    # ladder on the screen: rails and rungs, green = power flow
    b("pc", "rail_l", [x0 + 6, 19, oz + 7], [x0 + 7, 28, oz + 8], "lampg")
    b("pc", "rail_r", [x0 + 23, 19, oz + 7], [x0 + 24, 28, oz + 8], "brk")
    for i, y in enumerate((26, 23, 20)):
        on = i != 1
        b("pc", "rung%d" % i, [x0 + 7, y, oz + 7], [x0 + 23, y + 1, oz + 7.5], "lampg" if on else "brk")
        b("pc", "contact%d" % i, [x0 + 10, y, oz + 6], [x0 + 12, y + 1, oz + 7], "lampg" if on else "brk")
        b("pc", "coil%d" % i, [x0 + 19, y, oz + 6], [x0 + 21, y + 1, oz + 7], "lampy" if on else "brk")
    b("pc", "keyboard", [x0 + 7, 13, oz + 3], [x0 + 21, 13.5, oz + 7], "plinth")
    b("pc", "mouse", [x0 + 23, 13, oz + 4], [x0 + 25, 13.5, oz + 7], "plinth")


def island(b, x0, z0=0):
    """Remote I/O island next to a machine: small box, Nordlogik interface module + 3 cards, FieldNet socket."""
    b("io", "box", [x0 + 2, 0, z0 + 6], [x0 + 14, 12, z0 + 16], "ral")
    b("io", "ifm", [x0 + 3, 2, z0 + 3], [x0 + 6, 11, z0 + 6], "nl")
    b("io", "ifm_lamp", [x0 + 4, 9, z0 + 2.5], [x0 + 5, 10, z0 + 3], "lampg")
    for i in range(3):
        b("io", "card%d" % i, [x0 + 7 + 2 * i, 3, z0 + 4], [x0 + 9 + 2 * i, 11, z0 + 6], "nl")
        b("io", "stripe%d" % i, [x0 + 7 + 2 * i, 10, z0 + 3.5], [x0 + 9 + 2 * i, 11, z0 + 4], "teal")
    b("io", "socket", [x0 + 6, 0, z0 + 16], [x0 + 10, 3, z0 + 17], "busg")


def redwell_rack(b, x0, oz=0):
    """The other family: a Redwell 7 slot chassis (tall modules, red latch), on a plate, for the hardware sheet."""
    b("rw", "plate", [x0, 0, oz + 6], [x0 + 32, 20, oz + 7], "plate")
    b("rw", "chassis", [x0 + 2, 2, oz + 3], [x0 + 30, 18, oz + 6], "plinth")
    for i in range(7):
        xs = x0 + 3 + 4 * i
        b("rw", "mod%d" % i, [xs, 3, oz + 1], [xs + 3, 17, oz + 6], "rw")
        b("rw", "latch%d" % i, [xs, 15, oz + 0.5], [xs + 3, 16, oz + 1], "rwred")
        b("rw", "led%d" % i, [xs + 1, 12, oz + 0.5], [xs + 2, 13, oz + 1], "lampg" if i != 4 else "lampr")
        if i == 1:
            b("rw", "key", [xs + 1, 8, oz + 0.5], [xs + 2, 10, oz + 1], "brk")


def scene(b):
    """A small plant: cabinet + water cooled exchanger, engineering station, power feed, FieldNet bus to a remote I/O
    island at a pump, redstone outputs to a lamp, a CC modem, and wireless Create links."""
    b("floor", "slab", [-24, -1, -40], [120, 0, 40], "plinth")
    cabinet(b, 0, open_=True, bays=2, oz=0)
    aircon(b, 32, water=True, oz=0)
    station(b, -38, oz=-30)
    island(b, 80, z0=-34)
    # power: an FE cable from the left into the cabinet bottom
    b("pwr", "feed", [-24, 0, 6], [2, 1, 8], "pwr")
    b("pwr", "feed_up", [1, 0, 6], [2, 3, 8], "pwr")
    # FieldNet bus (green): cabinet -> station, cabinet -> island
    b("bus", "to_pc", [-22, 0, -16], [8, 0.5, -15], "busg")
    b("bus", "to_pc2", [7, 0, -16], [8, 0.5, 1], "busg")
    b("bus", "to_pc3", [-22, 0, -28], [-21, 0.5, -16], "busg")
    b("bus", "to_io", [24, 0, -6], [88, 0.5, -5], "busg")
    b("bus", "to_io2", [87, 0, -18], [88, 0.5, -5], "busg")
    b("bus", "up_cab", [24, 0, -6], [25, 3, 1], "busg")
    # redstone outputs from the terminal block side to a lamp
    b("rs", "rs1", [52, 0, 10], [70, 0.3, 11], "rs")
    b("rs", "rs_lamp", [70, 0, 6], [80, 10, 16], "lampy")
    b("rs", "rs_from", [42, 0, 10], [52, 0.3, 11], "rs")
    # CC wired modem on a tank (grey box with a red ring) linked by a CC cable (grey)
    b("cc", "tank", [96, 0, 6], [112, 22, 22], "tank")
    b("cc", "modem", [100, 6, 4], [108, 14, 6], "rald")
    b("cc", "modem_led", [103, 9, 3.5], [105, 11, 4], "lampr")
    b("cc", "cable", [42, 0, 18], [104, 1, 19], "duct")
    b("cc", "cable2", [103, 0, 6], [104, 6, 19], "duct")
    # Create redstone link on a pole (wireless channel from the Create link card)
    b("link", "pole", [-14, 0, 18], [-12, 14, 20], "rald")
    b("link", "link", [-16, 14, 16], [-10, 16, 22], "brk")
    b("link", "freq1", [-15, 16, 17], [-13, 17, 19], "lampr")
    b("link", "freq2", [-13, 16, 19], [-11, 17, 21], "teal")


def render(name, build, views, title, sub, W=1400, H=1000):
    m, b0 = new([4, 2, 1])

    def b(g, n, f, t, col):          # the texture baker works on whole pixels: at least 1 px thick
        f = [int(math.floor(v)) for v in f]
        t = [max(int(math.ceil(v)), f[i] + 1) for i, v in enumerate(t)]
        b0(g, n, f, t, col)
    build(b)
    D = TX.build("mekanism", {name: m}, tag=name, out_root=os.path.join(OUT, "_tex"))
    fa, at = D[name]
    q = TX.face_quads(m, fa, at, [0, 0, 0])
    for yaw, pitch, suffix in views:
        TX.titled(TX.render(q, yaw, pitch, W=W, H=H, top_margin=100), title, sub).save(os.path.join(OUT, "%s_%s.png" % (name, suffix)))
    print(name, "ok")


if __name__ == "__main__":
    ONLY = [a[5:].split(",") for a in sys.argv[2:] if a.startswith("only=")]
    _render = render
    render = lambda name, *a, **k: (not ONLY or name in ONLY[0]) and _render(name, *a, **k)
    V = ((-28, -20, "a"), (152, -20, "b"))
    render("cabinet_closed", lambda b: cabinet(b, 0, False), V[:1],
           "Armoire d'automatisme (2 travees) - porte fermee", "2 x 2 x 1 blocs, gris RAL 7035, poignees, grille de ventilation, plaque")
    render("cabinet_open", lambda b: cabinet(b, 0, True), ((-20, -14, "a"),),
           "Armoire ouverte : plaque de montage", "Rail 1 : alimentation, CPU Nordlogik, cartes ; rail 2 : borniers et disjoncteurs ; goulottes")
    render("cabinet_ac", lambda b: (cabinet(b, 0, False), aircon(b, 32, False)), ((-38, -18, "a"),),
           "Armoire + climatiseur", "Climatiseur pose sur le flanc : FE en entree, ecran d'etat")
    render("cabinet_water", lambda b: (cabinet(b, 0, False), aircon(b, 32, True)), ((-50, -18, "a"),),
           "Armoire + echangeur air / eau", "Eau froide (bleu) en entree, eau chaude (orange) en sortie")
    render("station", lambda b: station(b, 0), ((-30, -18, "a"),),
           "Poste d'ingenierie", "Bureau 2 x 1, tour, ecran (editeur ladder en ligne), clavier")
    render("island", lambda b: island(b, 0), ((-35, -22, "a"),),
           "Ilot d'E/S deporte", "1 bloc : module d'interface FieldNet + 3 cartes, prise du bus (vert)")
    render("redwell", lambda b: redwell_rack(b, 0), ((-20, -10, "a"),),
           "Gamme Redwell CL-5000 (esprit americain)", "Chassis 7 fentes, modules hauts, verrous rouges, cle RUN / PROG sur le CPU")
    render("scene", scene, ((-35, -30, "a"), (145, -30, "b")),
           "Installation type", "Alimentation FE (noir), bus FieldNet (vert), redstone (rouge), reseau CC (gris), lien Create",
           W=1800, H=1100)
