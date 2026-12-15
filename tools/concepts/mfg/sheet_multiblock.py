# Contact sheet of the eight machining multiblocks as generated (cell models of the mod, glass left out). ASCII only.
# usage: /usr/bin/python3 sheet_multiblock.py [out.jpg]
import sys, os, json
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(HERE)))
RES = os.path.join(ROOT, "src", "main", "resources")
out = sys.argv[1] if len(sys.argv) > 1 else "/home/user/MekanismDieselGenerators/dist/previews/nlx_mfg_multiblock/final_sheet.jpg"
sys.path.insert(0, HERE)
sys.argv = [sys.argv[0], os.path.dirname(out)]
import mfg
from PIL import Image
pal = Image.open(os.path.join(RES, "assets", "mcautomation", "textures", "block", "mfg", "mb_palette.png")).convert("RGB")
layouts = json.load(open(os.path.join(RES, "data", "mcautomation", "mfg", "layouts.json")))["machines"]
mdir = os.path.join(RES, "assets", "mcautomation", "models", "block", "mb")
tiles = []
for L in layouts:
    W, D, H = L["size"]
    s = mfg.Scene("%s  %d x %d x %d" % (L["id"], W, D, H))
    ports = {tuple(p["cell"]): p["type"] for p in L["ports"]}
    for cz in range(H):
        for cd in range(D):
            for cu in range(W):
                ci = cu + W * (cd + D * cz)
                name = "%s_%d%s" % (L["id"], ci, "_" + ports[(cu, cd, cz)] if (cu, cd, cz) in ports else "")
                m = json.load(open(os.path.join(mdir, name + ".json")))
                for e in m["elements"]:
                    f0 = list(e["from"]); t0 = list(e["to"])
                    face = next(iter(e["faces"].values()))
                    if face["texture"] == "#glass": continue
                    u = face["uv"]; col = pal.getpixel((u[0], u[1]))
                    ox, oy, oz = (W - 1 - cu) * 16, cz * 16, cd * 16
                    s.box((f0[0] + ox) / 16, D - (t0[2] + oz) / 16, (f0[1] + oy) / 16, (t0[0] + ox) / 16, D - (f0[2] + oz) / 16, (t0[1] + oy) / 16, col)
    tmp = os.path.join(os.path.dirname(out), "_t_%s.png" % L["id"])
    tiles.append(s.render(tmp).resize((450, 338)))
    os.remove(tmp)
sheet = Image.new("RGB", (450 * 4, 338 * 2), (20, 24, 32))
for i, im in enumerate(tiles):
    sheet.paste(im, ((i % 4) * 450, (i // 4) * 338))
sheet.save(out, quality=88)
print("ok", out)
