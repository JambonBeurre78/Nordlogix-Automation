#!/usr/bin/env python3
"""Nordlogix visual theme: redraws the flat 16x16 textures in the style of the first items (the sensors and the network adapter)
and points the models that used foreign textures (AE2 parts, vanilla concrete) at the mod's own. Run it after gen_assets.py and
gen_parts.py (they draw the earlier placeholder versions of the same files). Idempotent. ASCII only.

Theme: 16x16, one dark 1 px outline in the hue of the plate, flat fill of 2-3 tones, a lighter 1 px bevel on the top and left
edges, white or pale symbols, corner rivets on the steel and housing plates. Palette: sensor steel (122,128,136), dark housing
(52,56,62), signal green / orange / red / blue plates. The Sea_Kerman network adapter textures are left untouched.
"""
import json
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(ROOT, "src", "main", "resources", "assets", "mcautomation")
M = "mcautomation"
WHITE = (255, 255, 255, 255)


def rgba(c):
    return tuple(c) + (255,)


def plate(fill, dark, light=None, rivet=None):
    """Outlined plate with a bevel highlight on the top and left inner edges and optional corner rivets."""
    img = Image.new("RGBA", (16, 16), rgba(fill))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=rgba(dark))
    if light:
        d.line([(1, 1), (14, 1)], fill=rgba(light))
        d.line([(1, 1), (1, 14)], fill=rgba(light))
    if rivet:
        for p in ((2, 2), (13, 2), (2, 13), (13, 13)):
            d.point(p, fill=rgba(rivet))
    return img, d


def save(img, *path):
    p = os.path.join(A, "textures", *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


def brake_resistor():
    img, d = plate((98, 72, 62), (40, 34, 32), (140, 106, 92), (176, 150, 140))
    for y in (4, 8, 12):
        d.rectangle([3, y, 12, y + 1], fill=rgba((40, 34, 32)))
        if y < 12:
            d.line([(3, y + 2), (12, y + 2)], fill=rgba((126, 94, 82)))
    save(img, "block", "brake_resistor.png")


def demo_power():
    img = Image.new("RGBA", (16, 16), rgba((36, 38, 42)))
    d = ImageDraw.Draw(img)
    for y in range(1, 15):
        for x in range(1, 15):
            if ((x + y) // 3) % 2 == 0:
                d.point((x, y), fill=rgba((240, 200, 30)))
    d.rectangle([0, 0, 15, 15], outline=rgba((20, 21, 24)))
    d.line([(1, 1), (14, 1)], fill=rgba((255, 226, 90)))
    save(img, "block", "demo_power.png")


def housings():
    img, _ = plate((52, 56, 62), (30, 33, 38), (68, 72, 78), (96, 100, 108))
    save(img, "block", "theme", "housing_dark.png")
    img, _ = plate((238, 126, 20), (150, 70, 10), (255, 164, 64), (190, 92, 14))
    save(img, "block", "theme", "housing_orange.png")


def arrow(d, up):
    d.rectangle([7, 4, 8, 9] if up else [7, 6, 8, 11], fill=WHITE)
    d.rectangle([5, 5, 10, 5] if up else [5, 10, 10, 10], fill=WHITE)
    d.rectangle([6, 4, 9, 4] if up else [6, 11, 9, 11], fill=WHITE)
    d.rectangle([7, 3, 8, 3] if up else [7, 12, 8, 12], fill=WHITE)


def parts():
    # input: green plate, white arrow into the unit, output: orange plate, arrow out, stock: red plate, rising bars
    img, d = plate((48, 158, 82), (0, 108, 32), (96, 200, 128))
    arrow(d, False)
    d.line([(4, 3), (11, 3)], fill=WHITE)
    save(img, "part", "input.png")
    img, d = plate((232, 130, 28), (150, 70, 10), (255, 170, 80))
    arrow(d, True)
    d.line([(4, 12), (11, 12)], fill=WHITE)
    save(img, "part", "output.png")
    img, d = plate((208, 56, 48), (130, 20, 20), (240, 110, 96))
    for i, x in enumerate((3, 6, 9, 12)):
        d.rectangle([x - 1, 11 - 2 * i, x, 12], fill=WHITE)
    save(img, "part", "stock.png")


def lamps():
    img, d = plate((86, 24, 24), (50, 10, 12), (120, 40, 40))
    save(img, "block", "sensor", "led_off.png")
    img, d = plate((96, 255, 110), (30, 170, 60), (200, 255, 210))
    save(img, "block", "sensor", "led_on.png")
    img, d = plate((214, 60, 48), (130, 20, 20), (250, 130, 112))
    save(img, "block", "io", "light_controller_tip.png")
    mast = Image.new("RGBA", (16, 16), rgba((58, 60, 64)))
    d = ImageDraw.Draw(mast)
    for y in range(0, 16, 4):
        d.line([(0, y), (15, y)], fill=rgba((84, 88, 94)))
    d.line([(0, 0), (0, 15)], fill=rgba((30, 33, 38)))
    d.line([(15, 0), (15, 15)], fill=rgba((30, 33, 38)))
    save(mast, "block", "io", "light_controller_mast.png")


def patch_models():
    def patch(rel, fn):
        p = os.path.join(A, "models", rel)
        with open(p) as f:
            m = json.load(f)
        fn(m["textures"])
        with open(p, "w") as f:
            json.dump(m, f, indent=1)
    own = {"ae2:part/export_bus_sides": M + ":part/import_bus_sides", "ae2:part/monitor_back": M + ":part/monitor_back",
           "minecraft:block/gray_concrete": M + ":block/theme/housing_dark", "minecraft:block/light_gray_concrete": M + ":block/sensor/body",
           "minecraft:block/orange_concrete": M + ":block/theme/housing_orange"}
    for rel in ("block/drive.json",
                "block/hmi_panel.json", "item/robot_arm.json"):
        patch(rel, lambda t: t.update({k: own.get(v, v) for k, v in t.items()}))


def part_models():
    """digital_input / digital_output / stock_reader: the network adapter's import-bus geometry (by Sea_Kerman, adapter_0_0.json)
    with the mod's own front plate (part/input, part/output, part/stock) stretched over the whole 8x8 front face."""
    with open(os.path.join(A, "models", "block", "part", "adapter_0_0.json")) as f:
        base = json.load(f)
    with open(os.path.join(A, "models", "item", "network_adapter.json")) as f:
        disp = json.load(f)["display"]
    for name, item in (("input", "digital_input"), ("output", "digital_output"), ("stock", "stock_reader")):
        m = json.loads(json.dumps(base))
        m["textures"]["front"] = M + ":part/" + name
        m["elements"][0]["faces"]["north"]["uv"] = [0, 0, 16, 16]
        for fn, obj in (("block/part/%s_0_0.json" % name, m),
                        ("item/%s.json" % item, {"parent": M + ":block/part/%s_0_0" % name, "display": disp})):
            with open(os.path.join(A, "models", fn), "w") as f:
                json.dump(obj, f, indent=1)


if __name__ == "__main__":
    brake_resistor()
    demo_power()
    housings()
    parts()
    lamps()
    patch_models()
    part_models()
