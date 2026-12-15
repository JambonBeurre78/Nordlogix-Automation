import sys, os, json; sys.path.insert(0, '.')
import realgen2 as R
R.gen_z()
import realscene as S
from realscene import *
import shutil
for lit in ("on", "off"): shutil.copy(HERE + "/Y/models/rotary_encoder_%s.json" % lit, HERE + "/Z/models/rotary_encoder_%s.json" % lit)
for f in os.listdir(HERE + "/Y/textures"):
    if f.startswith("enc_") or f.startswith("led_"): shutil.copy(HERE + "/Y/textures/" + f, HERE + "/Z/textures/" + f)
for lit in ("on", "off"): shutil.copy(REPO + "textures/block/sensor/led_%s.png" % lit, HERE + "/Z/textures/led_%s.png" % lit)
Z = Src("Z", HERE + "/Z"); S.A.SRC["Z"] = Z
cell, lw, top = 200, 100, 54
sh = Image.new("RGBA", (lw + cell * 10, top + cell * 2 + 24 + 150 + 120 + 40), BG)
label(sh, "Sensors v6: ONE common stepped square-section body (coupler plate + neck, 4x4 gland, 6x6 body, thin colour collar, 8x8 bezel head with the v5 face, 1 LED). Rotary encoder = v5 through-shaft block.", (10, 12), 15)
for r, lit in enumerate((True, False)):
    label(sh, "ON" if lit else "off", (8, top + r * cell + cell // 2 - 10), 17)
    for i, k in enumerate(KINDS):
        sh.paste(render(pair(Z, k, lit), size=(cell, cell), scale=6.6, yaw=32, pitch=22, center=(14, 7, 6), bg=BG), (lw + i * cell, top + r * cell))
        if r == 0: label(sh, k.replace("_", " "), (lw + i * cell + 6, top - 18), 12)
y = top + cell * 2 + 4
label(sh, "Side profile (seen from the east, wall plate on the left): plate 8x8x2 | neck 6x6x1 | gland 4x4x1 | body 6x6 with colour collar | head 8x8 (photo, level, linear encoder: one px deeper)", (10, y), 13, (255, 230, 150, 255)); y += 20
for i, k in enumerate(KINDS):
    c = render(Z.quads(k, True), size=(cell, 150), scale=11, yaw=90, pitch=0, center=(8, 8, 8), bg=BG)
    sh.paste(c, (lw + i * cell, y)); label(sh, k.replace("_", " "), (lw + i * cell + 6, y + 128), 12)
y += 156
label(sh, "1:1 native pixels: hotbar icons (GUI scale 2), x2 copy, and the world wall seen from ~3 blocks", (10, y), 14, (255, 230, 150, 255)); y += 22
bar = Image.new("RGBA", (404, 44), (60, 60, 64, 255)); d = ImageDraw.Draw(bar)
for i, k in enumerate(KINDS):
    d.rectangle([2 + i * 40, 2, 2 + i * 40 + 37, 41], fill=(40, 40, 44, 255), outline=(110, 110, 116, 255))
    bar.paste(render(Z.quads(k, True), size=(32, 32), scale=1.55, yaw=45, pitch=30, center=(8, 8, 8), bg=(40, 40, 44, 255), ss=4), (5 + i * 40, 6))
sh.paste(bar, (10, y)); sh.paste(bar.resize((808, 88), Image.NEAREST), (10, y + 56))
sh.paste(render(wall_scene(Z, True), size=(520, 200), scale=3.2, yaw=18, pitch=14, bg=BG, center=(80, 36, 56), ss=3), (900, y))
sh.convert("RGB").save(OUT + "sheet_v6.jpg", quality=92)
