# Nordlogix Automation - robot range previews from the REAL geometry table (RobotParts, dumped by RobotPartsTest).
# usage: python3 tools/preview/robot_range.py <dump_dir> <out_dir>      (ASCII only; numpy + Pillow)
import os, sys, json, math
import numpy as np
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import gen_robots as G

LIGHTS = [np.array([0.2, 1.0, -0.7]), np.array([-0.2, 1.0, 0.7])]
LIGHTS = [v / np.linalg.norm(v) for v in LIGHTS]
FACES = [((0, 0, 1), [(0, 1, 1), (1, 1, 1), (1, 0, 1), (0, 0, 1)]), ((0, 0, -1), [(1, 1, 0), (0, 1, 0), (0, 0, 0), (1, 0, 0)]),
         ((1, 0, 0), [(1, 1, 1), (1, 1, 0), (1, 0, 0), (1, 0, 1)]), ((-1, 0, 0), [(0, 1, 0), (0, 1, 1), (0, 0, 1), (0, 0, 0)]),
         ((0, 1, 0), [(0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1)]), ((0, -1, 0), [(0, 0, 1), (1, 0, 1), (1, 0, 0), (0, 0, 0)])]


class Box:
    def __init__(self, c, h, R, col):
        self.c, self.h, self.R, self.col = np.array(c, float), np.array(h, float), np.array(R, float), np.array(col, float)


def aabb(p0, p1, col):
    p0, p1 = np.array(p0, float), np.array(p1, float)
    return Box((p0 + p1) / 2, (p1 - p0) / 2, np.eye(3), col)


def shade(n):
    s = sum(max(0.0, float(np.dot(n, L))) for L in LIGHTS)
    return 0.55 + 0.45 * min(1.0, s / 1.3)


def render(boxes, az, el, center, zoom, size, ss=2):
    W, H = size
    SW, SH = W * ss, H * ss
    a, e = math.radians(az), math.radians(el)
    d = np.array([math.sin(a) * math.cos(e), math.sin(e), math.cos(a) * math.cos(e)])
    r = np.cross([0, 1, 0], d)
    r /= np.linalg.norm(r)
    u = np.cross(d, r)
    zb = np.full((SH, SW), -1e18)
    t = np.linspace(0, 1, SH)[:, None, None]
    col = (np.array((214, 224, 236), float) * (1 - t) + np.array((236, 240, 246), float) * t) * np.ones((SH, SW, 3))
    sc = zoom * ss
    for b in boxes:
        for nrm, cor in FACES:
            nw = b.R @ np.array(nrm, float)
            if np.dot(nw, d) <= 1e-6:
                continue
            pts = []
            for (sx, sy, sz) in cor:
                lp = np.array([(1 if sx else -1) * b.h[0], (1 if sy else -1) * b.h[1], (1 if sz else -1) * b.h[2]])
                wp = b.R @ lp + b.c - center
                pts.append((SW / 2 + sc * np.dot(wp, r), SH / 2 - sc * np.dot(wp, u), np.dot(wp, d)))
            c = np.clip(b.col * shade(nw), 0, 255)
            for tri in ((0, 1, 2), (0, 2, 3)):
                p, q, w = (pts[i] for i in tri)
                x0, x1 = int(max(0, math.floor(min(p[0], q[0], w[0])))), int(min(SW - 1, math.ceil(max(p[0], q[0], w[0]))))
                y0, y1 = int(max(0, math.floor(min(p[1], q[1], w[1])))), int(min(SH - 1, math.ceil(max(p[1], q[1], w[1]))))
                if x1 < x0 or y1 < y0:
                    continue
                den = (q[1] - w[1]) * (p[0] - w[0]) + (w[0] - q[0]) * (p[1] - w[1])
                if abs(den) < 1e-9:
                    continue
                xs, ys = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
                l1 = ((q[1] - w[1]) * (xs - w[0]) + (w[0] - q[0]) * (ys - w[1])) / den
                l2 = ((w[1] - p[1]) * (xs - w[0]) + (p[0] - w[0]) * (ys - w[1])) / den
                l3 = 1 - l1 - l2
                m = (l1 >= -1e-6) & (l2 >= -1e-6) & (l3 >= -1e-6)
                z = l1 * p[2] + l2 * q[2] + l3 * w[2]
                sub = zb[y0:y1 + 1, x0:x1 + 1]
                m &= z > sub
                sub[m] = z[m]
                col[y0:y1 + 1, x0:x1 + 1][m] = c
    img = col.reshape(H, ss, W, ss, 3).mean(axis=(1, 3))
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))


