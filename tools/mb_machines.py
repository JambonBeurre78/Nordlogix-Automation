# Nordlogix machining machines as multiblocks (concept preview, boxes only, nothing in a mod). ASCII only.
# Machine definitions (boxes in px) of the machining multiblocks, imported by gen_manufacturing.py; run alone it draws the concept sheet.
# usage: python3 mb_machines.py [outdir]
# Units: 1 px = 1/16 block. u = left->right seen from the front, d = depth from the front (0 = front), h = height.
import sys, os, math
from PIL import Image, ImageDraw, ImageFont
OUT = None  # set by main()
# palette of gen_manufacturing.py (PAL) + the preview palette of tools/concepts/mfg/mfg.py
WHITE = (232, 236, 240); BLUE = (84, 104, 130); DARK = (48, 54, 62); STEEL = (122, 128, 136); YEL = (244, 196, 36)
GREEN = (84, 220, 110); RED = (210, 60, 50); PLAS = (240, 130, 40); COPPER = (196, 120, 70); GLASS = (150, 190, 220)
LSTEEL = (190, 196, 204); BLACK = (24, 24, 28); LGREY = (186, 190, 195); SCREEN = (24, 44, 34)
BG1 = (28, 34, 44); BG2 = (52, 62, 78)
# port plates (kind -> colour, label)
PORTS = {"FE": ((244, 196, 36), "FE power"), "ITEM": ((60, 120, 220), "Item"), "FLUID": ((50, 190, 200), "Fluid / gas"),
         "NET": ((236, 236, 236), "Network (ME + FieldNet)")}


def shade(c, f): return tuple(max(0, min(255, int(v * f))) for v in c)


