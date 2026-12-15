# Models, textures, blockstates and item models of the Redwell RX family (cabinet, chassis, cards). ASCII only.
#   PYTHONPATH=<MDG>/pack/src:tools/preview MEK_DIRS=... /usr/bin/python3 tools/gen_redwell.py <scratch_dir>
# Uses the same voxel pipeline as tools/export_models.py (imported, not modified).
import sys, os, json
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "preview"))
import export_models as EM
import textures as TX

ASSETS, MODID = EM.ASSETS, EM.MODID
EXTRA = {"rwb": (74, 70, 70), "rwbd": (46, 43, 44), "rwband": (196, 38, 34), "rwchs": (92, 88, 86),
         "rwlab_psu": (240, 200, 60), "rwlab_cpu": (236, 236, 232), "rwlab_di": (70, 190, 90),
         "rwlab_do": (230, 140, 50), "rwlab_ai": (70, 150, 220), "rwlab_ao": (170, 110, 220)}
TX.PALS["mekanism"].update(EXTRA)
for k, v in EXTRA.items():
    TX.COL.setdefault(k, v)

CARDS = {"rx_psu": ("rwlab_psu", 0), "rx_cpu_1": ("rwlab_cpu", 1), "rx_cpu_2": ("rwlab_cpu", 2), "rx_cpu_3": ("rwlab_cpu", 3),
         "rx_di8": ("rwlab_di", 0), "rx_do8": ("rwlab_do", 0), "rx_ai4": ("rwlab_ai", 0), "rx_aq4": ("rwlab_ao", 0)}


def card(b, lab, tier, psu):
    """A Redwell card: 2 px wide, 9 px tall, tall and thin like a rack card; red latch band on top, function colour strip.
    Anchor as the Nordlogix modules: centre x = 8, the renderer moves it to its slot."""
    b("m", "body", [7, 4, 2], [9, 13, 12], "rwb")
    b("m", "latch", [7, 12, 1], [9, 13, 2], "rwband")
    b("m", "face", [7, 5, 1], [9, 12, 2], "rwbd")
    b("m", "label", [7, 9, 1], [9, 11, 2], lab)
    b("m", "led", [7, 7, 0], [8, 8, 1], "lampy" if psu else "lampg")
    for i in range(tier):
        b("m", "tier%d" % i, [8, 5 + 2 * i, 0], [9, 6 + 2 * i, 1], "rwlab_cpu")


def chassis_frame(b, y0, depth_front=2):
    """Rails, backplane and the red band of one chassis (one block wide), bottom at y0."""
    b("ch", "back", [0, y0, 13], [16, y0 + 13, 15], "rwbd")
    b("ch", "rail_t", [0, y0 + 12, 2], [16, y0 + 13, 13], "rwchs")
    b("ch", "rail_b", [0, y0, 2], [16, y0 + 1, 13], "rwchs")
    b("ch", "band_t", [0, y0 + 11, 1], [16, y0 + 12, 2], "rwband")
    b("ch", "band_b", [0, y0 + 1, 1], [16, y0 + 2, 2], "rwband")
    for i in range(9):                                            # card guides, 2 px pitch
        b("ch", "g%d" % i, [2 * i - (1 if i == 8 else 0), y0 + 1, 3], [2 * i + 1 - (1 if i == 8 else 0), y0 + 12, 13], "rwbd") if 0 < i < 8 else None


