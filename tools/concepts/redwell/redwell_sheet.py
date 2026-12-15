# Contact sheet of the Redwell concept previews. ASCII only.   python3 redwell_sheet.py <dir>
import sys, os
from PIL import Image, ImageDraw, ImageFont
D = sys.argv[1]
N = ["chassis_closed_iso", "chassis_open_iso", "chassis_sizes_iso", "modules_iso", "side_by_side_iso", "chassis_open_front",
     "cabinet_closed_iso", "cabinet_open_iso", "cabinet_sizes_iso", "cab_vs_nlx_closed_iso", "cab_vs_nlx_open_iso", "cabinet_open_front"]
TW, TH, C = 700, 500, 3
rows = (len(N) + C - 1) // C
s = Image.new("RGB", (TW * C, TH * rows + 90), (236, 238, 240))
d = ImageDraw.Draw(s)
d.text((24, 20), "Redwell - concept (rien en jeu)", fill=(30, 30, 30), font=ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 36))
for i, n in enumerate(N):
    im = Image.open(os.path.join(D, n + ".png")).convert("RGB"); im.thumbnail((TW, TH), Image.LANCZOS)
    s.paste(im, ((i % C) * TW + (TW - im.width) // 2, 90 + (i // C) * TH + (TH - im.height) // 2))
s.save(os.path.join(D, "sheet.jpg"), quality=88)
