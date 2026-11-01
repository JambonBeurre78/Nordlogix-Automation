# Blockstates, item models, loot tables, tags and recipes of the prototype. Run after tools/export_models.py. ASCII only.
import os, json

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
A = os.path.join(RES, "assets", "mcautomation")
D = os.path.join(RES, "data", "mcautomation")
M = "mcautomation"
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
MODULES = ["psu", "cpu", "di8", "do8", "vfd", "ai4", "aq4"]


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=1)


def b(v):
    return str(v).lower()


# cabinet section: a wall stays on a side without a neighbour section
v = {}
for f, r in ROT.items():
    for half in ("lower", "upper"):
        for op in (False, True):
            for left in (False, True):
                for right in (False, True):
                    name = "section_%s_%s%s_0_%d" % ("open" if op else "closed", "" if left else "l", "" if right else "r",
                                                     0 if half == "lower" else 1)
                    m = {"model": "%s:block/section/%s" % (M, name)}
                    if r:
                        m["y"] = r
                    v["facing=%s,half=%s,left=%s,open=%s,right=%s" % (f, half, b(left), b(op), b(right))] = m
write(os.path.join(A, "blockstates", "cabinet_section.json"), {"variants": v})

# section item: the closed section, both halves shrunk into one slot
els, tex = [], None
for half in (0, 1):
    with open(os.path.join(A, "models", "block", "section", "section_closed_lr_0_%d.json" % half)) as fh:
        mdl = json.load(fh)
    tex = mdl["textures"]
    for e in mdl["elements"]:
        e["from"][1] += 16 * half
        e["to"][1] += 16 * half
        for k in range(3):
            c = (8, 16, 8)[k]
            e["from"][k] = 8 + (e["from"][k] - c) * 0.5
            e["to"][k] = 8 + (e["to"][k] - c) * 0.5
        e.pop("rotation", None)
        els.append(e)
write(os.path.join(A, "models", "item", "cabinet_section.json"),
      {"parent": "minecraft:block/block", "textures": tex, "elements": els,
       "display": {"gui": {"rotation": [30, 225, 0], "scale": [1.1, 1.1, 1.1]},
                   "ground": {"scale": [0.5, 0.5, 0.5]},
                   "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.5, 0.5, 0.5]},
                   "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.6, 0.6, 0.6]}}})

# rack modules: small block models, enlarged in the inventory
for k in MODULES:
    write(os.path.join(A, "models", "item", "module_" + k + ".json"),
          {"parent": "%s:block/module/module_%s_0_0" % (M, k),
           "display": {"gui": {"rotation": [20, 160, 0], "translation": [0, 0, 0], "scale": [1.9, 1.9, 1.9]},
                       "ground": {"scale": [0.8, 0.8, 0.8]}, "fixed": {"scale": [1.6, 1.6, 1.6]},
                       "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.8, 0.8, 0.8]},
                       "firstperson_righthand": {"rotation": [0, 160, 0], "scale": [1.2, 1.2, 1.2]}}})

for kind in ("input", "output"):
    v = {}
    for f, r in ROT.items():
        for ch in range(32):
            for lit in (False, True):
                m = {"model": "%s:block/io/io_%s_%s_0_0" % (M, kind, "on" if lit else "off")}
                if r:
                    m["y"] = r
                v["channel=%d,facing=%s,lit=%s" % (ch, f, b(lit))] = m
    write(os.path.join(A, "blockstates", "%s_module.json" % kind), {"variants": v})
    write(os.path.join(A, "models", "item", "%s_module.json" % kind), {"parent": "%s:block/io/io_%s_off_0_0" % (M, kind)})
v = {}
for f, r in ROT.items():
    for ch in range(8):
        for p in range(16):
            m = {"model": "%s:block/io/io_motor_%s_0_0" % (M, "on" if p else "off")}
            if r:
                m["y"] = r
            v["channel=%d,facing=%s,power=%d" % (ch, f, p)] = m
write(os.path.join(A, "blockstates", "motor_terminal.json"), {"variants": v})
write(os.path.join(A, "models", "item", "motor_terminal.json"), {"parent": "%s:block/io/io_motor_off_0_0" % M})

for kind, name in (("input", "analog_input_module"), ("output", "analog_output_module")):
    v = {}
    for f, r in ROT.items():
        for ch in range(8):
            for p in range(16):
                m = {"model": "%s:block/io/io_%s_%s_0_0" % (M, kind, "on" if p else "off")}
                if r:
                    m["y"] = r
                v["channel=%d,facing=%s,power=%d" % (ch, f, p)] = m
    write(os.path.join(A, "blockstates", name + ".json"), v and {"variants": v})
    write(os.path.join(A, "models", "item", name + ".json"), {"parent": "%s:block/io/io_%s_off_0_0" % (M, kind)})

# patch cabinet (1 x 2)
v = {}
for f, r in ROT.items():
    for half, cell in (("lower", "0_0"), ("upper", "0_1")):
        m = {"model": M + ":block/section/patch_" + cell}
        if r:
            m["y"] = r
        v["facing=%s,half=%s" % (f, half)] = m
write(os.path.join(A, "blockstates", "patch_cabinet.json"), {"variants": v})
write(os.path.join(A, "models", "item", "patch_cabinet.json"), {"parent": M + ":block/section/patch_0_0"})
write(os.path.join(D, "loot_table", "blocks", "patch_cabinet.json"), {
    "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":patch_cabinet"}],
                                         "conditions": [{"condition": "minecraft:block_state_property", "block": M + ":patch_cabinet",
                                                         "properties": {"half": "lower"}}]}]})

import gen_parts
gen_parts.run()
write(os.path.join(A, "blockstates", "laptop.json"),
      {"variants": {"facing=" + f: ({"model": M + ":block/bus/laptop_0_0", "y": r} if r else {"model": M + ":block/bus/laptop_0_0"})
                    for f, r in ROT.items()}})
write(os.path.join(A, "models", "item", "laptop.json"), {"parent": M + ":block/bus/laptop_0_0"})
write(os.path.join(A, "blockstates", "creative_power_feed.json"), {"variants": {"": {"model": M + ":block/bus/power_feed_0_0"}}})
write(os.path.join(A, "models", "item", "creative_power_feed.json"), {"parent": M + ":block/bus/power_feed_0_0"})

# loot: the section drops from its lower half only (its rack contents drop when it is broken)
write(os.path.join(D, "loot_table", "blocks", "cabinet_section.json"), {
    "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":cabinet_section"}],
                                         "conditions": [{"condition": "minecraft:block_state_property", "block": M + ":cabinet_section",
                                                         "properties": {"half": "lower"}}]}]})
