# Renders for the coherent family H / J (ASCII only). usage: /usr/bin/python3 -I realscene.py [H J family sheet]
import sys, os
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
import ae2scene as A
from ae2scene import *
import realgen2 as R
OUT = "/home/user/MekanismDieselGenerators/dist/previews/sensor_real/"
os.makedirs(OUT, exist_ok=True)
for k, root in (("H", HERE + "/H"), ("J", HERE + "/J"), ("P", HERE + "/P")): A.SRC[k] = Src(k, root)
A.NAMES.update({"H": "H  Real forms, coupler finish", "J": "J  Alternative real forms"})
KINDS = A.KINDS
WALL = wall_tex(); CAB = cable_tex()


def coupler_block(off=(1, 0, 0)):
    """the Nordlogix Network Coupler as in the mod (reference) clipped on a cable stub that meets the wall."""
    q = mod_model_quads("models/block/part/adapter_0_0.json", None, off)
    q += box_quads([5, 5, 5], [11, 11, 16], CAB, off)
    return q


def pair(src, kind, lit, with_coupler=True):
    q = src.quads(kind, lit, off=(0, 0, 0))
    if with_coupler: q += coupler_block((1, 0, 0))
    for x in (0, 1): q += cube_quads(WALL, (x, 0, 1)) + cube_quads(WALL, (x, 1, 1)) if False else cube_quads(WALL, (x, 0, 1))
    return q


