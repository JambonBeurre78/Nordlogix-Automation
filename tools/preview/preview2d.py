# 2D previews (concept stage): plant architecture (power, bus, redstone, CC, Create, water), inside the CPU (scan cycle,
# tags), and GUI mockups (cabinet interior, engineering station editor). PIL only. ASCII only.
#   python3 preview2d.py [out_dir]
import sys, os
from PIL import Image, ImageDraw, ImageFont

OUT = sys.argv[1] if len(sys.argv) > 1 else "preview"
os.makedirs(OUT, exist_ok=True)
FD = "/usr/share/fonts/truetype/dejavu/"


def font(size, bold=False, mono=False):
    name = "DejaVuSansMono" if mono else "DejaVuSans"
    return ImageFont.truetype(FD + name + ("-Bold" if bold else "") + ".ttf", size)


BG = (236, 238, 240)
INK = (30, 30, 30)
GREY = (90, 90, 90)
C = {"fe": (30, 30, 34), "bus": (40, 160, 70), "rs": (200, 30, 30), "cc": (120, 124, 130), "create": (200, 140, 40),
     "water_c": (50, 120, 210), "water_h": (230, 120, 40), "pg": (130, 60, 170)}


def box(d, x0, y0, x1, y1, title, lines=(), fill=(250, 250, 250), edge=(60, 60, 60), head=(196, 199, 192)):
    d.rectangle([x0, y0, x1, y1], fill=fill, outline=edge, width=3)
    d.rectangle([x0, y0, x1, y0 + 34], fill=head, outline=edge, width=3)
    d.text((x0 + 10, y0 + 6), title, fill=INK, font=font(19, True))
    for i, t in enumerate(lines):
        d.text((x0 + 12, y0 + 44 + 24 * i), t, fill=GREY, font=font(16))


def wire(d, pts, col, w=6, label=None, at=0, dy=-24, lxy=None):
    d.line(pts, fill=col, width=w, joint="curve")
    for p in (pts[0], pts[-1]):
        d.ellipse([p[0] - 6, p[1] - 6, p[0] + 6, p[1] + 6], fill=col)
    if label and lxy:
        d.text(lxy, label, fill=col, font=font(15, True))
    elif label:
        x, y = pts[at]
        x2, y2 = pts[at + 1]
        d.text(((x + x2) / 2 - 60, (y + y2) / 2 + dy), label, fill=col, font=font(15, True))