for blk in ("input_module", "output_module", "motor_terminal", "analog_input_module", "analog_output_module", "light_controller"):
    write(os.path.join(D, "loot_table", "blocks", blk + ".json"), {
        "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":" + blk}],
                                             "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
# the laptop keeps its project
write(os.path.join(D, "loot_table", "blocks", "laptop.json"), {
    "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":laptop", "functions": [
        {"function": "minecraft:copy_components", "source": "block_entity", "include": ["minecraft:custom_data"]}]}],
                                         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json"),
      {"values": [M + ":cabinet_section", M + ":patch_cabinet", M + ":hmi_panel", M + ":input_module", M + ":output_module", M + ":motor_terminal", M + ":analog_input_module", M + ":analog_output_module",
                  M + ":light_controller"]})


def shaped(name, pattern, key, count=1):
    write(os.path.join(D, "recipe", name + ".json"), {
        "type": "minecraft:crafting_shaped", "category": "redstone",
        "key": {k: {"item": i} for k, i in key.items()}, "pattern": pattern, "result": {"id": M + ":" + name, "count": count}})


# recipes (vanilla items: the prototype stands alone)
shaped("cabinet_section", ["III", "IDI", "III"], {"I": "minecraft:iron_ingot", "D": "minecraft:iron_door"})
shaped("module_psu", ["IGI", "RCR"], {"I": "minecraft:iron_ingot", "G": "minecraft:glowstone_dust", "R": "minecraft:redstone", "C": "minecraft:copper_ingot"})
shaped("module_cpu", ["IQI", "RCR"], {"I": "minecraft:iron_ingot", "Q": "minecraft:quartz", "R": "minecraft:repeater", "C": "minecraft:comparator"})
shaped("module_di8", ["ILI", "RCR"], {"I": "minecraft:iron_ingot", "L": "minecraft:lever", "R": "minecraft:redstone", "C": "minecraft:copper_ingot"})
shaped("module_do8", ["ITI", "RCR"], {"I": "minecraft:iron_ingot", "T": "minecraft:redstone_torch", "R": "minecraft:redstone", "C": "minecraft:copper_ingot"})
shaped("module_ai4", ["ICI", "RQR"], {"I": "minecraft:iron_ingot", "C": "minecraft:comparator", "R": "minecraft:copper_ingot", "Q": "minecraft:quartz"})
shaped("module_aq4", ["IRI", "CQC"], {"I": "minecraft:iron_ingot", "R": "minecraft:repeater", "C": "minecraft:copper_ingot", "Q": "minecraft:quartz"})
shaped("patch_cabinet", ["IFI", "CSC", "IFI"], {"I": "minecraft:iron_ingot", "F": "minecraft:iron_bars", "C": "minecraft:copper_ingot", "S": "minecraft:comparator"})
shaped("laptop", ["GSG", "IQI", "RCR"], {"G": "minecraft:glass_pane", "S": "minecraft:glowstone_dust", "I": "minecraft:iron_ingot",
                                         "Q": "minecraft:quartz", "R": "minecraft:redstone", "C": "minecraft:comparator"})
shaped("input_module", [" X ", "IRI"], {"I": "minecraft:iron_ingot", "X": "minecraft:lever", "R": "minecraft:redstone"}, 2)
shaped("output_module", [" X ", "IRI"], {"I": "minecraft:iron_ingot", "X": "minecraft:redstone_torch", "R": "minecraft:redstone"}, 2)
shaped("analog_input_module", [" X ", "IRI"], {"I": "minecraft:iron_ingot", "X": "minecraft:comparator", "R": "minecraft:copper_ingot"}, 2)
shaped("analog_output_module", [" X ", "IRI"], {"I": "minecraft:iron_ingot", "X": "minecraft:repeater", "R": "minecraft:copper_ingot"}, 2)
shaped("motor_terminal", [" X ", "IRI"], {"I": "minecraft:iron_ingot", "X": "minecraft:comparator", "R": "minecraft:redstone"})
shaped("light_controller", [" A ", "ITI"], {"I": "minecraft:iron_ingot", "A": "minecraft:lightning_rod", "T": "minecraft:redstone_torch"})
F = "ae2:fluix_crystal"
shaped("network_adapter", ["IFI", "CRC"], {"I": "minecraft:iron_ingot", "F": F, "C": "minecraft:copper_ingot", "R": "minecraft:redstone"})
shaped("digital_input", [" X ", "IFI"], {"I": "minecraft:iron_ingot", "X": "minecraft:lever", "F": F}, 2)
shaped("digital_output", [" X ", "IFI"], {"I": "minecraft:iron_ingot", "X": "minecraft:redstone_torch", "F": F}, 2)
shaped("stock_reader", [" X ", "IFI"], {"I": "minecraft:iron_ingot", "X": "minecraft:observer", "F": F})
print("assets ok")