def robot_boxes(dump, pose, ox=0.0):
    s = dump["scale"]
    fam = G.FAMILY[dump["family"]]
    pal = G.PALETTES[fam]
    out = []
    plinth, colm = G.BASES[dump["model"]]
    tilec = {"ind": (150, 164, 180), "cobot": (196, 204, 212), "generic": (150, 164, 180)}[fam]
    for (bx, col) in ((plinth, tilec), (colm, tilec)):
        out.append(aabb((bx[0] - 8 + ox, bx[1], bx[2] - 8), (bx[3] - 8 + ox, bx[4], bx[5] - 8), col))
    out.append(aabb((plinth[0] - 8 + ox, 0, plinth[2] - 8), (plinth[3] - 8 + ox, 1.0, plinth[5] - 8), (244, 200, 40) if fam != "cobot" else pal[4]))
    for b in dump["poses"][pose]:
        c = np.array(b["c"]) * s
        c[0] += ox
        out.append(Box(c, np.array(b["h"]) * s, b["r"], pal[b["s"]]))
    return out


def scene(dump, pose):
    s = dump["scale"]
    P = 16.0
    out = [aabb((-96, -4, -96), (96 + 96 * 0, 0, 96), (132, 136, 140))]
    reach = 2 * s * P
    if pose == "chest":
        out.append(aabb((reach - 8, 0, -8), (reach + 8, 16, 8), (168, 118, 60)))
    if pose == "up":
        top = min(3 * s, dump.get("above", 3 * s)) * P
        out.append(aabb((reach - 8, top, -8), (reach + 8, top + 16, 8), (168, 118, 60)))
        for dz in (-6, 6):
            out.append(aabb((reach - 3, 0, dz - 3), (reach + 3, top, dz + 3), (120, 120, 118)))
    if pose == "furnace":
        fx = (2 * s - 0.5) * P
        out.append(aabb((fx, 0, s * P - 8), (fx + 16, 16, s * P + 8), (118, 118, 116)))
    return out


def label(im, text):
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, im.width, 26], fill=(18, 22, 28))
    d.text((8, 5), text, fill=(240, 240, 240), font=ImageFont.load_default())
    return im


def main(dump_dir, out_dir):
    os.makedirs(out_dir, exist_ok=True)
    order = ["ra_3", "ra_6", "ra_12", "cx_3", "cx_6", "ga_8"]
    dumps = {m: json.load(open(os.path.join(dump_dir, m + ".json"))) for m in order}
    names = {"ra_3": "RA-3 compact", "ra_6": "RA-6", "ra_12": "RA-12", "cx_3": "CX-3 cobot", "cx_6": "CX-6 cobot", "ga_8": "GA-8 general"}
    TW, TH = 380, 440
    sheet = Image.new("RGB", (TW * 4, TH * 6 + 0), (18, 22, 28))
    for r, m in enumerate(order):
        d = dumps[m]
        s = d["scale"]
        for c, pose in enumerate(("home", "chest", "up", "furnace")):
            boxes = robot_boxes(d, pose) + scene(d, pose)
            im = render(boxes, 205, 22, (14 * s, 36 * s, 0), min(5.2, 6.4 / max(s, 1.0)) if s >= 1 else 6.8, (TW, TH))
            sheet.paste(label(im, "%s: %s" % (names[m], pose)), (c * TW, r * TH))
            if pose == "home":
                im.save(os.path.join(out_dir, "%s_home.png" % m))
        print(m)
    sheet.save(os.path.join(out_dir, "range_sheet.jpg"), quality=88)
    # line up, home pose, with a 2 block player outline
    boxes = []
    x = -160
    for m in order:
        s = dumps[m]["scale"]
        boxes += robot_boxes(dumps[m], "home", ox=x)
        x += 60 + 20 * s
    boxes.append(aabb((-400, -4, -300), (400, 0, 300), (132, 136, 140)))
    pl = [aabb((x0, 0, -2.4), (x0 + 4.8, 11.5, 2.4), (60, 70, 160)) for x0 in (-200, -195.2)]
    pl += [aabb((-200, 11.5, -2.4), (-190.4, 23, 2.4), (70, 190, 190)), aabb((-199, 23, -4), (-191, 31, 4), (200, 160, 120))]
    im = render(boxes + pl, 200, 14, (-10, 62, 0), 2.5, (1900, 900), ss=2)
    im.save(os.path.join(out_dir, "range_lineup.png"))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
