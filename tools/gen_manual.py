#!/usr/bin/env python3
"""Item texture of the Nordlogix manual (textures/item/manual.png): a grey book with a blue spine and text lines. ASCII only, idempotent.
usage: python3 tools/gen_manual.py
"""
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "mcautomation", "textures", "item", "manual.png")


def c(t):
    return tuple(t) + (255,)


def main():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle([2, 1, 13, 14], fill=c((60, 66, 76)), outline=c((24, 28, 34)))
    d.rectangle([3, 2, 12, 13], fill=c((222, 226, 232)))
    d.rectangle([3, 2, 5, 13], fill=c((38, 78, 140)))
    for y in (4, 6, 8, 10):
        d.line([(7, y), (11, y)], fill=c((90, 98, 110)))
    d.point((11, 12), fill=c((244, 196, 36)))
    im.save(OUT)


main()
