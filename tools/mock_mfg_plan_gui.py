#!/usr/bin/env python3
"""Flat mock-up of the machine plan screen (client/MfgPlanScreen.java), read from layouts.json like the game: a PNG for review, not a screenshot.
usage: python3 tools/mock_mfg_plan_gui.py [machine=vmc] [layer=1] [rot=0] [out=dist/previews/nlx_mfg_multiblock/blueprint_gui.png]
The 'scan' overlay shows an example build (a few cells missing, one wrong). ASCII only.
"""
import json, os, sys
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LAY = os.path.join(ROOT, "src/main/resources/data/mcautomation/mfg/layouts.json")
S = 3  # pixel scale
W, H, LIST_W, ROW = 380, 204, 100, 17
PANEL, DARK, LIGHT, INSET, TEXT, ACCENT = (198, 203, 210), (55, 61, 69), (255, 255, 255), (30, 37, 46), (48, 54, 64), (42, 92, 170)
KIND = {"casing": (138, 147, 160), "controller": (46, 54, 64), "fe": (244, 196, 36), "item": (60, 120, 220), "fluid": (50, 190, 200), "net": (236, 236, 236)}
LAB = {"controller": "C", "fe": "FE", "item": "I", "fluid": "F", "net": "N", "casing": ""}
NAMES = {"vmc": "Vertical Machining Centre", "turning": "CNC Turning Centre", "laser": "Fibre Laser Cutter", "fdm": "Enclosed FDM Printer",
         "sls": "Metal SLS Printer", "brake": "CNC Press Brake", "wire": "Wire Drawing Line", "inject": "Injection Moulding Press"}
KNAME = {"casing": "Machine casing", "controller": "Controller", "fe": "Power port (FE)", "item": "Item port", "fluid": "Fluid port", "net": "Network port"}


def font(sz):
    for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/usr/share/fonts/dejavu/DejaVuSans.ttf"):
        if os.path.exists(p):
            return ImageFont.truetype(p, sz * S)
    return ImageFont.load_default()


