# Manufacturing: part-making machines, USB program keys, tools and parts (models, textures, blockstates, loot, tags, recipes, machining
# recipes, village loot, lang en + fr). Idempotent; run from anywhere with /usr/bin/python3. ASCII only (accents as \u escapes).
import os, json
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
A = os.path.join(RES, "assets", "mcautomation")
D = os.path.join(RES, "data", "mcautomation")
M = "mcautomation"
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=1)


def ing(s):
    """'#tag' -> tag ingredient, else item."""
    return {"tag": s[1:]} if s.startswith("#") else {"item": s}


# ------------------------------------------------------------------ palette (4 x 4 swatches of 4 px, flat colours, sober white / blue-grey / yellow)
PAL = [(232, 236, 240), (84, 104, 130), (48, 54, 62), (122, 128, 136), (244, 196, 36), (84, 220, 110), (210, 60, 50), (240, 130, 40),
       (196, 120, 70), (150, 190, 220), (190, 196, 204), (24, 24, 28), (30, 120, 70), (186, 190, 195), (40, 70, 50), (84, 232, 110)]
WHITE, BLUE, DARK, STEEL, YEL, GREEN, RED, ORANGE, COPPER, GLASS, LSTEEL, BLACK, PCB, LGREY, LEDOFF, LEDON = range(16)


def palette_png():
    im = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(im)
    for i, c in enumerate(PAL):
        x, y = (i % 4) * 4, (i // 4) * 4
        d.rectangle([x, y, x + 3, y + 3], fill=c + (255,))
    os.makedirs(os.path.join(A, "textures", "block", "mfg"), exist_ok=True)
    im.save(os.path.join(A, "textures", "block", "mfg", "palette.png"))


def front_png(kind, on):
    """Front panel 16x16: display on top, keypad, a status LED (green when running); a glyph of the process in the display."""
    im = Image.new("RGBA", (16, 16), PAL[LGREY] + (255,))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=PAL[STEEL] + (255,))
    d.rectangle([2, 2, 13, 7], fill=(24, 44, 34, 255), outline=PAL[DARK] + (255,))
    g = (110, 240, 150, 255)
    GL = {"lathe": [(3, 5, 12, 5), (3, 3, 3, 7)], "mill": [(4, 3, 4, 6), (8, 3, 8, 6), (4, 6, 8, 6)], "laser": [(3, 3, 12, 3), (7, 3, 7, 6)],
          "fdm": [(3, 6, 12, 6), (4, 3, 11, 3), (4, 3, 4, 6)], "sls": [(3, 6, 12, 6), (5, 4, 10, 4), (7, 3, 8, 3)],
          "brake": [(3, 3, 8, 3), (8, 3, 11, 6)], "wire": [(3, 4, 12, 4), (3, 6, 12, 6)], "inject": [(3, 5, 9, 5), (9, 3, 9, 7), (10, 5, 12, 5)],
          "press": [(3, 3, 12, 3), (3, 6, 12, 6), (7, 3, 7, 6)], "reflow": [(3, 6, 5, 6), (5, 4, 7, 4), (7, 3, 9, 3), (9, 4, 12, 6)]}
    for x0, y0, x1, y1 in GL.get(kind, []):
        d.rectangle([x0, y0, x1, y1], fill=g)
    for kx in (3, 7, 11):
        d.rectangle([kx, 10, kx + 2, 11], fill=PAL[DARK] + (255,))
    d.rectangle([12, 13, 13, 14], fill=(PAL[LEDON] if on else PAL[LEDOFF]) + (255,))
    os.makedirs(os.path.join(A, "textures", "block", "mfg"), exist_ok=True)
    im.save(os.path.join(A, "textures", "block", "mfg", "front_%s%s.png" % (kind, "_on" if on else "")))