# HMI panel: a thin touch screen on a wall (front = facing). The model fills the whole face so panels side by side make
# one screen; the live picture is drawn over it by the renderer (HmiPanelRenderer), inside a 1 px bezel.
from PIL import Image, ImageDraw
img = Image.new("RGBA", (16, 16), (16, 19, 23, 255))
d = ImageDraw.Draw(img)
d.rectangle([0, 0, 15, 15], outline=(52, 56, 62, 255))
d.point([(14, 14)], fill=(61, 190, 90, 255))
os.makedirs(os.path.join(A, "textures", "block"), exist_ok=True)
img.save(os.path.join(A, "textures", "block", "hmi_panel.png"))
side = {"texture": "#side"}
write(os.path.join(A, "models", "block", "hmi_panel.json"), {
    "parent": "minecraft:block/block", "textures": {"front": M + ":block/hmi_panel", "side": "minecraft:block/gray_concrete", "particle": M + ":block/hmi_panel"},
    "elements": [{"from": [0, 0, 13], "to": [16, 16, 16], "faces": {"north": {"texture": "#front"}, "south": side, "east": side, "west": side, "up": side, "down": side}}]})
write(os.path.join(A, "blockstates", "hmi_panel.json"),
      {"variants": {"facing=" + f: ({"model": M + ":block/hmi_panel", "y": r} if r else {"model": M + ":block/hmi_panel"}) for f, r in ROT.items()}})
