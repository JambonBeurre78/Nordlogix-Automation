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

# data probe: faces any of the 6 directions, 4 channels
v = {}
XROT = {"up": 270, "down": 90}
for f, r in list(ROT.items()) + [("up", 0), ("down", 0)]:
    for ch in range(4):
        m = {"model": M + ":block/io/probe_0_0"}
        if f in XROT:
            m["x"] = XROT[f]
        elif r:
            m["y"] = r
        v["channel=%d,facing=%s" % (ch, f)] = m
write(os.path.join(A, "blockstates", "data_probe.json"), {"variants": v})
write(os.path.join(A, "models", "item", "data_probe.json"), {"parent": M + ":block/io/probe_0_0"})
write(os.path.join(D, "loot_table", "blocks", "data_probe.json"), {
    "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":data_probe"}],
                                         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
shaped("data_probe", ["IGI", "CRC"], {"I": "minecraft:iron_ingot", "G": "minecraft:glass_pane", "C": "minecraft:comparator", "R": "minecraft:copper_ingot"}) if False else None

# ME coupler (only registered when AE2 is loaded)
v = {}
for f, r in ROT.items():
    m = {"model": M + ":block/io/me_coupler_0_0"}
    if r:
        m["y"] = r
    v["facing=" + f] = m
write(os.path.join(A, "blockstates", "me_coupler.json"), {"variants": v})
write(os.path.join(A, "models", "item", "me_coupler.json"), {"parent": M + ":block/io/me_coupler_0_0"})
write(os.path.join(D, "loot_table", "blocks", "me_coupler.json"), {
    "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":me_coupler"}],
                                         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
write(os.path.join(D, "recipe", "me_coupler.json"), {
    "type": "minecraft:crafting_shaped", "category": "redstone",
    "neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "ae2"}],
    "key": {"I": {"item": "minecraft:iron_ingot"}, "C": {"item": "minecraft:copper_ingot"}, "R": {"item": "minecraft:redstone"},
            "F": {"item": "ae2:fluix_crystal"}},
    "pattern": ["IFI", "CRC"], "result": {"id": M + ":me_coupler", "count": 1}})

# field cables (thin, dense, 16 colours)
import gen_cables
gen_cables.run()
v = {}
for f, r in ROT.items():
    for fr in range(16):
        m = {"model": M + ":block/bus/modem_0_0"}
        if r:
            m["y"] = r
        v["facing=%s,frequency=%d" % (f, fr)] = m
write(os.path.join(A, "blockstates", "wireless_modem.json"), {"variants": v})
write(os.path.join(A, "models", "item", "wireless_modem.json"), {"parent": M + ":block/bus/modem_0_0"})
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
for blk in ("input_module", "output_module", "motor_terminal", "wireless_modem", "analog_input_module", "analog_output_module"):
    write(os.path.join(D, "loot_table", "blocks", blk + ".json"), {
        "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":" + blk}],
                                             "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
# the laptop keeps its project
write(os.path.join(D, "loot_table", "blocks", "laptop.json"), {
    "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":laptop", "functions": [
        {"function": "minecraft:copy_components", "source": "block_entity", "include": ["minecraft:custom_data"]}]}],
                                         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json"),
      {"values": [M + ":cabinet_section", M + ":input_module", M + ":output_module", M + ":motor_terminal", M + ":wireless_modem", M + ":analog_input_module", M + ":analog_output_module", M + ":data_probe", M + ":patch_cabinet",
                {"id": M + ":me_coupler", "required": False}]})


def shaped(name, pattern, key, count=1):
    write(os.path.join(D, "recipe", name + ".json"), {
        "type": "minecraft:crafting_shaped", "category": "redstone",
        "key": {k: {"item": i} for k, i in key.items()}, "pattern": pattern, "result": {"id": M + ":" + name, "count": count}})


# recipes (vanilla items: the prototype stands alone)
shaped("cabinet_section", ["III", "IDI", "III"], {"I": "minecraft:iron_ingot", "D": "minecraft:iron_door"})
shaped("input_module", [" X ", "IRI"], {"I": "minecraft:iron_ingot", "X": "minecraft:lever", "R": "minecraft:redstone"}, 2)
shaped("output_module", [" X ", "IRI"], {"I": "minecraft:iron_ingot", "X": "minecraft:redstone_torch", "R": "minecraft:redstone"}, 2)
shaped("motor_terminal", [" X ", "IRI"], {"I": "minecraft:iron_ingot", "X": "minecraft:comparator", "R": "minecraft:redstone"})
shaped("module_psu", ["IGI", "RCR"], {"I": "minecraft:iron_ingot", "G": "minecraft:glowstone_dust", "R": "minecraft:redstone", "C": "minecraft:copper_ingot"})
shaped("module_cpu", ["IQI", "RCR"], {"I": "minecraft:iron_ingot", "Q": "minecraft:quartz", "R": "minecraft:repeater", "C": "minecraft:comparator"})
shaped("module_di8", ["ILI", "RCR"], {"I": "minecraft:iron_ingot", "L": "minecraft:lever", "R": "minecraft:redstone", "C": "minecraft:copper_ingot"})
shaped("module_do8", ["ITI", "RCR"], {"I": "minecraft:iron_ingot", "T": "minecraft:redstone_torch", "R": "minecraft:redstone", "C": "minecraft:copper_ingot"})
shaped("module_vfd", ["IGI", "CRC", "IQI"], {"I": "minecraft:iron_ingot", "G": "minecraft:gold_ingot", "C": "minecraft:copper_ingot",
                                            "R": "minecraft:comparator", "Q": "minecraft:quartz"})
shaped("analog_input_module", [" X ", "IRI"], {"I": "minecraft:iron_ingot", "X": "minecraft:comparator", "R": "minecraft:copper_ingot"}, 2)
shaped("analog_output_module", [" X ", "IRI"], {"I": "minecraft:iron_ingot", "X": "minecraft:repeater", "R": "minecraft:copper_ingot"}, 2)
shaped("module_ai4", ["ICI", "RQR"], {"I": "minecraft:iron_ingot", "C": "minecraft:comparator", "R": "minecraft:copper_ingot", "Q": "minecraft:quartz"})
shaped("module_aq4", ["IRI", "CQC"], {"I": "minecraft:iron_ingot", "R": "minecraft:repeater", "C": "minecraft:copper_ingot", "Q": "minecraft:quartz"})
shaped("data_probe", ["IGI", "CRC"], {"I": "minecraft:iron_ingot", "G": "minecraft:glass_pane", "C": "minecraft:comparator", "R": "minecraft:copper_ingot"}, 2)
shaped("patch_cabinet", ["IFI", "CSC", "IFI"], {"I": "minecraft:iron_ingot", "F": "minecraft:iron_bars", "C": "minecraft:copper_ingot", "S": "minecraft:comparator"})
shaped("field_cable", ["WWW", "RCG", "WWW"], {"W": "minecraft:black_wool", "R": "minecraft:redstone", "C": "minecraft:copper_ingot",
                                               "G": "minecraft:gold_nugget"}, 8)
shaped("wireless_modem", [" A ", "IEI", "IRI"], {"A": "minecraft:lightning_rod", "I": "minecraft:iron_ingot", "E": "minecraft:ender_pearl",
                                               "R": "minecraft:redstone"})
shaped("laptop", ["GSG", "IQI", "RCR"], {"G": "minecraft:glass_pane", "S": "minecraft:glowstone_dust", "I": "minecraft:iron_ingot",
                                         "Q": "minecraft:quartz", "R": "minecraft:redstone", "C": "minecraft:comparator"})
print("assets ok")