# ------------------------------------------------------------------ machine shapes: boxes (from, to, colour) in 16 units, model faces north (front = -z)
def sw(i):
    x, y = (i % 4) * 4, (i // 4) * 4
    return [x + 1, y + 1, x + 3, y + 3]


SHAPES = {
    "lathe": [([0, 0, 0], [16, 4, 16], DARK), ([1, 4, 2], [15, 6, 14], STEEL), ([0, 4, 2], [5, 14, 14], BLUE), ([5, 6, 6], [7, 12, 10], BLACK),
              ([7, 8, 7], [13, 10, 9], LSTEEL), ([12, 4, 5], [16, 12, 11], STEEL), ([8, 6, 10], [11, 9, 14], YEL), ([0, 14, 2], [5, 16, 14], WHITE),
              ([6, 10, 1], [15, 14, 2], GLASS)],
    "mill": [([0, 0, 0], [16, 4, 16], DARK), ([3, 4, 10], [13, 16, 16], BLUE), ([3, 10, 3], [13, 16, 10], WHITE), ([2, 4, 2], [14, 6, 10], STEEL),
             ([5, 6, 4], [11, 9, 8], DARK), ([6, 9, 5], [10, 10, 7], LSTEEL), ([7, 6, 5.5], [9, 10, 6.5], YEL), ([7.5, 10, 5.5], [8.5, 14, 6.5], STEEL),
             ([13, 6, 6], [16, 12, 12], YEL), ([0, 6, 6], [3, 12, 12], STEEL)],
    "laser": [([0, 0, 0], [16, 3, 16], DARK), ([1, 3, 1], [15, 5, 15], STEEL), ([3, 5, 3], [13, 5.5, 13], LSTEEL), ([0, 5, 1], [2, 10, 15], BLUE),
              ([14, 5, 1], [16, 10, 15], BLUE), ([0, 10, 6], [16, 14, 10], WHITE), ([6, 7, 7], [10, 10, 9], DARK), ([7.5, 5.5, 7.5], [8.5, 7, 8.5], RED),
              ([4, 14, 4], [12, 16, 12], YEL)],
    "fdm": [([0, 0, 0], [16, 3, 16], DARK), ([0, 3, 0], [2, 16, 2], DARK), ([14, 3, 0], [16, 16, 2], DARK), ([0, 3, 14], [2, 16, 16], DARK),
            ([14, 3, 14], [16, 16, 16], DARK), ([0, 14, 0], [16, 16, 16], DARK), ([3, 3, 3], [13, 5, 13], STEEL), ([3, 5, 3], [13, 5.5, 13], BLACK),
            ([5, 5.5, 5], [11, 9, 11], ORANGE), ([1, 9, 7], [15, 10, 9], STEEL), ([6, 8, 6], [10, 11, 10], YEL), ([2, 3, 0.5], [14, 14, 1], GLASS)],
}


def faces(f, t, col, front):
    uv = sw(col)
    fc = {k: {"texture": "#pal", "uv": uv} for k in ("north", "south", "east", "west", "up", "down")}
    if front:
        fc["north"] = {"texture": "#front", "uv": [0, 0, 16, 4]}
    return fc


def machine_model(kind, on):
    els = []
    for i, (f, t, col) in enumerate(SHAPES[kind]):
        c = col
        els.append({"from": f, "to": t, "faces": faces(f, t, c, i == 0)})
    return {"parent": "minecraft:block/block",
            "textures": {"pal": M + ":block/mfg/palette", "front": M + ":block/mfg/front_%s%s" % (kind, "_on" if on else ""), "particle": M + ":block/mfg/palette"},
            "elements": els}


# ------------------------------------------------------------------ the catalogue
# machine: block id, recipe kind, shaped recipe
MACHINES = {
    "lathe": ("cnc_lathe", ["III", "PDC", "III"], {"I": "#c:ingots/iron", "P": "minecraft:piston", "D": M + ":drive", "C": "minecraft:comparator"}),
    "mill": ("cnc_mill", ["III", "SDC", "IPI"], {"I": "#c:ingots/iron", "S": M + ":steel_shaft", "D": M + ":drive", "C": "minecraft:comparator", "P": "minecraft:piston"}),
    "laser": ("laser_cutter", ["III", "LRC", "IQI"], {"I": "#c:ingots/iron", "L": M + ":laser_lens", "R": "#c:storage_blocks/redstone", "C": "minecraft:comparator", "Q": "#c:gems/quartz"}),
    "fdm": ("fdm_printer", ["ISI", "NDC", "III"], {"I": "#c:ingots/iron", "S": M + ":steel_shaft", "N": M + ":print_nozzle", "D": M + ":drive", "C": "minecraft:comparator"}),
}
# key: id -> (machine, [programs], reference item for the transcription recipe, colour)
KEYS = {
    "key_lathe_shaft": ("lathe", ["shaft", "rotor"], "#c:ingots/iron", (84, 140, 230)),
    "key_lathe_gear": ("lathe", ["gear"], "#c:ingots/copper", (84, 140, 230)),
    "key_mill_housing": ("mill", ["housing", "heatsink"], "minecraft:iron_pickaxe", (244, 196, 36)),
    "key_laser_sheet": ("laser", ["lamination", "blank"], "#c:dusts/glowstone", (210, 60, 50)),
    "key_fdm_print": ("fdm", ["casing", "printed_gear"], "minecraft:slime_ball", (240, 130, 40)),
}
# tool id -> (durability, shaped pattern, key, count)
TOOLS = {
    "turning_insert": (128, ["II", "Q "], {"I": "#c:ingots/iron", "Q": "#c:gems/quartz"}, 1),
    "end_mill": (96, [" D ", " I ", " I "], {"D": "#c:gems/diamond", "I": "#c:ingots/iron"}, 1),
    "laser_lens": (160, ["GQG"], {"G": "#c:glass_panes", "Q": "#c:gems/quartz"}, 1),
    "print_nozzle": (256, ["C", "I"], {"C": "#c:ingots/copper", "I": "#c:ingots/iron"}, 1),
}
PARTS = ["steel_shaft", "rotor", "gear_set", "motor_housing", "heat_sink", "lamination_stack", "steel_blank", "steel_sheet", "filament", "plastic_casing", "printed_gear"]
# machining recipes: name -> (machine, program, [(ingredient, count)], result, count, ticks, fe, tool, wear, value)
IRON, COPPER_, FEED = "#c:ingots/iron", "#c:ingots/copper", "#mcautomation:plastic_feed"
MACHINING = {
    "steel_shaft": ("lathe", "shaft", [(IRON, 1)], "steel_shaft", 1, 80, 40, "turning_insert", 1, 2400),
    "rotor": ("lathe", "rotor", [(M + ":steel_shaft", 1), (COPPER_, 1)], "rotor", 1, 120, 50, "turning_insert", 2, 1800),
    "gear_set": ("lathe", "gear", [(IRON, 2)], "gear_set", 1, 100, 45, "turning_insert", 2, 600),
    "motor_housing": ("mill", "housing", [(IRON, 2)], "motor_housing", 1, 160, 70, "end_mill", 2, 8000),
    "heat_sink": ("mill", "heatsink", [(COPPER_, 1)], "heat_sink", 1, 100, 60, "end_mill", 1, 10000),
    "lamination_stack": ("laser", "lamination", [(M + ":steel_sheet", 1)], "lamination_stack", 1, 60, 90, "laser_lens", 1, 3000),
    "steel_blank": ("laser", "blank", [(M + ":steel_sheet", 2)], "steel_blank", 3, 90, 90, "laser_lens", 1, 3000),
    "plastic_casing": ("fdm", "casing", [(FEED, 2)], "plastic_casing", 1, 300, 25, "print_nozzle", 1, 215),
    "printed_gear": ("fdm", "printed_gear", [(FEED, 1)], "printed_gear", 1, 200, 25, "print_nozzle", 1, 215),
}
# plain crafting recipes: name -> (pattern or None for shapeless, key/ingredients, count)
CRAFT = {
    "steel_sheet": (["II"], {"I": IRON}, 1),
    "filament": (None, ["minecraft:slime_ball", "minecraft:charcoal"], 2),
    "key_blank": (["IQI", "CRC"], {"I": IRON, "Q": "#c:gems/quartz", "C": COPPER_, "R": "#c:dusts/redstone"}, 2),
}

# ---- stage B: metal SLS printer, press brake, wire drawing machine, injection moulding press
SHAPES.update({
    "sls": [([0, 0, 0], [16, 3, 16], DARK), ([1, 3, 1], [15, 11, 10], WHITE), ([3, 5, 0.5], [13, 9, 1], GLASS), ([1, 11, 2], [5, 16, 6], YEL),
            ([11, 11, 2], [15, 16, 6], STEEL), ([6, 11, 5], [10, 16, 9], RED), ([10, 3, 11], [15, 12, 15], PCB), ([1, 3, 11], [9, 8, 15], BLUE)],
    "brake": [([0, 0, 0], [16, 4, 16], DARK), ([0, 4, 3], [2, 16, 13], BLUE), ([14, 4, 3], [16, 16, 13], BLUE), ([1, 4, 5], [15, 6, 11], STEEL),
              ([0, 9, 4], [16, 14, 12], WHITE), ([2, 6.5, 6], [14, 9, 10], YEL), ([3, 6, 3], [13, 6.5, 13], LSTEEL), ([7, 14, 6], [9, 16, 10], STEEL)],
    "wire": [([0, 0, 0], [16, 4, 16], DARK), ([1, 4, 6], [6, 10, 10], STEEL), ([8, 4, 2], [15, 14, 14], COPPER), ([10, 6, 7], [13, 12, 9], DARK),
             ([6, 6, 7], [8, 8, 9], LSTEEL), ([0, 4, 11], [6, 10, 15], BLUE), ([0, 4, 1], [6, 7, 5], YEL)],
    "inject": [([0, 0, 0], [16, 4, 16], DARK), ([0, 5, 4], [10, 9, 12], STEEL), ([0, 9, 6], [4, 14, 10], ORANGE), ([2, 5, 4], [3, 9, 12], RED),
               ([10, 4, 2], [12, 14, 14], BLUE), ([14, 4, 2], [16, 14, 14], BLUE), ([12, 6, 5], [14, 12, 11], DARK), ([10, 5, 2], [16, 6, 3], LSTEEL),
               ([10, 5, 13], [16, 6, 14], LSTEEL)],
})
MACHINES.update({
    "sls": ("sls_printer", ["ILI", "BDB", "III"], {"I": "#c:ingots/iron", "L": M + ":laser_lens", "B": M + ":steel_blank", "D": M + ":drive"}),
    "brake": ("press_brake", ["IPI", "BDC", "III"], {"I": "#c:ingots/iron", "P": "minecraft:piston", "B": M + ":steel_blank", "D": M + ":drive", "C": "minecraft:comparator"}),
    "wire": ("wire_drawer", ["IGI", "KDK", "III"], {"I": "#c:ingots/iron", "G": M + ":gear_set", "K": "#c:ingots/copper", "D": M + ":drive"}),
    "inject": ("injection_press", ["IPI", "HDC", "III"], {"I": "#c:ingots/iron", "P": "minecraft:piston", "H": "minecraft:hopper", "D": M + ":drive", "C": "minecraft:comparator"}),
})
KEYS.update({
    "key_sls_metal": ("sls", ["precision"], "#c:ingots/gold", (84, 200, 110)),
    "key_brake_bend": ("brake", ["enclosure"], "minecraft:anvil", (190, 196, 204)),
    "key_wire_draw": ("wire", ["copper_wire"], "#c:ingots/copper", (196, 120, 70)),
    "key_inject_mould": ("inject", ["casing_mould"], "minecraft:hopper", (240, 130, 40)),
})
TOOLS.update({
    "bending_die": (200, ["IQI", "III"], {"I": "#c:ingots/iron", "Q": "#c:gems/quartz"}, 1),
    "drawing_die": (256, [" I ", "IQI", " I "], {"I": "#c:ingots/iron", "Q": "#c:gems/diamond"}, 1),
    "mould_die": (512, ["III", "IBI", "III"], {"I": "#c:ingots/iron", "B": "#c:storage_blocks/iron"}, 1),
})
PARTS += ["metal_powder", "argon_canister", "precision_housing", "enclosure_shell", "copper_wire"]
MACHINING.update({
    "precision_housing": ("sls", "precision", [(M + ":metal_powder", 4), (M + ":argon_canister", 1)], "precision_housing", 1, 600, 220, "", 0, 400),
    "enclosure_shell": ("brake", "enclosure", [(M + ":steel_sheet", 1)], "enclosure_shell", 1, 80, 60, "bending_die", 1, 40),
    "copper_wire": ("wire", "copper_wire", [(COPPER_, 1)], "copper_wire", 6, 40, 35, "drawing_die", 1, 120),
    "plastic_casing_mould": ("inject", "casing_mould", [(FEED, 2)], "plastic_casing", 4, 100, 80, "mould_die", 1, 230),
})
CRAFT.update({
    "metal_powder": (None, ["#c:ingots/iron", "minecraft:flint"], 2),
    "argon_canister": (["I", "B", "I"], {"I": "#c:ingots/iron", "B": "minecraft:glass_bottle"}, 1),
})

# ---- stage C and D: motor family (components), PCB chain (press, reflow oven, board routing on the mill)
SHAPES.update({
    "press": [([0, 0, 0], [16, 4, 16], DARK), ([0, 4, 3], [2, 16, 13], BLUE), ([14, 4, 3], [16, 16, 13], BLUE), ([2, 4, 4], [14, 6, 12], STEEL),
              ([1, 12, 3], [15, 16, 13], WHITE), ([3, 7, 5], [13, 11, 11], YEL), ([4, 6, 5], [12, 6.5, 11], PCB)],
    "reflow": [([0, 0, 0], [16, 4, 16], DARK), ([0, 4, 2], [16, 12, 14], WHITE), ([0, 6, 1], [16, 10, 2], GLASS), ([1, 12, 3], [5, 14, 11], RED),
               ([6, 12, 3], [10, 14, 11], YEL), ([11, 12, 3], [15, 14, 11], GREEN), ([0, 5, 14], [16, 9, 16], STEEL)],
})
MACHINES.update({
    "press": ("pcb_press", ["IPI", "EME", "ICI"], {"I": "#c:ingots/iron", "P": "minecraft:piston", "E": M + ":enclosure_shell", "M": M + ":motor_small", "C": "minecraft:comparator"}),
    "reflow": ("reflow_oven", ["IHI", "ECE", "IDI"], {"I": "#c:ingots/iron", "H": M + ":heat_sink", "E": M + ":enclosure_shell", "C": "minecraft:comparator", "D": M + ":drive"}),
})
# machines of the earlier stages now ask for the motors (the lathe, mill and laser cutter stay the bootstrap)
MACHINES["fdm"] = ("fdm_printer", ["ISI", "NMC", "IDI"], {"I": "#c:ingots/iron", "S": M + ":steel_shaft", "N": M + ":print_nozzle", "M": M + ":motor_small", "C": "minecraft:comparator", "D": M + ":drive"})
MACHINES["sls"] = ("sls_printer", ["ILI", "BMB", "IDI"], {"I": "#c:ingots/iron", "L": M + ":laser_lens", "B": M + ":steel_blank", "M": M + ":motor_small", "D": M + ":drive"})
MACHINES["brake"] = ("press_brake", ["IPI", "BMB", "IDI"], {"I": "#c:ingots/iron", "P": "minecraft:piston", "B": M + ":steel_blank", "M": M + ":motor_medium", "D": M + ":drive"})
MACHINES["wire"] = ("wire_drawer", ["IGI", "KMK", "IDI"], {"I": "#c:ingots/iron", "G": M + ":gear_set", "K": "#c:ingots/copper", "M": M + ":motor_small", "D": M + ":drive"})
MACHINES["inject"] = ("injection_press", ["IPI", "HMH", "IDI"], {"I": "#c:ingots/iron", "P": "minecraft:piston", "H": "minecraft:hopper", "M": M + ":motor_medium", "D": M + ":drive"})
KEYS.update({
    "key_pcb_press": ("press", ["clad"], "minecraft:piston", (30, 120, 70)),
    "key_mill_pcb": ("mill", ["route"], "minecraft:comparator", (244, 196, 36)),
    "key_reflow": ("reflow", ["reflow"], "minecraft:blaze_powder", (210, 60, 50)),
})
PARTS += ["pcb_substrate", "copper_clad_board", "etched_board", "solder_paste", "smd_kit", "pcb_board",
          "motor_micro", "motor_small", "motor_medium", "servo_motor", "stepper_motor", "servo_driver", "stepper_driver"]
MACHINING.update({
    "copper_clad_board": ("press", "clad", [(M + ":pcb_substrate", 1), (COPPER_, 1)], "copper_clad_board", 1, 120, 60, "", 0, 180),
    "etched_board": ("mill", "route", [(M + ":copper_clad_board", 1)], "etched_board", 1, 120, 70, "end_mill", 1, 12000),
    "pcb_board": ("reflow", "reflow", [(M + ":etched_board", 1), (M + ":smd_kit", 1)], "pcb_board", 1, 200, 90, "", 0, 245),
})
CRAFT.update({
    "pcb_substrate": (None, [M + ":filament", M + ":filament", "minecraft:paper", "minecraft:paper"], 2),
    "solder_paste": (None, ["#c:nuggets/iron", "#c:nuggets/iron", "minecraft:slime_ball"], 2),
    "smd_kit": (None, [M + ":solder_paste", "#c:dusts/redstone", "#c:dusts/redstone", "#c:gems/quartz"], 1),
    "motor_micro": (["WLW", " R ", " H "], {"W": M + ":copper_wire", "L": M + ":lamination_stack", "R": M + ":rotor", "H": M + ":motor_housing"}, 1),
    "motor_small": (["WLW", "GRG", "IHI"], {"W": M + ":copper_wire", "L": M + ":lamination_stack", "G": M + ":gear_set", "R": M + ":rotor", "I": "#c:ingots/iron", "H": M + ":motor_housing"}, 1),
    "motor_medium": (["WLW", "HRH", "IGI"], {"W": M + ":copper_wire", "L": M + ":lamination_stack", "H": M + ":motor_housing", "R": M + ":rotor", "I": "#c:storage_blocks/iron", "G": M + ":gear_set"}, 1),
    "servo_motor": (["ED", "MP"], {"E": M + ":rotary_encoder", "D": M + ":servo_driver", "M": M + ":motor_small", "P": M + ":precision_housing"}, 1),
    "stepper_motor": (["DM", "GL"], {"D": M + ":stepper_driver", "M": M + ":motor_micro", "G": M + ":gear_set", "L": M + ":lamination_stack"}, 1),
    "servo_driver": (["EBE", "WHW"], {"E": M + ":enclosure_shell", "B": M + ":pcb_board", "W": M + ":copper_wire", "H": M + ":heat_sink"}, 1),
    "stepper_driver": (["PBP", "WRW"], {"P": M + ":plastic_casing", "B": M + ":pcb_board", "W": M + ":copper_wire", "R": "#c:dusts/redstone"}, 1),
})

LANG = {}


def L(key, en, fr):
    LANG[key] = (en, fr)


L("block.mcautomation.cnc_lathe", "CNC Lathe", "Tour \u00e0 commande num\u00e9rique")
L("block.mcautomation.cnc_mill", "CNC Milling Machine", "Fraiseuse \u00e0 commande num\u00e9rique")
L("block.mcautomation.laser_cutter", "Laser Cutter", "D\u00e9coupeuse laser")
L("block.mcautomation.fdm_printer", "Filament 3D Printer", "Imprimante 3D \u00e0 filament")
L("item.mcautomation.key_blank", "Blank USB Key", "Cl\u00e9 USB vierge")
L("item.mcautomation.turning_insert", "Turning Insert", "Plaquette de tournage")
L("item.mcautomation.end_mill", "End Mill", "Fraise 2 tailles")
L("item.mcautomation.laser_lens", "Laser Focus Lens", "Lentille de focalisation laser")
L("item.mcautomation.print_nozzle", "Print Nozzle", "Buse d'impression")
L("item.mcautomation.steel_shaft", "Steel Shaft", "Arbre en acier")
L("item.mcautomation.rotor", "Motor Rotor", "Rotor de moteur")
L("item.mcautomation.gear_set", "Gear Set", "Jeu d'engrenages")
L("item.mcautomation.motor_housing", "Motor Housing", "Carter de moteur")
L("item.mcautomation.heat_sink", "Heat Sink", "Dissipateur thermique")
L("item.mcautomation.lamination_stack", "Lamination Stack", "Paquet de t\u00f4les magn\u00e9tiques")
L("item.mcautomation.steel_blank", "Steel Blank", "Flan d'acier")
L("item.mcautomation.steel_sheet", "Steel Sheet", "T\u00f4le d'acier")
L("item.mcautomation.filament", "Plastic Filament", "Filament plastique")
L("item.mcautomation.plastic_casing", "Plastic Casing", "Bo\u00eetier plastique")
L("item.mcautomation.printed_gear", "Printed Gear", "Engrenage imprim\u00e9")
L("item.mcautomation.key_lathe_shaft", "USB Key: Turning Shafts", "Cl\u00e9 USB : tournage d'arbres")
L("item.mcautomation.key_lathe_gear", "USB Key: Gear Hobbing", "Cl\u00e9 USB : taillage d'engrenages")
L("item.mcautomation.key_mill_housing", "USB Key: Milling Housings", "Cl\u00e9 USB : fraisage de carters")
L("item.mcautomation.key_laser_sheet", "USB Key: Sheet Cutting", "Cl\u00e9 USB : d\u00e9coupe de t\u00f4le")
L("item.mcautomation.key_fdm_print", "USB Key: FDM Printing", "Cl\u00e9 USB : impression FDM")
L("tooltip.mcautomation.key.machine", "Program for: %s", "Programme pour : %s")
L("program.mcautomation.shaft", "Turn a shaft", "Tourner un arbre")
L("program.mcautomation.shaft.params", "Vc 180 m/min, 2400 rpm, feed 0.20 mm/rev, ap 1.5 mm, T01 roughing insert",
  "Vc 180 m/min, 2400 tr/min, avance 0,20 mm/tr, ap 1,5 mm, T01 plaquette d'\u00e9bauche".replace("\u00e9", "\u00e9"))
L("program.mcautomation.rotor", "Turn a rotor", "Tourner un rotor")
L("program.mcautomation.rotor.params", "Vc 120 m/min, 1800 rpm, feed 0.10 mm/rev, ap 0.5 mm, T02 finishing pass", "Vc 120 m/min, 1800 tr/min, avance 0,10 mm/tr, ap 0,5 mm, T02 finition")
L("program.mcautomation.gear", "Hob a gear set", "Tailler des engrenages")
L("program.mcautomation.gear.params", "Hobbing, 600 rpm, module 1.5, 20 degree pressure angle", "Taillage par fraise-m\u00e8re, 600 tr/min, module 1,5, angle de pression 20 degr\u00e9s")
L("program.mcautomation.housing", "Mill a housing", "Fraiser un carter")
L("program.mcautomation.housing.params", "Vc 160 m/min, 8000 rpm, fz 0.08 mm/tooth, 4 flutes, climb milling", "Vc 160 m/min, 8000 tr/min, fz 0,08 mm/dent, 4 dents, fraisage en avalant")
L("program.mcautomation.heatsink", "Mill a heat sink", "Fraiser un dissipateur")
L("program.mcautomation.heatsink.params", "10000 rpm, fz 0.05 mm/tooth, slotting 1 mm fins", "10000 tr/min, fz 0,05 mm/dent, rainurage d'ailettes de 1 mm")
L("program.mcautomation.lamination", "Cut laminations", "D\u00e9couper des t\u00f4les magn\u00e9tiques")
L("program.mcautomation.lamination.params", "3 kW fibre laser, 0.5 mm sheet, nitrogen assist, 12 m/min", "Laser fibre 3 kW, t\u00f4le 0,5 mm, assistance azote, 12 m/min")
L("program.mcautomation.blank", "Cut blanks", "D\u00e9couper des flans")
L("program.mcautomation.blank.params", "3 kW, 2 mm sheet, oxygen assist, 2.5 m/min", "3 kW, t\u00f4le 2 mm, assistance oxyg\u00e8ne, 2,5 m/min")
L("program.mcautomation.casing", "Print a casing", "Imprimer un bo\u00eetier")
L("program.mcautomation.casing.params", "PLA, nozzle 215 C, bed 60 C, layer 0.2 mm, infill 20 %", "PLA, buse 215 C, plateau 60 C, couche 0,2 mm, remplissage 20 %")
L("program.mcautomation.printed_gear", "Print a gear", "Imprimer un engrenage")
L("program.mcautomation.printed_gear.params", "PLA, nozzle 215 C, layer 0.1 mm, infill 100 %", "PLA, buse 215 C, couche 0,1 mm, remplissage 100 %")
L("gui.mcautomation.fab.key", "USB", "USB")
L("gui.mcautomation.fab.plc", "PLC controlled", "Command\u00e9 par automate")
for i, (en, fr) in enumerate([("Idle", "Au repos"), ("Running", "En cycle"), ("No program key", "Pas de cl\u00e9 de programme"), ("No tool / worn", "Pas d'outil"),
                              ("Output full", "Sortie pleine"), ("No power", "Pas d'\u00e9nergie"), ("Hold", "En pause"), ("No program for this job", "Pas de recette")]):
    L("gui.mcautomation.fab.status.%d" % i, en, fr)
L("message.mcautomation.fab.address", "NET device number: %s (0 = auto)", "Num\u00e9ro d'appareil NET : %s (0 = auto)")


L("block.mcautomation.sls_printer", "Metal SLS Printer", "Imprimante 3D m\u00e9tal (SLS)")
L("block.mcautomation.press_brake", "Press Brake", "Plieuse")
L("block.mcautomation.wire_drawer", "Wire Drawing Machine", "Tr\u00e9fileuse")
L("block.mcautomation.injection_press", "Injection Moulding Press", "Presse \u00e0 injecter")
L("item.mcautomation.bending_die", "Bending Die", "Matrice de pliage")
L("item.mcautomation.drawing_die", "Drawing Die", "Fili\u00e8re de tr\u00e9filage")
L("item.mcautomation.mould_die", "Injection Mould", "Moule d'injection")
L("item.mcautomation.metal_powder", "Metal Powder", "Poudre m\u00e9tallique")
L("item.mcautomation.argon_canister", "Argon Canister", "Bouteille d'argon")
L("item.mcautomation.precision_housing", "Precision Housing", "Carter de pr\u00e9cision")
L("item.mcautomation.enclosure_shell", "Enclosure Shell", "Coque de bo\u00eetier t\u00f4l\u00e9")
L("item.mcautomation.copper_wire", "Copper Winding Wire", "Fil de bobinage en cuivre")
L("item.mcautomation.key_sls_metal", "USB Key: Metal Sintering", "Cl\u00e9 USB : frittage m\u00e9tal")
L("item.mcautomation.key_brake_bend", "USB Key: Sheet Bending", "Cl\u00e9 USB : pliage de t\u00f4le")
L("item.mcautomation.key_wire_draw", "USB Key: Wire Drawing", "Cl\u00e9 USB : tr\u00e9filage")
L("item.mcautomation.key_inject_mould", "USB Key: Injection Moulding", "Cl\u00e9 USB : injection plastique")
L("program.mcautomation.precision", "Sinter a precision housing", "Fritter un carter de pr\u00e9cision")
L("program.mcautomation.precision.params", "Laser 400 W, layer 30 um, argon < 100 ppm O2, bed 180 C, 10 min", "Laser 400 W, couche 30 um, argon < 100 ppm O2, plateau 180 C, 10 min")
L("program.mcautomation.enclosure", "Bend an enclosure", "Plier un bo\u00eetier")
L("program.mcautomation.enclosure.params", "40 t, V-die 12 mm, 1.5 mm sheet, bend radius 1.5 mm, backgauge 80 mm", "40 t, matrice en V 12 mm, t\u00f4le 1,5 mm, rayon de pliage 1,5 mm, but\u00e9e 80 mm")
L("program.mcautomation.copper_wire", "Draw winding wire", "Tr\u00e9filer du fil de bobinage")
L("program.mcautomation.copper_wire.params", "120 m/min, 8 passes, area reduction 20 % per die, anneal at 400 C", "120 m/min, 8 passes, r\u00e9duction de section 20 % par fili\u00e8re, recuit 400 C")
L("program.mcautomation.casing_mould", "Injection mould a casing", "Mouler un bo\u00eetier")
L("program.mcautomation.casing_mould.params", "Barrel 230 C, mould 40 C, injection 800 bar, cooling 20 s, clamp 50 t", "Fourreau 230 C, moule 40 C, injection 800 bar, refroidissement 20 s, fermeture 50 t")

L("block.mcautomation.pcb_press", "PCB Lamination Press", "Presse de stratification de circuits imprim\u00e9s")
L("block.mcautomation.reflow_oven", "Reflow Oven", "Four de refusion")
L("item.mcautomation.pcb_substrate", "PCB Substrate", "Substrat de circuit imprim\u00e9")
L("item.mcautomation.copper_clad_board", "Copper Clad Board", "Plaque cuivr\u00e9e")
L("item.mcautomation.etched_board", "Routed PCB", "Circuit imprim\u00e9 grav\u00e9")
L("item.mcautomation.solder_paste", "Solder Paste", "P\u00e2te \u00e0 braser")
L("item.mcautomation.smd_kit", "SMD Component Kit", "Kit de composants CMS")
L("item.mcautomation.pcb_board", "Populated PCB", "Carte \u00e9lectronique assembl\u00e9e")
L("item.mcautomation.motor_micro", "Micro Motor", "Micro-moteur")
L("item.mcautomation.motor_small", "Small Motor", "Petit moteur")
L("item.mcautomation.motor_medium", "Medium Motor", "Moteur moyen")
L("item.mcautomation.servo_motor", "Servo Motor", "Servomoteur")
L("item.mcautomation.stepper_motor", "Stepper Motor", "Moteur pas \u00e0 pas")
L("item.mcautomation.servo_driver", "Servo Driver", "Variateur de servomoteur")
L("item.mcautomation.stepper_driver", "Stepper Driver", "Pilote de moteur pas \u00e0 pas")
L("item.mcautomation.key_pcb_press", "USB Key: PCB Lamination", "Cl\u00e9 USB : stratification de circuits")
L("item.mcautomation.key_mill_pcb", "USB Key: PCB Routing", "Cl\u00e9 USB : gravure de circuits")
L("item.mcautomation.key_reflow", "USB Key: Reflow Profile", "Cl\u00e9 USB : profil de refusion")
L("program.mcautomation.clad", "Laminate a copper clad board", "Stratifier une plaque cuivr\u00e9e")
L("program.mcautomation.clad.params", "Substrate + 35 um copper foil, 180 C, 25 bar, 90 min cycle", "Substrat + feuille de cuivre 35 um, 180 C, 25 bar, cycle de 90 min")
L("program.mcautomation.route", "Route a PCB", "Graver un circuit")
L("program.mcautomation.route.params", "Isolation routing, 12000 rpm, V-bit 30 degrees, 0.2 mm depth, 0.3 mm tracks", "Gravure par isolation, 12000 tr/min, fraise en V 30 degr\u00e9s, profondeur 0,2 mm, pistes 0,3 mm")
L("program.mcautomation.reflow", "Reflow solder", "Refusion de la brasure")
L("program.mcautomation.reflow.params", "Lead-free: ramp 2 C/s, soak 150-180 C for 90 s, peak 245 C for 30 s, cool < 4 C/s", "Sans plomb : mont\u00e9e 2 C/s, palier 150-180 C 90 s, pic 245 C 30 s, descente < 4 C/s")

WHAT = {
    "pcb_substrate": ("Glass-fibre epoxy substrate (made from filament and paper)", "Substrat verre-\u00e9poxy (filament et papier)"),
    "copper_clad_board": ("Substrate laminated with copper foil", "Substrat stratifi\u00e9 avec une feuille de cuivre"),
    "etched_board": ("Board with the copper tracks routed on the mill", "Carte dont les pistes sont grav\u00e9es \u00e0 la fraiseuse"),
    "solder_paste": ("Tin-flux paste for the reflow oven", "P\u00e2te \u00e9tain-flux pour le four de refusion"),
    "smd_kit": ("Components and paste for one board", "Composants et p\u00e2te pour une carte"),
    "pcb_board": ("Populated and reflowed board: the heart of drivers", "Carte assembl\u00e9e et refondue : le coeur des variateurs"),
    "motor_micro": ("0.1 kW class motor, 3000 rpm (component)", "Moteur de classe 0,1 kW, 3000 tr/min (composant)"),
    "motor_small": ("1.5 kW class motor, 1450 rpm (component)", "Moteur de classe 1,5 kW, 1450 tr/min (composant)"),
    "motor_medium": ("7.5 kW class motor, 1450 rpm (component)", "Moteur de classe 7,5 kW, 1450 tr/min (composant)"),
    "servo_motor": ("Servo motor with an encoder (131072 counts per turn), 3000 rpm: axes of machines and robots", "Servomoteur avec codeur (131072 points par tour), 3000 tr/min : axes de machines et de robots"),
    "stepper_motor": ("Stepper motor, 200 steps per turn (1.8 degrees), microstep 1/16: STEP / DIR", "Moteur pas \u00e0 pas, 200 pas par tour (1,8 degr\u00e9), micropas 1/16 : STEP / DIR"),
    "servo_driver": ("Servo driver board: closes the position loop (pairs with the drive and servo of Nordlogix)", "Carte variateur de servo : boucle de position (va avec le variateur et le servo Nordlogix)"),
    "stepper_driver": ("Stepper driver board: STEP / DIR input, microstepping", "Carte pilote pas \u00e0 pas : entr\u00e9e STEP / DIR, micropas"),
    "bending_die": ("Wearing die of the press brake (lasts 200 bends)", "Matrice d'usure de la plieuse (200 pliages)"),
    "drawing_die": ("Wearing die of the wire drawing machine (lasts 256 draws)", "Fili\u00e8re d'usure de la tr\u00e9fileuse (256 passes)"),
    "mould_die": ("Wearing mould of the injection press (lasts 512 shots)", "Moule d'usure de la presse \u00e0 injecter (512 coups)"),
    "metal_powder": ("Fine iron powder: feedstock of the SLS printer (with an argon canister)", "Poudre de fer fine : mati\u00e8re de l'imprimante SLS (avec une bouteille d'argon)"),
    "argon_canister": ("Inert gas for one SLS print: keeps oxygen out of the powder bed", "Gaz inerte pour une impression SLS : prot\u00e8ge le lit de poudre de l'oxyg\u00e8ne"),
    "precision_housing": ("Sintered precision housing for servos and medium motors", "Carter de pr\u00e9cision fritt\u00e9 pour servos et moteurs moyens"),
    "enclosure_shell": ("Bent sheet metal enclosure for drivers and machines", "Bo\u00eetier en t\u00f4le pli\u00e9e pour variateurs et machines"),
    "copper_wire": ("Winding wire for motors and coils (drawn by hand: 2 per ingot, by machine: 6)", "Fil de bobinage pour moteurs et bobines (\u00e0 la main : 2 par lingot, \u00e0 la machine : 6)"),
    "turning_insert": ("Wearing tool of the CNC lathe: put it in the tool slot (lasts 128 parts)", "Outil d'usure du tour : \u00e0 mettre dans l'emplacement d'outil (128 pi\u00e8ces)"),
    "end_mill": ("Wearing tool of the CNC mill (lasts 96 parts)", "Outil d'usure de la fraiseuse (96 pi\u00e8ces)"),
    "laser_lens": ("Wearing focus lens of the laser cutter (lasts 160 cuts)", "Lentille d'usure de la d\u00e9coupeuse laser (160 d\u00e9coupes)"),
    "print_nozzle": ("Wearing nozzle of the filament 3D printer (lasts 256 prints)", "Buse d'usure de l'imprimante 3D (256 impressions)"),
    "key_blank": ("Blank USB key: craft it with a book and a reference item to record a program, or with a recorded key to copy it", "Cl\u00e9 USB vierge : avec un livre et un objet de r\u00e9f\u00e9rence pour enregistrer un programme, ou avec une cl\u00e9 pour la copier"),
    "steel_shaft": ("Turned shaft: motors, rails and the mill", "Arbre tourn\u00e9 : moteurs, rails, fraiseuse"),
    "rotor": ("Turned rotor for motors", "Rotor tourn\u00e9 pour moteurs"),
    "gear_set": ("Hobbed gear set for gearboxes and servos", "Jeu d'engrenages taill\u00e9s pour r\u00e9ducteurs et servos"),
    "motor_housing": ("Milled motor housing", "Carter de moteur fraise"),
    "heat_sink": ("Milled copper heat sink for drivers", "Dissipateur en cuivre fraise pour variateurs"),
    "lamination_stack": ("Laser cut electrical steel laminations for stators", "T\u00f4les magn\u00e9tiques d\u00e9coup\u00e9es au laser pour stators"),
    "steel_blank": ("Laser cut blank, the base of machine frames", "Flan d\u00e9coup\u00e9 au laser, base des ch\u00e2ssis de machines"),
    "steel_sheet": ("Rolled steel sheet: laser cutter and press brake feed", "T\u00f4le d'acier laminee : mati\u00e8re de la d\u00e9coupeuse et de la plieuse"),
    "filament": ("Plastic feedstock of the 3D printer (Mekanism HDPE works too)", "Mati\u00e8re plastique de l'imprimante 3D (le HDPE de Mekanism convient aussi)"),
    "plastic_casing": ("Printed plastic casing for drivers and keys", "Bo\u00eetier plastique imprim\u00e9 pour variateurs et cl\u00e9s"),
    "printed_gear": ("Printed plastic gear for light gearboxes", "Engrenage plastique imprim\u00e9 pour petits r\u00e9ducteurs"),
}


def tips():
    for i, (en, fr) in WHAT.items():
        L("tip.mcautomation.%s.what" % i, en, fr)
        L("tip.mcautomation.%s.power" % i, "Needs no power", "Aucune alimentation")
        L("tip.mcautomation.%s.channels" % i, "Used in machines and recipes", "Sert dans les machines et les recettes")
    for k in KEYS:
        L("tip.mcautomation.%s.what" % k, "USB key with part programs: put it in the key slot of its machine. Copy it with a blank key", "Cl\u00e9 USB de programmes de pi\u00e8ces : dans l'emplacement cl\u00e9 de la machine. Copiable avec une cl\u00e9 vierge")
        L("tip.mcautomation.%s.power" % k, "Needs no power", "Aucune alimentation")
        L("tip.mcautomation.%s.channels" % k, "Programs are listed below", "Programmes list\u00e9s ci-dessous")
    for kind, v in MACHINES.items():
        bid = v[0]
        L("tip.mcautomation.%s.what" % bid, "Part-making machine: input item(s) + tool + USB key + FE make a part. Right click opens it", "Machine de fabrication de pi\u00e8ces : mati\u00e8res + outil + cl\u00e9 USB + FE donnent une pi\u00e8ce. Clic droit pour l'ouvrir")
        L("tip.mcautomation.%s.power" % bid, "Draws FE while working (buffer 32 000 FE, any side)", "Consomme des FE en cycle (tampon 32 000 FE, toutes faces)")
        L("tip.mcautomation.%s.channels" % bid, "NET card device (control, feed %, status, value, progress); AE2 pattern provider target; item handler; comparator = output", "Appareil de carte NET (commande, avance %, \u00e9tat, valeur, progr\u00e8s) ; cible de fournisseur de patrons AE2 ; inventaire ; comparateur = sortie")


# ------------------------------------------------------------------ item icons (16x16 pixel art)
def icon(path, fn):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    fn(ImageDraw.Draw(im))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    im.save(path)


def key_icon(c):
    def f(d):
        d.rectangle([1, 5, 4, 10], fill=(190, 196, 204, 255), outline=(100, 106, 116, 255))
        d.point([(2, 7), (2, 8)], fill=(60, 60, 60, 255))
        d.rectangle([5, 4, 14, 11], fill=c + (255,), outline=tuple(int(v * .55) for v in c) + (255,))
        d.rectangle([7, 6, 12, 9], fill=(235, 238, 242, 255))
    return f


def blank_key(d):
    key_icon((90, 96, 106))(d)


def tool_icon(kind):
    def f(d):
        s, k = (190, 196, 204, 255), (70, 76, 86, 255)
        if kind == "turning_insert":
            d.polygon([(3, 8), (8, 3), (13, 8), (8, 13)], fill=s, outline=k); d.rectangle([7, 7, 8, 8], fill=k)
        elif kind == "end_mill":
            d.rectangle([7, 1, 9, 8], fill=(244, 196, 36, 255), outline=k)
            d.rectangle([6, 8, 10, 15], fill=s, outline=k)
            d.line([(6, 10), (10, 12)], fill=k); d.line([(6, 12), (10, 14)], fill=k)
        elif kind == "laser_lens":
            d.ellipse([3, 3, 12, 12], fill=(150, 190, 220, 255), outline=k); d.ellipse([6, 6, 8, 8], fill=(230, 240, 250, 255))
        elif kind == "bending_die":
            d.rectangle([2, 8, 13, 13], fill=s, outline=k); d.polygon([(4, 8), (8, 4), (11, 8)], fill=(120, 126, 136, 255), outline=k)
        elif kind == "drawing_die":
            d.rectangle([3, 3, 12, 12], fill=(122, 128, 136, 255), outline=k); d.ellipse([6, 6, 9, 9], fill=(20, 20, 24, 255))
        elif kind == "mould_die":
            d.rectangle([2, 3, 13, 12], fill=(84, 104, 130, 255), outline=k); d.rectangle([5, 6, 10, 9], fill=(20, 20, 24, 255))
        else:
            d.polygon([(5, 2), (10, 2), (10, 8), (8, 14), (7, 14), (5, 8)], fill=(196, 120, 70, 255), outline=k)
    return f


def part_icon(name):
    def f(d):
        s, k, y = (190, 196, 204, 255), (70, 76, 86, 255), (244, 196, 36, 255)
        o = (240, 130, 40, 255)
        if name == "steel_shaft":
            d.rectangle([1, 7, 14, 8], fill=s, outline=k); d.rectangle([4, 6, 6, 9], fill=s, outline=k); d.rectangle([10, 6, 12, 9], fill=s, outline=k)
        elif name == "rotor":
            d.rectangle([2, 7, 13, 8], fill=k); d.rectangle([4, 3, 11, 12], fill=(196, 120, 70, 255), outline=k)
            for x in (5, 7, 9): d.line([(x, 4), (x, 11)], fill=(150, 90, 50, 255))
        elif name == "gear_set":
            d.ellipse([1, 4, 9, 12], fill=s, outline=k); d.ellipse([8, 2, 14, 8], fill=s, outline=k); d.point([(5, 8), (11, 5)], fill=k)
        elif name == "motor_housing":
            d.rectangle([2, 3, 13, 12], fill=(84, 104, 130, 255), outline=k); d.ellipse([5, 5, 10, 10], fill=(30, 36, 44, 255))
            d.line([(3, 4), (3, 11)], fill=(120, 140, 170, 255)); d.line([(12, 4), (12, 11)], fill=(60, 76, 100, 255))
        elif name == "heat_sink":
            d.rectangle([2, 11, 13, 13], fill=(196, 120, 70, 255), outline=k)
            for x in range(3, 13, 2): d.rectangle([x, 3, x, 11], fill=(196, 120, 70, 255))
        elif name == "lamination_stack":
            for i in range(4): d.rectangle([3, 3 + i * 2, 12, 4 + i * 2], fill=s if i % 2 else (160, 166, 176, 255), outline=k)
        elif name == "steel_blank":
            d.ellipse([2, 2, 13, 13], fill=s, outline=k); d.ellipse([6, 6, 9, 9], fill=(0, 0, 0, 0), outline=k)
        elif name == "steel_sheet":
            d.polygon([(2, 5), (13, 3), (14, 11), (3, 13)], fill=s, outline=k)
        elif name == "filament":
            d.ellipse([2, 2, 13, 13], fill=o, outline=k); d.ellipse([6, 6, 9, 9], fill=(60, 60, 66, 255))
        elif name == "plastic_casing":
            d.rectangle([2, 4, 13, 12], fill=o, outline=k); d.rectangle([4, 6, 11, 10], fill=(60, 60, 66, 255))
        elif name == "printed_gear":
            d.ellipse([2, 2, 13, 13], fill=o, outline=k); d.ellipse([6, 6, 9, 9], fill=(0, 0, 0, 0), outline=k)
        elif name == "metal_powder":
            d.polygon([(2, 12), (8, 4), (14, 12)], fill=(120, 126, 136, 255), outline=k)
        elif name == "argon_canister":
            d.rectangle([5, 4, 10, 14], fill=(30, 120, 70, 255), outline=k); d.rectangle([6, 2, 9, 4], fill=s, outline=k)
        elif name == "precision_housing":
            d.rectangle([2, 3, 13, 12], fill=(190, 196, 204, 255), outline=k); d.ellipse([5, 5, 10, 10], fill=(30, 36, 44, 255)); d.point([(3, 4), (12, 4), (3, 11), (12, 11)], fill=k)
        elif name == "enclosure_shell":
            d.polygon([(2, 6), (8, 2), (14, 6), (14, 12), (8, 14), (2, 12)], fill=(150, 160, 172, 255), outline=k)
        elif name == "copper_wire":
            d.ellipse([3, 3, 12, 12], fill=(196, 120, 70, 255), outline=k); d.ellipse([6, 6, 9, 9], fill=(0, 0, 0, 0), outline=k)
        elif name == "pcb_substrate":
            d.rectangle([2, 3, 13, 12], fill=(176, 170, 110, 255), outline=k)
        elif name == "copper_clad_board":
            d.rectangle([2, 3, 13, 12], fill=(196, 120, 70, 255), outline=k)
        elif name == "etched_board":
            d.rectangle([2, 3, 13, 12], fill=(30, 120, 70, 255), outline=k)
            for y in (5, 8, 10): d.line([(3, y), (12, y)], fill=(196, 120, 70, 255))
        elif name == "solder_paste":
            d.rectangle([4, 4, 10, 13], fill=(170, 176, 186, 255), outline=k); d.rectangle([5, 1, 9, 4], fill=y)
        elif name == "smd_kit":
            d.rectangle([2, 5, 13, 12], fill=(60, 66, 76, 255), outline=k)
            for x in (3, 6, 9, 11): d.rectangle([x, 7, x + 1, 9], fill=(220, 220, 224, 255))
        elif name == "pcb_board":
            d.rectangle([2, 3, 13, 12], fill=(30, 120, 70, 255), outline=k); d.rectangle([5, 5, 9, 9], fill=(40, 40, 46, 255)); d.rectangle([10, 5, 12, 6], fill=(220, 200, 90, 255))
        elif name in ("motor_micro", "motor_small", "motor_medium", "servo_motor", "stepper_motor"):
            w = {"motor_micro": 4, "motor_small": 6, "motor_medium": 8, "servo_motor": 6, "stepper_motor": 7}[name]
            col = {"servo_motor": y, "stepper_motor": (60, 66, 76, 255)}.get(name, (84, 104, 130, 255))
            d.rectangle([3, 8 - w // 2, 11, 8 + w // 2], fill=col, outline=k); d.rectangle([11, 7, 14, 8], fill=s)
            if name == "servo_motor": d.rectangle([1, 7, 3, 9], fill=(60, 66, 76, 255))
        elif name in ("servo_driver", "stepper_driver"):
            d.rectangle([3, 2, 12, 13], fill=(232, 236, 240, 255) if name == "servo_driver" else (84, 104, 130, 255), outline=k)
            d.rectangle([5, 4, 10, 7], fill=(24, 44, 34, 255)); d.point([(5, 10), (8, 10)], fill=(84, 220, 110, 255))
    return f


# ------------------------------------------------------------------ emit
# ------------------------------------------------------------------ multiblocks (layouts and cell models from tools/mb_machines.py)
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mb_machines as MB
import gen_mb_mi as MI

MB_KIND = {"vmc": "MILL", "turning": "LATHE", "laser": "LASER", "fdm": "FDM", "sls": "SLS", "brake": "BRAKE", "wire": "WIRE", "inject": "INJECT"}
MB_LEGACY = {"vmc": "cnc_mill", "turning": "cnc_lathe", "laser": "laser_cutter", "fdm": "fdm_printer", "sls": "sls_printer", "brake": "press_brake",
             "wire": "wire_drawer", "inject": "injection_press"}
MB_NAME = {"vmc": ("Vertical Machining Centre", "Centre d'usinage vertical"), "turning": ("CNC Turning Centre", "Centre de tournage CN"),
           "laser": ("Fibre Laser Cutter", "D\u00e9coupeuse laser \u00e0 fibre"), "fdm": ("Enclosed FDM Printer", "Imprimante FDM ferm\u00e9e"),
           "sls": ("Metal SLS Printer", "Imprimante SLS m\u00e9tal"), "brake": ("CNC Press Brake", "Plieuse CN"),
           "wire": ("Wire Drawing Line", "Ligne de tr\u00e9filage"), "inject": ("Injection Moulding Press", "Presse \u00e0 injecter")}
PORT_TYPE = {"FE": "fe", "ITEM": "item", "FLUID": "fluid", "NET": "net"}
# accent colour of each hatch type (the plan screen uses the same): fe yellow, item bus in blue / out orange / both violet, fluid in cyan /
# out green / coolant pale blue, network white
HATCH_RGB = {"fe": (244, 196, 36), "item_in": (60, 120, 220), "item_out": (240, 140, 50), "item": (150, 112, 220),
             "fluid_in": (50, 190, 200), "fluid_out": (70, 200, 140), "fluid": (150, 215, 255), "net": (236, 236, 236)}
HATCHES = ["fe", "item_in", "item_out", "item", "fluid_in", "fluid_out", "fluid", "net"]
HATCH_ID = {t: ("machine_port_" + t if t in ("fe", "item", "fluid", "net") else "machine_hatch_" + t) for t in HATCHES}
# allowed hatches per group {min, max}: the controller forms with any casing cell turned into a hatch within these limits
HATCH_LIMITS = {"fe": (1, 2), "item_in": (1, 4), "item_out": (1, 4), "fluid": (0, 3), "net": (0, 1)}
FACES = ("north", "south", "east", "west", "up", "down")
INF = 10 ** 6


def port_io(kind, role):
    if kind != "ITEM":
        return "both"
    r = role.lower()
    return "both" if r.startswith("item in /") else "in" if r.startswith("item in") else "out"


# ------------------------------------------------------------------ shared casing / port textures (AE2-like layered metal panels, 16x16)
# One set for the 8 machining multiblocks: casing side / top / bottom in two tones (light, blue-grey), corner post, edge trim, glass frame, and the
# port family (same frame for all four, only the accent colour differs; no glyphs).
TONES = {"light": (206, 212, 220), "blue": (96, 116, 144)}
ACCENT = (132, 206, 236)
STEEL_D = (58, 64, 74)


def _sh(c, f):
    return tuple(max(0, min(255, int(round(v * f)))) for v in c)


def _noise(x, y, s):
    return (((x * 73856093) ^ (y * 19349663) ^ (s * 83492791)) >> 3) % 5 - 2


def _panel(base, seed=0, grain=1.0):
    """16x16 metal panel: dark outline, 1 px bevel (light top / left, shade bottom / right), fine grain."""
    im = Image.new("RGBA", (16, 16))
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = _sh(base, 1 + _noise(x, y, seed) * 0.012 * grain) + (255,)
    for i in range(16):
        for (x, y) in ((i, 0), (i, 15), (0, i), (15, i)):
            px[x, y] = _sh(base, 0.58) + (255,)
    for i in range(1, 15):
        px[i, 1] = _sh(base, 1.16) + (255,)
        px[1, i] = _sh(base, 1.12) + (255,)
        px[i, 14] = _sh(base, 0.84) + (255,)
        px[14, i] = _sh(base, 0.88) + (255,)
    px[1, 1] = _sh(base, 1.22) + (255,)
    return im


def _rivet(px, x, y, base):
    px[x, y] = _sh(base, 0.62) + (255,)
    px[x + 1, y] = _sh(base, 1.2) + (255,) if x + 1 < 15 else px[x + 1, y]
    px[x, y + 1] = _sh(base, 0.8) + (255,) if y + 1 < 15 else px[x, y + 1]


def _inset(px, base, x0, y0, x1, y1):
    """Recessed rectangle: dark top / left lip, light bottom / right lip."""
    for x in range(x0, x1 + 1):
        px[x, y0] = _sh(base, 0.66) + (255,)
        px[x, y1] = _sh(base, 1.1) + (255,)
    for y in range(y0, y1 + 1):
        px[x0, y] = _sh(base, 0.66) + (255,)
        px[x1, y] = _sh(base, 1.1) + (255,)
    px[x1, y0] = _sh(base, 0.9) + (255,)
    px[x0, y1] = _sh(base, 0.9) + (255,)
    for y in range(y0 + 1, y1):
        for x in range(x0 + 1, x1):
            px[x, y] = _sh(px[x, y][:3], 0.94) + (255,)


def casing_side(base):
    im = _panel(base, 1)
    px = im.load()
    _inset(px, base, 3, 3, 12, 12)
    for x in range(1, 15):                      # horizontal panel seam across the whole tile
        if x < 3 or x > 12:
            px[x, 8] = _sh(base, 0.72) + (255,)
            px[x, 9] = _sh(base, 1.1) + (255,)
    for x in range(4, 12):
        px[x, 8] = _sh(base, 0.8) + (255,)
        px[x, 9] = _sh(base, 1.04) + (255,)
    for (x, y) in ((2, 2), (13, 2), (2, 12), (13, 12)):
        px[x, y] = _sh(base, 0.64) + (255,)
    for x in (6, 7, 8):                         # small light accent
        px[x, 11] = ACCENT + (255,)
    return im


def casing_top(base):
    im = _panel(base, 2)
    px = im.load()
    for i in range(2, 14):                      # cross seams: four plates
        px[i, 7] = _sh(base, 0.72) + (255,)
        px[i, 8] = _sh(base, 1.1) + (255,)
        px[7, i] = _sh(base, 0.72) + (255,)
        px[8, i] = _sh(base, 1.1) + (255,)
    for (x, y) in ((3, 3), (11, 3), (3, 11), (11, 11)):
        _rivet(px, x, y, base)
    return im


def casing_bottom(base):
    im = _panel(_sh(base, 0.72), 3, 1.6)
    px = im.load()
    for i in range(2, 14):
        px[i, 7] = _sh(base, 0.5) + (255,)
        px[i, 8] = _sh(base, 0.78) + (255,)
    return im


def casing_corner():
    base = STEEL_D
    im = _panel(base, 4)
    px = im.load()
    for y in range(2, 14):                      # vertical groove, rivets
        px[7, y] = _sh(base, 0.55) + (255,)
        px[8, y] = _sh(base, 1.3) + (255,)
    for (x, y) in ((3, 3), (11, 3), (3, 11), (11, 11)):
        _rivet(px, x, y, base)
    return im


def casing_edge():
    base = (70, 78, 90)
    im = _panel(base, 5)
    px = im.load()
    for y in (4, 8, 12):                        # horizontal ribs
        for x in range(2, 14):
            px[x, y] = _sh(base, 0.6) + (255,)
            px[x, y + 1] = _sh(base, 1.18) + (255,)
    for x in (13,):
        px[x, 2] = ACCENT + (255,)
    return im


def casing_glass():
    im = Image.new("RGBA", (16, 16), (150, 190, 220, 88))
    px = im.load()
    for i in range(16):
        for (x, y) in ((i, 0), (i, 15), (0, i), (15, i)):
            px[x, y] = (46, 54, 66, 238)
    for i in range(1, 15):
        px[i, 1] = (214, 232, 242, 150)
        px[1, i] = (214, 232, 242, 150)
        px[i, 14] = (70, 84, 100, 150)
        px[14, i] = (70, 84, 100, 150)
    for k in range(4, 9):                       # diagonal glint
        px[k, 12 - k + 3] = (240, 248, 255, 150)
    return im


def _hatch_frame(seed):
    base = (84, 96, 116)
    im = _panel(base, seed)
    px = im.load()
    _inset(px, base, 2, 2, 13, 13)
    for y in range(3, 13):
        for x in range(3, 13):
            px[x, y] = (26, 30, 36, 255)
    return im, px


def _marks(px, acc, top, bottom):
    """Direction marks, no glyph: an accent line along the top edge of the panel = input, along the bottom edge = output, both = in / out."""
    for x in range(4, 12):
        if top: px[x, 3] = acc + (255,)
        if bottom: px[x, 12] = acc + (255,)


def hatch_tile(t, acc):
    """One frame for every hatch, an accent colour per type and a front pattern per family: item bus = slot grid, fluid = port ring, energy = contacts,
    network = data sockets. Input / output / both is told by the accent lines along the top / bottom edge. No glyphs or text."""
    im, px = _hatch_frame(6)
    dim = _sh(acc, 0.32) + (255,)
    if t.startswith("item"):
        for sy in (4, 7, 10):
            for sx in (4, 7, 10):
                px[sx, sy] = acc + (255,); px[sx + 1, sy] = _sh(acc, 0.7) + (255,)
                px[sx, sy + 1] = _sh(acc, 0.7) + (255,); px[sx + 1, sy + 1] = dim
        _marks(px, acc, t in ("item_in", "item"), t in ("item_out", "item"))
    elif t.startswith("fluid"):
        import math
        for y in range(3, 13):
            for x in range(3, 13):
                r = math.hypot(x - 7.5, y - 7.5)
                if 3.0 <= r <= 4.3: px[x, y] = acc + (255,)
                elif t == "fluid" and 1.3 <= r <= 2.3: px[x, y] = _sh(acc, 0.75) + (255,)
                elif r < 3.0: px[x, y] = dim if t != "fluid" else (26, 30, 36, 255)
        px[6, 5] = _sh(acc, 1.0 if max(acc) >= 205 else 1.25) + (255,)
        _marks(px, acc, t in ("fluid_in", "fluid"), t in ("fluid_out", "fluid"))
    elif t == "fe":
        for sx in (4, 7, 10):
            for y in range(5, 11):
                px[sx, y] = acc + (255,); px[sx + 1, y] = _sh(acc, 0.62) + (255,)
            px[sx, 4] = _sh(acc, 1.0) + (255,); px[sx + 1, 4] = _sh(acc, 0.8) + (255,)
        for x in range(4, 12): px[x, 12] = dim
    else:                                            # net
        for sx in (4, 8):
            for y in range(4, 8):
                for x in range(sx, sx + 4):
                    edge = x in (sx, sx + 3) or y in (4, 7)
                    px[x, y] = acc + (255,) if edge else (10, 12, 16, 255)
            for x in (sx + 1, sx + 2): px[x, 6] = _sh(acc, 0.5) + (255,)
        for i, x in enumerate((4, 6, 8, 10)):
            px[x, 10] = (84, 220, 110, 255) if i % 2 == 0 else dim
            px[x + 1, 10] = (84, 220, 110, 255) if i % 2 == 0 else dim
    return im


def controller_front():
    """Control cabinet front: steel frame, dark screen with a green status line and amber keys."""
    base = (84, 96, 116)
    im = _panel(base, 7)
    px = im.load()
    _inset(px, base, 2, 2, 13, 13)
    for y in range(3, 10):
        for x in range(3, 13):
            px[x, y] = (22, 38, 30, 255)
    for x in range(4, 12):
        px[x, 5] = (84, 220, 110, 255)
    for x in range(4, 9):
        px[x, 7] = (60, 150, 80, 255)
    for x in (4, 6, 8, 10):
        px[x, 11] = (244, 196, 36, 255)
    return im


def mb_textures():
    d = os.path.join(A, "textures", "block", "mfg", "mb")
    os.makedirs(d, exist_ok=True)
    for tone, base in TONES.items():
        casing_side(base).save(os.path.join(d, "casing_%s_side.png" % tone))
        casing_top(base).save(os.path.join(d, "casing_%s_top.png" % tone))
        casing_bottom(base).save(os.path.join(d, "casing_%s_bottom.png" % tone))
    casing_corner().save(os.path.join(d, "casing_corner.png"))
    controller_front().save(os.path.join(d, "controller_front.png"))
    for t, c in HATCH_RGB.items():
        hatch_tile(t, c).save(os.path.join(d, "hatch_%s.png" % t))


def tex_ref(name):
    return M + ":block/mfg/mb/" + name


def face_uv(face, f, t):
    """UV (px of a 16x16 tile) of a face of an element from f to t (block-local px): the tile follows the world, so it continues across blocks."""
    if face in ("north", "south"): a0, a1, b0, b1 = f[0], t[0], f[1], t[1]
    elif face in ("east", "west"): a0, a1, b0, b1 = f[2], t[2], f[1], t[1]
    else: a0, a1, b0, b1 = f[0], t[0], f[2], t[2]
    def span(lo, hi):
        k = ((lo + 0.1) // 16) * 16
        return max(0.0, lo - k), min(16.0, hi - k)
    ua, ub = span(a0, a1)
    vb, vt = span(b0, b1)
    if face == "north": return [16 - ub, 16 - vt, 16 - ua, 16 - vb]
    if face == "south": return [ua, 16 - vt, ub, 16 - vb]
    if face == "east": return [16 - ub, 16 - vt, 16 - ua, 16 - vb]
    if face == "west": return [ua, 16 - vt, ub, 16 - vb]
    return [ua, vb, ub, vt]


def tone_faces(tone, f, t, omit, tex, guv=None):
    """Faces of a textured element; tone = light / blue / edge / corner / glass; tex = dict collecting the used texture keys."""
    out = {}
    for k in FACES:
        if k in omit: continue
        if tone in ("light", "blue"):
            part = "top" if k == "up" else "bottom" if k == "down" else "side"
            key = tone[0] + part[0]
            tex[key] = tex_ref("casing_%s_%s" % (tone, part))
        else:
            key = tone[:2]
            tex[key] = tex_ref("casing_" + tone)
        out[k] = {"texture": "#" + key, "uv": face_uv(k, f, t)}
    return out



def mb_palette():
    cols = []
    for m in MB.MACH:
        for b in m.bx:
            if not b[7] and b[6] not in cols: cols.append(b[6])
    for c in HATCH_RGB.values():
        if c not in cols: cols.append(c)
    assert len(cols) <= 64, len(cols)
    im = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(im)
    uv = {}
    for i, c in enumerate(cols):
        x, y = (i % 8) * 2, (i // 8) * 2
        d.rectangle([x, y, x + 1, y + 1], fill=c + (255,))
        uv[c] = [x, y, x + 2, y + 2]
    os.makedirs(os.path.join(A, "textures", "block", "mfg"), exist_ok=True)
    im.save(os.path.join(A, "textures", "block", "mfg", "mb_palette.png"))
    Image.new("RGBA", (16, 16), (150, 190, 220, 96)).save(os.path.join(A, "textures", "block", "mfg", "mb_glass.png"))
    return uv


def clip_axis(lo, hi, c, n):
    cl = -INF if c == 0 else 16 * c
    ch = INF if c == n - 1 else 16 * c + 16
    a, b = max(lo, cl), min(hi, ch)
    if b <= a:
        return None
    return a, b, (c > 0 and lo < cl), (c < n - 1 and hi > ch)


def cell_box(box, cu, cd, ch, W, D, H):
    """A box (u0, d0, h0, u1, d1, h1 in px of the machine) clipped to the cell, as (from, to, omitted faces) in block-local pixels."""
    u0, d0, h0, u1, d1, h1 = box
    cu_ = clip_axis(u0, u1, cu, W)
    cd_ = clip_axis(d0, d1, cd, D)
    chh = clip_axis(h0, h1, ch, H)
    if not (cu_ and cd_ and chh):
        return None
    omit = set()
    xa, xb = 16 * (cu + 1) - cu_[1], 16 * (cu + 1) - cu_[0]
    if cu_[2]: omit.add("east")       # continues towards smaller u = larger x
    if cu_[3]: omit.add("west")
    za, zb = cd_[0] - 16 * cd, cd_[1] - 16 * cd
    if cd_[2]: omit.add("north")
    if cd_[3]: omit.add("south")
    ya, yb = chh[0] - 16 * ch, chh[1] - 16 * ch
    if chh[2]: omit.add("down")
    if chh[3]: omit.add("up")
    for v in (xa, xb, ya, yb, za, zb):
        assert -16 <= v <= 32, ("model coordinate out of range", box, cu, cd, ch, v)
    return [xa, ya, za], [xb, yb, zb], omit


def mb_cell_model(m, uvs, cx, cy, cz):
    W, D, H = m.W // 16, m.D // 16, m.H
    els, glass = [], False
    for (u0, d0, h0, u1, d1, h1, col, gl) in m.bx:
        r = cell_box((u0, d0, h0, u1, d1, h1), cx, cy, cz, W, D, H)
        if not r: continue
        f, t, omit = r
        if gl:
            glass = True
            faces = {k: {"texture": "#glass", "uv": [0, 0, 16, 16]} for k in FACES if k not in omit}
        else:
            faces = {k: {"texture": "#pal", "uv": uvs[col]} for k in FACES if k not in omit}
        if faces: els.append({"from": f, "to": t, "faces": faces})
    if not els:
        # an empty cell of the box: four dark corner posts so that the block is seen
        dk = uvs[MB.DARK]
        for (x, z) in ((0, 0), (14, 0), (0, 14), (14, 14)):
            els.append({"from": [x, 0, z], "to": [x + 2, 16, z + 2], "faces": {k: {"texture": "#pal", "uv": dk} for k in FACES}})
    model = {"parent": "minecraft:block/block", "textures": {"pal": M + ":block/mfg/mb_palette", "glass": M + ":block/mfg/mb_glass", "particle": M + ":block/mfg/mb_palette"},
             "elements": els}
    if glass: model["render_type"] = "minecraft:translucent"
    return model


def casing_model(uvs, plate=None):
    """The standalone casing block (blue-grey body, corner posts, light top band) or a port block (port tile on 5 faces, casing bottom)."""
    tex = {}
    if plate:
        tex["pp"] = tex_ref("hatch_" + plate)
        tex["bt"] = tex_ref("casing_blue_bottom")
        faces = {k: {"texture": "#pp", "uv": [0, 0, 16, 16]} for k in FACES if k != "down"}
        faces["down"] = {"texture": "#bt", "uv": [0, 0, 16, 16]}
        els = [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}]
        tex["particle"] = tex_ref("hatch_" + plate)
        return {"parent": "minecraft:block/block", "textures": tex, "elements": els}
    f, t = [0, 0, 0], [16, 16, 16]
    els = [{"from": f, "to": t, "faces": tone_faces("blue", f, t, set(), tex)}]
    for (x, z) in ((0, 0), (14, 0), (0, 14), (14, 14)):
        f, t = [x - 0.02, -0.02, z - 0.02], [x + 2.02, 16.02, z + 2.02]
        els.append({"from": f, "to": t, "faces": tone_faces("corner", f, t, set(), tex)})
    f, t = [-0.02, 14, -0.02], [16.02, 16.02, 16.02]
    els.append({"from": f, "to": t, "faces": tone_faces("light", f, t, set(), tex)})
    tex["particle"] = tex_ref("casing_blue_side")
    return {"parent": "minecraft:block/block", "textures": tex, "elements": els}


PLATE = {"north": ([1, 1, -1], [15, 15, 0]), "south": ([1, 1, 16], [15, 15, 17]), "east": ([16, 1, 1], [17, 15, 15]),
         "west": ([-1, 1, 1], [0, 15, 15]), "up": ([1, 16, 1], [15, 17, 15]), "down": ([1, -1, 1], [15, 0, 15])}
OPPOSITE = {"north": "south", "south": "north", "east": "west", "west": "east", "up": "down", "down": "up"}


def exterior_faces(W, D, H, cx, cd, ch):
    """Faces of a cell that look out of the machine (model frame of a machine facing north: u = 0 is the east side, d = 0 the front)."""
    f = []
    if cd == 0: f.append("north")
    if cd == D - 1: f.append("south")
    if cx == 0: f.append("east")
    if cx == W - 1: f.append("west")
    if ch == H - 1: f.append("up")
    if not f and ch == 0: f.append("down")
    return f


def hatch_overlay_model(uvs, t, faces):
    """The hatch seen from outside on a formed machine: a 14 x 14 px plate of the hatch tile, 1 px proud of each outside face of the cell."""
    els = []
    for fc in faces:
        f, to = PLATE[fc]
        fcs = {k: {"texture": "#pal", "uv": uvs[MB.DARK]} for k in FACES if k != OPPOSITE[fc]}
        fcs[fc] = {"texture": "#t", "uv": [0, 0, 16, 16]}
        els.append({"from": f, "to": to, "faces": fcs})
    return {"parent": "minecraft:block/block", "textures": {"t": tex_ref("hatch_" + t), "pal": M + ":block/mfg/mb_palette", "particle": tex_ref("hatch_" + t)}, "elements": els}


def controller_model():
    """Unformed controller block: the casing with a dark HMI window on its north (front) face."""
    m = casing_model(None)
    m["textures"]["hm"] = M + ":block/mfg/mb/controller_front"
    m["elements"].append({"from": [2, 2, -0.05], "to": [14, 14, 0], "faces": {"north": {"texture": "#hm", "uv": [2, 2, 14, 14]}}})
    return m


def rot_variant(model, facing):
    v = {"model": model}
    if ROT[facing]: v["y"] = ROT[facing]
    return v


D0 = D


MI_CODE = {"plated": "p", "frame": "r", "stain": "s", "heat": "h", "pipe": "P", "gear": "G", "filt": "l", "vent": "v", "glass": "a", "bed": "t",
           "coilc": "C", "coilh": "H", "coill": "O", "plinth": "L", "arm": "A"}
HATCH_JSON = {"item_in": ("item", "in"), "item_out": ("item", "out"), "item": ("item", "both"), "fluid": ("fluid", "both"),
              "fluid_in": ("fluid_in", "both"), "fluid_out": ("fluid_out", "both"), "fe": ("fe", "both"), "net": ("net", "both")}
FACE_BIT = {"north": 1, "south": 2, "east": 4, "west": 8, "up": 16, "down": 32}
MI_MACHINE0 = 9      # block state machine of a part formed in a new layout (1..8 are the cells of the old layouts)


def mi_layout(key, legacy):
    """The new (Modern Industrialization style) shape of a machine as a layouts.json entry; the old 3 x 2 x 3 style shape is kept as 'legacy'."""
    m = next(q for q in MB.MI if q.key == key)
    ports = []
    seen = set()
    for (t, face, cell, io, base) in m.hat:
        assert cell not in seen and cell != m.ctrl, (key, cell)
        seen.add(cell)
        jt, jio = HATCH_JSON[t]
        ports.append({"type": jt, "io": jio, "cell": list(cell), "face": MB.MI_HATCH_FACE[face]})
    types = [p[0] for p in m.hat]
    lim = {g: list(v) for g, v in HATCH_LIMITS.items()}
    lim["item_in"][0] = 1 if "item_in" in types or "item" in types else 0
    lim["item_out"][0] = 1 if "item_out" in types or "item" in types else 0
    layers = []
    for z in range(m.H):
        rows = []
        for y in range(m.D):
            row = ""
            for x in range(m.W):
                if (x, y, z) == m.ctrl: row += "X"
                elif (x, y, z) in m.c: row += MI_CODE[m.c[x, y, z]]
                else: row += "."
            rows.append(row)
        layers.append(rows)
    return {"id": key, "kind": MB_KIND[key], "size": [m.W, m.D, m.H], "controller": list(m.ctrl), "ports": ports, "hatches": lim, "layers": layers, "legacy": legacy}


def mask_of(faces): return sum(FACE_BIT[f] for f in faces)


def mi_exterior(m, x, y, z):
    return exterior_faces(m.W, m.D, m.H, x, y, z)


def gen_mb():
    DATA = D0
    uvs = mb_palette()
    mb_textures()
    mdir = os.path.join(A, "models", "block", "mb")
    layouts, cellmodels = [], {}
    import glob
    for old in glob.glob(os.path.join(mdir, "*.json")):
        n = os.path.basename(old)
        if n.startswith("port_") or n.count("_") >= 2 and n.split("_")[-1][:-5] in HATCHES + ["in", "out", "io"]: os.remove(old)
    masks = {}
    for m in MB.MACH:
        W, DEP, H = m.W // 16, m.D // 16, m.H
        ports = []
        pcell = {}
        for (kind, role, face, cx, cd, ch) in m.ports:
            t = PORT_TYPE[kind]
            assert (cx, cd, ch) not in pcell and (cx, cd, ch) != tuple(m.ctrl), (m.key, cx, cd, ch)
            pcell[(cx, cd, ch)] = (t, face)
            ports.append({"type": t, "io": port_io(kind, role), "cell": [cx, cd, ch], "face": face})
        lim = {g: list(v) for g, v in HATCH_LIMITS.items()}
        lim["item_in"][0] = 1 if any(p["type"] == "item" and p["io"] in ("in", "both") for p in ports) else 0
        lim["item_out"][0] = 1 if any(p["type"] == "item" and p["io"] in ("out", "both") for p in ports) else 0
        legacy = {"size": [W, DEP, H], "controller": list(m.ctrl), "ports": ports, "hatches": lim}
        layouts.append(mi_layout(m.key, legacy))
        for ch in range(H):
            for cd in range(DEP):
                for cx in range(W):
                    ci = cx + W * (cd + DEP * ch)
                    write(os.path.join(mdir, "%s_%d.json" % (m.key, ci)), mb_cell_model(m, uvs, cx, cd, ch))
                    cellmodels[(m.key, ci)] = True
                    masks[(m.key, ci)] = exterior_faces(W, DEP, H, cx, cd, ch)
    write(os.path.join(DATA, "mfg", "layouts.json"), {"palette": dict({"X": "controller", ".": "air"}, **{v: k for k, v in MI_CODE.items()}), "machines": layouts})
    # exterior-face masks of the cells of the new layouts (the block state 'cell' of a formed hatch there); overlay models for each
    newmasks = {}
    for m in MB.MI:
        for (x, y, z) in m.c:
            fcs = tuple(mi_exterior(m, x, y, z))
            newmasks[mask_of(fcs)] = fcs
    MI.setup(write=write, A=A, D=DATA, M=M, L=L, ing=ing, RES=RES)
    mi_blocks = MI.write_all()
    MI.controllers()
    write(os.path.join(mdir, "casing.json"), casing_model(uvs))
    write(os.path.join(mdir, "controller_unformed.json"), controller_model())
    for t in HATCHES:
        write(os.path.join(mdir, "hatch_" + t + ".json"), casing_model(uvs, t))
        for fs in sorted(({tuple(v) for v in masks.values()} | set(newmasks.values())) - {()}):
            write(os.path.join(mdir, "hatch_%s_%s.json" % (t, "".join(f[0] for f in fs))), hatch_overlay_model(uvs, t, fs))
    order = [m.key for m in MB.MACH]
    cells = {m.key: (m.W // 16) * (m.D // 16) * m.H for m in MB.MACH}

    def part_state():
        """The old casing: the full block, or the cell of the old machine it is part of (multipart: the new machines never use it)."""
        parts = [{"when": {"machine": "0"}, "apply": {"model": M + ":block/mb/casing"}}]
        for mi in range(1, 9):
            for ci in range(cells[order[mi - 1]]):
                for f in ROT:
                    parts.append({"when": {"AND": [{"machine": str(mi)}, {"cell": str(ci)}, {"facing": f}]}, "apply": rot_variant(M + ":block/mb/%s_%d" % (order[mi - 1], ci), f)})
        return {"multipart": parts}

    def hatch_state(t):
        """A hatch is a multipart: the machine cell it stands on, and its plate on the outside faces of that cell (any casing cell can hold one)."""
        parts = [{"when": {"machine": "0"}, "apply": {"model": M + ":block/mb/hatch_" + t}}]
        for mi in range(1, 9):
            key = order[mi - 1]
            for ci in range(cells[key]):
                ov = M + ":block/mb/hatch_%s_%s" % (t, "".join(f[0] for f in masks[(key, ci)]))
                for f in ROT:
                    when = {"AND": [{"machine": str(mi)}, {"cell": str(ci)}, {"facing": f}]}
                    parts.append({"when": when, "apply": rot_variant(M + ":block/mb/%s_%d" % (key, ci), f)})
                    parts.append({"when": when, "apply": rot_variant(ov, f)})
        newm = str(MI_MACHINE0)
        for mask, fcs in sorted(newmasks.items()):
            if not fcs: continue
            ov = M + ":block/mb/hatch_%s_%s" % (t, "".join(f[0] for f in fcs))
            for f in ROT:
                parts.append({"when": {"AND": [{"machine": newm}, {"cell": str(mask)}, {"facing": f}]}, "apply": rot_variant(ov, f)})
        parts.append({"when": {"machine": newm}, "apply": {"model": M + ":block/mb/mi_plated"}})
        return {"multipart": parts}

    blocks = [("machine_casing", "casing")] + [(HATCH_ID[t], t) for t in HATCHES]
    for bid, t in blocks:
        write(os.path.join(A, "blockstates", bid + ".json"), part_state() if t == "casing" else hatch_state(t))
        write(os.path.join(A, "models", "item", bid + ".json"), {"parent": M + ":block/mb/" + ("casing" if t == "casing" else "hatch_" + t)})
    ids = [b for b, _ in blocks] + mi_blocks
    for m in MB.MACH:
        cid = m.key + "_controller"
        ci = m.ctrl[0] + (m.W // 16) * (m.ctrl[1] + (m.D // 16) * m.ctrl[2])
        v = {}
        for f in ROT:
            for run in ("false", "true"):
                for formed in ("false", "true"):
                    for leg in ("false", "true"):
                        if leg == "true" and formed == "false": continue
                        mdl = M + ":block/mb/%s_%d" % (m.key, ci) if leg == "true" else M + ":block/mb/mi_%s_controller%s" % (m.key, "_on" if run == "true" else "")
                        v["facing=%s,formed=%s,legacy=%s,running=%s" % (f, formed, leg, run)] = rot_variant(mdl, f)
        for f in ROT:   # a legacy flag never stands without a formed machine, but every state needs a model
            for run in ("false", "true"):
                v["facing=%s,formed=false,legacy=true,running=%s" % (f, run)] = rot_variant(M + ":block/mb/mi_%s_controller" % m.key, f)
        write(os.path.join(A, "blockstates", cid + ".json"), {"variants": v})
        write(os.path.join(A, "models", "item", cid + ".json"), {"parent": M + ":block/mb/mi_%s_controller" % m.key})
        ids.append(cid)
    for bid in ids:
        write(os.path.join(DATA, "loot_table", "blocks", bid + ".json"), {
            "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":" + bid}],
                                                 "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    p = os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json")
    t = json.load(open(p))
    for b in ids:
        if M + ":" + b not in t["values"]: t["values"].append(M + ":" + b)
    write(p, t)

    def shaped_r(name, pat, key, n=1):
        write(os.path.join(DATA, "recipe", name + ".json"), {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": pat,
                                                          "key": {k: ing(v) for k, v in key.items()}, "result": {"id": M + ":" + name, "count": n}})
    shaped_r("machine_casing", ["ISI", "SGS", "ISI"], {"I": IRON, "S": M + ":steel_sheet", "G": "#c:glass_panes"}, 4)
    # hatches: casing + one item (the old ports keep their recipes); the input / output ones add lapis / redstone, a different set so that no two recipes match
    for t_, extra in (("fe", ["#c:ingots/copper"]), ("item", ["minecraft:hopper"]), ("fluid", ["#c:buckets/empty"]), ("net", [M + ":network_adapter"]),
                      ("item_in", ["minecraft:hopper", "#c:gems/lapis"]), ("item_out", ["minecraft:hopper", "#c:dusts/redstone"]),
                      ("fluid_in", ["#c:buckets/empty", "#c:gems/lapis"]), ("fluid_out", ["#c:buckets/empty", "#c:dusts/redstone"])):
        write(os.path.join(DATA, "recipe", HATCH_ID[t_] + ".json"), {"type": "minecraft:crafting_shapeless", "category": "misc",
                                                                 "ingredients": [{"tag": M + ":machine_casings"}] + [ing(x) for x in extra],
                                                                 "result": {"id": M + ":" + HATCH_ID[t_], "count": 1}})
    # new structure blocks (Modern Industrialization style): the plated casing is made from iron and steel sheets, every other block upgrades it
    def shapeless_r(name, items, n=1):
        write(os.path.join(DATA, "recipe", name + ".json"), {"type": "minecraft:crafting_shapeless", "category": "misc",
                                                          "ingredients": [ing(x) for x in items], "result": {"id": M + ":" + name, "count": n}})
    CAS, SH, WIRE_ = M + ":mfg_plated_casing", M + ":steel_sheet", M + ":copper_wire"
    shaped_r("mfg_plated_casing", ["SIS", "I I", "SIS"], {"S": SH, "I": IRON}, 4)
    shaped_r("mfg_frame_column", ["ISI", "ISI", "ISI"], {"S": SH, "I": IRON}, 4)
    shapeless_r("mfg_stainless_casing", [CAS, M + ":enclosure_shell"])
    shapeless_r("mfg_heatproof_casing", [CAS, M + ":heat_sink", "minecraft:nether_brick"])
    shapeless_r("mfg_pipe_casing", [CAS, M + ":steel_shaft", COPPER_])
    shapeless_r("mfg_gearbox_casing", [CAS, M + ":gear_set", M + ":steel_shaft"])
    shapeless_r("mfg_filter_casing", [CAS, "minecraft:hopper", "minecraft:iron_bars"])
    shapeless_r("mfg_vent_casing", [CAS, "minecraft:iron_bars", M + ":heat_sink"])
    shapeless_r("mfg_glass", ["#c:glass_blocks", "#c:glass_blocks", SH], 2)
    shapeless_r("mfg_bed_block", [CAS, SH, SH])
    shapeless_r("mfg_copper_coil", [CAS, WIRE_, WIRE_, WIRE_])
    shapeless_r("mfg_heating_coil", [CAS, WIRE_, WIRE_, "minecraft:blaze_powder"])
    shapeless_r("mfg_optics_coil", [CAS, WIRE_, WIRE_, "minecraft:amethyst_shard"])
    shapeless_r("mfg_robot_plinth", [CAS, SH, "minecraft:yellow_dye"])
    shapeless_r("mfg_robot_arm", [M + ":mfg_robot_plinth", M + ":motor_small", M + ":steel_shaft", M + ":steel_shaft"])
    write(os.path.join(DATA, "tags", "item", "machine_casings.json"), {"values": [M + ":machine_casing", M + ":mfg_plated_casing", M + ":mfg_stainless_casing"]})
    for m in MB.MACH:
        shaped_r(m.key + "_controller", ["IHI", "IMI", "IBI"], {"I": IRON, "H": M + ":hmi_panel", "M": M + ":" + MB_LEGACY[m.key], "B": M + ":pcb_board"})
    # lang
    L("block.mcautomation.machine_casing", "Machine Casing", "Carcasse de machine")
    HNAME = {"fe": ("Energy Hatch", "Trappe d'\u00e9nergie"), "item_in": ("Item Input Bus", "Bus d'entr\u00e9e d'objets"),
             "item_out": ("Item Output Bus", "Bus de sortie d'objets"), "item": ("Item Bus (input and output)", "Bus d'objets (entr\u00e9e et sortie)"),
             "fluid_in": ("Fluid Input Hatch", "Trappe d'entr\u00e9e de fluide"), "fluid_out": ("Fluid Output Hatch", "Trappe de sortie de fluide"),
             "fluid": ("Coolant Hatch", "Trappe de refroidissement"), "net": ("Network Hatch", "Trappe r\u00e9seau")}
    for t_, (en, fr) in HNAME.items():
        L("block.mcautomation." + HATCH_ID[t_], en, fr)
        L("gui.mcautomation.plan.kind." + t_, en, fr)
    L("gui.mcautomation.plan.kind.casing", "Machine casing", "Carcasse de machine")
    for k, (en, fr) in MB_NAME.items():
        L("block.mcautomation.%s_controller" % k, en + " (controller)", fr + " (contr\u00f4leur)")
        L("tip.mcautomation.%s_controller.what" % k, "Control cabinet of a %s multiblock: build the casing around it (see the layout in docs/MANUFACTURING.md), then right click" % en.lower(),
          "Armoire de commande d'un multibloc %s : construire la carcasse autour, puis clic droit" % fr.lower())
        L("tip.mcautomation.%s_controller.power" % k, "FE through an energy hatch only", "FE par une trappe d'\u00e9nergie seulement")
        L("tip.mcautomation.%s_controller.channels" % k, "Hatches on any casing cell: item buses, coolant, network (ME, NET card words); comparator on any part", "Trappes sur n'importe quelle cellule de carcasse : bus d'objets, refroidissement, r\u00e9seau (ME, mots de la carte NET) ; comparateur sur n'importe quelle pi\u00e8ce")
    for bid, en, fr in (("machine_casing", "Structural casing of the machining multiblocks; glass, frames and panels appear once the machine is formed", "Carcasse des multiblocs d'usinage ; vitres, ch\u00e2ssis et panneaux apparaissent une fois la machine form\u00e9e"),
                        (HATCH_ID["fe"], "Energy hatch: FE goes to the controller. Place it on any casing cell of the machine", "Trappe d'\u00e9nergie : les FE vont au contr\u00f4leur. \u00c0 poser sur n'importe quelle cellule de carcasse"),
                        (HATCH_ID["item_in"], "Item input bus: pipes, hoppers, robot arms and AE2 pattern providers insert the inputs here. Any casing cell", "Bus d'entr\u00e9e d'objets : tuyaux, entonnoirs, bras robotis\u00e9s et fournisseurs de patrons AE2 y mettent les ingr\u00e9dients. N'importe quelle cellule de carcasse"),
                        (HATCH_ID["item_out"], "Item output bus: the parts made are taken from here (hoppers, pipes, robot arms). Any casing cell", "Bus de sortie d'objets : on y retire les pi\u00e8ces fabriqu\u00e9es (entonnoirs, tuyaux, bras). N'importe quelle cellule de carcasse"),
                        (HATCH_ID["item"], "Item bus, input and output (the former item port); it counts as an input and an output bus", "Bus d'objets, entr\u00e9e et sortie (l'ancien port d'objets) ; il compte comme un bus d'entr\u00e9e et de sortie"),
                        (HATCH_ID["fluid_in"], "Fluid input hatch: fills the coolant tank, nothing comes out", "Trappe d'entr\u00e9e de fluide : remplit le r\u00e9servoir de refroidissement, rien n'en sort"),
                        (HATCH_ID["fluid_out"], "Fluid output hatch: drains the coolant tank, nothing goes in", "Trappe de sortie de fluide : vide le r\u00e9servoir de refroidissement, rien n'y entre"),
                        (HATCH_ID["fluid"], "Coolant hatch (the former fluid port): coolant or lubricant in and out, a cooled cut wears the tool half as much (1 mB per tick)", "Trappe de refroidissement (l'ancien port de fluide) : liquide de refroidissement ou lubrifiant, entr\u00e9e et sortie, une coupe refroidie use l'outil deux fois moins (1 mB par tick)"),
                        (HATCH_ID["net"], "Network hatch: an ME node linked to the controller (NET card words, AE2)", "Trappe r\u00e9seau : n\u0153ud ME reli\u00e9 au contr\u00f4leur (mots de la carte NET, AE2)")):
        L("tip.mcautomation.%s.what" % bid, en, fr)
        L("tip.mcautomation.%s.power" % bid, "Needs no power", "Aucune alimentation")
        L("tip.mcautomation.%s.channels" % bid, "Casing block: place it where the layout says", "Bloc de carcasse : \u00e0 poser l\u00e0 o\u00f9 le plan l'indique") if bid == "machine_casing" else \
            L("tip.mcautomation.%s.channels" % bid, "Hatch: replaces any casing cell; each machine accepts a limited number of each (see the plan)", "Trappe : remplace n'importe quelle cellule de carcasse ; chaque machine en accepte un nombre limit\u00e9 de chaque (voir le plan)")
    L("message.mcautomation.mb.expected", "Machine incomplete: expected %s at %s %s %s, found %s", "Machine incompl\u00e8te : %s attendu en %s %s %s, trouv\u00e9 : %s")
    # manual (ASCII in French, like the other chapters)
    L("manual.mcautomation.hatches.title", "Hatches", "Trappes")
    L("manual.mcautomation.hatches.body",
      "A machining multiblock is a hollow room of casing blocks around its controller (see Multiblock structure). Any plated steel, frame column or stainless casing cell may be a hatch instead: the controller forms the machine as soon as every cell holds its block (or a hatch) and the number of each hatch is within the limits of the machine.\n"
      "Energy hatch (yellow, three contacts): FE. Item input bus (blue, slot grid, line on top) and item output bus (orange, line below): hoppers, pipes, robot arms, AE2 pattern providers. Item bus (violet): both ways, counts as one input and one output. Fluid input hatch (cyan), fluid output hatch (green) and coolant hatch (pale blue, double ring): the coolant tank. Network hatch (white, sockets): ME node and NET card words.\n"
      "Limits (all machines): 1 to 2 energy hatches, 1 to 4 input buses, 1 to 4 output buses, 0 to 3 fluid hatches, 0 to 1 network hatch. The plan screen shows the count and turns it red when it is out of range. A formed hatch shows its plate on every face that looks out of the machine.\n"
      "In the plan screen: click a plated, frame or stainless cell to turn it into the next hatch (right click: previous, back to the casing after the last one), and 'Default hatches' puts everything back as designed. PRINT then builds your layout. Hatches can be placed by hand on any of those cells, the plan is only a help. Glass, coils, pipes and the other working blocks cannot be replaced.\n"
      "The old power, item, fluid and network ports are still valid: they are the energy hatch, the item bus, the coolant hatch and the network hatch. Formed machines keep working.",
      "Un multibloc d'usinage est une salle creuse de blocs de carcasse autour de son controleur (voir Structure des multiblocs). N'importe quelle cellule de carcasse en acier plaque, de colonne de chassis ou de carcasse inox peut etre une trappe : le controleur forme la machine des que chaque cellule contient son bloc (ou une trappe) et que le nombre de chaque trappe respecte les limites de la machine.\n"
      "Trappe d'energie (jaune, trois contacts) : FE. Bus d'entree d'objets (bleu, grille d'emplacements, trait en haut) et bus de sortie (orange, trait en bas) : entonnoirs, tuyaux, bras robotises, fournisseurs de schemas AE2. Bus d'objets (violet) : les deux sens, compte comme un bus d'entree et un bus de sortie. Trappe d'entree de fluide (cyan), de sortie de fluide (verte) et de refroidissement (bleu pale, double anneau) : le reservoir de refroidissement. Trappe reseau (blanche, prises) : noeud ME et mots de la carte NET.\n"
      "Limites (toutes les machines) : 1 a 2 trappes d'energie, 1 a 4 bus d'entree, 1 a 4 bus de sortie, 0 a 3 trappes de fluide, 0 a 1 trappe reseau. L'ecran du plan montre le compte et le passe en rouge hors limites. Une trappe formee montre sa plaque sur chaque face tournee vers l'exterieur.\n"
      "Dans l'ecran du plan : cliquez une cellule plaquee, de chassis ou inox pour en faire la trappe suivante (clic droit : precedente, retour a la carcasse apres la derniere), et 'Trappes par defaut' remet tout comme prevu. IMPRIMER construit alors votre disposition. On peut aussi poser les trappes a la main sur ces cellules, le plan n'est qu'une aide. Vitres, bobines, tuyaux et autres blocs de travail ne peuvent pas etre remplaces.\n"
      "Les anciens ports d'energie, d'objets, de fluide et reseau restent valides : ce sont la trappe d'energie, le bus d'objets, la trappe de refroidissement et la trappe reseau. Les machines formees continuent de fonctionner.")
    L("manual.mcautomation.structure.title", "Multiblock structure", "Structure des multiblocs")
    L("manual.mcautomation.structure.body",
      "The eight machining machines are Modern Industrialization style multiblocks: a mostly hollow room (5 x 4 x 4 up to 5 x 5 x 5 blocks) with the controller in the middle of the front face, one block above the floor. Its front shows a big picture of the machine, dark when idle and lit while it runs.\n"
      "Plated Steel Casing (tier 1) makes the walls, Frame Columns the four vertical edges and Stainless Casing (tier 2) the roof row; Heat-proof Casing (tier 3) stands around the hot processes (printing, sintering, moulding). Working blocks sit in the walls and the room: Pipe Casing (coolant and lubricant), Gearbox Casing (drive), Filter Casing, Muffler Vent Casing (roof), T-slot Bed Block (work table), Copper, Heating and Optics Coil Blocks, Machine Window Glass, and in the FDM cell a Robot Plinth with a Robot Arm Display. The arm is a static model made to look like an RA-6: the printing itself is done by the machine logic, not by the arm.\n"
      "Every cell is listed in the plan: the layers show hollow cells dark, and PRINT places all the blocks from your inventory. Recipes: Plated Steel Casing is made from iron ingots and steel sheets (4 at a time); every other block upgrades one plated casing with a part or two (see the recipe book or EMI). Hatches replace plated, frame or stainless cells (see Hatches).\n"
      "Machines built with the previous layouts (a solid 3 x 2 x 3 box of Machine Casing and hatches) still form and work: the controller accepts both shapes, old blocks, ids and recipes are unchanged. The Machine Casing and the Stainless and Plated casings can all be used in the hatch recipes.",
      "Les huit machines d'usinage sont des multiblocs dans le style Modern Industrialization : une salle surtout creuse (de 5 x 4 x 4 a 5 x 5 x 5 blocs) avec le controleur au milieu de la face avant, un bloc au-dessus du sol. Sa face montre un grand dessin de la machine, sombre au repos et allume pendant le travail.\n"
      "La carcasse en acier plaque (niveau 1) fait les murs, les colonnes de chassis les quatre aretes verticales et la carcasse inox (niveau 2) la rangee du toit ; la carcasse refractaire (niveau 3) entoure les procedes chauds (impression, frittage, moulage). Les blocs de travail sont dans les murs et la salle : carcasse a tuyauterie (refroidissement et lubrifiant), boite d'engrenages (entrainement), carcasse filtrante, carcasse a event silencieux (toit), bloc de table a rainures en T (plan de travail), blocs de bobine de cuivre, de resistance chauffante et de bobine optique, vitre de machine et, dans la cellule FDM, un socle de robot avec un bras robot decoratif. Le bras est un modele immobile en forme de RA-6 : l'impression est faite par la logique de la machine, pas par le bras.\n"
      "Chaque cellule figure dans le plan : les couches montrent les cellules creuses en sombre, et IMPRIMER place tous les blocs depuis votre inventaire. Recettes : la carcasse en acier plaque se fait avec des lingots de fer et des toles d'acier (4 a la fois) ; chaque autre bloc ameliore une carcasse plaquee avec une ou deux pieces (voir le livre de recettes ou EMI). Les trappes remplacent les cellules plaquees, de chassis ou inox (voir Trappes).\n"
      "Les machines construites avec les anciens plans (une boite pleine de 3 x 2 x 3 en carcasse de machine et trappes) se forment et fonctionnent toujours : le controleur accepte les deux formes, les anciens blocs, identifiants et recettes ne changent pas. La carcasse de machine, la carcasse plaquee et la carcasse inox servent toutes aux recettes de trappes.")
    L("manual.mcautomation.plan.body",
      "The eight machining machines are multiblocks. Craft a Machine Plan (2 paper, a PCB board, blue dye).\n1. Right click in the air: choose the machine in the list, read the layers (slider or mouse wheel: hollow cells are dark, the blocks and the hatch counts are listed on the right). Click a plated, frame or stainless cell to make it a hatch (see Hatches).\n2. Right click a block: the machine is projected as ghost blocks, the controller facing you. Red = wrong or blocked cell. A hollow cell must stay empty.\n3. PRINT (button, key B, or right click again): the server places the missing cells block by block from your inventory (free in creative). The controller then forms the multiblock.\n4. Right click a controller with the plan: each cell is shown as placed (green), missing (red) or wrong (orange). Sneak + click erases the projection.",
      "Les huit machines d'usinage sont des multiblocs. Fabriquez un Plan de machine (2 papiers, une carte PCB, un colorant bleu).\n1. Clic droit dans le vide : choisissez la machine dans la liste, lisez les couches (curseur ou molette : les cellules creuses sont sombres, les blocs et le nombre de trappes sont listes a droite). Cliquez une cellule plaquee, de chassis ou inox pour en faire une trappe (voir Trappes).\n2. Clic droit sur un bloc : la machine est projetee en blocs fantomes, le controleur tourne vers vous. Rouge = cellule fausse ou bloquee. Une cellule creuse doit rester vide.\n3. IMPRIMER (bouton, touche B, ou nouveau clic droit) : le serveur place les cellules manquantes bloc par bloc depuis votre inventaire (gratuit en creatif). Le controleur forme alors le multibloc.\n4. Clic droit sur un controleur avec le plan : chaque cellule apparait posee (vert), manquante (rouge) ou fausse (orange). Sneak + clic efface la projection.")
    L("manual.mcautomation.use.body",
      "Right click the controller: two input slots, tool, USB key, output, FE bar, progress, status and the process value.\nThe machine starts by itself when inputs, tool and key match a recipe and the output has room. Inputs are consumed at the end of the cycle. A redstone signal holds it; a comparator reads the output.\nCoolant: pipe any fluid into a fluid input or coolant hatch (the tank holds 4000 mB). A cooled cut (fluid present for at least half the cycle) wears the tool half as much.\nItems: hoppers, pipes and robots see three slots (input A, input B, output extract-only); an input bus only inserts, an output bus only extracts. The sneak + right click sets the NET device number (0 = automatic).",
      "Clic droit sur le controleur : deux entrees, outil, cle USB, sortie, barre de FE, progression, etat et valeur de procede.\nLa machine demarre seule quand entrees, outil et cle correspondent a une recette et que la sortie a de la place. Les entrees sont consommees en fin de cycle. Un signal redstone la retient ; un comparateur lit la sortie.\nLiquide de coupe : amenez un fluide quelconque a une trappe d'entree de fluide ou de refroidissement (reservoir de 4000 mB). Une coupe refroidie (fluide present au moins la moitie du cycle) use l'outil deux fois moins.\nObjets : entonnoirs, tuyaux et robots voient trois emplacements (entree A, entree B, sortie en extraction seule) ; un bus d'entree ne fait qu'inserer, un bus de sortie qu'extraire. Accroupi + clic droit regle le numero d'appareil NET (0 = automatique).")
    L("message.mcautomation.mb.hatch_min", "Not enough %s: at least %s needed, %s placed", "Pas assez de %s : au moins %s n\u00e9cessaire(s), %s pos\u00e9(s)")
    L("message.mcautomation.mb.hatch_max", "Too many %s: at most %s allowed, %s placed", "Trop de %s : au plus %s autoris\u00e9(s), %s pos\u00e9(s)")
    for g, en, fr in (("fe", "energy hatches", "trappes d'\u00e9nergie"), ("item_in", "item input buses", "bus d'entr\u00e9e d'objets"), ("item_out", "item output buses", "bus de sortie d'objets"),
                      ("fluid", "fluid hatches", "trappes de fluide"), ("net", "network hatches", "trappes r\u00e9seau")):
        L("gui.mcautomation.plan.group." + g, en, fr)
    L("gui.mcautomation.plan.hatches", "Hatches (placed, allowed)", "Trappes (pos\u00e9es, autoris\u00e9es)")
    L("gui.mcautomation.plan.reset", "Default hatches", "Trappes par d\u00e9faut")
    L("gui.mcautomation.plan.reset.tip", "Puts every hatch back where the machine was designed.", "Remet chaque trappe l\u00e0 o\u00f9 la machine a \u00e9t\u00e9 con\u00e7ue.")
    L("gui.mcautomation.plan.tip.click", "Click: next hatch, right click: previous (any casing cell can be a hatch)", "Clic : trappe suivante, clic droit : pr\u00e9c\u00e9dente (toute cellule de carcasse peut \u00eatre une trappe)")
    L("gui.mcautomation.plan.custom", "Custom hatch layout", "Disposition des trappes personnalis\u00e9e")
    L("gui.mcautomation.plan.print.invalid", "The hatch counts are outside the limits of the machine (see Hatches).", "Le nombre de trappes sort des limites de la machine (voir Trappes).")
    L("message.mcautomation.mb.busy", "The block at %s %s %s already belongs to another machine", "Le bloc en %s %s %s appartient d\u00e9j\u00e0 \u00e0 une autre machine")
    L("message.mcautomation.mb.formed", "Machine assembled", "Machine assembl\u00e9e")
    L("message.mcautomation.mb.unloaded", "Part of the structure is in an unloaded chunk", "Une partie de la structure est dans un chunk non charg\u00e9")
    L("gui.mcautomation.fab.status.8", "Structure incomplete", "Structure incompl\u00e8te")


def gen_docs():
    """Tutorial and manufacturing docs: the per machine structure paragraphs and the layout table come from the layout data."""
    for fn, idx in (("TUTORIALS_MACHINES.md", 0), ("TUTORIALS_MACHINES_fr.md", 1)):
        lang = json.load(open(os.path.join(A, "lang", ("en_us", "fr_fr")[idx] + ".json")))
        titles = {m.key: lang["manual.mcautomation.%s.title" % m.key] for m in MB.MI}
        MI.patch_docs(os.path.join(ROOT, "docs", fn), titles, MB.MI, idx)
        MI.patch_sections(os.path.join(ROOT, "docs", fn), [(lang["manual.mcautomation.plan.title"], lang["manual.mcautomation.plan.body"], None),
                                                           (lang["manual.mcautomation.hatches.title"], lang["manual.mcautomation.hatches.body"], None),
                                                           (lang["manual.mcautomation.structure.title"], lang["manual.mcautomation.structure.body"], lang["manual.mcautomation.hatches.title"])])
    p = os.path.join(ROOT, "docs", "MANUFACTURING.md")
    t = open(p).read()
    a, b = "<!-- mb-layouts:begin -->", "<!-- mb-layouts:end -->"
    if a in t:
        t = t[:t.index(a) + len(a)] + "\n" + MI.layouts_table(MB.MI) + "\n" + t[t.index(b):]
        open(p, "w").write(t)


def gen():
    gen_mb()
    tips()
    palette_png()
    machine_blocks = []
    for kind, (bid, pat, key) in MACHINES.items():
        front_png(kind, False)
        front_png(kind, True)
        write(os.path.join(A, "models", "block", "mfg", kind + ".json"), machine_model(kind, False))
        write(os.path.join(A, "models", "block", "mfg", kind + "_on.json"), machine_model(kind, True))
        v = {}
        for f, r in ROT.items():
            for on in ("false", "true"):
                m = {"model": "%s:block/mfg/%s%s" % (M, kind, "_on" if on == "true" else "")}
                if r: m["y"] = r
                v["facing=%s,running=%s" % (f, on)] = m
        write(os.path.join(A, "blockstates", bid + ".json"), {"variants": v})
        write(os.path.join(A, "models", "item", bid + ".json"), {"parent": "%s:block/mfg/%s" % (M, kind)})
        write(os.path.join(D, "loot_table", "blocks", bid + ".json"), {
            "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":" + bid}],
                                                 "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
        machine_blocks.append(M + ":" + bid)
        write(os.path.join(D, "recipe", bid + ".json"), {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": pat,
                                                         "key": {k: ing(i) for k, i in key.items()}, "result": {"id": M + ":" + bid, "count": 1}})
    # pickaxe tag: add to the existing list
    p = os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json")
    t = json.load(open(p))
    for b in machine_blocks:
        if b not in t["values"]: t["values"].append(b)
    write(p, t)

    def item_model(i, tex):
        write(os.path.join(A, "models", "item", i + ".json"), {"parent": "minecraft:item/generated", "textures": {"layer0": M + ":item/" + tex}})

    for i, (mk, progs, ref, col) in KEYS.items():
        icon(os.path.join(A, "textures", "item", i + ".png"), key_icon(col))
        item_model(i, i)
        write(os.path.join(D, "recipe", i + ".json"), {"type": "minecraft:crafting_shapeless", "category": "misc",
                                                       "ingredients": [{"item": M + ":key_blank"}, {"item": "minecraft:book"}, ing(ref)], "result": {"id": M + ":" + i, "count": 1}})
        write(os.path.join(D, "recipe", "key_copy", i + ".json"), {"type": "minecraft:crafting_shapeless", "category": "misc",
                                                            "ingredients": [{"item": M + ":" + i}, {"item": M + ":key_blank"}], "result": {"id": M + ":" + i, "count": 2}})
    icon(os.path.join(A, "textures", "item", "key_blank.png"), blank_key)
    item_model("key_blank", "key_blank")
    for i, (dur, pat, key, n) in TOOLS.items():
        icon(os.path.join(A, "textures", "item", i + ".png"), tool_icon(i))
        item_model(i, i)
        write(os.path.join(D, "recipe", i + ".json"), {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": pat,
                                                       "key": {k: ing(v) for k, v in key.items()}, "result": {"id": M + ":" + i, "count": n}})
    for i in PARTS:
        icon(os.path.join(A, "textures", "item", i + ".png"), part_icon(i))
        item_model(i, i)
    for i, (pat, key, n) in CRAFT.items():
        if pat is None:
            r = {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [ing(x) for x in key], "result": {"id": M + ":" + i, "count": n}}
        else:
            r = {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": pat, "key": {k: ing(v) for k, v in key.items()}, "result": {"id": M + ":" + i, "count": n}}
        write(os.path.join(D, "recipe", i + ".json"), r)
    for n, (mk, prog, ins, res, cnt, ticks, fe, tool, wear, val) in MACHINING.items():
        inputs = []
        for i, c in ins:
            e = ing(i)
            e = {"ingredient": e, "count": c}
            inputs.append(e)
        write(os.path.join(D, "recipe", "machining", n + ".json"), {
            "type": M + ":machining", "machine": mk, "program": prog, "inputs": inputs, "result": {"id": M + ":" + res, "count": cnt},
            "ticks": ticks, "fe": fe, "tool": (M + ":" + tool) if tool else "", "wear": wear, "value": val})
    # plastic feed tag: our filament, and Mekanism's HDPE when it is there (optional entries)
    write(os.path.join(D, "tags", "item", "plastic_feed.json"), {"values": [M + ":filament", {"id": "mekanism:hdpe_pellet", "required": False},
                                                                            {"id": "mekanism:hdpe_sheet", "required": False}]})
    # village loot: one key or two found in the workshops
    entries = [{"type": "minecraft:item", "name": M + ":" + k, "weight": 1} for k in KEYS]
    write(os.path.join(D, "loot_table", "chests", "workshop_keys.json"), {
        "type": "minecraft:chest", "pools": [{"rolls": 1, "entries": entries, "conditions": [{"condition": "minecraft:random_chance", "chance": 0.35}]}]})
    mods = []
    for chest in ("toolsmith", "weaponsmith", "armorer", "mason"):
        name = "workshop_keys_" + chest
        write(os.path.join(D, "loot_modifiers", name + ".json"), {
            "type": "neoforge:add_table",
            "conditions": [{"condition": "neoforge:loot_table_id", "loot_table_id": "minecraft:chests/village/village_" + chest}],
            "table": M + ":chests/workshop_keys"})
        mods.append(M + ":" + name)
    write(os.path.join(RES, "data", "neoforge", "loot_modifiers", "global_loot_modifiers.json"), {"replace": False, "entries": mods})
    # lang
    for fn, idx in (("en_us.json", 0), ("fr_fr.json", 1)):
        p = os.path.join(A, "lang", fn)
        d = json.load(open(p))
        for k, v in LANG.items(): d[k] = v[idx]
        MI.patch_lang(d, idx, MB.MI)
        with open(p, "w") as f:
            json.dump(d, f, indent=2, ensure_ascii=False)
            f.write("\n")
    gen_docs()
    print("manufacturing assets ok")


if __name__ == "__main__":
    gen()
