#!/usr/bin/env python3
"""Contact sheet of the mod's 16x16 textures (upscaled, labelled) above the GUI icon sheet. ASCII only.

  python3 tools/theme_sheet.py OUT.png
"""
import glob, os, subprocess, sys, tempfile
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TEX = os.path.join(ROOT, "src", "main", "resources", "assets", "mcautomation", "textures")


def textures():
    out = []
    for f in sorted(glob.glob(TEX + "/**/*.png", recursive=True)):
        if Image.open(f).size == (16, 16):
            out.append(f)
    return out


def main(out):
    fs = textures()
    cols, sz, pad = 10, 96, 18
    rows = (len(fs) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * (sz + 8), rows * (sz + pad + 4)), (80, 80, 80, 255))
    d = ImageDraw.Draw(sheet)
    for i, f in enumerate(fs):
        t = Image.open(f).convert("RGBA").resize((sz, sz), Image.NEAREST)
        x, y = (i % cols) * (sz + 8) + 4, (i // cols) * (sz + pad + 4) + pad
        sheet.paste(t, (x, y), t)
        d.text((x, y - 12), os.path.relpath(f, TEX)[:-4].replace("block/", "").replace("sensor/", "s/")[-17:], fill=(255, 255, 0, 255))
    tmp = tempfile.mktemp(suffix=".png")
    subprocess.check_call([sys.executable, os.path.join(ROOT, "tools", "check_gui_fit.py"), "--sheet", tmp], stdout=subprocess.DEVNULL)
    icons = Image.open(tmp).convert("RGBA")
    os.remove(tmp)
    w = max(sheet.width, icons.width)
    res = Image.new("RGBA", (w, sheet.height + icons.height), (80, 80, 80, 255))
    res.paste(sheet, (0, 0))
    res.paste(icons, (0, sheet.height))
    res.save(out)


if __name__ == "__main__":
    main(sys.argv[1])