def rw_chassis(b, open_):
    """Chassis block 1 x 1 x 1: frame, 8 card slots at 2 px, cover with a window strip (closed) or lifted forward (open)."""
    b("ch", "plinth", [0, 0, 0], [16, 1, 16], "plinth")
    chassis_frame(b, 1)
    b("ch", "end_r", [0, 1, 2], [1, 13, 13], "rwchs")
    b("ch", "end_l", [15, 1, 2], [16, 13, 13], "rwchs")
    b("ch", "roof", [0, 14, 0], [16, 16, 16], "rwb")
    b("ch", "top", [0, 13, 2], [16, 14, 14], "rwchs")
    if not open_:
        b("cv", "bar_b", [1, 2, 0], [15, 3, 1], "rwb")
        b("cv", "bar_t", [1, 12, 0], [15, 13, 1], "rwb")
        b("cv", "bar_r", [0, 2, 0], [1, 13, 1], "rwb")
        b("cv", "bar_l", [15, 2, 0], [16, 13, 1], "rwb")
        b("cv", "latch", [7, 12, -1], [9, 13, 0], "rwband")
    else:
        b("cv", "flap", [1, 2, -12], [15, 3, 1], "rwb")
        b("cv", "flap_band", [1, 3, -12], [15, 4, -11], "rwband")


def rw_section(b, open_, wall_l, wall_r):
    """One Redwell cabinet section 1 x 2 x 1 (front at z = 0, the viewer's right is x = 0), same footprint as the Nordlogix one:
    graphite, a viewing window over the chassis (upper half), grille at the bottom of the door, red header with the status lamps."""
    b("cab", "plinth", [0, 0, 1], [16, 2, 16], "plinth")
    b("cab", "back", [0, 2, 15], [16, 31, 16], "rwbd")
    b("cab", "roof", [0, 31, 0], [16, 32, 16], "rwbd")
    b("cab", "floor", [1, 2, 1], [15, 3, 15], "rwbd")
    if wall_r:
        b("cab", "side_r", [0, 2, 1], [1, 31, 15], "rwb")
    else:
        b("cab", "post_r", [0, 2, 1], [1, 31, 2], "rwbd")
    if wall_l:
        b("cab", "side_l", [15, 2, 1], [16, 31, 15], "rwb")
    else:
        b("cab", "post_l", [15, 2, 1], [16, 31, 2], "rwbd")
    b("in", "mplate", [1, 3, 14], [15, 31, 15], "plate")
    # the chassis, upper half: guides and rails, cards are drawn by the renderer
    b("ch", "rail_b", [1, 16, 2], [15, 17, 14], "rwchs")
    b("ch", "rail_t", [1, 29, 2], [15, 30, 14], "rwchs")
    b("ch", "band_b", [1, 17, 1], [15, 18, 2], "rwband")
    b("ch", "band_t", [1, 28, 1], [15, 29, 2], "rwband")
    b("ch", "back", [1, 18, 13], [15, 28, 14], "rwbd")
    if not open_:
        b("door", "bot", [1, 3, 0], [15, 16, 1], "rwb")
        b("door", "grille", [4, 5, -1], [12, 9, 0], "grate")
        b("door", "top", [1, 30, 0], [15, 31, 1], "rwb")
        b("door", "red", [1, 29, 0], [15, 30, 1], "rwband")
        b("door", "bar_r", [1, 16, 0], [3, 29, 1], "rwb")
        b("door", "bar_l", [13, 16, 0], [15, 29, 1], "rwb")
        b("door", "handle", [12, 19, -1], [13, 25, 0], "plinth")
        b("door", "lamp_run", [4, 30, -1], [6, 31, 0], "lampg")
        b("door", "lamp_flt", [7, 30, -1], [9, 31, 0], "lampr")
        return
    b("door", "door", [-1, 3, -13], [0, 31, 1], "rwb")
    b("door", "door_red", [-1, 29, -13], [0, 30, 1], "rwband")
    b("door", "handle", [-2, 19, -12], [-1, 25, -11], "plinth")
    for y in (4, 9):
        b("in", "duct_%d" % y, [1, y, 10], [15, y + 2, 14], "duct")


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=1)


def blockstate(name, variants):
    """Variants per facing (y rotation) for every combination of the given properties."""
    out = {}
    for facing, rot in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for key, model in variants:
            v = {"model": model}
            if rot:
                v["y"] = rot
            out["facing=%s,%s" % (facing, key)] = v
    write(os.path.join(ASSETS, "blockstates", name + ".json"), {"variants": out})


