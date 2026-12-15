# Mismatch check: the concept sheet (tools/mb_machines.py boxes) against the same iso render rebuilt from the generated cell models of the mod.
# Top row = concept, middle row = rebuilt from the cell JSON models (glass included), bottom row = per-pixel difference. ASCII only.
# usage: python3 match_check.py [out.jpg]
import sys, os, json
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(HERE)))
sys.path.insert(0, os.path.join(ROOT, "tools"))
import mb_machines as MB
from PIL import Image, ImageChops, ImageDraw
RES = os.path.join(ROOT, "src", "main", "resources", "assets", "mcautomation")
out = sys.argv[1] if len(sys.argv) > 1 else "/home/user/MekanismDieselGenerators/dist/previews/nlx_mfg_multiblock/match_check.jpg"
pal = Image.open(os.path.join(RES, "textures", "block", "mfg", "mb_palette.png")).convert("RGB")
layouts = {l["id"]: l for l in json.load(open(os.path.join(ROOT, "src", "main", "resources", "data", "mcautomation", "mfg", "layouts.json")))["machines"]}
mdir = os.path.join(RES, "models", "block", "mb")
rows = [[], [], []]
for m in MB.MACH:
    L = layouts[m.key]; W, D, H = L["size"]
    r = MB.M(m.key, m.name, W * 16, D * 16, H)
    ports = {tuple(p["cell"]): p["type"] for p in L["ports"]}
    n = 0
    for cz in range(H):
        for cd in range(D):
            for cu in range(W):
                ci = cu + W * (cd + D * cz)
                name = "%s_%d%s" % (m.key, ci, "_" + ports[(cu, cd, cz)] if (cu, cd, cz) in ports else "")
                mod = json.load(open(os.path.join(mdir, name + ".json")))
                for e in mod["elements"]:
                    f0, t0 = e["from"], e["to"]
                    face = next(iter(e["faces"].values()))
                    gl = face["texture"] == "#glass"
                    col = MB.GLASS if gl else pal.getpixel((face["uv"][0], face["uv"][1]))
                    r.g(round(16 * cu + 16 - t0[0]), round(16 * cd + f0[2]), round(16 * cz + f0[1]),
                        round(16 * cu + 16 - f0[0]), round(16 * cd + t0[2]), round(16 * cz + t0[1]), col, gl)
                    n += 1
    a = m.render("/tmp/_mc_a.png").resize((450, 338), Image.LANCZOS)
    b = r.render("/tmp/_mc_b.png").resize((450, 338), Image.LANCZOS)
    d = ImageChops.difference(a, b).convert("L").point(lambda v: 255 if v > 24 else 0)
    frac = sum(1 for v in d.getdata() if v) / float(d.width * d.height)
    print("%-8s elements=%d differing pixels=%.3f%%" % (m.key, n, 100 * frac))
    rows[0].append(a); rows[1].append(b); rows[2].append(d.convert("RGB"))
sheet = Image.new("RGB", (450 * 8, 338 * 3), (20, 24, 32))
for j, row in enumerate(rows):
    for i, im in enumerate(row): sheet.paste(im, (i * 450, j * 338))
dr = ImageDraw.Draw(sheet)
for j, t in enumerate(("CONCEPT (gen_multiblock.py)", "REBUILT FROM GENERATED CELL MODELS (glass included)", "DIFFERENCE (white = mismatch)")): dr.text((6, j * 338 + 30), t, fill=(255, 255, 0))
sheet.resize((sheet.width // 2 * 1, sheet.height // 2 * 1)).save(out, quality=90) if False else sheet.save(out, quality=88)
print("ok", out)
