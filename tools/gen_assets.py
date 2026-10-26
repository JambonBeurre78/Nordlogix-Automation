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
                  M + ":light_controller", M + ":drive", M + ":brake_resistor"]})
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
