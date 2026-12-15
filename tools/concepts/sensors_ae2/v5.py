import sys, os, json; sys.path.insert(0, '.')
import realgen2 as R
import realscene as S
from realscene import *
from PIL import Image, ImageDraw
ID = R.ID
def sc(c, k): return tuple(max(0, min(255, int(v * k))) for v in c[:3])
def bezel_face(col, detail, base=(34, 38, 46)):
    im = Image.new("RGBA", (16, 16), base + (255,)); px = im.load(); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=sc(base, 0.55) + (255,))
    for i in (1, 2):   # 2 px bevelled bezel in the identification colour
        for x in range(i, 16 - i):
            px[x, i] = sc(col, 1.22 if i == 1 else 1.0) + (255,); px[x, 15 - i] = sc(col, 0.66 if i == 1 else 0.84) + (255,)
        for y in range(i, 16 - i):
            px[i, y] = sc(col, 1.22 if i == 1 else 1.0) + (255,); px[15 - i, y] = sc(col, 0.66 if i == 1 else 0.84) + (255,)
    d.rectangle([3, 3, 12, 12], fill=(22, 24, 30, 255)); d.line([(3, 3), (12, 3)], fill=(12, 13, 17, 255))
    detail(d, px); return im
def bev(d, x0, y0, x1, y1, c):
    d.rectangle([x0, y0, x1, y1], fill=sc(c, 1) + (255,)); d.line([(x0, y0), (x1, y0)], fill=sc(c, 1.25) + (255,)); d.line([(x0, y0), (x0, y1)], fill=sc(c, 1.25) + (255,))
    d.line([(x0, y1), (x1, y1)], fill=sc(c, 0.65) + (255,)); d.line([(x1, y0), (x1, y1)], fill=sc(c, 0.65) + (255,))
ST = (176, 182, 190); DS = (84, 90, 100)
D = {}
D["inductive_sensor"] = lambda d, px: bev(d, 5, 5, 10, 10, ST)
D["capacitive_sensor"] = lambda d, px: [bev(d, 4, y, 11, y, DS) for y in (5, 8, 11)] and None
D["photo_sensor"] = lambda d, px: (d.rectangle([4, 4, 11, 11], fill=(10, 12, 18, 255), outline=(70, 78, 90, 255)), d.rectangle([5, 5, 6, 6], fill=(150, 160, 175, 255)))
D["hall_sensor"] = lambda d, px: (bev(d, 4, 5, 5, 10, (70, 76, 86)), bev(d, 10, 5, 11, 10, (70, 76, 86)), bev(d, 7, 4, 8, 11, (150, 156, 166)))
def lim(d, px):
    for x, y in ((3, 3), (11, 3), (3, 11), (11, 11)): bev(d, x, y, x + 1, y + 1, (120, 126, 136))
    bev(d, 6, 6, 9, 9, ST)
D["limit_switch"] = lim
D["level_sensor"] = lambda d, px: (bev(d, 5, 4, 6, 11, DS), bev(d, 9, 4, 10, 11, DS))
D["temperature_sensor"] = lambda d, px: bev(d, 6, 6, 9, 9, ST)
D["angle_sensor"] = lambda d, px: (d.rectangle([4, 4, 11, 11], outline=(120, 126, 136, 255)), bev(d, 6, 6, 9, 9, ST))
D["rotary_encoder"] = D["temperature_sensor"]
D["linear_encoder"] = lambda d, px: bev(d, 4, 7, 11, 8, ST)
for k in KINDS: bezel_face(ID[k], D[k]).save("Y/textures/%s_head.png" % k)
bezel_face(ID["digital_input"], lambda d, px: bev(d, 6, 6, 9, 9, (8, 9, 12))).save("Y/textures/input.png")
bezel_face((74, 78, 88), lambda d, px: (bev(d, 5, 6, 6, 7, ST), bev(d, 9, 6, 10, 7, ST))).save("Y/textures/output.png")
bezel_face(ID["stock_reader"], D["photo_sensor"]).save("Y/textures/stock.png")
# rotary encoder block textures
def enc_body():
    im = Image.new("RGBA", (16, 16), (60, 64, 72, 255)); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(36, 38, 44, 255)); d.line([(1, 1), (14, 1)], fill=(92, 98, 110, 255)); d.line([(1, 1), (1, 14)], fill=(92, 98, 110, 255))
    d.line([(1, 14), (14, 14)], fill=(44, 47, 54, 255)); d.line([(14, 1), (14, 14)], fill=(44, 47, 54, 255)); return im