def architecture():
    W, H = 1900, 1220
    im = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(im)
    d.text((32, 22), "Architecture d'une installation", fill=INK, font=font(34, True))
    d.text((32, 66), "Alimentation, bus de terrain FieldNet, redstone, reseau ComputerCraft, liens Create, eau de refroidissement",
           fill=GREY, font=font(20))
    # centre: the cabinet with its backplane
    cx0, cy0, cx1, cy1 = 660, 300, 1250, 860
    d.rectangle([cx0, cy0, cx1, cy1], fill=(214, 216, 210), outline=(60, 60, 60), width=4)
    d.text((cx0 + 14, cy0 + 10), "ARMOIRE 1  (2 travees)", fill=INK, font=font(22, True))
    d.text((cx0 + 14, cy0 + 40), "temperature 27 C   -   mode CPU : Pousse", fill=GREY, font=font(16))
    # modules on the rail
    mods = [("ALIM", "10 A", (58, 62, 68)), ("CPU", "NX-1500", (58, 62, 68)), ("DI 16", "", (58, 62, 68)),
            ("DO 16", "", (58, 62, 68)), ("AI 4", "", (58, 62, 68)), ("NET", "FieldNet", (58, 62, 68)),
            ("CC", "interface", (58, 62, 68)), ("LINK", "Create", (58, 62, 68))]
    mx = cx0 + 20
    for name, sub, col in mods:
        d.rectangle([mx, cy0 + 80, mx + 52, cy0 + 250], fill=col, outline=(20, 20, 20), width=2)
        d.rectangle([mx, cy0 + 80, mx + 52, cy0 + 92], fill=(0, 150, 160))
        d.text((mx + 4, cy0 + 100), name, fill=(240, 240, 240), font=font(13, True))
        d.text((mx + 4, cy0 + 118), sub[:8], fill=(190, 200, 205), font=font(10))
        for j in range(3):
            d.rectangle([mx + 6, cy0 + 150 + 22 * j, mx + 14, cy0 + 158 + 22 * j], fill=(60, 230, 90))
        mx += 60
    # backplane bus
    d.rectangle([cx0 + 20, cy0 + 262, cx0 + 20 + 60 * 8 - 8, cy0 + 280], fill=(150, 110, 40))
    d.text((cx0 + 24, cy0 + 284), "fond de panier : 24 V + bus interne (chaque module consomme du courant)", fill=GREY, font=font(14))
    # terminal strip
    d.rectangle([cx0 + 20, cy0 + 330, cx1 - 20, cy0 + 380], fill=(150, 154, 160), outline=(60, 60, 60), width=2)
    for i in range(30):
        x = cx0 + 26 + i * 15.5
        d.line([x, cy0 + 332, x, cy0 + 378], fill=(110, 112, 118), width=2)
    d.text((cx0 + 26, cy0 + 388), "bornier redstone (une borne = une voie DI / DO)", fill=GREY, font=font(14))
    # internal scan box
    d.rectangle([cx0 + 20, cy0 + 430, cx1 - 20, cy1 - 20], fill=(246, 246, 244), outline=(120, 120, 120), width=2)
    d.text((cx0 + 32, cy0 + 440), "CPU : cycle d'automate (1 par tick si Pousse)", fill=INK, font=font(16, True))
    steps = ["1 entrees", "2 programme", "3 sorties", "4 echanges"]
    for i, s in enumerate(steps):
        x = cx0 + 34 + i * 136
        d.rectangle([x, cy0 + 476, x + 126, cy0 + 530], fill=(220, 236, 224), outline=(60, 140, 80), width=2)
        for k, part in enumerate(s.split(" ", 1)):
            d.text((x + 6, cy0 + 482 + 22 * k), part, fill=INK, font=font(13, k == 0))
    d.text((cx0 + 32, cy0 + 536), "tags : %I / %Q, memoires, appareils CC (qualite BONNE / MAUVAISE)",
           fill=GREY, font=font(13))

    # left column: power + water
    box(d, 40, 160, 440, 290, "Source d'energie (FE)", ["groupe electrogene MDG, cube Mekanism,", "panneaux, n'importe quel FE"])
    wire(d, [(440, 230), (560, 230), (560, 340), (cx0, 340)], C["fe"], 8, "cable FE", 0)
    box(d, 40, 330, 440, 450, "Onduleur (option)", ["module batterie : l'automate", "reste en RUN si le FE coupe"])
    wire(d, [(440, 390), (600, 390), (600, 400), (cx0, 400)], C["fe"], 5)
    box(d, 40, 500, 440, 650, "Tour de refroidissement MDG", ["ou une boucle d'eau froide", "(petite tour, grande tour)"],
        head=(170, 200, 230))
    box(d, 1240, 160, 1600, 280, "Echangeur air / eau", ["pose sur le flanc de l'armoire", "chaleur armoire -> eau"], head=(170, 200, 230))
    wire(d, [(440, 560), (520, 560), (520, 140), (1300, 140), (1300, 160)], C["water_c"], 6, "eau froide", lxy=(700, 146))
    wire(d, [(1360, 160), (1360, 110), (480, 110), (480, 600), (440, 600)], C["water_h"], 6, "eau chaude", lxy=(1400, 88))
    d.line([(1240, 220), (1225, 220), (1225, 300)], fill=(60, 60, 60), width=4)
    box(d, 1620, 160, 1880, 280, "Climatiseur", ["variante : FE au lieu", "de l'eau"])

    # right column: field side
    box(d, 1320, 330, 1880, 470, "Ilot d'E/S deporte (pres d'une machine)",
        ["module FieldNet + cartes, sa propre redstone,", "evite de tirer 50 blocs de redstone"])
    wire(d, [(cx1, 560), (1270, 560), (1270, 400), (1320, 400)], C["bus"], 8)
    box(d, 1320, 500, 1880, 640, "Appareils ComputerCraft", ["modem filaire CC sur la machine (cube, reservoir,", "moteur MDG...) : ses methodes deviennent des tags"])
    wire(d, [(cx1, 610), (1290, 610), (1290, 570), (1320, 570)], C["cc"], 6)
    box(d, 1320, 670, 1880, 800, "Liens Redstone Create (sans fil)",
        ["carte LINK : 8 voies, 2 objets de frequence chacune,", "commande contraptions, portes, trains"])
    for k in range(3):
        d.arc([1220 + 10 * k, 705 - 10 * k, 1270 + 10 * k, 775 + 10 * k], -40, 40, fill=C["create"], width=4)
    box(d, 1320, 830, 1880, 960, "Sorties / entrees redstone", ["lampes, pistons, portes, leviers, capteurs", "vanilla et de n'importe quel mod"])
    wire(d, [(cx1 - 20, 655), (1305, 655), (1305, 900), (1320, 900)], C["rs"], 6)

    # bottom: station, HMI, second cabinet on the bus
    box(d, 40, 720, 440, 860, "Poste d'ingenierie", ["editeur LAD / GRAFCET, tags,", "chargement, en ligne, forcage"], head=(200, 190, 220))
    wire(d, [(440, 790), (620, 790), (620, 600), (cx0, 600)], C["bus"], 8, "FieldNet", 0)
    wire(d, [(440, 830), (560, 830), (560, 700), (cx0, 700)], C["pg"], 4, "ou cable de prog.", 0, 4)
    box(d, 40, 900, 440, 1030, "Armoire 2", ["echanges de tags entre automates", "(lecture / ecriture distantes)"])
    wire(d, [(440, 960), (900, 960), (900, cy1)], C["bus"], 8, "FieldNet", 0)
    box(d, 500, 1000, 900, 1130, "Pupitre IHM (plus tard)", ["boutons, voyants, valeurs, alarmes,", "affiches dans le monde"])
    wire(d, [(900, 1060), (1000, 1060), (1000, cy1)], C["bus"], 8)
    box(d, 1320, 1000, 1880, 1130, "Ordinateur CC / Lua", ["l'armoire est un peripherique CC :", "getTag, setTag (autorise), getAlarms"])
    wire(d, [(1180, cy1), (1180, 1060), (1320, 1060)], C["cc"], 6)

    # legend
    lx, ly = 980, 1150
    for i, (k, t) in enumerate((("fe", "energie FE"), ("bus", "bus FieldNet"), ("rs", "redstone"), ("cc", "reseau CC"),
                                ("create", "lien Create"), ("water_c", "eau froide"), ("water_h", "eau chaude"))):
        x = 40 + i * 260
        d.line([(x, ly + 40), (x + 50, ly + 40)], fill=C[k], width=8)
        d.text((x + 60, ly + 30), t, fill=INK, font=font(17))
    im.save(os.path.join(OUT, "architecture.png"))


