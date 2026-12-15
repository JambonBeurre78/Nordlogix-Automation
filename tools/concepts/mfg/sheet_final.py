# Contact sheet of the ten manufacturing machines as built (boxes of tools/gen_manufacturing.py, same palette). ASCII only.
# usage: /usr/bin/python3 sheet_final.py [out.jpg]
import sys, os, importlib.util
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from PIL import Image
spec = importlib.util.spec_from_file_location("gm", os.path.join(os.path.dirname(os.path.dirname(HERE)), "gen_manufacturing.py"))
gm = importlib.util.module_from_spec(spec); spec.loader.exec_module(gm)
out = sys.argv[1] if len(sys.argv) > 1 else "/home/user/MekanismDieselGenerators/dist/previews/nlx_mfg/final_sheet.jpg"
sys.argv = [sys.argv[0], os.path.dirname(out)]
import mfg
tiles = []
for kind, boxes in gm.SHAPES.items():
    s = mfg.Scene("%s (%s)" % (kind, gm.MACHINES[kind][0]))
    for f, t, col in boxes:
        s.box(f[0] / 16, 1 - t[2] / 16, f[1] / 16, t[0] / 16, 1 - f[2] / 16, t[1] / 16, gm.PAL[col])
    tmp = os.path.join(os.path.dirname(out), "_tmp_%s.png" % kind)
    tiles.append(s.render(tmp).resize((360, 270)))
    os.remove(tmp)
sheet = Image.new("RGB", (360 * 5, 270 * 2), (20, 24, 32))
for i, im in enumerate(tiles):
    sheet.paste(im, ((i % 5) * 360, (i // 5) * 270))
sheet.save(out, quality=88)
print("ok", out)
