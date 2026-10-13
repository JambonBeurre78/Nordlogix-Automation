# Blockstates, item models, loot tables, tags and recipes of the prototype. Run after tools/export_models.py. ASCII only.
import os, json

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


# cabinet: cell 0..3 = lx + 2 ly, open / closed
v = {}
for f, r in ROT.items():
    for cell in range(4):
        for op in (False, True):
            m = {"model": "%s:block/cabinet/cabinet_%s_%d_%d" % (M, "open" if op else "closed", cell % 2, cell // 2)}
            if r:
                m["y"] = r
            v["cell=%d,facing=%s,open=%s" % (cell, f, str(op).lower())] = m
write(os.path.join(A, "blockstates", "nordlogix_cabinet.json"), {"variants": v})

# item: the whole closed cabinet shrunk into one slot
els, tex = [], None
for cell in range(4):
    with open(os.path.join(A, "models", "block", "cabinet", "cabinet_closed_%d_%d.json" % (cell % 2, cell // 2))) as fh:
        mdl = json.load(fh)
    tex = mdl["textures"]
    for e in mdl["elements"]:
        e["from"][0] += 16 * (cell % 2)
        e["to"][0] += 16 * (cell % 2)
        e["from"][1] += 16 * (cell // 2)
        e["to"][1] += 16 * (cell // 2)
        # item models must stay within -16..32: shrink around the centre of the 2 x 2 block
        for k in range(3):
            c = (16, 16, 8)[k]
            e["from"][k] = c + (e["from"][k] - c) * 0.5 - (8 if k < 2 else 0)
            e["to"][k] = c + (e["to"][k] - c) * 0.5 - (8 if k < 2 else 0)
        if "rotation" in e:
            del e["rotation"]
        els.append(e)
write(os.path.join(A, "models", "item", "nordlogix_cabinet.json"),
      {"parent": "minecraft:block/block", "textures": tex, "elements": els,
       "display": {"gui": {"rotation": [30, 225, 0], "scale": [0.9, 0.9, 0.9]},
                   "ground": {"translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
                   "fixed": {"scale": [0.9, 0.9, 0.9]},
                   "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
                   "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4, 0.4, 0.4]}}})

for kind in ("input", "output"):
    v = {}
    for f, r in ROT.items():
        for ch in range(8):
            for lit in (False, True):
                m = {"model": "%s:block/io/io_%s_%s_0_0" % (M, kind, "on" if lit else "off")}
                if r:
                    m["y"] = r
                v["channel=%d,facing=%s,lit=%s" % (ch, f, str(lit).lower())] = m
    write(os.path.join(A, "blockstates", "%s_module.json" % kind), {"variants": v})
    write(os.path.join(A, "models", "item", "%s_module.json" % kind), {"parent": "%s:block/io/io_%s_off_0_0" % (M, kind)})

# loot: the cabinet drops from its controller cell only
write(os.path.join(D, "loot_table", "blocks", "nordlogix_cabinet.json"), {
    "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":nordlogix_cabinet"}],
                                         "conditions": [{"condition": "minecraft:block_state_property", "block": M + ":nordlogix_cabinet",
                                                         "properties": {"cell": "0"}}]}]})
for b in ("input_module", "output_module"):
    write(os.path.join(D, "loot_table", "blocks", b + ".json"), {
        "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + ":" + b}],
                                             "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json"),
      {"values": [M + ":nordlogix_cabinet", M + ":input_module", M + ":output_module"]})

# recipes (vanilla items: the prototype stands alone)
write(os.path.join(D, "recipe", "nordlogix_cabinet.json"), {
    "type": "minecraft:crafting_shaped", "category": "redstone",
    "key": {"I": {"item": "minecraft:iron_ingot"}, "C": {"item": "minecraft:comparator"}, "R": {"item": "minecraft:repeater"},
            "D": {"item": "minecraft:iron_door"}},
    "pattern": ["ICI", "RDR", "III"], "result": {"id": M + ":nordlogix_cabinet", "count": 1}})
for b, extra in (("input_module", "minecraft:lever"), ("output_module", "minecraft:redstone_torch")):
    write(os.path.join(D, "recipe", b + ".json"), {
        "type": "minecraft:crafting_shaped", "category": "redstone",
        "key": {"I": {"item": "minecraft:iron_ingot"}, "X": {"item": extra}, "R": {"item": "minecraft:redstone"}},
        "pattern": [" X ", "IRI"], "result": {"id": M + ":" + b, "count": 2}})
print("assets ok")