def cabinet_gui():
    """Mekanism-like panel: the open cabinet, rails with modules, LEDs, RUN/STOP, heat, energy, CPU mode, inventory."""
    S = 4                                   # gui pixel scale
    W, H = 248, 228
    im = Image.new("RGB", (W * S + 80, H * S + 150), BG)
    d = ImageDraw.Draw(im)
    d.text((32, 20), "Interface de l'armoire (porte ouverte)", fill=INK, font=font(30, True))
    d.text((32, 60), "Maquette : panneau gris facon Mekanism, echelle x4", fill=GREY, font=font(18))
    ox, oy = 40, 110

    def R(x0, y0, x1, y1, fill, out=None, w=1):
        d.rectangle([ox + x0 * S, oy + y0 * S, ox + x1 * S - 1, oy + y1 * S - 1], fill=fill, outline=out, width=w * S // 2 if out else 0)

    def T(x, y, t, col=INK, size=7, bold=False):
        d.text((ox + x * S, oy + y * S), t, fill=col, font=font(size * S // 2 + 2, bold))

    # panel with Mekanism bevel
    R(0, 0, W, H, (198, 198, 198))
    R(0, 0, W, 2, (255, 255, 255)); R(0, 0, 2, H, (255, 255, 255))
    R(0, H - 2, W, H, (85, 85, 85)); R(W - 2, 0, W, H, (85, 85, 85))
    T(8, 5, "Armoire 1 - Nordlogik NX-1500", (64, 64, 64), 7, True)
    # mounting plate
    R(7, 16, 177, 116, (178, 168, 132), (80, 80, 80))
    for ry in (24, 70):
        R(9, ry + 18, 175, ry + 22, (146, 151, 158))
    mods = [("PS", 10, (58, 62, 68)), ("CPU", 14, (58, 62, 68)), ("DI16", 8, (58, 62, 68)), ("DO16", 8, (58, 62, 68)),
            ("AI4", 8, (58, 62, 68)), ("NET", 8, (58, 62, 68)), ("CC", 8, (58, 62, 68)), ("LINK", 8, (58, 62, 68))]
    x = 12
    for i, (nm, w, col) in enumerate(mods):
        R(x, 22, x + w, 62, col, (20, 20, 20))
        R(x, 22, x + w, 25, (0, 150, 160))
        T(x + 1, 27, nm, (235, 235, 235), 4, True)
        for j in range(3):
            led = (60, 230, 90) if (i + j) % 4 else (60, 64, 70)
            if nm == "CPU" and j == 2:
                led = (250, 200, 40)
            R(x + 2, 38 + 6 * j, x + 4, 40 + 6 * j, led)
        x += w + 2
    # empty slots on rail 1 and the second rail with free slots
    while x + 8 <= 174:
        R(x, 22, x + 8, 62, (160, 152, 120), (120, 112, 90))
        x += 10
    T(12, 66, "Rail 2 : vide (glisser une carte ici)", (70, 70, 60), 5)
    for k in range(9):
        R(12 + 18 * k, 76, 28 + 18 * k, 112, (160, 152, 120), (120, 112, 90))
    # right column: RUN/STOP switch, status, heat, energy, mode
    R(184, 16, 241, 50, (60, 60, 64), (30, 30, 30))
    T(187, 18, "RUN", (60, 230, 90), 5, True); T(187, 26, "STOP", (150, 150, 150), 5, True)
    R(214, 20, 236, 44, (40, 40, 44)); R(216, 22, 234, 31, (200, 200, 200))
    T(187, 38, "SF  BF  MAINT", (110, 110, 110), 4)
    R(184, 56, 198, 116, (40, 40, 44), (20, 20, 20)); R(186, 84, 196, 114, (230, 120, 40))
    T(184, 118, "27 C", INK, 5, True)
    R(204, 56, 218, 116, (40, 40, 44), (20, 20, 20)); R(206, 64, 216, 114, (200, 40, 40))
    T(203, 118, "FE", INK, 5, True)
    for i, (nm, on) in enumerate((("Normal", False), ("Pousse", True), ("Maximal", False))):
        R(222, 56 + 20 * i, 244, 72 + 20 * i, (60, 140, 80) if on else (140, 140, 140), (40, 40, 40))
        T(223, 61 + 20 * i, nm, (255, 255, 255), 3, True)
    # player inventory
    T(8, 134, "Inventaire", (64, 64, 64), 6)
    for r in range(4):
        for c in range(9):
            yy = 144 + 18 * r + (4 if r == 3 else 0)
            R(44 + 18 * c, yy, 62 + 18 * c, yy + 18, (139, 139, 139), (55, 55, 55))
    im.save(os.path.join(OUT, "gui_cabinet.png"))


def ide():
    """Engineering station editor, TIA Portal like: project tree, ladder online, instructions, tag table."""
    W, H = 1900, 1120
    im = Image.new("RGB", (W, H), (30, 33, 38))
    d = ImageDraw.Draw(im)
    f, fb, fm = font(16), font(16, True), font(15, mono=True)
    d.rectangle([0, 0, W, 44], fill=(0, 110, 120))
    d.text((16, 10), "Poste d'ingenierie  -  Projet : Centrale_MDG  -  Armoire 1 / CPU NX-1500  -  EN LIGNE",
           fill=(255, 255, 255), font=font(19, True))
    d.rectangle([W - 260, 8, W - 16, 36], fill=(60, 200, 90))
    d.text((W - 248, 12), "RUN   cycle : 1 tick", fill=(10, 30, 10), font=fb)
    # tree
    d.rectangle([0, 44, 300, H - 70], fill=(42, 46, 52))
    tree = ["Armoire 1", "  CPU NX-1500", "    Configuration materielle", "    Tags (142)", "    Programmes",
            "      Main  [LAD]", "      Demarrage_V16  [GRAF]", "      Delestage  [LAD]", "    Appareils CC", "      CUBE1  (energy_cube)",
            "      V16_1  (mdg_engine)", "      V16_2  (mdg_engine)", "      BAC_GAZOLE  (mdg_process)", "    Liens Create (8)",
            "Armoire 2", "Pupitre IHM 1"]
    for i, t in enumerate(tree):
        col = (240, 240, 240) if "Main" in t else (190, 196, 204)
        if "Main" in t:
            d.rectangle([6, 60 + 26 * i - 2, 294, 60 + 26 * i + 22], fill=(0, 90, 100))
        d.text((12, 60 + 26 * i), t, fill=col, font=f)
    # instruction palette
    d.rectangle([W - 300, 44, W, H - 70], fill=(42, 46, 52))
    d.text((W - 286, 56), "Instructions", fill=(240, 240, 240), font=fb)
    for i, t in enumerate(["-| |-  contact NO   F2", "-|/|-  contact NF   F3", "-|P|-  front montant", "-( )-  bobine   F7",
                           "-(S)-  mise a 1", "-(R)-  mise a 0", "TON  tempo travail", "TOF  tempo repos", "CTU  compteur",
                           "CMP  comparaison", "MOVE  copie", "SCALE  mise a l'echelle", "PID  regulation",
                           "GRAFCET : etape", "GRAFCET : transition"]):
        d.text((W - 286, 92 + 30 * i), t, fill=(190, 196, 204), font=fm)
    # ladder area
    x0, x1 = 320, W - 320
    d.rectangle([x0, 44, x1, 760], fill=(250, 250, 248))
    d.text((x0 + 14, 54), "Main [LAD]  -  Reseau 1 : demarrage du V16 n.2 si la charge du V16 n.1 depasse 80 %", fill=INK, font=fb)
    G, OFF = (30, 170, 70), (150, 150, 150)

    def contact(x, y, name, val, nc=False, on=True):
        col = G if on else OFF
        d.line([(x, y), (x + 14, y)], fill=col, width=4)
        d.line([(x + 14, y - 18), (x + 14, y + 18)], fill=INK, width=3)
        d.line([(x + 40, y - 18), (x + 40, y + 18)], fill=INK, width=3)
        if nc:
            d.line([(x + 12, y + 18), (x + 42, y - 18)], fill=INK, width=3)
        if on:
            d.rectangle([x + 16, y - 16, x + 38, y + 16], fill=(200, 240, 210))
        d.line([(x + 40, y), (x + 54, y)], fill=col, width=4)
        d.text((x - 20, y - 46), name, fill=INK, font=fm)
        d.text((x - 6, y + 22), val, fill=(0, 120, 60) if on else GREY, font=fm)

    def coil(x, y, name, on=True, kind=" "):
        col = G if on else OFF
        d.arc([x, y - 18, x + 24, y + 18], 100, 260, fill=INK, width=3)
        d.arc([x + 16, y - 18, x + 40, y + 18], -80, 80, fill=INK, width=3)
        d.text((x + 15, y - 9), kind, fill=INK, font=fb)
        if on:
            d.ellipse([x + 10, y - 6, x + 30, y + 6], fill=(200, 240, 210))
        d.text((x - 20, y - 46), name, fill=INK, font=fm)

    def rung(y, parts, on, out, out_on=True, kind=" "):
        d.line([(x0 + 40, y - 50), (x0 + 40, y + 50)], fill=G, width=5)
        x = x0 + 40
        for p in parts:
            d.line([(x, y), (x + 40, y)], fill=G if on else OFF, width=4)
            contact(x + 40, y, *p)
            x += 200
        d.line([(x, y), (x1 - 140, y)], fill=G if out_on else OFF, width=4)
        coil(x1 - 140, y, out, out_on, kind)
        d.line([(x1 - 100, y), (x1 - 60, y)], fill=G if out_on else OFF, width=4)
        d.line([(x1 - 60, y - 50), (x1 - 60, y + 50)], fill=INK, width=5)

    rung(170, [("V16_1.Load_pct > 80", "86.4 %", False, True), ("V16_2.Ready", "TRUE", False, True),
               ("Arret_urgence", "FALSE", True, True)], True, "V16_2.Start", True)
    d.text((x0 + 14, 250), "Reseau 2 : tempo de 30 s avant delestage", fill=INK, font=fb)
    rung(340, [("BAC_GAZOLE.Level < 10", "4.2 %", False, True)], True, "T_Delest", True, "T")
    d.rectangle([x0 + 640, 300, x0 + 860, 380], outline=INK, width=3, fill=(255, 255, 255))
    d.text((x0 + 650, 306), "TON  T_Delest", fill=INK, font=fb)
    d.text((x0 + 650, 330), "PT  T#30s", fill=INK, font=fm)
    d.text((x0 + 650, 352), "ET  T#12.4s", fill=(0, 120, 60), font=fm)
    d.text((x0 + 14, 420), "Reseau 3 : lien Create vers l'embrayage des pompes", fill=INK, font=fb)
    rung(510, [("T_Delest.Q", "FALSE", False, False)], False, "LINK.Ch3_Pompes", False)
    d.text((x0 + 14, 600), "Reseau 4 : alarme temperature armoire", fill=INK, font=fb)
    rung(690, [("Armoire1.Temp > 45", "27.0", False, False)], False, "ALM_Chaud", False, "S")
    # bottom: tag table
    d.rectangle([x0, 770, x1, H - 70], fill=(250, 250, 248))
    d.text((x0 + 14, 778), "Table des tags (en ligne)", fill=INK, font=fb)
    cols = [("Nom", 0), ("Type", 300), ("Source", 400), ("Valeur", 760), ("Qualite", 900), ("Ecriture", 1040)]
    for t, cxx in cols:
        d.text((x0 + 14 + cxx, 808), t, fill=GREY, font=fb)
    rows = [("V16_1.Load_pct", "REAL", "CC mdg_engine_0 getLoad()", "86.4", "BONNE", "non"),
            ("V16_2.Start", "BOOL", "CC mdg_engine_1 start()", "TRUE", "BONNE", "oui (front)"),
            ("CUBE1.Energy", "DINT", "CC energy_cube_0 getEnergy()", "41 250 000", "BONNE", "non"),
            ("BAC_GAZOLE.Level", "REAL", "API MDG bac 3", "4.2", "BONNE", "non"),
            ("LINK.Ch3_Pompes", "BOOL", "carte LINK voie 3 (fer + cuivre)", "FALSE", "BONNE", "oui"),
            ("Porte_Nord", "BOOL", "%I0.3 bornier", "TRUE", "BONNE", "non"),
            ("CUBE2.Energy", "DINT", "CC energy_cube_1 (debranche)", "0", "MAUVAISE", "non")]
    for i, r in enumerate(rows):
        y = 836 + 26 * i
        if i % 2:
            d.rectangle([x0 + 4, y - 2, x1 - 4, y + 22], fill=(238, 240, 242))
        for (t, cxx), v in zip(cols, r):
            col = (190, 40, 40) if v == "MAUVAISE" else INK
            d.text((x0 + 14 + cxx, y), v, fill=col, font=fm)
    # bottom bar
    d.rectangle([0, H - 70, W, H], fill=(42, 46, 52))
    for i, t in enumerate(["Compiler", "Charger dans l'automate", "Mode en ligne", "Forcer", "Simulation", "RUN", "STOP"]):
        x = 16 + i * 250
        d.rectangle([x, H - 56, x + 230, H - 16], fill=(0, 110, 120) if i != 2 else (60, 200, 90))
        d.text((x + 14, H - 47), t, fill=(255, 255, 255), font=fb)
    im.save(os.path.join(OUT, "gui_ide.png"))


def grafcet():
    """Grafcet editor view: start sequence of a genset (steps, transitions, actions)."""
    W, H = 1100, 1120
    im = Image.new("RGB", (W, H), (250, 250, 248))
    d = ImageDraw.Draw(im)
    d.text((24, 18), "Demarrage_V16 [GRAF]  -  en ligne", fill=INK, font=font(24, True))
    steps = [("0", "Attente", "", False), ("1", "Prelubrification", "Pompe_huile := 1", False),
             ("2", "Lancement", "V16_2.Start := 1", True), ("3", "Chauffe", "V16_2.Cran := 1", False),
             ("4", "En charge", "V16_2.Cran := 8   ALM_Def := 0", False)]
    trans = ["V16_1.Load_pct > 80  ET  NON Arret_urgence", "Pression_huile > 2 bar  (T#5s)", "V16_2.Rpm > 600",
             "V16_2.Temp > 70"]
    x, y = 120, 90
    for i, (n, name, act, on) in enumerate(steps):
        col = (60, 200, 90) if on else (255, 255, 255)
        d.rectangle([x, y, x + 90, y + 70], fill=col, outline=INK, width=3)
        if i == 0:
            d.rectangle([x + 6, y + 6, x + 84, y + 64], outline=INK, width=2)
        d.text((x + 36, y + 20), n, fill=INK, font=font(26, True))
        d.text((x + 110, y + 4), name, fill=GREY, font=font(17))
        if act:
            d.line([(x + 90, y + 48), (x + 140, y + 48)], fill=INK, width=2)
            d.rectangle([x + 140, y + 32, x + 640, y + 66], outline=INK, width=2, fill=(240, 246, 250))
            d.text((x + 152, y + 39), act, fill=INK, font=font(17, mono=True))
        if i < len(trans):
            d.line([(x + 45, y + 70), (x + 45, y + 200)], fill=INK, width=3)
            d.line([(x + 25, y + 135), (x + 65, y + 135)], fill=INK, width=5)
            d.text((x + 80, y + 122), trans[i], fill=(0, 100, 50) if i == 1 else INK, font=font(17, mono=True))
            y += 200
    d.line([(x + 45, y + 70), (x + 45, y + 120), (x - 60, y + 120), (x - 60, 70), (x + 45, 70), (x + 45, 90)], fill=INK, width=3)
    d.text((x - 50, y + 130), "retour a l'etape 0 sur Arret_V16", fill=GREY, font=font(15))
    im.save(os.path.join(OUT, "gui_grafcet.png"))


if __name__ == "__main__":
    architecture()
    cabinet_gui()
    ide()
    grafcet()
    print("2d ok")
