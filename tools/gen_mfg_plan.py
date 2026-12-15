#!/usr/bin/env python3
"""Item texture of the machine plan (src/main/resources/assets/mcautomation/textures/item/mfg_plan.png): a blue plan sheet with a pale grid,
a machine outline in two layers and the four port colours (FE yellow, item blue, fluid cyan, network white), in the flat Nordlogix item
style of gen_theme.py (dark 1 px outline, bevel on the top and left edges). No glyphs. Idempotent, ASCII only.
usage: python3 tools/gen_mfg_plan.py
"""
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "mcautomation", "textures", "item", "mfg_plan.png")


def c(t):
    return tuple(t) + (255,)


def main():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([1, 1, 14, 14], fill=c((38, 78, 140)), outline=c((20, 36, 66)))
    d.line([(2, 2), (13, 2)], fill=c((92, 140, 208)))
    d.line([(2, 2), (2, 13)], fill=c((92, 140, 208)))
    grid = c((70, 114, 178))
    for v in (5, 8, 11):
        d.line([(3, v), (13, v)], fill=grid)
        d.line([(v, 3), (v, 13)], fill=grid)
    # machine outline: back layer then front layer, offset by one cell
    line = c((226, 234, 246))
    d.rectangle([5, 4, 11, 9], outline=c((150, 178, 220)))
    d.rectangle([4, 6, 10, 11], outline=line)
    # port dots on the front layer edges
    d.point((4, 7), fill=c((244, 196, 36)))
    d.point((10, 7), fill=c((60, 120, 220)))
    d.point((7, 11), fill=c((50, 190, 200)))
    d.point((10, 10), fill=c((236, 236, 236)))
    # rolled corner
    d.point((13, 13), fill=c((20, 36, 66)))
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    img.save(OUT)
    print("wrote", OUT)


if __name__ == "__main__":
    main()