write(os.path.join(A, "models", "item", "hmi_panel.json"), {"parent": M + ":block/hmi_panel"})
write(os.path.join(D, "loot_table", "blocks", "hmi_panel.json"), {
    "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":hmi_panel"}],
                                         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
shaped("hmi_panel", ["IGI", "ISI", "IRI"], {"I": "minecraft:iron_ingot", "G": "minecraft:glass_pane", "S": "minecraft:glowstone_dust", "R": "minecraft:redstone"})
print("hmi ok")

# wireless light controller (io/LightControllerBlock): the output module with a radio mast on its box; lit while one of
# its 8 outputs is on. Blockstate: facing x output group x light bank x lit
mast = Image.new("RGBA", (16, 16), (58, 60, 64, 255))
d = ImageDraw.Draw(mast)
for y in range(0, 16, 4):
    d.line([(0, y), (15, y)], fill=(84, 88, 94, 255))
mast.save(os.path.join(A, "textures", "block", "io", "light_controller_mast.png"))
tip = Image.new("RGBA", (16, 16), (214, 60, 48, 255))
tip.save(os.path.join(A, "textures", "block", "io", "light_controller_tip.png"))
for state in ("off", "on"):
    with open(os.path.join(A, "models", "block", "io", "io_output_%s_0_0.json" % state)) as fh:
        mdl = json.load(fh)
    mdl["textures"]["mast"] = M + ":block/io/light_controller_mast"
    mdl["textures"]["tip"] = M + ":block/io/light_controller_tip"
    full = lambda t: {f: {"texture": t} for f in ("north", "south", "east", "west", "up", "down")}
    mdl["elements"] += [
        {"name": "mast_foot", "from": [10, 13, 10], "to": [13, 14, 13], "faces": full("#mast")},
        {"name": "mast", "from": [11, 14, 11], "to": [12, 22, 12], "faces": full("#mast")},
        {"name": "mast_tip", "from": [10.75, 22, 10.75], "to": [12.25, 23, 12.25], "faces": full("#tip")}]
    write(os.path.join(A, "models", "block", "io", "light_controller_%s.json" % state), mdl)
v = {}
for f, r in ROT.items():
    for g in range(4):
        for bank in range(8):
            for lit in (False, True):
                m = {"model": "%s:block/io/light_controller_%s" % (M, "on" if lit else "off")}
                if r:
                    m["y"] = r
                v["bank=%d,facing=%s,group=%d,lit=%s" % (bank, f, g, b(lit))] = m
write(os.path.join(A, "blockstates", "light_controller.json"), {"variants": v})
write(os.path.join(A, "models", "item", "light_controller.json"), {"parent": M + ":block/io/light_controller_off"})
print("light controller ok")

# standalone variable speed drive (drive/DriveBlock): a thin light grey wall enclosure, keypad and display on the front (north
# face of the model, rotated by the blockstate); the braking resistor is a finned grey block; the NET network card is the DI-8
# card in violet.
dr = Image.new("RGBA", (16, 16), (186, 190, 195, 255))
d = ImageDraw.Draw(dr)
d.rectangle([0, 0, 15, 15], outline=(128, 133, 139, 255))
d.rectangle([2, 2, 13, 6], fill=(24, 44, 34, 255), outline=(70, 76, 82, 255))     # display
d.line([(3, 4), (7, 4)], fill=(110, 240, 150, 255))
for kx in (3, 7, 11):                                                              # keypad
    for ky in (9, 12):
        d.rectangle([kx, ky, kx + 2, ky + 1], fill=(70, 76, 82, 255))
d.point([(12, 3)], fill=(61, 190, 90, 255))
dr.save(os.path.join(A, "textures", "block", "drive.png"))
side = {"texture": "#side"}
write(os.path.join(A, "models", "block", "drive.json"), {
    "parent": "minecraft:block/block",
    "textures": {"front": M + ":block/drive", "side": "minecraft:block/light_gray_concrete", "particle": "minecraft:block/light_gray_concrete"},
    "elements": [{"name": "enclosure", "from": [1, 1, 10], "to": [15, 15, 16],
                  "faces": {"north": {"texture": "#front"}, "south": side, "east": side, "west": side, "up": side, "down": side}},
                 {"name": "gland", "from": [7, 0, 12], "to": [9, 1, 14], "faces": {f: {"texture": "#side"} for f in ("north", "south", "east", "west", "up", "down")}}]})
write(os.path.join(A, "blockstates", "drive.json"),
      {"variants": {"facing=" + f: ({"model": M + ":block/drive", "y": r} if r else {"model": M + ":block/drive"}) for f, r in ROT.items()}})
write(os.path.join(A, "models", "item", "drive.json"), {"parent": M + ":block/drive"})
res = Image.new("RGBA", (16, 16), (92, 70, 62, 255))
d = ImageDraw.Draw(res)
for y in range(1, 16, 3):
    d.line([(0, y), (15, y)], fill=(40, 34, 32, 255))
res.save(os.path.join(A, "textures", "block", "brake_resistor.png"))
write(os.path.join(A, "models", "block", "brake_resistor.json"), {
    "parent": "minecraft:block/cube_all", "textures": {"all": M + ":block/brake_resistor"}})
write(os.path.join(A, "blockstates", "brake_resistor.json"), {"variants": {"": {"model": M + ":block/brake_resistor"}}})
write(os.path.join(A, "models", "item", "brake_resistor.json"), {"parent": M + ":block/brake_resistor"})
for blk in ("drive", "brake_resistor"):
    write(os.path.join(D, "loot_table", "blocks", blk + ".json"), {
        "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":" + blk}],
                                             "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json"),
      {"values": [M + ":cabinet_section", M + ":patch_cabinet", M + ":hmi_panel", M + ":input_module", M + ":output_module", M + ":motor_terminal", M + ":analog_input_module", M + ":analog_output_module",
                  M + ":light_controller", M + ":drive", M + ":brake_resistor", M + ":robot_arm"]})
shaped("drive", ["IGI", "CRC", "IQI"], {"I": "minecraft:iron_ingot", "G": "minecraft:gold_ingot", "C": "minecraft:copper_ingot",
                                       "R": "minecraft:comparator", "Q": "minecraft:quartz"})
shaped("brake_resistor", ["ICI", "CRC", "ICI"], {"I": "minecraft:iron_ingot", "C": "minecraft:copper_ingot", "R": "minecraft:redstone"})
shaped("module_net", ["IFI", "RCR"], {"I": "minecraft:iron_ingot", "F": "minecraft:comparator", "R": "minecraft:redstone", "C": "minecraft:copper_ingot"})
# network card: the DI-8 card model and texture, recoloured violet
with open(os.path.join(A, "models", "block", "module", "module_di8_0_0.json")) as fh:
    mdl = json.load(fh)
mdl["textures"] = {"0": M + ":block/module/module_net", "particle": M + ":block/module/module_net"}
write(os.path.join(A, "models", "block", "module", "module_net_0_0.json"), mdl)
src = Image.open(os.path.join(A, "textures", "block", "module", "module_di8.png")).convert("RGBA")
r_, g_, b_, a_ = src.split()
Image.merge("RGBA", (b_, r_, g_, a_)).save(os.path.join(A, "textures", "block", "module", "module_net.png"))
write(os.path.join(A, "models", "item", "module_net.json"),
      {"parent": "%s:block/module/module_net_0_0" % M,
       "display": {"gui": {"rotation": [20, 160, 0], "translation": [0, 0, 0], "scale": [1.9, 1.9, 1.9]},
                   "ground": {"scale": [0.8, 0.8, 0.8]}, "fixed": {"scale": [1.6, 1.6, 1.6]},
                   "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.8, 0.8, 0.8]},
                   "firstperson_righthand": {"rotation": [0, 160, 0], "scale": [1.2, 1.2, 1.2]}}})
print("drive ok")


# industrial robot arm (robot/RobotBlock): the block model is only the plinth and the J1 base (the turret and the arm are drawn
# by the block entity renderer, client/RobotRenderer, from entity/robot.png = 4 x 4 swatches of 4 px, one flat colour each).
# Colours follow tools/preview/robots.py: industrial orange, grey joints, black harness, a white mark.
ORANGE, ORANGE_D, ORANGE_L = (238, 126, 20, 255), (190, 92, 14, 255), (252, 160, 56, 255)
STEEL, DARK, MOTOR, CABLE = (132, 136, 142, 255), (68, 72, 78, 255), (92, 98, 106, 255), (28, 28, 32, 255)
CHROME, WHITE, BLACK = (200, 206, 212, 255), (240, 240, 236, 255), (30, 32, 36, 255)
sw = Image.new("RGBA", (16, 16))
d = ImageDraw.Draw(sw)
for i, col in enumerate([ORANGE, ORANGE_D, ORANGE_L, STEEL, DARK, MOTOR, CABLE, CHROME, WHITE, BLACK]):
    d.rectangle([(i % 4) * 4, (i // 4) * 4, (i % 4) * 4 + 3, (i // 4) * 4 + 3], fill=col)
os.makedirs(os.path.join(A, "textures", "entity"), exist_ok=True)
sw.save(os.path.join(A, "textures", "entity", "robot.png"))
rb = Image.new("RGBA", (16, 16), DARK)
d = ImageDraw.Draw(rb)
for y in range(0, 13, 4):
    d.line([(0, y), (15, y)], fill=(54, 58, 64, 255))
d.rectangle([0, 13, 15, 14], fill=ORANGE)
d.line([(0, 15), (15, 15)], fill=ORANGE_D)
for bx in (1, 13):
    d.rectangle([bx, 1, bx + 1, 2], fill=CHROME)
rb.save(os.path.join(A, "textures", "block", "robot_arm.png"))
els = lambda name, a, b, tex: {"name": name, "from": a, "to": b, "faces": {f: {"texture": tex} for f in ("north", "south", "east", "west", "up", "down")}}
write(os.path.join(A, "models", "block", "robot_arm.json"), {
    "parent": "minecraft:block/block",
    "textures": {"base": M + ":block/robot_arm", "particle": M + ":block/robot_arm"},
    "elements": [els("plinth", [1, 0, 1], [15, 3, 15], "#base"), els("j1_base", [3, 3, 3], [13, 8, 13], "#base")]})
write(os.path.join(A, "blockstates", "robot_arm.json"), {"variants": {"": {"model": M + ":block/robot_arm"}}})
# the item shows the folded arm (upper arm up, forearm forward, gripper down), scaled down in the slot
oe = lambda name, a, b: els(name, a, b, "#orange")
write(os.path.join(A, "models", "item", "robot_arm.json"), {
    "parent": "minecraft:block/block",
    "textures": {"base": M + ":block/robot_arm", "orange": "minecraft:block/orange_concrete", "grey": "minecraft:block/gray_concrete",
                 "steel": "minecraft:block/light_gray_concrete", "particle": M + ":block/robot_arm"},
    "elements": [els("plinth", [1, 0, 1], [15, 3, 15], "#base"), els("j1_base", [3, 3, 3], [13, 8, 13], "#base"),
                 oe("turret", [4, 8, 4], [12, 12, 12]), oe("yoke", [3, 11, 3], [9, 17, 13]), els("cap", [5, 12, 13], [7, 16, 14], "#grey"),
                 oe("upper", [4, 12, 5], [8, 28, 11]), oe("elbow", [3, 26, 4], [9, 32, 12]), oe("forearm", [8, 27, 6], [27, 31, 10]),
                 els("wrist", [26, 25, 5], [30, 33, 11], "#grey"), els("tool", [26, 15, 5], [30, 25, 11], "#orange"),
                 els("finger_a", [26, 8, 5], [30, 16, 7], "#steel"), els("finger_b", [26, 8, 9], [30, 16, 11], "#steel")],
    "display": {"gui": {"rotation": [30, 225, 0], "translation": [-3.5, -4.5, 0], "scale": [0.42, 0.42, 0.42]},
                "ground": {"scale": [0.3, 0.3, 0.3]}, "fixed": {"translation": [-2, -3, 0], "scale": [0.4, 0.4, 0.4]},
                "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.3, 0.3, 0.3]},
                "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.35, 0.35, 0.35]}}})
write(os.path.join(D, "loot_table", "blocks", "robot_arm.json"), {
    "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":robot_arm"}],
                                         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
# teach pendant: a handheld unit with a screen and an orange stop button
tp = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(tp)
d.rectangle([4, 3, 11, 14], fill=DARK, outline=BLACK)
d.rectangle([5, 4, 10, 8], fill=(24, 44, 34, 255), outline=(70, 76, 82, 255))
d.line([(6, 5), (9, 5)], fill=(110, 240, 150, 255))
d.line([(6, 7), (8, 7)], fill=(110, 240, 150, 255))
d.rectangle([6, 10, 9, 12], fill=ORANGE, outline=ORANGE_D)
d.point([(5, 10), (10, 10), (5, 12), (10, 12)], fill=CHROME)
d.line([(7, 2), (7, 1), (8, 0)], fill=CABLE)
os.makedirs(os.path.join(A, "textures", "item"), exist_ok=True)
tp.save(os.path.join(A, "textures", "item", "teach_pendant.png"))
write(os.path.join(A, "models", "item", "teach_pendant.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": M + ":item/teach_pendant"}})
shaped("robot_arm", ["IPI", "CDC", "IHI"], {"I": "minecraft:iron_ingot", "P": "minecraft:piston", "C": "minecraft:copper_ingot", "D": M + ":drive", "H": "minecraft:hopper"})
shaped("teach_pendant", [" G ", "IBI", "ICI"], {"G": "minecraft:glass_pane", "I": "minecraft:iron_ingot", "B": "minecraft:stone_button", "C": "minecraft:comparator"})
print("robot ok")


# ---- sensors and encoders (sensor/SensorBlock): a compact body that looks the way you place it (model drawn facing north, front = -z),
# a coloured sensing head per kind, a status LED (lit while the output is on). Ideas by Ratrix1234.
SENSORS = ["inductive_sensor", "capacitive_sensor", "photo_sensor", "hall_sensor", "limit_switch", "level_sensor", "temperature_sensor",
           "angle_sensor", "rotary_encoder", "linear_encoder"]
os.makedirs(os.path.join(A, "textures", "block", "sensor"), exist_ok=True)
SB = os.path.join(A, "textures", "block", "sensor")
body = Image.new("RGBA", (16, 16), (122, 128, 136, 255))
d = ImageDraw.Draw(body)
d.rectangle([0, 0, 15, 15], outline=(86, 91, 98, 255))
d.line([(1, 1), (14, 1)], fill=(150, 156, 164, 255))
for px in ((2, 2), (13, 2), (2, 13), (13, 13)):
    d.point([px], fill=(60, 64, 70, 255))
body.save(os.path.join(SB, "body.png"))
for name, col in (("off", (86, 24, 24, 255)), ("on", (96, 255, 110, 255))):
    Image.new("RGBA", (16, 16), col).save(os.path.join(SB, "led_%s.png" % name))


def head(name, base, draw):
    im = Image.new("RGBA", (16, 16), base)
    dd = ImageDraw.Draw(im)
    dd.rectangle([0, 0, 15, 15], outline=tuple(max(0, c - 50) for c in base[:3]) + (255,))
    draw(dd)
    im.save(os.path.join(SB, name + "_head.png"))


def rings(dd, col):
    for r, c in ((6, col), (4, (230, 235, 240, 255)), (2, col)):
        dd.ellipse([8 - r, 8 - r, 7 + r, 7 + r], outline=c)


head("inductive_sensor", (40, 104, 196, 255), lambda dd: rings(dd, (20, 50, 110, 255)))
head("capacitive_sensor", (232, 204, 70, 255), lambda dd: [dd.line([(2, y), (13, y)], fill=(150, 125, 20, 255)) for y in range(3, 14, 3)])
head("photo_sensor", (36, 38, 42, 255), lambda dd: (dd.ellipse([3, 3, 12, 12], fill=(190, 36, 36, 255)), dd.ellipse([6, 6, 9, 9], fill=(255, 150, 130, 255))))
head("hall_sensor", (48, 158, 82, 255), lambda dd: (dd.line([(4, 3), (4, 12)], fill=(255, 255, 255, 255)), dd.line([(11, 3), (11, 12)], fill=(255, 255, 255, 255)), dd.line([(4, 7), (11, 7)], fill=(255, 255, 255, 255))))
head("limit_switch", (230, 132, 30, 255), lambda dd: (dd.rectangle([5, 5, 10, 10], fill=(30, 30, 34, 255)), dd.rectangle([7, 7, 8, 8], fill=(200, 200, 205, 255))))
head("level_sensor", (46, 166, 200, 255), lambda dd: [dd.line([(2, y), (13, y)], fill=(210, 245, 255, 255)) for y in (5, 8, 11)])
head("temperature_sensor", (214, 70, 40, 255), lambda dd: (dd.line([(8, 3), (8, 10)], fill=(255, 235, 200, 255)), dd.ellipse([6, 9, 9, 12], fill=(255, 235, 200, 255))))
head("angle_sensor", (122, 80, 180, 255), lambda dd: (dd.arc([3, 3, 12, 12], 200, 340, fill=(240, 235, 255, 255)), dd.line([(8, 8), (11, 4)], fill=(255, 255, 255, 255))))
head("rotary_encoder", (44, 46, 52, 255), lambda dd: (dd.ellipse([2, 2, 13, 13], outline=(206, 212, 218, 255)), dd.ellipse([6, 6, 9, 9], fill=(206, 212, 218, 255)), [dd.point([(8 + int(5 * __import__("math").cos(a * 0.785)), 8 + int(5 * __import__("math").sin(a * 0.785)))], fill=(206, 212, 218, 255)) for a in range(8)]))
head("linear_encoder", (58, 62, 70, 255), lambda dd: [dd.line([(x, 4), (x, 4 + (4 if x % 4 == 0 else 2))], fill=(220, 224, 228, 255)) for x in range(2, 14, 2)])

full = lambda t: {f: {"texture": t} for f in ("north", "south", "east", "west", "up", "down")}


def sensor_model(name, led_on):
    els = [{"name": "flange", "from": [3, 3, 13], "to": [13, 13, 16], "faces": full("#body")},
           {"name": "barrel", "from": [5, 5, 3], "to": [11, 11, 13], "faces": full("#body")},
           {"name": "led", "from": [7.5, 11, 7], "to": [8.5, 12, 9], "faces": full("#led")}]
    hd = {"name": "head", "from": [4.5, 4.5, 1], "to": [11.5, 11.5, 3], "faces": full("#body")}
    hd["faces"]["north"] = {"texture": "#head", "uv": [0, 0, 16, 16]}
    els.append(hd)
    if name == "rotary_encoder":
        els = [{"name": "housing", "from": [3, 3, 6], "to": [13, 13, 16], "faces": full("#body")},
               {"name": "led", "from": [7.5, 13, 8], "to": [8.5, 14, 10], "faces": full("#led")},
               {"name": "shaft", "from": [6, 6, 0], "to": [10, 10, 6], "faces": dict(full("#body"), north={"texture": "#head", "uv": [0, 0, 16, 16]})}]
    if name == "linear_encoder":
        els = [{"name": "housing", "from": [4, 4, 0], "to": [12, 12, 16], "faces": dict(full("#body"), north={"texture": "#head", "uv": [0, 0, 16, 16]}, up={"texture": "#head", "uv": [0, 0, 16, 16]})},
               {"name": "led", "from": [7.5, 12, 12], "to": [8.5, 13, 14], "faces": full("#led")}]
    if name == "limit_switch":
        els.append({"name": "roller", "from": [7, 7, -2], "to": [9, 9, 1], "faces": dict(full("#body"), north={"texture": "#head", "uv": [0, 0, 16, 16]})})
    return {"parent": "minecraft:block/block", "ambientocclusion": False,
            "textures": {"body": M + ":block/sensor/body", "head": M + ":block/sensor/%s_head" % name,
                         "led": M + ":block/sensor/led_%s" % ("on" if led_on else "off"), "particle": M + ":block/sensor/body"},
            "elements": els}


ROT3 = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270}, "up": {"x": 270}, "down": {"x": 90}}
for name in SENSORS:
    for on in (False, True):
        write(os.path.join(A, "models", "block", "sensor", "%s_%s.json" % (name, "on" if on else "off")), sensor_model(name, on))
    v = {}
    for f, rot in ROT3.items():
        for ch in range(32):
            for lit in (False, True):
                m = {"model": "%s:block/sensor/%s_%s" % (M, name, "on" if lit else "off")}
                m.update(rot)
                v["channel=%d,facing=%s,lit=%s" % (ch, f, b(lit))] = m
    write(os.path.join(A, "blockstates", name + ".json"), {"variants": v})
    write(os.path.join(A, "models", "item", name + ".json"), {
        "parent": "%s:block/sensor/%s_off" % (M, name),
        "display": {"gui": {"rotation": [30, 135, 0], "scale": [1.3, 1.3, 1.3]}, "ground": {"scale": [0.8, 0.8, 0.8]}, "fixed": {"rotation": [0, 180, 0], "scale": [1.3, 1.3, 1.3]},
                    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.7, 0.7, 0.7]}}})
    write(os.path.join(D, "loot_table", "blocks", name + ".json"), {
        "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":" + name}],
                                             "conditions": [{"condition": "minecraft:survives_explosion"}]}]})

# the permanent magnet (a Hall sensor detects it)
mg = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(mg)
d.rectangle([3, 3, 6, 12], fill=(200, 40, 40, 255))
d.rectangle([9, 3, 12, 12], fill=(200, 40, 40, 255))
d.rectangle([3, 9, 12, 12], fill=(200, 40, 40, 255))
d.rectangle([3, 3, 6, 5], fill=(220, 224, 228, 255))
d.rectangle([9, 3, 12, 5], fill=(220, 224, 228, 255))
d.rectangle([3, 3, 12, 12], outline=(60, 20, 20, 255))
mg.save(os.path.join(A, "textures", "item", "magnet.png"))
write(os.path.join(A, "models", "item", "magnet.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": M + ":item/magnet"}})

# HSC card: the DI-8 card recoloured (like the network card)
src = Image.open(os.path.join(A, "textures", "block", "module", "module_di8.png")).convert("RGBA")
r_, g_, b_, a_ = src.split()
Image.merge("RGBA", (r_, b_, g_, a_)).save(os.path.join(A, "textures", "block", "module", "module_hsc.png"))
with open(os.path.join(A, "models", "block", "module", "module_di8_0_0.json")) as fh:
    mdl = json.load(fh)
mdl["textures"] = {"0": M + ":block/module/module_hsc", "particle": M + ":block/module/module_hsc"}
write(os.path.join(A, "models", "block", "module", "module_hsc_0_0.json"), mdl)
with open(os.path.join(A, "models", "item", "module_net.json")) as fh:
    itm = json.load(fh)
itm["parent"] = "%s:block/module/module_hsc_0_0" % M
write(os.path.join(A, "models", "item", "module_hsc.json"), itm)

# tags: what an inductive sensor sees as metal, what a Hall sensor sees as a magnet, what presses a limit switch
metal_blocks = ["iron_block", "gold_block", "copper_block", "exposed_copper", "weathered_copper", "oxidized_copper", "cut_copper", "exposed_cut_copper",
                "weathered_cut_copper", "oxidized_cut_copper", "waxed_copper_block", "waxed_cut_copper", "netherite_block", "raw_iron_block", "raw_gold_block",
                "raw_copper_block", "iron_ore", "deepslate_iron_ore", "gold_ore", "copper_ore", "iron_bars", "iron_door", "iron_trapdoor", "chain", "anvil",
                "chipped_anvil", "damaged_anvil", "cauldron", "water_cauldron", "lava_cauldron", "powder_snow_cauldron", "hopper", "rail", "powered_rail",
                "detector_rail", "activator_rail", "lightning_rod", "heavy_weighted_pressure_plate", "light_weighted_pressure_plate", "bell", "lantern", "soul_lantern",
                "blast_furnace", "dispenser", "dropper", "piston", "sticky_piston", "observer", "tripwire_hook", "brewing_stand"]
optional = ["#c:storage_blocks/iron", "#c:storage_blocks/gold", "#c:storage_blocks/copper", "#c:storage_blocks/steel", "#c:storage_blocks/brass",
            "#c:storage_blocks/bronze", "#c:storage_blocks/zinc", "#c:storage_blocks/tin", "#c:storage_blocks/lead", "#c:storage_blocks/silver",
            "#c:storage_blocks/nickel", "#c:storage_blocks/aluminum", "#c:storage_blocks/osmium", "#c:storage_blocks/uranium", "#c:ores/iron", "#c:ores/gold", "#c:ores/copper"]
write(os.path.join(D, "tags", "block", "metal.json"), {"values": ["minecraft:" + n for n in metal_blocks] + [{"id": o, "required": False} for o in optional]})
metal_items = ["iron_ingot", "gold_ingot", "copper_ingot", "netherite_ingot", "iron_nugget", "gold_nugget", "raw_iron", "raw_gold", "raw_copper", "iron_block",
               "gold_block", "copper_block", "netherite_block", "iron_pickaxe", "iron_axe", "iron_shovel", "iron_hoe", "iron_sword", "golden_pickaxe", "golden_axe",
               "golden_sword", "iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots", "golden_helmet", "golden_chestplate", "golden_leggings", "golden_boots",
               "chainmail_helmet", "chainmail_chestplate", "chainmail_leggings", "chainmail_boots", "netherite_pickaxe", "netherite_sword", "bucket", "shears",
               "flint_and_steel", "compass", "clock", "minecart", "hopper_minecart", "chest_minecart", "iron_bars", "chain", "anvil", "hopper", "rail", "powered_rail",
               "detector_rail", "activator_rail", "iron_door", "iron_trapdoor", "lightning_rod", "shield", "crossbow", "iron_horse_armor", "golden_horse_armor"]
opt_items = ["#c:ingots/iron", "#c:ingots/gold", "#c:ingots/copper", "#c:ingots/steel", "#c:ingots/brass", "#c:ingots/bronze", "#c:ingots/zinc", "#c:ingots/tin",
             "#c:ingots/lead", "#c:ingots/silver", "#c:ingots/nickel", "#c:ingots/aluminum", "#c:ingots/osmium", "#c:ingots/uranium", "#c:nuggets/iron",
             "#c:nuggets/gold", "#c:nuggets/copper", "#c:plates", "#c:gears", "#c:raw_materials/iron", "#c:raw_materials/gold", "#c:raw_materials/copper"]
write(os.path.join(D, "tags", "item", "metal.json"), {"values": ["minecraft:" + n for n in metal_items] + [{"id": o, "required": False} for o in opt_items]})
write(os.path.join(D, "tags", "block", "magnetic.json"), {"values": ["minecraft:lodestone"]})
write(os.path.join(D, "tags", "item", "magnetic.json"), {"values": [M + ":magnet", "minecraft:lodestone"]})
write(os.path.join(D, "tags", "block", "actuators.json"), {"values": ["minecraft:piston_head", "minecraft:moving_piston"]})

SENS_BLOCKS = [M + ":" + n for n in SENSORS]
with open(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json")) as fh:
    pick = json.load(fh)
pick["values"] = [v for v in pick["values"] if v not in SENS_BLOCKS] + SENS_BLOCKS
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json"), pick)

# recipes (vanilla items only, like the other prototype recipes)
shaped("inductive_sensor", ["CCC", "IRI"], {"C": "minecraft:copper_ingot", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"})
shaped("capacitive_sensor", ["QQQ", "IRI"], {"Q": "minecraft:quartz", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"})
shaped("photo_sensor", [" G ", "IRI"], {"G": "minecraft:glass_pane", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"})
shaped("hall_sensor", [" M ", "IRI"], {"M": M + ":magnet", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"})
shaped("limit_switch", [" B ", "IRI"], {"B": "minecraft:stone_button", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"})
shaped("level_sensor", [" P ", "IRI"], {"P": "minecraft:light_weighted_pressure_plate", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"})
shaped("temperature_sensor", [" T ", "IRI"], {"T": "minecraft:blaze_powder", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"})
shaped("angle_sensor", [" K ", "IRI"], {"K": "minecraft:compass", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"})
shaped("rotary_encoder", ["ICI", "RWR"], {"I": "minecraft:iron_ingot", "C": "minecraft:comparator", "R": "minecraft:redstone", "W": "minecraft:clock"})
shaped("linear_encoder", ["ICI", "RPR"], {"I": "minecraft:iron_ingot", "C": "minecraft:comparator", "R": "minecraft:redstone", "P": "minecraft:piston"})
shaped("magnet", ["IRI", "I I"], {"I": "minecraft:iron_ingot", "R": "minecraft:redstone"})
shaped("module_hsc", ["ISI", "RCR"], {"I": "minecraft:iron_ingot", "S": "minecraft:clock", "R": "minecraft:redstone", "C": "minecraft:comparator"})
print("sensors ok")