def enc_port():
    im = enc_body(); d = ImageDraw.Draw(im); bev(d, 4, 4, 11, 11, (150, 156, 166)); d.rectangle([6, 6, 9, 9], fill=(20, 22, 28, 255)); return im
enc_port().save("Y/textures/enc_port.png"); enc_body().save("Y/textures/enc_body.png")
bezel_face(ID["rotary_encoder"], lambda d, px: None).save("Y/textures/enc_axis.png")
im = Image.new("RGBA", (16, 16), (184, 190, 198, 255)); d = ImageDraw.Draw(im); d.rectangle([0, 0, 15, 15], outline=(110, 116, 126, 255)); d.line([(1, 1), (14, 1)], fill=(226, 230, 236, 255)); im.save("Y/textures/enc_steel.png")
im = Image.new("RGBA", (16, 16), ID["rotary_encoder"] + (255,)); d = ImageDraw.Draw(im); d.rectangle([0, 0, 15, 15], outline=sc(ID["rotary_encoder"], 0.65) + (255,)); im.save("Y/textures/enc_col.png")
FULL = [0, 0, 16, 16]
def encmodel(lit):
    f = lambda t, uv=None: {"texture": "#" + t, **({"uv": uv} if uv else {})}
    m = {"parent": "minecraft:block/block", "ambientocclusion": False,
         "textures": {"body": "mcautomation:block/sensor/enc_body", "port": "mcautomation:block/sensor/enc_port", "axis": "mcautomation:block/sensor/enc_axis", "steel": "mcautomation:block/sensor/enc_steel",
                      "col": "mcautomation:block/sensor/enc_col", "led": "mcautomation:block/sensor/led_" + ("on" if lit else "off"), "particle": "mcautomation:block/sensor/enc_body"},
         "elements": [
          {"name": "body", "from": [3, 3, 3], "to": [13, 13, 13], "faces": {"north": f("port", FULL), "south": f("port", FULL), "up": f("port", FULL), "down": f("port", FULL), "east": f("axis", FULL), "west": f("axis", FULL)}},
          {"name": "shaft", "from": [0, 6, 6], "to": [16, 10, 10], "faces": {k: f("steel") for k in ("north", "south", "up", "down", "east", "west")}},
          {"name": "collar_w", "from": [2, 5, 5], "to": [3, 11, 11], "faces": {k: f("col") for k in ("north", "south", "up", "down", "west")}},
          {"name": "collar_e", "from": [13, 5, 5], "to": [14, 11, 11], "faces": {k: f("col") for k in ("north", "south", "up", "down", "east")}},
          {"name": "led", "from": [7, 13, 7], "to": [9, 13.5, 9], "faces": {k: f("led") for k in ("north", "south", "up", "east", "west")}}]}
    return m
for lit in (False, True): json.dump(encmodel(lit), open("Y/models/rotary_encoder_%s.json" % ("on" if lit else "off"), "w"), indent=1)
class SrcY(Src):
    def model(s, kind, lit=True):
        p = HERE + "/Y/models/%s_%s.json" % (kind, "on" if lit else "off")
        return json.load(open(p)) if os.path.exists(p) else Src("cur").model(kind, lit)