def sheet_sensors():
    cell, lw, top = 200, 150, 54
    rows = [("cur", True, "Current"), ("H", True, "H  ON"), ("J", True, "J  ON"), ("H", False, "H  off"), ("J", False, "J  off")]
    sh = Image.new("RGBA", (lw + cell * 10, top + cell * len(rows) + 8), BG)
    label(sh, "Nordlogix sensors, real forms at the Network Coupler's finish (coupler clipped on a cable beside each sensor = reference). No screens, no glyphs.", (10, 12), 17)
    for r, (key, lit, cap) in enumerate(rows):
        label(sh, cap, (8, top + r * cell + cell // 2 - 10), 17, (255, 230, 150, 255) if key != "cur" else (235, 238, 242, 255))
        for i, k in enumerate(KINDS):
            q = pair(A.SRC[key], k, lit)
            c = render(q, size=(cell, cell), scale=6.6, yaw=32, pitch=22, center=(14, 7, 6), bg=BG)
            sh.paste(c, (lw + i * cell, top + r * cell))
            if r == 0: label(sh, k.replace("_", " "), (lw + i * cell + 6, top - 18), 12)
    return sh


def refs_table():
    rows = [
     ("inductive sensor", "M18x1 cylindrical proximity switch, threaded barrel + 2 lock nuts, plastic rear, M12 plug (IEC 60947-5-2)", "rectangular block proximity switch with plastic sensing face"),
     ("capacitive sensor", "M30 plastic-barrel capacitive proximity switch, plastic nuts (IEC 60947-5-2)", "capacitive rod probe: insulated rod, process fitting, round housing"),
     ("photo sensor", "rectangular diffuse photoelectric sensor: optics window, LED, side M12", "slot (fork) photoelectric sensor"),
     ("hall sensor", "threaded Hall speed / gear-tooth pick-up with cable gland", "magnetic cylinder-position sensor with dovetail foot"),
     ("limit switch", "EN 50047 style limit switch: die-cast housing, roller lever, cable gland", "plunger-type limit switch with boot"),
     ("level sensor", "vibrating-fork point level switch, G3/4 thread, cast housing", "magnetic float level switch on a guide stem"),
     ("temperature sensor", "RTD thermowell with DIN form B terminal head (IEC 60751)", "Pt100 cable probe, compression fitting, flying lead"),
     ("angle sensor", "servo-flange absolute angle sensor, anodised housing", "inclinometer block with mounting ears"),
     ("rotary encoder", "incremental encoder, synchro flange, 6 mm shaft", "hollow-shaft encoder with torque stop"),
     ("linear encoder", "magnetic linear encoder: scale profile + read head", "draw-wire encoder"),
    ]
    W = 1500; im = Image.new("RGBA", (W, 60 + 28 * (len(rows) + 1)), BG)
    label(im, "Real-world reference per sensor kind (generic types, no brands)", (10, 8), 17)
    y = 40; label(im, "sensor", (10, y), 14, (255, 230, 150, 255)); label(im, "H: form", (190, y), 14, (255, 230, 150, 255)); label(im, "J: alternative form", (900, y), 14, (255, 230, 150, 255))
    for a, b_, c in rows:
        y += 28; label(im, a, (10, y), 13); label(im, b_, (190, y), 12); label(im, c, (900, y), 12)
    return im


def direction_png(key):
    src = A.SRC[key]; cell = 330; cols = 5
    g = Image.new("RGBA", (cols * cell, 4 * cell), BG)
    for row, lit in ((0, True), (2, False)):
        for i, k in enumerate(KINDS):
            c = render(pair(src, k, lit), size=(cell, cell), scale=10.5, yaw=32, pitch=22, center=(14, 7, 6), bg=BG)
            g.paste(c, ((i % cols) * cell, (row + i // cols) * cell))
            label(g, k.replace("_", " ") + (" ON" if lit else " off") + "  (coupler = reference)", ((i % cols) * cell + 8, (row + i // cols) * cell + cell - 24), 13)
    W = cols * cell
    wall = render(wall_scene(src, True), size=(W, 560), scale=8.0, yaw=16, pitch=12, bg=BG, center=(80, 36, 56))
    ae = render(scene_ae2(src), size=(W // 2, 560), scale=7.4, yaw=32, pitch=22, bg=BG, center=(58, 14, 52))
    ck = "limit_switch" if key == "H" else "temperature_sensor"
    c1 = render(pair(src, ck, True), size=(W // 4, 560), scale=21, yaw=30, pitch=20, center=(14, 7, 6), bg=BG)
    c2 = render(pair(src, ck, False), size=(W // 4, 560), scale=21, yaw=30, pitch=20, center=(14, 7, 6), bg=BG)
    H_ = 80 + g.height + 560 + 560
    im = Image.new("RGBA", (W, H_), BG)
    label(im, A.NAMES[key], (14, 8), 30)
    label(im, "no screen, no glyph, no text; coupler frame plate + neck base; identification colour on collar and cable; one IEC LED", (14, 46), 15, (190, 198, 208, 255))
    im.paste(g, (0, 80)); y = 80 + g.height
    im.paste(wall, (0, y)); label(im, "wall of 10: top row ON, bottom row off", (10, y + 4), 15)
    y2 = y + 560
    im.paste(ae, (0, y2)); label(im, "beside a cabinet, an ME-style cable and the Network Coupler", (10, y2 + 4), 15)
    im.paste(c1, (W // 2, y2)); im.paste(c2, (W // 2 + W // 4, y2)); label(im, "close-up ON / off, coupler beside", (W // 2 + 10, y2 + 4), 15)
    im.convert("RGB").save(OUT + "direction_%s.png" % key)


FAM_RULES = [
 "FAMILY RULES (one body language for every cable-attached part and every sensor)",
 "1 Base: the coupler's own proportions: light frame plate 8 x 8 x 2, 6 x 6 neck, bevel light top-left / shade bottom-right, 1 texel per pixel, flat tones.",
 "2 Role body: SENSE = the real sensor form (sheet.jpg). I/O = a socket (input) / two pins (output). TRANSPORT = an open mouth (import) / a nozzle (export).",
 "   LINK = flat tile (coupler); tunnel adds a second flange. MACHINE = two ports (interface). STOCK = a plain probe lens.",
 "3 Colour: tile / collar / cable jacket carry the identification colour (EN 60204-1, IEC 60751, ISO 14726, ...): blue DC control, black power, orange interlock / machine,",
 "   green level, white neutral / items, violet fieldbus, and the sensor table. Housing = plain metal or matte plastic.",
 "4 LED: one 2 x 2 IEC 60073 LED on a dark pad (top edge of the plate, or on the housing): unlit = off, green = output active / link up. Amber / red never lit here.",
 "5 Faces: plain materials only. No pictograms, text, tag plates, screws, stickers, patterns.",
]


def family():
    cell = 200; lw = 190; top = 70
    parts_now = [("network_adapter", "Coupler (reference)"), ("input", "digital input"), ("output", "digital output"), ("stock", "stock reader")]
    fam = [("digital_input", "digital input", False), ("digital_output", "digital output", False), ("stock_reader", "stock reader", False),
           ("tunnel", "tunnel (P2P-like)", True), ("interface", "machine interface", True), ("import", "import", True), ("export", "export", True)]
    cols = 10; W = lw + cell * cols
    rows = 7
    sh = Image.new("RGBA", (W, top + cell * rows + 20 + 190), BG)
    label(sh, "Nordlogix cable-attached parts and sensors: current look vs one coherent family (3/4 view from the front)", (10, 10), 20)
    label(sh, "Orange captions = proposal, not in the mod (no import / export / interface / P2P part exists today; the tunnel is the pair of patch cabinets)", (10, 38), 14, (255, 190, 120, 255))
    def part_cell(quads, x, y, cap, prop=False):
        c = render(quads, size=(cell, cell), scale=9.0, yaw=35, pitch=22, center=(8, 8, 3), bg=BG)
        sh.paste(c, (x, y)); label(sh, cap, (x + 8, y + cell - 22), 12, (255, 190, 120, 255) if prop else (235, 238, 242, 255))
    # row 0: current
    y = top; label(sh, "Current (in mod)", (8, y + 80), 15)
    nowmap = {"network_adapter": "adapter", "input": "input", "output": "output", "stock": "stock"}
    for i, (n, cap) in enumerate(parts_now):
        q = mod_model_quads("models/block/part/%s_0_0.json" % nowmap[n], None, (0, 0, 0)); part_cell(q, lw + i * cell, y, cap)
    # rows 1-2: family ON / off
    for r, lit in ((1, True), (2, False)):
        y = top + r * cell; label(sh, "Family  " + ("ON" if lit else "off"), (8, y + 80), 15, (255, 230, 150, 255))
        q = mod_model_quads("models/block/part/adapter_0_0.json", None, (0, 0, 0)); part_cell(q, lw, y, "coupler (reference)")
        for i, (n, cap, prop) in enumerate(fam):
            part_cell(A.SRC["P"].quads(n, lit), lw + (i + 1) * cell, y, cap + ("  PROPOSAL" if prop else ""), prop)
    # rows 3-6: sensors H
    for r, lit in ((3, True), (4, False)):
        y = top + r * cell; label(sh, "Sensors H  " + ("ON" if lit else "off"), (8, y + 80), 15, (255, 230, 150, 255))
        for i, k in enumerate(KINDS):
            c = render(A.SRC["H"].quads(k, lit), size=(cell, cell), scale=8.0, yaw=35, pitch=22, center=(8, 8, 8), bg=BG)
            sh.paste(c, (lw + i * cell, y)); label(sh, k.replace("_", " "), (lw + i * cell + 8, y + cell - 22), 12)
    # rows 5-6: side by side comparison, coupler next to the 4 existing + 3 new part kinds already above; use rows 5 for J sensors ON
    y = top + 5 * cell; label(sh, "Sensors J  ON", (8, y + 80), 15, (255, 230, 150, 255))
    for i, k in enumerate(KINDS):
        c = render(A.SRC["J"].quads(k, True), size=(cell, cell), scale=8.0, yaw=35, pitch=22, center=(8, 8, 8), bg=BG)
        sh.paste(c, (lw + i * cell, y)); label(sh, k.replace("_", " "), (lw + i * cell + 8, y + cell - 22), 12)
    y = top + 6 * cell; label(sh, "all together", (8, y + 80), 15)
    # a shelf: coupler + 7 parts + 3 sensors on a cable run
    q = []
    allp = [("ref", None)] + [(n, None) for n, _, _ in fam]
    sc_ = render(shelf(), size=(W - lw, cell), scale=5.6, yaw=24, pitch=20, center=(70, 6, 12), bg=BG)
    sh.paste(sc_, (lw, y))
    yy = y + cell + 6
    for i, line in enumerate(FAM_RULES): label(sh, line, (10, yy + i * 22), 13 if i else 15, (255, 230, 150, 255) if i == 0 else (225, 230, 238, 255))
    return sh


def shelf():
    """parts clipped along one ME-style cable on a wall: the family at a glance (own cable pixels)."""
    q = []
    for x in range(-1, 12):
        q += cube_quads(WALL, (x, 0, 1)) + cube_quads(floor_tex(), (x, -1, 0))
    names = ["ref", "digital_input", "digital_output", "stock_reader", "tunnel", "interface", "import", "export"]
    for i, n in enumerate(names):
        off = (i, 0, 0)
        q += box_quads([5, 5, 5], [11, 11, 16], CAB, off)
        if n == "ref": q += mod_model_quads("models/block/part/adapter_0_0.json", None, off)
        else: q += A.SRC["P"].quads(n, True, off=off)
    for j, k in enumerate(("inductive_sensor", "level_sensor", "temperature_sensor")):
        q += A.SRC["H"].quads(k, True, off=(8 + j, 0, 0))
    return q


if __name__ == "__main__":
    what = sys.argv[1:] or ["H", "J", "sheet", "family"]
    for w in what:
        if w in ("H", "J"): direction_png(w)
        elif w == "sheet":
            s = sheet_sensors(); t = refs_table(); t = t.crop((0, 0, min(t.width, s.width), t.height))
            full = Image.new("RGBA", (s.width, s.height + t.height), BG); full.paste(s, (0, 0)); full.paste(t, (0, s.height))
            full.convert("RGB").save(OUT + "sheet.jpg", quality=92)
        elif w == "family": family().convert("RGB").save(OUT + "family.jpg", quality=92)
    print("done")