class M:
    """One machine: boxes in px, W x D x H blocks. Mirror = rear view."""
    def __init__(self, key, name, W, D, H):
        self.key, self.name, self.W, self.D, self.H = key, name, W, D, H
        self.bx = []          # (u0,d0,h0,u1,d1,h1,colour,glass)
        self.ports = []       # (kind, role, face, cx, cd, ch)
        self.ctrl = None
        self.mir = False

    def g(self, u0, d0, h0, u1, d1, h1, c, gl=False):
        if self.mir: u0, u1 = self.W - u1, self.W - u0
        self.bx.append((u0, d0, h0, u1, d1, h1, c, gl))
    def glass(self, u0, d0, h0, u1, d1, h1): self.g(u0, d0, h0, u1, d1, h1, GLASS, True)
    def port(self, kind, role, face, cx, cd, ch):
        if self.mir:
            cx = self.W // 16 - 1 - cx; face = {"left": "right", "right": "left"}.get(face, face)
        self.ports.append((kind, role, face, cx, cd, ch))

    def disc(self, ax, c1, c2, r, a0, a1, col):
        """Chunky round part (octagon from two crossed boxes). ax = axis of the disc: 'h' vertical, 'd' along depth, 'u' along width."""
        for k in (1, 0):
            if ax == "h": self.g(c1 - r + k, c2 - r + (1 - k), a0, c1 + r - k, c2 + r - (1 - k), a1, col)
            if ax == "d": self.g(c1 - r + k, a0, c2 - r + (1 - k), c1 + r - k, a1, c2 + r - (1 - k), col)
            if ax == "u": self.g(a0, c1 - r + k, c2 - r + (1 - k), a1, c1 + r - k, c2 + r - (1 - k), col)

    def stack_light(self, u, d, h):
        self.g(u, d, h, u + 1, d + 1, h + 3, STEEL)
        self.g(u - 1, d - 1, h + 3, u + 2, d + 2, h + 5, GREEN)
        self.g(u - 1, d - 1, h + 5, u + 2, d + 2, h + 7, YEL)
        self.g(u - 1, d - 1, h + 7, u + 2, d + 2, h + 9, RED)

    def hmi(self, u0, u1, h0, h1, d=0, estop=True):
        """Front operator panel on the face d: bezel, screen, key row, LEDs, e-stop (yellow ring + red button)."""
        self.g(u0, d - 1, h0, u1, d, h1, DARK)
        self.g(u0 + 1, d - 2, h0 + 4, u1 - 1, d - 1, h1 - 1, SCREEN)
        self.g(u0 + 2, d - 2, h0 + 5, u0 + 4, d - 1, h0 + 6, GREEN)
        for i in range(0, max(1, (u1 - u0 - 2) // 3)):
            self.g(u0 + 1 + 3 * i, d - 2, h0 + 1, u0 + 3 + 3 * i, d - 1, h0 + 3, LGREY)
        if estop:
            self.g(u1 - 4, d - 2, h1 - 4, u1 - 1, d - 1, h1 - 1, YEL)
            self.g(u1 - 3, d - 3, h1 - 3, u1 - 2, d - 2, h1 - 2, RED)

    def cabinet(self, u0, u1, d0, d1, h0, h1, hmi_h=None):
        self.g(u0, d0, h0, u1, d1, h1, BLUE)
        self.g(u0, d0, h1 - 1, u1, d1, h1, WHITE)
        self.g(u0 + 1, d0 - 1, h0 + 1, u1 - 1, d0, h1 - 2, WHITE)       # door
        self.g(u1 - 3, d0 - 2, h0 + 8, u1 - 2, d0 - 1, h0 + 14, DARK)   # handle
        self.g(u0 + 3, d0 - 1, h0 + 1, u1 - 3, d0, h0 + 3, DARK)        # vent grille
        hh = hmi_h if hmi_h is not None else h1 - 14
        self.hmi(u0 + 2, u1 - 2, hh, hh + 11, d0 - 1)

    def base(self, h=3):
        self.g(0, 0, 0, self.W, self.D, h, DARK)

    # ------------------------------------------------------------------ render
    def render(self, path, back=False, size=(800, 600)):
        Wp, Hp = size
        boxes = []
        for (u0, d0, h0, u1, d1, h1, c, gl) in self.bx:
            if back: x0, x1, y0, y1 = u0, u1, d0, d1
            else: x0, x1, y0, y1 = self.W - u1, self.W - u0, self.D - d1, self.D - d0
            boxes.append((x0 / 16., y0 / 16., h0 / 16., x1 / 16., y1 / 16., h1 / 16., c, gl))
        for kind, role, face, cx, cd, ch in self.ports:
            c = PORTS[kind][0]
            uc, dc, hc = cx * 16 + 8, cd * 16 + 8, ch * 16 + 8
            if face == "front": b = (uc - 3, -1, hc - 3, uc + 3, 0, hc + 3)
            elif face == "back": b = (uc - 3, self.D, hc - 3, uc + 3, self.D + 1, hc + 3)
            elif face == "left": b = (-1, dc - 3, hc - 3, 0, dc + 3, hc + 3)
            elif face == "right": b = (self.W, dc - 3, hc - 3, self.W + 1, dc + 3, hc + 3)
            elif face == "top": b = (uc - 3, dc - 3, self.H * 16, uc + 3, dc + 3, self.H * 16 + 1)
            self.bx2 = getattr(self, "bx2", [])
            u0, d0, h0, u1, d1, h1 = b
            if back: x0, x1, y0, y1 = u0, u1, d0, d1
            else: x0, x1, y0, y1 = self.W - u1, self.W - u0, self.D - d1, self.D - d0
            boxes.append((x0 / 16., y0 / 16., h0 / 16., x1 / 16., y1 / 16., h1 / 16., c, False))
        S = 10.0; ox = oy = 0.0
        def p(x, y, z): return (Wp / 2 + (x - y) * S * 0.866 + ox, Hp * 0.62 + (x + y) * S * 0.5 - z * S + oy)
        W_, D_, H_ = self.W / 16., self.D / 16., self.H
        corners = [(x, y, z) for b in boxes for x in (b[0], b[3]) for y in (b[1], b[4]) for z in (b[2], b[5])]
        pts = [p(*c) for c in corners]
        k = min((Wp - 60) / (max(q[0] for q in pts) - min(q[0] for q in pts)), (Hp - 120) / (max(q[1] for q in pts) - min(q[1] for q in pts)))
        S = 10.0 * k
        pts = [p(*c) for c in corners]
        ox = Wp / 2 - (min(q[0] for q in pts) + max(q[0] for q in pts)) / 2
        oy = Hp / 2 + 18 - (min(q[1] for q in pts) + max(q[1] for q in pts)) / 2
        im = Image.new("RGB", (Wp, Hp)); d = ImageDraw.Draw(im)
        for y in range(Hp):
            t = y / Hp; d.line([(0, y), (Wp, y)], fill=tuple(int(BG1[i] * (1 - t) + BG2[i] * t) for i in range(3)))
        # floor: footprint cells
        d.polygon([p(-.05, -.05, 0), p(W_ + .05, -.05, 0), p(W_ + .05, D_ + .05, 0), p(-.05, D_ + .05, 0)], fill=(40, 48, 60))
        for i in range(0, self.W // 16 + 1):
            d.line([p(i, 0, 0), p(i, D_, 0)], fill=(80, 94, 114))
        for j in range(0, self.D // 16 + 1):
            d.line([p(0, j, 0), p(W_, j, 0)], fill=(80, 94, 114))
        for (x0, y0, z0, x1, y1, z1, c, gl) in sorted(boxes, key=lambda q: q[0] + q[3] + q[1] + q[4] + q[2] + q[5]):
            top = [p(x0, y0, z1), p(x1, y0, z1), p(x1, y1, z1), p(x0, y1, z1)]
            xf = [p(x1, y0, z1), p(x1, y1, z1), p(x1, y1, z0), p(x1, y0, z0)]
            yf = [p(x0, y1, z1), p(x1, y1, z1), p(x1, y1, z0), p(x0, y1, z0)]
            if gl:
                lay = Image.new("RGBA", (Wp, Hp), (0, 0, 0, 0)); dl = ImageDraw.Draw(lay)
                for poly, f in ((yf, 0.85), (xf, 0.7), (top, 1.0)):
                    dl.polygon(poly, fill=shade(c, f) + (84,), outline=shade(c, 1.1) + (170,))
                im = Image.alpha_composite(im.convert("RGBA"), lay).convert("RGB"); d = ImageDraw.Draw(im)
            else:
                for poly, f in ((yf, 0.72), (xf, 0.55), (top, 1.0)):
                    col = shade(c, f); d.polygon(poly, fill=col, outline=shade(col, 0.6))
        f = ImageFont.load_default()
        d.rectangle([0, 0, Wp, 26], fill=(18, 22, 30))
        d.text((10, 8), "%s   %d x %d x %d blocks%s" % (self.name, self.W // 16, self.D // 16, self.H, "   (rear view)" if back else ""), fill=(230, 236, 244), font=f)
        im.save(path)
        return im


# =============================================================== the machines
MACH = []


def new(key, name, W, D, H):
    m = M(key, name, W * 16, D * 16, H); MACH.append(m); return m


# ---- 1. vertical machining centre 3 x 2 x 3
def vmc():
    m = new("vmc", "Vertical machining centre", 3, 2, 3)
    m.base()
    # enclosure: panels around a window, left side window too
    m.g(0, 0, 3, 32, 2, 8, WHITE); m.g(0, 0, 26, 32, 2, 30, WHITE); m.g(0, 0, 8, 4, 2, 26, WHITE); m.g(28, 0, 8, 32, 2, 26, WHITE)
    m.glass(4, 0, 8, 28, 1, 26)
    m.g(3, -1, 7, 29, 0, 8, DARK); m.g(3, -1, 26, 29, 0, 27, DARK); m.g(3, -1, 8, 4, 0, 26, DARK); m.g(28, -1, 8, 29, 0, 26, DARK)  # door frame
    m.g(26, -2, 12, 27, -1, 22, DARK)                                                       # handle
    m.g(0, 0, 3, 2, 32, 8, WHITE); m.g(0, 0, 26, 2, 32, 30, WHITE); m.g(0, 0, 8, 2, 6, 26, WHITE); m.g(0, 24, 8, 2, 32, 26, WHITE)
    m.glass(0, 6, 8, 1, 24, 26)
    m.g(0, 30, 3, 32, 32, 30, WHITE)                                                         # back wall
    m.g(0, 0, 30, 32, 12, 32, BLUE)                                                          # front roof
    # table, vise, workpiece
    m.g(6, 8, 3, 26, 26, 9, DARK); m.g(8, 10, 9, 24, 24, 11, STEEL)
    for dd in (12, 16, 20): m.g(8, dd, 11, 24, dd + 1, 12, BLACK)
    m.g(12, 14, 12, 20, 20, 15, LSTEEL); m.g(14, 15, 15, 18, 19, 18, STEEL)
    # column + head hood (rear), spindle, tool
    m.g(6, 24, 3, 26, 30, 30, BLUE)
    m.g(4, 12, 30, 28, 32, 44, BLUE); m.g(5, 13, 31, 27, 14, 43, WHITE)
    m.g(10, 14, 22, 22, 26, 30, WHITE); m.g(11, 15, 21, 21, 25, 22, DARK)
    m.g(14, 18, 18, 18, 22, 21, STEEL); m.g(15, 19, 12, 17, 21, 18, LSTEEL)
    m.g(12, 18, 44, 20, 26, 48, DARK)
    # tool changer carousel on the roof (disc + pockets)
    m.disc("h", 8, 7, 5, 32, 35, LSTEEL)
    for (a, b) in ((14, 7), (12, 11), (12, 3), (8, 12), (8, 2), (3, 11), (3, 3), (2, 7)):
        m.g(a - 1, b - 1, 32, a + 1, b + 1, 36, STEEL); m.g(a - 1, b - 1, 36, a + 1, b + 1, 37, YEL)
    m.g(7, 6, 35, 9, 8, 38, DARK)
    # control cabinet column on the right
    m.g(32, 2, 3, 48, 30, 36, BLUE); m.g(32, 2, 35, 48, 30, 36, WHITE)
    m.g(33, 1, 4, 47, 2, 20, WHITE); m.g(43, 0, 10, 44, 1, 16, DARK); m.g(35, 1, 4, 41, 2, 6, DARK)
    m.g(34, -1, 20, 46, 2, 22, DARK)                                                          # pendant arm
    m.hmi(35, 47, 22, 34, -1)
    m.stack_light(44, 16, 36)
    m.ports += [("ITEM", "Item in / out (workpiece pallet, door tray)", "front", 0, 0, 0), ("FLUID", "Coolant in / out", "left", 0, 1, 0),
                ("FE", "Power", "back", 2, 1, 0), ("NET", "Network", "back", 2, 1, 1)]
    m.ctrl = (2, 0, 1)
    m.cells = {"enclosure + table": "x 0..1, y 0..2, z 0..1", "spindle hood / head": "x 0..1, y 1, z 2", "tool changer": "x 0, y 0, z 2",
               "control cabinet": "x 2, y 0..1, z 0..2"}
    m.note = "Spindle head + carousel tool changer on top; control cabinet with pendant HMI on the right."


# ---- 2. CNC turning centre 3 x 2 x 2
def lathe():
    m = new("turning", "CNC turning centre", 3, 2, 2)
    m.base()
    m.g(0, 0, 3, 34, 2, 8, WHITE); m.g(0, 0, 26, 34, 2, 30, WHITE); m.g(0, 0, 8, 4, 2, 26, WHITE); m.g(30, 0, 8, 34, 2, 26, WHITE)
    m.glass(4, 0, 8, 30, 1, 26)
    m.g(3, -1, 7, 31, 0, 8, DARK); m.g(3, -1, 26, 31, 0, 27, DARK); m.g(3, -1, 8, 4, 0, 26, DARK); m.g(30, -1, 8, 31, 0, 26, DARK)
    m.g(28, -2, 12, 29, -1, 22, DARK)
    m.g(0, 0, 3, 2, 32, 8, WHITE); m.g(0, 0, 26, 2, 32, 30, WHITE); m.g(0, 0, 8, 2, 6, 26, WHITE); m.g(0, 26, 8, 2, 32, 26, WHITE)
    m.glass(0, 6, 8, 1, 26, 26)
    m.g(0, 30, 3, 34, 32, 30, WHITE); m.g(0, 0, 30, 34, 32, 32, BLUE)
    # bed + headstock + chuck + bar
    m.g(2, 8, 3, 32, 28, 8, DARK); m.g(2, 6, 8, 14, 26, 24, BLUE); m.g(3, 7, 24, 13, 25, 25, WHITE)
    m.disc("u", 17, 15, 5, 14, 17, STEEL)
    for (dd, hh) in ((17, 20), (12, 12), (22, 12)): m.g(17, dd - 1, hh - 1 + (1 if hh == 20 else 0), 19, dd + 1, hh + 1 + (1 if hh == 20 else 0), DARK)
    m.g(19, 16, 14, 30, 18, 16, LSTEEL)
    # turret with tools
    m.g(22, 10, 8, 32, 26, 11, STEEL); m.g(24, 12, 11, 31, 22, 19, DARK)
    m.g(20, 16, 13, 24, 19, 15, LSTEEL); m.g(26, 16, 19, 29, 19, 22, STEEL); m.g(26, 9, 12, 29, 12, 15, STEEL); m.g(26, 22, 12, 29, 25, 15, STEEL)
    m.g(21, 15, 13, 22, 16, 15, YEL)
    m.g(10, 26, 3, 34, 31, 6, STEEL)                                                         # chip trough
    # control cabinet
    m.cabinet(34, 48, 2, 30, 3, 26, hmi_h=10)
    m.stack_light(45, 14, 26)
    m.ports += [("ITEM", "Item in (bar stock / blanks)", "left", 0, 0, 1), ("ITEM", "Item out (finished parts chute)", "front", 1, 0, 0),
                ("FLUID", "Coolant in", "back", 0, 1, 0), ("FE", "Power", "back", 2, 1, 0), ("NET", "Network", "back", 2, 1, 1)]
    m.ctrl = (2, 0, 0)
    m.cells = {"enclosure (door, headstock, turret)": "x 0..1, y 0..1, z 0..1", "control cabinet": "x 2, y 0..1, z 0..1"}
    m.note = "Chuck + bar on the left, tool turret on the right behind the door window, chip trough at the rear."


# ---- 3. fibre laser cutter 3 x 3 x 2
def laser():
    m = new("laser", "Fibre laser cutter", 3, 3, 2)
    m.base()
    for (a, b) in ((2, 4), (30, 4), (2, 34), (30, 34)): m.g(a, b, 3, a + 4, b + 4, 10, BLUE)    # table legs
    m.g(2, 4, 10, 34, 38, 12, STEEL)
    for i in range(0, 32, 4): m.g(3 + i, 5, 12, 5 + i, 37, 13, DARK)                          # slats
    m.g(5, 9, 13, 31, 33, 14, LSTEEL)                                                         # sheet
    # gantry
    m.g(0, 4, 12, 3, 38, 18, BLUE); m.g(33, 4, 12, 36, 38, 18, BLUE)                           # side rails
    m.g(0, 18, 18, 36, 26, 23, BLUE); m.g(0, 18, 23, 36, 26, 24, WHITE)
    m.g(13, 15, 16, 23, 29, 24, WHITE); m.g(16, 19, 13, 20, 23, 16, STEEL); m.g(17, 20, 12, 19, 22, 13, COPPER); m.g(15, 14, 20, 21, 15, 22, YEL)
    # enclosure frame + glass
    for (a, b) in ((0, 0), (34, 0), (0, 38), (34, 38)): m.g(a, b, 3, a + 2, b + 2, 30, DARK)
    m.g(0, 0, 28, 36, 2, 30, DARK); m.g(0, 38, 28, 36, 40, 30, DARK); m.g(0, 0, 28, 2, 40, 30, DARK); m.g(34, 0, 28, 36, 40, 30, DARK)
    m.g(2, 0, 3, 34, 2, 8, WHITE)
    m.glass(2, 0, 8, 34, 1, 28); m.glass(0, 2, 8, 1, 38, 28); m.glass(2, 2, 29, 34, 38, 30)
    m.g(2, 38, 3, 34, 40, 28, WHITE)
    m.g(34, 2, 3, 36, 38, 8, WHITE); m.glass(35, 2, 8, 36, 38, 28)
    # laser source / extraction cabinet behind
    m.g(0, 40, 3, 36, 48, 30, WHITE); m.g(0, 40, 29, 36, 48, 30, BLUE); m.g(4, 39, 8, 18, 40, 22, DARK)
    for i in range(4): m.g(22, 39, 8 + 3 * i, 32, 40, 9 + 3 * i, DARK)
    # right column: control cabinet (front) + chiller (rear)
    m.cabinet(36, 48, 2, 16, 3, 32, hmi_h=16)
    m.g(36, 18, 3, 48, 46, 20, BLUE); m.g(36, 18, 19, 48, 46, 20, WHITE); m.g(37, 17, 5, 47, 18, 15, DARK)
    for i in range(4): m.g(38, 17, 6 + 3 * i, 46, 18, 7 + 3 * i, STEEL)
    m.stack_light(41, 8, 32 - 9 if False else 23) if False else None
    m.g(46, 4, 32, 47, 5, 32, STEEL)
    m.ports += [("ITEM", "Item in (sheet stock, front table door)", "front", 1, 0, 0), ("ITEM", "Item out (cut parts + skeleton)", "front", 0, 0, 0),
                ("FLUID", "Assist gas in (N2 / O2)", "back", 1, 2, 0), ("FLUID", "Chiller coolant in / out", "right", 2, 2, 0),
                ("FE", "Power", "back", 2, 2, 1), ("NET", "Network", "right", 2, 0, 1)]
    m.ctrl = (2, 0, 0)
    m.cells = {"cutting enclosure (glass, table, gantry)": "x 0..1, y 0..1, z 0..1", "laser source / extraction": "x 0..1, y 2, z 0..1",
               "control cabinet": "x 2, y 0, z 0..1", "chiller": "x 2, y 1..2, z 0"}
    m.note = "Slat table with sheet under a travelling bridge + head; glass safety enclosure; chiller beside the control cabinet."


# ---- 4. FDM printer 3 x 2 x 2
def fdm():
    m = new("fdm", "FDM printer (enclosed)", 3, 2, 2)
    m.base()
    for (a, b) in ((0, 0), (30, 0), (0, 30), (30, 30)): m.g(a, b, 3, a + 2, b + 2, 32, BLUE)
    m.g(0, 0, 30, 32, 2, 32, BLUE); m.g(0, 30, 30, 32, 32, 32, BLUE); m.g(0, 0, 30, 2, 32, 32, BLUE); m.g(30, 0, 30, 32, 32, 32, BLUE)
    m.g(2, 0, 3, 30, 2, 7, WHITE); m.g(2, 30, 3, 30, 32, 30, WHITE); m.g(0, 2, 3, 2, 30, 7, WHITE)
    m.glass(2, 0, 7, 30, 1, 30); m.glass(0, 2, 7, 1, 30, 30); m.glass(2, 2, 31, 30, 30, 32)
    m.g(28, -1, 12, 29, 0, 24, DARK)
    # bed, plate, part
    m.g(4, 4, 7, 6, 28, 29, LSTEEL)                                                           # z lead screws
    m.g(6, 6, 8, 26, 26, 10, STEEL); m.g(7, 7, 10, 25, 25, 11, BLACK)
    m.g(11, 11, 11, 21, 21, 14, PLAS); m.g(12, 12, 14, 20, 20, 17, PLAS); m.g(14, 14, 17, 18, 18, 18, PLAS)
    # gantry
    m.g(3, 4, 22, 5, 28, 24, LSTEEL); m.g(27, 4, 22, 29, 28, 24, LSTEEL); m.g(3, 14, 22, 29, 17, 24, STEEL)
    m.g(13, 11, 20, 20, 20, 26, WHITE); m.g(15, 14, 17, 18, 17, 20, COPPER); m.g(14, 10, 22, 19, 11, 25, YEL)
    # electronics + filament module
    m.g(32, 2, 3, 48, 30, 22, BLUE); m.g(32, 2, 21, 48, 30, 22, WHITE)
    m.g(33, 1, 4, 47, 2, 20, WHITE); m.g(43, 0, 10, 44, 1, 16, DARK)
    m.hmi(35, 46, 8, 19, 0)
    m.g(34, 8, 22, 46, 24, 23, DARK)                                                          # spool flange (lower)
    m.g(37, 11, 23, 43, 21, 29, PLAS); m.g(38, 12, 23, 42, 20, 30, PLAS)                      # filament wound
    m.g(36, 10, 29, 44, 22, 30, DARK); m.g(39, 15, 22, 41, 17, 32, STEEL)                     # flange + axle
    m.stack_light(34, 4, 22) if False else None
    m.ports += [("ITEM", "Item in (filament spools)", "back", 2, 1, 1), ("ITEM", "Item out (finished prints, door tray)", "front", 0, 0, 0),
                ("FE", "Power", "back", 2, 1, 0), ("NET", "Network", "back", 1, 1, 0)]
    m.ctrl = (2, 0, 0)
    m.cells = {"build chamber (glass, bed, gantry)": "x 0..1, y 0..1, z 0..1", "electronics + filament dry box": "x 2, y 0..1, z 0..1"}
    m.note = "2 x 2 x 2 heated glass chamber, cartesian gantry, spool on top of the electronics column."


# ---- 5. metal SLS 3 x 2 x 2
def sls():
    m = new("sls", "Metal SLS printer", 3, 2, 2)
    m.base()
    m.g(0, 0, 3, 30, 2, 8, WHITE); m.g(0, 0, 24, 30, 2, 30, WHITE); m.g(0, 0, 8, 3, 2, 24, WHITE); m.g(27, 0, 8, 30, 2, 24, WHITE)
    m.glass(3, 0, 8, 27, 1, 24)
    m.g(2, -1, 7, 28, 0, 8, DARK); m.g(2, -1, 24, 28, 0, 25, DARK); m.g(2, -1, 8, 3, 0, 24, DARK); m.g(27, -1, 8, 28, 0, 24, DARK)
    m.g(25, -2, 12, 26, -1, 20, DARK)
    m.g(0, 0, 3, 2, 32, 8, WHITE); m.g(0, 0, 24, 2, 32, 30, WHITE); m.g(0, 0, 8, 2, 6, 24, WHITE); m.g(0, 26, 8, 2, 32, 24, WHITE)
    m.glass(0, 6, 8, 1, 26, 24)
    m.g(0, 30, 3, 30, 32, 30, WHITE); m.g(0, 0, 30, 30, 32, 32, BLUE)
    # powder bed: table, feed pistons (powder heaps), build platform with part, rails + recoater
    m.g(2, 4, 3, 28, 28, 11, DARK); m.g(2, 4, 11, 28, 28, 13, STEEL)
    m.g(3, 9, 13, 8, 21, 15, LGREY); m.g(22, 9, 13, 27, 21, 15, LGREY)
    m.g(9, 8, 13, 21, 22, 14, BLACK); m.g(11, 10, 14, 19, 20, 15, LGREY); m.g(13, 12, 15, 17, 18, 18, STEEL)
    m.g(2, 4, 13, 28, 6, 16, LSTEEL); m.g(2, 26, 13, 28, 28, 16, LSTEEL)
    m.g(8, 5, 14, 11, 27, 17, DARK); m.g(8, 5, 17, 11, 27, 18, YEL)
    # scanner head + laser source on the roof
    m.g(10, 10, 32, 20, 20, 36, BLUE); m.g(11, 11, 36, 19, 19, 38, WHITE); m.g(12, 12, 24, 18, 18, 30, DARK); m.g(13, 13, 23, 17, 17, 24, LSTEEL)
    m.g(14, 14, 30, 16, 16, 32, DARK)
    # control cabinet (front) + argon rack (rear)
    m.cabinet(30, 48, 2, 16, 3, 24, hmi_h=8)
    m.g(30, 18, 3, 48, 30, 5, DARK)
    for (a, b) in ((31, 19), (40, 19)):
        m.disc("h", a + 4, b + 5, 4, 5, 22, LSTEEL)
        m.disc("h", a + 4, b + 5, 4, 22, 27, GREEN)
        m.g(a + 3, b + 4, 27, a + 5, b + 6, 31, COPPER)
    m.g(30, 17, 14, 48, 19, 16, DARK)                                                         # chain bar
    m.ports += [("ITEM", "Item in (powder)", "top", 0, 0, 1), ("ITEM", "Item out (parts + recovered powder)", "front", 1, 0, 0),
                ("FLUID", "Argon in", "back", 2, 1, 0), ("FE", "Power", "back", 2, 1, 1), ("NET", "Network", "right", 2, 0, 1)]
    m.ctrl = (2, 0, 0)
    m.cells = {"process chamber (window, powder bed, recoater)": "x 0..1, y 0..1, z 0..1", "scanner head": "top of x 0, y 0, z 1",
               "control cabinet": "x 2, y 0, z 0..1", "argon rack (2 bottles)": "x 2, y 1, z 0..1"}
    m.note = "Powder bed with two feed heaps and a recoater on rails, scanner above, argon bottles in the rear half of the right column."


# ---- 6. press brake 3 x 2 x 2
def brake():
    m = new("brake", "CNC press brake", 3, 2, 2)
    m.base()
    for (a, b) in ((0, 6), (42, 6)):                                                          # C frames (throat open to the front)
        m.g(a, b, 3, a + 6, b + 24, 12, BLUE); m.g(a, b + 16, 3, a + 6, b + 24, 30, BLUE); m.g(a, b, 20, a + 6, b + 24, 30, BLUE)
        m.g(a + (0 if a == 0 else 5), b, 20, a + (1 if a == 0 else 6), b + 24, 30, WHITE)
    m.g(6, 8, 10, 42, 22, 16, STEEL); m.g(8, 9, 16, 40, 12, 20, LSTEEL); m.g(8, 14, 16, 40, 17, 20, LSTEEL)   # bed + V die
    m.g(6, 6, 24, 42, 22, 30, BLUE); m.g(6, 6, 29, 42, 22, 30, WHITE)                          # ram beam
    m.g(8, 11, 21, 40, 13, 24, STEEL); m.g(8, 11, 20, 40, 13, 21, LSTEEL)                      # punch
    m.g(14, 6, 20, 34, 16, 21, LSTEEL)                                                        # sheet (being bent)
    m.g(10, 10, 30, 16, 16, 32, DARK); m.g(32, 10, 30, 38, 16, 32, DARK)                      # hydraulic cylinders
    m.g(6, 20, 14, 42, 22, 16, DARK); m.g(12, 17, 16, 14, 20, 18, YEL); m.g(34, 17, 16, 36, 20, 18, YEL)   # back gauge
    m.g(6, 0, 6, 8, 2, 28, YEL); m.g(40, 0, 6, 42, 2, 28, YEL)                                # light curtain posts
    m.g(7, 0, 8, 8, 1, 26, DARK); m.g(40, 0, 8, 41, 1, 26, DARK)
    m.g(16, 2, 3, 26, 8, 6, DARK); m.g(17, 3, 6, 25, 7, 7, YEL)                               # foot pedal
    m.g(14, 24, 3, 36, 32, 14, WHITE); m.g(18, 26, 14, 24, 30, 18, DARK); m.g(14, 23, 6, 36, 24, 7, DARK)   # hydraulic power pack
    m.cabinet(36, 48, 0, 6, 3, 26, hmi_h=8) if False else None
    m.g(36, 0, 3, 48, 6, 26, BLUE); m.g(36, 0, 25, 48, 6, 26, WHITE); m.hmi(38, 47, 10, 21, 0)
    m.g(38, -2, 6, 40, 0, 9, DARK)
    m.ports += [("ITEM", "Item in (sheet blanks, left of the bed)", "left", 0, 1, 0), ("ITEM", "Item out (bent parts)", "front", 1, 0, 0),
                ("FLUID", "Hydraulic oil (optional top-up)", "back", 1, 1, 0), ("FE", "Power", "back", 2, 1, 0), ("NET", "Network", "right", 2, 0, 1)]
    m.ctrl = (2, 0, 0)
    m.cells = {"frame, bed, ram, back gauge": "x 0..2, y 1, z 0..1 (+ y 0 behind the light curtain)", "hydraulic power pack": "x 1, y 1, z 0",
               "control cabinet": "x 2, y 0, z 0..1"}
    m.note = "Two C frames, lower V die, upper punch on the ram, back gauge fingers, light-curtain posts and foot pedal."


# ---- 7. wire drawing machine 3 x 2 x 2
def wire():
    m = new("wire", "Wire drawing machine", 3, 2, 2)
    m.base()
    m.g(18, 6, 3, 38, 26, 10, BLUE); m.g(18, 6, 9, 38, 26, 10, WHITE)                          # bench
    # pay-off reel (axis along depth) on its stand
    m.g(6, 4, 3, 10, 6, 15, BLUE); m.g(6, 24, 3, 10, 26, 15, BLUE)
    m.g(7, 5, 14, 9, 25, 16, STEEL)
    m.disc("d", 8, 15, 7, 6, 8, DARK); m.disc("d", 8, 15, 7, 22, 24, DARK); m.disc("d", 8, 15, 5, 8, 22, COPPER)
    m.g(14, 14, 14, 19, 16, 15, COPPER)                                                       # wire to the die box
    m.g(18, 9, 10, 24, 21, 18, WHITE); m.g(19, 8, 13, 23, 9, 18, STEEL); m.g(20, 9, 14, 22, 10, 16, DARK)   # die box
    m.g(24, 14, 14, 28, 16, 15, COPPER)
    # capstan behind a glass guard
    m.disc("h", 32, 16, 5, 10, 24, STEEL); m.disc("h", 32, 16, 6, 24, 26, DARK); m.disc("h", 32, 16, 4, 12, 20, COPPER)
    m.g(31, 15, 26, 33, 17, 27, YEL)
    m.glass(25, 8, 10, 38, 9, 28); m.glass(25, 24, 10, 38, 25, 28)
    for (a_, b_) in ((25, 8), (37, 8)): m.g(a_, b_, 10, a_ + 1, b_ + 1, 28, DARK)
    m.g(25, 8, 27, 38, 9, 28, DARK)
    # lubricant tank
    m.g(18, 22, 3, 26, 30, 12, WHITE); m.g(19, 21, 3, 25, 22, 6, DARK); m.g(20, 23, 12, 24, 27, 13, STEEL)
    m.cabinet(38, 48, 2, 30, 3, 28, hmi_h=10)
    m.stack_light(43, 16, 28)
    m.ports += [("ITEM", "Item in (wire rod coil)", "left", 0, 0, 0), ("ITEM", "Item out (drawn wire coil)", "front", 1, 0, 0),
                ("FLUID", "Drawing lubricant in", "back", 1, 1, 0), ("FE", "Power", "back", 2, 1, 0), ("NET", "Network", "back", 2, 1, 1)]
    m.ctrl = (2, 0, 0)
    m.cells = {"pay-off reel": "x 0, y 0..1, z 0..1", "die box + bench + capstan": "x 1..2, y 0..1, z 0", "control column": "x 2, y 0..1, z 0..1"}
    m.note = "Pay-off reel, die box with lubricant tank, one capstan behind a guard, control column on the right."


# ---- 8. injection moulding press 3 x 2 x 2
def inject():
    m = new("inject", "Injection moulding press", 3, 2, 2)
    m.mir = True
    m.base()
    m.g(12, 6, 3, 48, 26, 10, BLUE); m.g(12, 6, 9, 48, 26, 10, WHITE)                          # bed
    # controller column at the left
    m.cabinet(0, 12, 2, 30, 3, 32, hmi_h=14)
    m.stack_light(5, 14, 32) if False else None
    # injection unit: carriage, motor, barrel, heater bands, hopper
    m.g(14, 8, 10, 28, 24, 14, DARK); m.g(14, 12, 14, 18, 20, 22, DARK)
    m.g(18, 14, 16, 28, 18, 20, STEEL)
    for a in (19, 22, 25): m.g(a, 13, 15, a + 2, 19, 21, PLAS)
    m.g(15, 10, 22, 25, 22, 28, WHITE); m.g(16, 11, 28, 24, 21, 29, WHITE); m.g(17, 12, 29, 23, 20, 30, WHITE)
    m.g(15, 10, 28, 25, 11, 32, WHITE); m.g(15, 21, 28, 25, 22, 32, WHITE); m.g(15, 10, 28, 16, 22, 32, WHITE); m.g(24, 10, 28, 25, 22, 32, WHITE)
    m.g(16, 11, 30, 24, 21, 31, PLAS)
    # clamp: platens, tie bars, mould, safety gate
    m.g(26, 6, 10, 30, 26, 28, BLUE); m.g(40, 6, 10, 44, 26, 28, BLUE); m.g(44, 8, 10, 48, 24, 26, DARK); m.g(44, 12, 12, 48, 20, 22, STEEL)
    for (a, b) in ((9, 12), (21, 12), (9, 22), (21, 22)): m.g(30, a, b, 44, a + 2, b + 2, STEEL)
    m.g(30, 10, 14, 34, 22, 24, STEEL); m.g(36, 10, 14, 40, 22, 24, LSTEEL)
    m.g(30, 14, 18, 34, 18, 20, DARK)
    for (a) in (26, 42): m.g(a, 2, 10, a + 2, 6, 30, DARK)
    m.glass(28, 3, 10, 42, 4, 30); m.g(28, 2, 29, 42, 4, 30, DARK); m.g(28, 2, 10, 42, 4, 12, DARK)
    m.g(40, 1, 18, 41, 2, 24, YEL)
    for _p in [("ITEM", "Item in (plastic granulate hopper)", "top", 1, 1, 1), ("ITEM", "Item out (moulded parts, under the mould)", "front", 2, 0, 0),
                ("FLUID", "Mould cooling water in / out", "back", 2, 1, 0), ("FE", "Power", "back", 0, 1, 0), ("NET", "Network", "back", 0, 1, 1)]:
        m.port(*_p)
    m.ctrl = (2, 0, 0)
    m.cells = {"clamp unit (mould, gate)": "x 0, y 0..1, z 0..1", "injection unit (barrel, hopper)": "x 1, y 0..1, z 0..1", "control column": "x 2, y 0..1, z 0..1"}
    m.note = "Left to right: clamp with mould behind the safety gate, injection barrel with heater bands + hopper, control column."


for f in (vmc, lathe, laser, fdm, sls, brake, wire, inject): f()

# =============================================================== Modern Industrialization / GregTech style layouts (data only)
# Axes seen from the FRONT: x = left to right, y = depth (0 = front panel), z = up; 1 cell = 1 block. Shell = plated steel casing, frame columns on the 4
# vertical edges, stainless roof row (z = H - 1); the interior is hollow (air) except the listed blocks. These are the layouts gen_manufacturing.py writes to
# layouts.json (the old 3 x 2 x 3 designs above stay as the "legacy" shape of each machine, so machines formed with them keep working).
MI_STRUCT = ["plated", "frame", "stain", "heat", "pipe", "gear", "filt", "vent", "glass", "bed", "coilc", "coilh", "coill", "plinth", "arm"]
HATCH_CAPABLE = ("plated", "frame", "stain")      # structural kinds a hatch may replace
MI_HATCH_FACE = {"F": "front", "R": "right", "T": "top"}
MI = []


class MiMach:
    def __init__(self, key, name, W, D, H, pic):
        self.key, self.name, self.W, self.D, self.H, self.pic = key, name, W, D, H, pic
        self.c = {}
        self.hat = []                        # (hatch type, face, cell, io, base kind)
        self.ctrl = None
        for x in range(W):
            for y in range(D):
                for z in range(H):
                    if x in (0, W - 1) or y in (0, D - 1) or z in (0, H - 1):
                        k = "plated"
                        if x in (0, W - 1) and y in (0, D - 1): k = "frame"
                        elif z == H - 1: k = "stain"
                        self.c[x, y, z] = k
        MI.append(self)

    def put(self, kind, *cells):
        for p in cells: self.c[p] = kind

    def glass(self, *cells): self.put("glass", *cells)

    def controller(self):
        self.ctrl = (self.W // 2, 0, 1)

    def vent(self, *xy):
        for (x, y) in xy: self.c[x, y, self.H - 1] = "vent"

    def hatch(self, htype, io, face, x, y, z):
        base = self.c[x, y, z]
        assert base in HATCH_CAPABLE, (self.key, htype, x, y, z, base)
        self.hat.append((htype, face, (x, y, z), io, base))


def _mi_build():
    # 1 vertical machining centre 5 x 4 x 5
    m = MiMach("vmc", "Vertical machining centre", 5, 4, 5, "vmc")
    m.glass((1, 0, 1), (3, 0, 1), (1, 0, 2), (2, 0, 2), (3, 0, 2), (1, 0, 3), (2, 0, 3), (3, 0, 3), (4, 1, 2), (4, 2, 2), (4, 1, 3), (4, 2, 3)); m.controller()
    m.put("pipe", (4, 3, 1), (4, 3, 2), (4, 3, 3), (0, 3, 1), (0, 3, 2), (0, 3, 3)); m.put("gear", (0, 1, 2), (0, 2, 2))
    m.put("bed", *[(x, y, 1) for x in (1, 2, 3) for y in (1, 2)]); m.put("gear", (2, 2, 3)); m.put("filt", (1, 3, 2), (3, 3, 2))
    m.hatch("item_in", "in", "F", 0, 0, 0); m.hatch("item_out", "out", "F", 4, 0, 0); m.hatch("fluid", "both", "R", 4, 1, 0); m.hatch("fe", "both", "R", 4, 2, 0); m.hatch("net", "both", "R", 4, 1, 1)
    m.vent((1, 1), (3, 2)); m.glass((2, 1, 4), (1, 2, 4))
    # 2 CNC turning centre 5 x 4 x 4
    m = MiMach("turning", "CNC turning centre", 5, 4, 4, "turn")
    m.glass((1, 0, 2), (2, 0, 2), (3, 0, 2), (4, 1, 2), (4, 2, 2), (1, 0, 1), (3, 0, 1)); m.controller()
    m.put("gear", (1, 1, 1)); m.put("heat", (3, 1, 1)); m.put("bed", (2, 1, 1), (2, 2, 1), (3, 2, 1), (1, 2, 1)); m.put("pipe", (4, 3, 1), (4, 3, 2), (0, 3, 1), (0, 3, 2))
    m.hatch("item_in", "in", "F", 0, 0, 0); m.hatch("item_out", "out", "F", 4, 0, 0); m.hatch("fluid", "both", "R", 4, 1, 0); m.hatch("fe", "both", "R", 4, 2, 0); m.hatch("net", "both", "R", 4, 1, 1)
    m.vent((1, 1), (3, 2)); m.glass((2, 1, 3), (2, 2, 3))
    # 3 fibre laser cutter 5 x 5 x 4
    m = MiMach("laser", "Fibre laser cutter", 5, 5, 4, "laser")
    m.glass((1, 0, 1), (3, 0, 1), (1, 0, 2), (2, 0, 2), (3, 0, 2), (4, 1, 2), (4, 2, 2), (4, 3, 2), (4, 2, 1), (4, 3, 1)); m.controller()
    m.put("bed", *[(x, y, 1) for x in (1, 2, 3) for y in (1, 2, 3)]); m.put("coill", (4, 4, 1), (4, 4, 2), (0, 4, 1), (0, 4, 2), (0, 3, 1), (0, 3, 2))
    m.put("filt", (1, 4, 2), (2, 4, 2), (3, 4, 2), (1, 4, 1), (3, 4, 1)); m.put("gear", (2, 4, 1))
    m.hatch("item_in", "in", "F", 1, 0, 0); m.hatch("item_out", "out", "F", 3, 0, 0); m.hatch("fluid_in", "both", "R", 4, 1, 0); m.hatch("fluid", "both", "R", 4, 3, 0)
    m.hatch("fe", "both", "R", 4, 1, 1); m.hatch("net", "both", "R", 4, 1, 3)
    m.vent((1, 3), (3, 3)); m.glass((2, 1, 3), (2, 2, 3), (2, 3, 3))
    # 4 robot-arm FDM printer 5 x 5 x 5 (glass-walled cell); the arm block is a decorative model, the printing is done by the machine logic
    m = MiMach("fdm", "Robot-arm FDM printer", 5, 5, 5, "fdm")
    m.glass((1, 0, 2), (2, 0, 2), (3, 0, 2), (1, 0, 3), (2, 0, 3), (3, 0, 3), (4, 1, 1), (4, 2, 1), (4, 3, 1), (4, 1, 2), (4, 2, 2), (4, 3, 2), (4, 1, 3), (4, 2, 3), (4, 3, 3), (1, 0, 1), (3, 0, 1)); m.controller()
    m.put("plinth", (1, 3, 1)); m.put("arm", (1, 3, 2)); m.put("bed", (2, 1, 1), (3, 1, 1)); m.put("heat", (3, 3, 1), (0, 2, 1), (0, 2, 2))
    m.hatch("item_out", "out", "F", 0, 0, 0); m.hatch("item_in", "in", "R", 4, 4, 1); m.hatch("fe", "both", "R", 4, 1, 0); m.hatch("net", "both", "F", 4, 0, 0); m.vent((3, 3))
    m.glass((1, 1, 4), (2, 1, 4), (1, 2, 4), (2, 2, 4), (1, 3, 4), (2, 3, 4))
    # 5 metal SLS printer 5 x 4 x 5
    m = MiMach("sls", "Metal SLS printer", 5, 4, 5, "sls")
    for x in range(5):
        for y in range(4):
            if (x in (0, 4) or y in (0, 3)) and not (x in (0, 4) and y in (0, 3)): m.put("coilh", (x, y, 2))
    m.glass((1, 0, 1), (3, 0, 1), (1, 0, 3), (2, 0, 3), (3, 0, 3), (4, 1, 3), (4, 2, 3), (4, 1, 1), (4, 2, 1)); m.controller()
    m.put("bed", *[(x, y, 1) for x in (1, 2, 3) for y in (1, 2)]); m.put("heat", (4, 3, 1), (0, 3, 1), (4, 3, 3), (0, 3, 3))
    m.hatch("item_out", "out", "F", 0, 0, 0); m.hatch("item_in", "in", "T", 0, 1, 4); m.hatch("fluid_in", "both", "R", 4, 1, 0); m.hatch("fe", "both", "R", 4, 2, 0); m.hatch("net", "both", "R", 4, 3, 2)
    m.vent((2, 1), (3, 2)); m.glass((3, 1, 4), (1, 2, 4))
    # 6 CNC press brake 5 x 4 x 4
    m = MiMach("brake", "CNC press brake", 5, 4, 4, "brake")
    m.glass((1, 0, 2), (2, 0, 2), (3, 0, 2), (4, 1, 2), (4, 2, 2), (1, 0, 1), (3, 0, 1)); m.controller()
    m.put("bed", (1, 1, 1), (2, 1, 1), (3, 1, 1), (1, 2, 1), (2, 2, 1), (3, 2, 1)); m.put("pipe", (4, 3, 1), (4, 3, 2), (0, 3, 1), (0, 3, 2), (0, 1, 2), (0, 2, 2))
    m.hatch("item_in", "in", "F", 0, 0, 0); m.hatch("item_out", "out", "F", 4, 0, 0); m.hatch("fluid", "both", "R", 4, 1, 0); m.hatch("fe", "both", "R", 4, 2, 0); m.hatch("net", "both", "R", 4, 1, 1)
    m.vent((2, 1)); m.glass((2, 2, 3), (1, 2, 3))
    # 7 wire drawing machine 5 x 4 x 4
    m = MiMach("wire", "Wire drawing machine", 5, 4, 4, "wire")
    m.glass((1, 0, 2), (2, 0, 2), (3, 0, 2), (4, 1, 2), (4, 2, 2), (1, 0, 1), (3, 0, 1)); m.controller()
    m.put("coilc", (1, 1, 1), (1, 2, 1), (3, 1, 1), (3, 2, 1), (1, 1, 2), (3, 1, 2)); m.put("gear", (2, 2, 1), (2, 2, 2)); m.put("bed", (2, 1, 1)); m.put("pipe", (4, 3, 1), (4, 3, 2), (0, 3, 1), (0, 3, 2))
    m.hatch("item_in", "in", "F", 0, 0, 0); m.hatch("item_out", "out", "F", 4, 0, 0); m.hatch("fluid_in", "both", "R", 4, 1, 0); m.hatch("fe", "both", "R", 4, 2, 0); m.hatch("net", "both", "R", 4, 1, 1)
    m.vent((1, 1), (3, 1)); m.glass((2, 1, 3), (2, 2, 3))
    # 8 injection moulding press 5 x 4 x 4
    m = MiMach("inject", "Injection moulding press", 5, 4, 4, "inject")
    m.glass((1, 0, 2), (2, 0, 2), (3, 0, 2), (4, 1, 2), (4, 2, 2), (1, 0, 1), (3, 0, 1)); m.controller()
    m.put("gear", (1, 1, 2)); m.put("coilh", (2, 1, 2), (3, 1, 2)); m.put("heat", (3, 2, 2), (3, 2, 1), (3, 1, 1)); m.put("bed", (1, 1, 1), (2, 1, 1), (1, 2, 1), (2, 2, 1)); m.put("pipe", (4, 3, 1), (4, 3, 2), (0, 3, 1), (0, 3, 2))
    m.hatch("item_out", "out", "F", 0, 0, 0); m.hatch("item_in", "in", "T", 1, 1, 3); m.hatch("fluid", "both", "R", 4, 1, 0); m.hatch("fe", "both", "R", 4, 2, 0); m.hatch("net", "both", "R", 4, 1, 1)
    m.vent((3, 1)); m.glass((2, 2, 3), (1, 2, 3))


_mi_build()


def main(out):
    global OUT
    OUT = out
    os.makedirs(OUT, exist_ok=True)
    tiles = []
    for m in MACH:
        tiles.append(m.render(os.path.join(OUT, m.key + ".png")))
        m.render(os.path.join(OUT, m.key + "_back.png"), back=True)
    TW, TH = 640, 480
    sheet = Image.new("RGB", (TW * 4, TH * 2 + 40), (20, 24, 32))
    for i, im in enumerate(tiles):
        sheet.paste(im.resize((TW, TH), Image.LANCZOS), ((i % 4) * TW, (i // 4) * TH))
    d = ImageDraw.Draw(sheet); f = ImageFont.load_default()
    x = 16
    for k, (c, lab) in PORTS.items():
        d.rectangle([x, TH * 2 + 14, x + 12, TH * 2 + 26], fill=c); d.text((x + 18, TH * 2 + 16), lab, fill=(220, 226, 236), font=f); x += 170
    d.text((x + 20, TH * 2 + 16), "Plates = port faces (cell centre). Floor grid = 1 block. Glass = see-through.", fill=(160, 170, 184), font=f)
    sheet.save(os.path.join(OUT, "sheet.jpg"), quality=90)

    L = ["# Nordlogix machining multiblocks (concept)", "",
         "Axes seen from the FRONT: x = left to right, y = depth (0 = front, door/window side), z = up. Cells are 1 block. Empty cells inside the box are still part of the structure (frame / air gap). "
         "Each machine = one **controller** block (the control cabinet with the HMI, the only block with a GUI) + casing blocks; ports are casing blocks with a plate (any listed face). "
         "Item/fluid/FE/network ports are interchangeable casing blocks, one per row below; ME + FieldNet share one network port. Renders: `sheet.jpg` (3/4 front), `<id>_back.png` (rear), `<id>.png`.", "",
         "| Machine (id) | Size x*y*z | Controller | FE | Item | Fluid / gas | Network | Silhouette |", "|---|---|---|---|---|---|---|---|"]
    def cell(p): return "(%d,%d,%d) %s" % (p[3], p[4], p[5], p[2])
    for m in MACH:
        def sel(k): return "; ".join("%s: %s" % (r.split(" (")[0], cell((None, None, fc, cx, cd, ch))) for kk, r, fc, cx, cd, ch in m.ports if kk == k) or "-"
        L.append("| %s (`%s`) | %d x %d x %d | (%d,%d,%d) front | %s | %s | %s | %s | %s |" % (
            m.name, m.key, m.W // 16, m.D // 16, m.H, m.ctrl[0], m.ctrl[1], m.ctrl[2], sel("FE"), sel("ITEM"), sel("FLUID"), sel("NET"), m.note))
    L += ["", "## Block groups per machine (cell ranges x, y, z)", ""]
    for m in MACH:
        L.append("- **%s** : " % m.name + " ; ".join("%s = %s" % (k, v) for k, v in m.cells.items()))
    L += ["", "Port plate colours: FE yellow, item blue, fluid/gas green-cyan, network white. Palette and helpers are those of `gen_manufacturing.py` / `tools/concepts/mfg/mfg.py` "
          "(white / blue-grey / dark base, yellow hazard accents, red e-stop, green status, orange plastic, copper wire). No text, no logos.", ""]
    open(os.path.join(OUT, "layout.md"), "w").write("\n".join(L))
    print("ok")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "/tmp/mb_out")
