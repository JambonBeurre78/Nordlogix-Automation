# Contact sheet of the preview images (concept stage). ASCII only.
#   python3 sheet.py <dir>
import sys, os
from PIL import Image, ImageDraw, ImageFont

D = sys.argv[1] if len(sys.argv) > 1 else "preview"
NAMES = ["cabinet_closed_a", "cabinet_open_a", "cabinet_ac_a", "cabinet_water_a", "station_a", "island_a", "redwell_a",
         "scene_a", "scene_b"]
TW, TH, COLS = 700, 500, 3
rows = (len(NAMES) + COLS - 1) // COLS
sheet = Image.new("RGB", (TW * COLS, TH * rows + 90), (236, 238, 240))
d = ImageDraw.Draw(sheet)
d.text((24, 20), "Minecraft Automation - preview des blocs (concept, rien en jeu)", fill=(30, 30, 30),
       font=ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 36))
for i, n in enumerate(NAMES):
    im = Image.open(os.path.join(D, n + ".png")).convert("RGB")
    im.thumbnail((TW, TH), Image.LANCZOS)
    sheet.paste(im, ((i % COLS) * TW + (TW - im.width) // 2, 90 + (i // COLS) * TH + (TH - im.height) // 2))
sheet.save(os.path.join(D, "planche_blocs.jpg"), quality=90)
print("sheet ok")