Y = SrcY("Y", HERE + "/Y"); S.A.SRC["Y"] = Y
cell, lw, top = 200, 150, 54
extra = 250
sh = Image.new("RGBA", (lw + cell * 10, top + cell * 2 + 640), BG)
label(sh, "Sensors v5 (new designs only): current bodies, detailed sober faces (bevelled bezel in the standards colour, recessed plain element, slots / ribs / mounting corners); rotary encoder = new block", (10, 12), 15)
for r, lit in enumerate((True, False)):
    label(sh, "ON" if lit else "off", (8, top + r * cell + cell // 2 - 10), 17)
    for i, k in enumerate(KINDS):
        c = render(pair(Y, k, lit), size=(cell, cell), scale=6.6, yaw=32, pitch=22, center=(14, 7, 6), bg=BG)
        sh.paste(c, (lw + i * cell, top + r * cell))
        if r == 0: label(sh, k.replace("_", " "), (lw + i * cell + 6, top - 18), 12)
y = top + cell * 2 + 4
label(sh, "Cable parts, new faces (ON):  coupler (unchanged) | digital input | digital output | stock reader", (10, y), 14, (255, 230, 150, 255)); y += 22
def pq(n):
    m = json.load(open(REPO + "models/block/part/%s_0_0.json" % n)); tm = {}
    for kk, v in m["textures"].items():
        if kk == "particle": continue
        nm = v.split(":")[1]; p = HERE + "/Y/textures/" + os.path.basename(nm) + ".png"
        tm[kk] = load_tex(p) if os.path.exists(p) else load_tex(REPO + "textures/" + nm + ".png")
    return model_quads(m, tm)
for i, n in enumerate(("adapter", "input", "output", "stock")):
    sh.paste(render(pq(n), size=(130, 130), scale=6.4, yaw=35, pitch=22, center=(8, 8, 3), bg=BG), (lw + i * 140, y))
# rotary block: three views / cable situations (own cable stubs, block rotated like a blockstate would)
def cab(f, t): return box_quads(f, t, cable_tex(), (0, 0, 0))
cases = [("shaft E-W, cable on top", dict(), cab([6, 13, 6], [10, 16, 10])), ("shaft E-W, cable north + south", dict(), cab([6, 6, 0], [10, 10, 3]) + cab([6, 6, 13], [10, 10, 16])),
         ("shaft N-S (y 90), cable on east", dict(by=90), cab([13, 6, 6], [16, 10, 10]))]
x0 = lw + 4 * 140 + 40
for i, (cap, kw, cq) in enumerate(cases):
    q = Y.quads("rotary_encoder", True, **kw) + cq
    sh.paste(render(q, size=(330, 190), scale=9.0, yaw=32, pitch=22, center=(8, 8, 8), bg=BG), (x0 + i * 340, y - 20)); label(sh, cap, (x0 + i * 340 + 6, y + 150), 12)
label(sh, "Rotary encoder block: shaft through, every other face = cable port", (x0, y - 22), 14, (255, 230, 150, 255)); y += 176
# 1:1
label(sh, "1:1 native pixels: hotbar icons (GUI scale 2), x2 copy, and the world wall seen from ~3 blocks", (10, y), 14, (255, 230, 150, 255)); y += 22
bar = Image.new("RGBA", (404, 44), (60, 60, 64, 255)); d = ImageDraw.Draw(bar)
for i, k in enumerate(KINDS):
    d.rectangle([2 + i * 40, 2, 2 + i * 40 + 37, 41], fill=(40, 40, 44, 255), outline=(110, 110, 116, 255))
    bar.paste(render(Y.quads(k, True), size=(32, 32), scale=1.55, yaw=45, pitch=30, center=(8, 8, 8), bg=(40, 40, 44, 255), ss=4), (5 + i * 40, 6))
sh.paste(bar, (10, y)); sh.paste(bar.resize((808, 88), Image.NEAREST), (10, y + 56))
sh.paste(render(wall_scene(Y, True), size=(520, 200), scale=3.2, yaw=18, pitch=14, bg=BG, center=(80, 36, 56), ss=3), (900, y))
jn = ["Rotary encoder as a block (needs more than textures):",
      "- model: 10 px housing + 4x4 shaft through it (axis pokes out both ends) + 2 collars; the 4 other faces = 4x4 cable ports; blockstates: axis x / y / z (rotate model).",
      "- Java: replace FACING by an AXIS property (placement from the clicked face), expose the grid node on ALL six sides (AE2: getGridConnectableSides = all directions, like a cable bus part),",
      "  connect to neighbours that are cables on any face; shaft source = the two blocks on the axis (Create kinetic / MDG motor), same SensorBlock logic with a different side test."]
for i, t in enumerate(jn): label(sh, t, (900 if False else 10, y + 156 + i * 18), 12, (225, 230, 238, 255))
sh.convert("RGB").save(OUT + "sheet_v5.jpg", quality=92)