def main():
    a = sys.argv[1:]
    mid = a[0] if a else "vmc"; layer = int(a[1]) - 1 if len(a) > 1 else 1; rot = int(a[2]) if len(a) > 2 else 0
    out = a[3] if len(a) > 3 else os.path.join(ROOT, "dist/previews/nlx_mfg_multiblock/blueprint_gui.png")
    ms = json.load(open(LAY))["machines"]
    m = next(x for x in ms if x["id"] == mid)
    w, d, h = m["size"]; cx, cy, cz = m["controller"]
    layer = max(0, min(h - 1, layer))
    ports = {tuple(p["cell"]): p for p in m["ports"]}
    kind = lambda x, y, z: "controller" if (x, y, z) == (cx, cy, cz) else ports[(x, y, z)]["type"] if (x, y, z) in ports else "casing"
    im = Image.new("RGB", (W * S, H * S), (60, 66, 76))
    g = ImageDraw.Draw(im)
    f8, f7 = font(8), font(7)
    R = lambda x0, y0, x1, y1, c: g.rectangle([x0 * S, y0 * S, x1 * S - 1, y1 * S - 1], fill=c)
    T = lambda x, y, s, c, f=f8: g.text((x * S, (y - 1) * S), s, fill=c, font=f)

    def panel(x, y, ww, hh):
        R(x, y, x + ww, y + hh, DARK); R(x, y, x + ww - 1, y + hh - 1, LIGHT); R(x + 1, y + 1, x + ww - 1, y + hh - 1, PANEL)

    def inset(x, y, ww, hh):
        R(x, y, x + ww, y + hh, LIGHT); R(x, y, x + ww - 1, y + hh - 1, DARK); R(x + 1, y + 1, x + ww - 1, y + hh - 1, INSET)
    panel(0, 0, W, H)
    T(8, 7, "Machine plan", TEXT)
    inset(8, 20, LIST_W, len(ms) * ROW + 2)
    for i, x in enumerate(ms):
        y = 21 + i * ROW
        sel = x["id"] == mid
        if sel: R(9, y, 7 + LIST_W, y + ROW, ACCENT)
        T(13, y + 5, NAMES[x["id"]][:19] + (".." if len(NAMES[x["id"]]) > 19 else ""), (255, 255, 255) if sel else (184, 192, 204))
    # button
    R(8, 176, 8 + LIST_W, 196, DARK); R(8, 176, 7 + LIST_W, 195, (120, 128, 140)); R(9, 177, 7 + LIST_W, 195, (90, 98, 110))
    T(22, 182, "Rotate view (R)", (255, 255, 255))
    # grid
    gx, gy, GW, GH = 114, 22, 140, 112
    inset(gx - 1, gy - 1, GW + 2, GH + 2)
    cols, rows = (w, d) if rot % 2 == 0 else (d, w)
    cs = max(8, min(26, (GW - 8) // cols, (GH - 8) // rows))
    ox, oy = gx + (GW - cs * cols) // 2, gy + (GH - cs * rows) // 2

    def view(x, y):
        c, r, cc, rr = x, d - 1 - y, w, d
        for _ in range(rot):
            c, r = rr - 1 - r, c; cc, rr = rr, cc
        return c, r
    # example scan: first casing cell of the layer missing, last port wrong
    cells = [(x, y) for y in range(d) for x in range(w)]
    miss = {c for c in cells if kind(c[0], c[1], layer) == "casing"}
    miss = set(sorted(miss)[:2]); wrong = set(c for c in cells if kind(c[0], c[1], layer) == "fluid")
    for (x, y) in cells:
        c, r = view(x, y); px, py = ox + c * cs, oy + r * cs
        k = kind(x, y, layer); col = KIND[k]
        st = "wrong" if (x, y) in wrong else "missing" if (x, y) in miss else "ok"
        R(px, py, px + cs, py + cs, (12, 16, 21))
        R(px + 1, py + 1, px + cs - 1, py + cs - 1, tuple(v // 3 for v in col) if st == "missing" else col)
        oc = {"ok": (61, 190, 90), "missing": (210, 60, 50), "wrong": (232, 160, 32)}[st]
        g.rectangle([px * S, py * S, (px + cs) * S - 1, (py + cs) * S - 1], outline=oc, width=S)
        if st != "ok": g.rectangle([(px + 1) * S, (py + 1) * S, (px + cs - 1) * S - 1, (py + cs - 1) * S - 1], outline=oc, width=S)
        lab = LAB[k]
        if lab: T(px + cs // 2 - len(lab) * 2, py + cs // 2 - 3, lab, (255, 255, 255) if k == "controller" else (20, 24, 30))
    mw, mh = cs * cols, cs * rows
    fm = [(ox, oy + mh + 2, ox + mw, oy + mh + 4), (ox - 4, oy, ox - 2, oy + mh), (ox, oy - 4, ox + mw, oy - 2), (ox + mw + 2, oy, ox + mw + 4, oy + mh)][rot % 4]
    R(*fm, ACCENT)
    # slider
    sy = 142
    T(gx, sy, "Layer %d / %d (wheel)" % (layer + 1, h), TEXT)
    inset(gx, sy + 10, GW, 8)
    seg = GW // h
    for i in range(h):
        R(gx + i * seg + 1, sy + 12, gx + i * seg + seg - 1, sy + 16, ACCENT if i == layer else (74, 84, 97))
    allc = w * d * h
    T(8, 162, "Controller scanned: %d / %d in place, %d missing, %d wrong" % (allc - 3, allc, 2, 1), TEXT)
    # right column
    rx, ry, rw = 262, 20, W - 262 - 8
    inset(rx, ry, rw, H - 20 - 8 - 18)
    y = ry + 5
    T(rx + 5, y, "%d x %d x %d, %d blocks" % (w, d, h, allc), (230, 234, 240)); y += 11
    T(rx + 5, y, "Required blocks", (143, 163, 191)); y += 10
    for kname in ("casing", "controller", "fe", "item", "fluid", "net"):
        n = sum(1 for z in range(h) for yy in range(d) for x in range(w) if kind(x, yy, z) == kname)
        if not n: continue
        R(rx + 5, y + 1, rx + 11, y + 7, KIND[kname])
        T(rx + 15, y, "%dx" % n, (230, 234, 240)); T(rx + 45, y, KNAME[kname][:16], (184, 192, 204)); y += 10
    y += 3
    T(rx + 5, y, "Ports", (143, 163, 191)); y += 10
    for p in m["ports"]:
        R(rx + 5, y + 1, rx + 11, y + 7, KIND[p["type"]])
        T(rx + 15, y, "%s %s" % ({"in": "in", "out": "out", "both": "in/out"}[p["io"]], p["face"]), (184, 192, 204)); y += 10
    T(rx, H - 22, "Front = blue edge (view %d deg)" % (rot * 90), TEXT, f7)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    im.save(out)
    print("wrote", out)


if __name__ == "__main__":
    main()