ITEM_DISPLAY = {"gui": {"rotation": [20, 160, 0], "translation": [0.764, -0.356, 0], "scale": [1.6253] * 3},
                "ground": {"scale": [0.8] * 3}, "fixed": {"scale": [1.6] * 3},
                "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.8] * 3},
                "firstperson_righthand": {"rotation": [0, 160, 0], "scale": [1.2] * 3}}


def main():
    sec = []
    for op in (False, True):
        for wl in (False, True):
            for wr in (False, True):
                n = "rx_section_%s_%s%s" % ("open" if op else "closed", "l" if wl else "", "r" if wr else "")
                EM.export("redwell", n, lambda b, o=op, l=wl, r=wr: rw_section(b, o, l, r), (1, 2, 1))
                sec.append((op, wl, wr, n))
    for op in (False, True):
        EM.export("redwell", "rx_chassis_%s" % ("open" if op else "closed"), lambda b, o=op: rw_chassis(b, o), (1, 1, 1))
    for cid, (lab, tier) in CARDS.items():
        EM.export("module", cid, lambda b, l=lab, t=tier, p=(cid == "rx_psu"): card(b, l, t, p), (1, 1, 1))
        write(os.path.join(ASSETS, "models", "item", cid + ".json"),
              {"parent": "%s:block/module/%s_0_0" % (MODID, cid), "display": ITEM_DISPLAY})
    # cabinet blockstate: halves x open x left / right (the right wall of the viewer is `left=false` -> as the Nordlogix cabinet)
    vs = []
    for half, cy in (("lower", 0), ("upper", 1)):
        for op, wl, wr, n in sec:
            # the Nordlogix names: _l = wall on the left kept, left=true means a neighbour on the left (shared wall: no wall)
            key = "half=%s,left=%s,open=%s,right=%s" % (half, "false" if wl else "true", str(op).lower(), "false" if wr else "true")
            vs.append((key, "%s:block/redwell/%s_0_%d" % (MODID, n, cy)))
    blockstate("redwell_cabinet", vs)
    cs = []
    for half in ("lower", "upper"):
        for lf in ("false", "true"):
            for rt in ("false", "true"):
                for op in (False, True):
                    cs.append(("half=%s,left=%s,open=%s,right=%s" % (half, lf, str(op).lower(), rt),
                               "%s:block/redwell/rx_chassis_%s_0_0" % (MODID, "open" if op else "closed")))
    blockstate("redwell_chassis", cs)
    # item models: the cabinet is both halves in one model, scaled down
    els = []
    for cy in (0, 1):
        with open(os.path.join(ASSETS, "models", "block", "redwell", "rx_section_closed_lr_0_%d.json" % cy)) as f:
            m = json.load(f)
        for e in m["elements"]:
            e["from"][1] += 16 * cy
            e["to"][1] += 16 * cy
            els.append(e)
    tex = "%s:block/redwell/rx_section_closed_lr" % MODID
    write(os.path.join(ASSETS, "models", "item", "redwell_cabinet.json"),
          {"parent": "minecraft:block/block", "textures": {"0": tex, "particle": tex}, "elements": els,
           "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, -0.07, 0], "scale": [0.55] * 3},
                       "ground": {"scale": [0.4] * 3}, "fixed": {"scale": [0.5] * 3},
                       "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.4] * 3},
                       "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.5] * 3}}})
    write(os.path.join(ASSETS, "models", "item", "redwell_chassis.json"),
          {"parent": "%s:block/redwell/rx_chassis_closed_0_0" % MODID,
           "display": {"gui": {"rotation": [30, 225, 0], "scale": [0.9] * 3}, "ground": {"scale": [0.5] * 3},
                       "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.5] * 3},
                       "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.6] * 3}}})


if __name__ == "__main__":
    main()
