# Preview sheet of the multiblock hatches: the 8 tiles next to a casing, and a casing wall with hatches on cells the machine was not designed with.
# usage: /usr/bin/python3 tools/hatch_sheet.py [out.jpg]   (default dist/previews/nlx_mfg_multiblock/hatches.jpg). ASCII only.
import os, sys
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
T = os.path.join(ROOT, "src/main/resources/assets/mcautomation/textures/block/mfg/mb")
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "dist/previews/nlx_mfg_multiblock/hatches.jpg")
NAMES = [("fe", "Energy hatch"), ("item_in", "Item input bus"), ("item_out", "Item output bus"), ("item", "Item bus (both)"),
         ("fluid_in", "Fluid input hatch"), ("fluid_out", "Fluid output hatch"), ("fluid", "Coolant hatch"), ("net", "Network hatch")]
BG, FG = (30, 36, 46), (226, 232, 240)


def font(sz):
    for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/usr/share/fonts/dejavu/DejaVuSans.ttf"):
        if os.path.exists(p): return ImageFont.truetype(p, sz)
    return ImageFont.load_default()


def tile(name): return Image.open(os.path.join(T, name + ".png")).convert("RGBA")


def up(im, k): return im.resize((im.width * k, im.height * k), Image.NEAREST)


def main():
    S = 8
    cell = 16 * S
    W, H = 4 * (cell + 24) + 24, 2 * (cell + 44) + 70 + 2 * (cell + 12) + 100
    sheet = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(sheet)
    f1, f2 = font(22), font(15)
    d.text((24, 16), "Machine hatches: any casing cell can be a hatch", fill=FG, font=f1)
    casing = up(tile("casing_blue_side"), S)
    for i, (t, name) in enumerate(NAMES):
        x, y = 24 + (i % 4) * (cell + 24), 60 + (i // 4) * (cell + 44)
        sheet.paste(up(tile("hatch_" + t), S).convert("RGB"), (x, y))
        d.text((x, y + cell + 6), name, fill=FG, font=f2)
    # a wall of casing seen from the front: hatches on cells chosen freely (plates 14 px, drawn 1 px inside the cell like the formed model)
    y0 = 60 + 2 * (cell + 44) + 10
    d.text((24, y0 - 6), "Front wall of a formed machine, hatches on freely chosen cells", fill=FG, font=f2)
    layout = {(0, 0): "item_in", (2, 0): "item_out", (3, 0): "fe", (1, 1): "fluid", (3, 1): "net", (0, 1): "item"}
    for r in range(2):
        for c in range(4):
            x, y = 24 + c * (cell + 24) - (24 if c else 0) + (24 if c else 0), y0 + 24 + r * (cell + 12)
            x = 24 + c * cell
            y = y0 + 24 + r * cell
            sheet.paste(casing.convert("RGB"), (x, y))
            t = layout.get((c, r))
            if t:
                plate = up(tile("hatch_" + t), S).resize((14 * S, 14 * S), Image.NEAREST).convert("RGB")
                d.rectangle([x + S - 2, y + S - 2, x + 15 * S + 1, y + 15 * S + 1], fill=(24, 28, 34))
                sheet.paste(plate, (x + S, y + S))
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    sheet.crop((0, 0, W, y0 + 24 + 2 * cell + 20)).save(OUT, quality=90)
    print(OUT)


main()
