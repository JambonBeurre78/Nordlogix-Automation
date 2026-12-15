# Nordlogix manufacturing concept renders (voxel / box iso, own pixels). ASCII only.
# usage: python3 mfg.py [outdir]   -> printer.png lathe.png mill.png motors.png pcb.png sheet.jpg
import sys, os, math
from PIL import Image, ImageDraw, ImageFont

OUT = sys.argv[1] if len(sys.argv) > 1 else "/home/user/MekanismDieselGenerators/dist/previews/nlx_mfg"
os.makedirs(OUT, exist_ok=True)
W, H, S = 720, 540, 38
WHITE = (232, 236, 240); GREY = (150, 160, 172); BLUE = (84, 104, 130); DARK = (48, 54, 62)
YEL = (244, 196, 36); STEEL = (122, 128, 136); GREEN = (84, 200, 110); RED = (210, 60, 50)
COPPER = (196, 120, 70); PLAS = (240, 130, 40); BG1 = (28, 34, 44); BG2 = (52, 62, 78)

def shade(c, f): return tuple(max(0, min(255, int(v * f))) for v in c)

class Scene:
    def __init__(self, title, ox=0.0, oy=0.0):
        self.b = []; self.title = title; self.ox = ox; self.oy = oy
    def box(self, x0, y0, z0, x1, y1, z1, c, glow=False):
        self.b.append((x0, y0, z0, x1, y1, z1, c, glow))
    S = 38
    def p(self, x, y, z):
        return (W / 2 + (x - y) * self.S * 0.866 + self.ox, H * 0.62 + (x + y) * self.S * 0.5 - z * self.S + self.oy)
    def fit(self):
        self.S = 10; self.ox = self.oy = 0
        pts = [self.p(x, y, z) for b in self.b for x in (b[0], b[3]) for y in (b[1], b[4]) for z in (b[2], b[5])]
        x0 = min(q[0] for q in pts); x1 = max(q[0] for q in pts); y0 = min(q[1] for q in pts); y1 = max(q[1] for q in pts)
        k = min((W - 60) / (x1 - x0), (H - 80) / (y1 - y0)); self.S = 10 * k
        pts = [self.p(x, y, z) for b in self.b for x in (b[0], b[3]) for y in (b[1], b[4]) for z in (b[2], b[5])]
        self.ox = W / 2 - (min(q[0] for q in pts) + max(q[0] for q in pts)) / 2
        self.oy = H / 2 + 12 - (min(q[1] for q in pts) + max(q[1] for q in pts)) / 2
    def render(self, path):
        self.fit()
        im = Image.new("RGB", (W, H)); d = ImageDraw.Draw(im)
        for y in range(H):
            t = y / H; d.line([(0, y), (W, y)], fill=tuple(int(BG1[i] * (1 - t) + BG2[i] * t) for i in range(3)))
        # floor grid
        for i in range(-1, 12):
            d.line([self.p(i, -1, 0), self.p(i, 11, 0)], fill=(70, 82, 100)); d.line([self.p(-1, i, 0), self.p(11, i, 0)], fill=(70, 82, 100))
        for x0, y0, z0, x1, y1, z1, c, glow in sorted(self.b, key=lambda q: q[0] + q[3] + q[1] + q[4] + q[2] + q[5]):
            top = [self.p(x0, y0, z1), self.p(x1, y0, z1), self.p(x1, y1, z1), self.p(x0, y1, z1)]
            xf = [self.p(x1, y0, z1), self.p(x1, y1, z1), self.p(x1, y1, z0), self.p(x1, y0, z0)]
            yf = [self.p(x0, y1, z1), self.p(x1, y1, z1), self.p(x1, y1, z0), self.p(x0, y1, z0)]
            k = 1.0 if glow else 0.0
            for poly, f in ((yf, 0.72), (xf, 0.55), (top, 1.0)):
                col = c if glow else shade(c, f)
                d.polygon(poly, fill=col, outline=shade(col, 0.6))
        f = ImageFont.load_default()
        d.rectangle([0, 0, W, 22], fill=(18, 22, 30)); d.text((8, 6), self.title, fill=(230, 236, 244), font=f)
        im.save(path); return im

def robot(s, x, y, a=0.0):
    """RA-6 style arm: white base, blue links, yellow wrist/gripper."""
    s.box(x, y, 0, x + 1, y + 1, 0.35, GREY); s.box(x + .15, y + .15, .35, x + .85, y + .85, .7, WHITE)
    s.box(x + .3, y + .3, .7, x + .7, y + .7, 1.0, YEL)
    s.box(x + .35, y + .35, 1.0, x + .65, y + .65, 2.3, WHITE)
    s.box(x + .3, y + .3, 2.3, x + .7, y + .7, 2.6, BLUE)
    s.box(x - .8, y + .38, 2.3, x + .35, y + .62, 2.55, WHITE)      # forearm toward -x
    s.box(x - 1.1, y + .3, 2.15, x - .8, y + .7, 2.6, YEL)
    s.box(x - 1.15, y + .3, 1.75, x - .85, y + .4, 2.15, DARK); s.box(x - 1.15, y + .6, 1.75, x - .85, y + .7, 2.15, DARK)

def frame_posts(s, x0, y0, x1, y1, h, c=DARK, t=.18):
    for (a, b) in ((x0, y0), (x1 - t, y0), (x0, y1 - t), (x1 - t, y1 - t)):
        s.box(a, b, 0.3, a + t, b + t, h, c)

def panel(s, x, y, z, c=DARK):
    s.box(x, y, z, x + .5, y + .12, z + .6, c); s.box(x + .1, y + .12, z + .35, x + .4, y + .15, z + .5, (20, 60, 90), True)
    s.box(x + .1, y + .12, z + .1, x + .2, y + .15, z + .2, GREEN, True); s.box(x + .28, y + .12, z + .1, x + .38, y + .15, z + .2, YEL, True)

def printer():
    s = Scene("FDM-1 3D printer + RA-6 robot (concept): robot swaps the build plate")
    s.box(2, 2, 0, 5, 5, .3, DARK); frame_posts(s, 2, 2, 5, 5, 3.2)
    s.box(2, 2, 3.2, 5, 5, 3.4, DARK)
    s.box(2.2, 2.2, .3, 4.8, 4.8, .9, WHITE)                           # electronics base
    s.box(2.4, 2.4, .9, 4.6, 4.6, 1.0, STEEL)                           # heated bed
    s.box(2.6, 2.6, 1.0, 4.4, 4.4, 1.05, (30, 30, 36))                  # plate
    n = 0
    for i in range(7):                                                  # printed object layers
        w = .9 - i * .06; s.box(3.5 - w, 3.5 - w, 1.05 + i * .12, 3.5 + w, 3.5 + w, 1.17 + i * .12, PLAS)
    s.box(2.2, 3.35, 2.1, 4.8, 3.65, 2.25, STEEL)                       # X gantry
    s.box(3.1, 3.2, 1.85, 3.9, 3.8, 2.25, YEL); s.box(3.4, 3.4, 1.65, 3.6, 3.6, 1.85, STEEL)   # head + nozzle
    s.box(4.9, 2.4, 2.2, 5.5, 3.0, 2.8, (200, 80, 40))                  # filament spool
    s.box(4.9, 3.4, 1.0, 5.1, 4.2, 1.6, (80, 200, 230), True)
    panel(s, 2.6, 5.0, .9)
    robot(s, 5.6, 3.0); s.box(4.55, 2.9, 1.0, 4.95, 4.1, 1.08, DARK)
    s.box(6.2, 5.6, 0, 7.6, 6.8, .5, WHITE); s.box(6.3, 5.7, .5, 7.5, 6.7, .58, PLAS)  # output pallet
    return s.render(OUT + "/printer.png")

def lathe():
    s = Scene("TL-1 CNC lathe (concept): bar stock in the chuck, turret with tools")
    s.box(1, 3, 0, 8, 6, .25, DARK); s.box(1, 3, .25, 8, 6, 1.0, WHITE)
    s.box(1.2, 3.3, 1.0, 7.8, 5.7, 1.15, STEEL)                          # bed ways
    s.box(1, 3, 1.15, 3, 6, 2.9, BLUE)                                    # headstock
    s.box(.4, 3.4, 1.5, 1, 4.4, 2.6, YEL)                                 # motor (spindle drive) rear
    s.box(3, 3.8, 1.35, 3.5, 5.2, 2.65, STEEL); s.box(3.5, 4.05, 1.6, 3.9, 4.95, 2.4, DARK)   # chuck
    s.box(3.9, 4.35, 1.95, 6.2, 4.65, 2.05, (190, 196, 204))             # workpiece (round bar)
    s.box(3.9, 4.4, 2.05, 4.9, 4.6, 2.12, (190, 196, 204))
    s.box(5.9, 3.2, 1.15, 6.7, 4.0, 1.7, WHITE); s.box(5.95, 3.25, 1.7, 6.65, 3.95, 2.1, YEL)   # turret on cross slide
    s.box(5.9, 3.3, 2.1, 6.1, 3.5, 2.6, DARK); s.box(6.4, 3.3, 2.1, 6.6, 3.5, 2.6, DARK)
    s.box(7.0, 4.0, 1.15, 7.8, 5.0, 2.2, STEEL); s.box(6.2, 4.4, 1.9, 7.0, 4.6, 2.1, STEEL)   # tailstock
    s.box(3.2, 3.0, 2.9, 7.8, 3.12, 3.8, (150, 190, 220), True)          # guard window
    panel(s, 1.2, 2.88, 1.2); s.box(8, 3.2, 0, 8.8, 5.8, .4, YEL)       # chip tray
    s.box(8.1, 3.4, .4, 8.7, 5.6, .55, STEEL)
    robot(s, 6.0, 1.0)                                                    # loader arm in front
    return s.render(OUT + "/lathe.png")

def mill():
    s = Scene("MM-1 CNC milling machine (concept): vise, spindle, tool magazine")
    s.box(2, 2, 0, 6, 6, .3, DARK); s.box(2.2, 2.2, .3, 5.8, 5.8, 1.4, WHITE)
    s.box(2.6, 3, 1.4, 5.4, 5, 1.6, BLUE); s.box(2.8, 3.2, 1.6, 5.2, 4.8, 1.8, STEEL)       # saddle + table
    s.box(3.4, 3.5, 1.8, 4.6, 4.5, 2.3, DARK); s.box(3.7, 3.6, 2.3, 4.3, 4.4, 2.6, (190, 196, 204))  # vise + work
    s.box(3.7, 4.2, 2.6, 4.3, 4.4, 2.75, (190, 196, 204))
    s.box(2.2, 5.0, 1.4, 5.8, 5.9, 4.8, BLUE)                            # column
    s.box(2.8, 3.4, 4.2, 5.2, 5.0, 4.9, WHITE)                            # head
    s.box(3.7, 3.7, 3.4, 4.3, 4.3, 4.2, YEL); s.box(3.9, 3.9, 2.8, 4.1, 4.1, 3.4, STEEL)   # spindle + cutter
    s.box(3.95, 3.95, 2.7, 4.05, 4.05, 2.8, (230, 230, 120))
    s.box(5.8, 3.0, 2.6, 6.2, 5.0, 4.5, DARK)                             # tool magazine (carousel)
    for k in range(5): s.box(6.2, 3.1 + k * .4, 3.0 + (k % 2) * .8, 6.5, 3.35 + k * .4, 3.9 + (k % 2) * .8, YEL)
    s.box(2, 2, 2.8, 2.12, 5.0, 4.5, (150, 190, 220), True)              # guard
    panel(s, 2.2, 1.88, 1.0)
    robot(s, 7.0, 3.6); s.box(6.3, 3.9, 0, 6.9, 5.0, .6, WHITE)
    return s.render(OUT + "/mill.png")

def motors():
    s = Scene("Motor family (concept): micro / small / medium, servo, stepper + driver, MDG W22 for scale")
    def mot(x, y, n, body, fin):
        L = 1.0 + .6 * n; h = .5 + .35 * n
        s.box(x, y, 0, x + L, y + h, h * .2, DARK)
        s.box(x, y, h * .2, x + L, y + h, h + h * .2, body)
        for k in range(int(L / .22)): s.box(x + .1 + k * .22, y - .05, h * .3, x + .16 + k * .22, y + h + .05, h, fin)
        s.box(x + L, y + h * .35, h * .5, x + L + .5, y + h * .65, h * .8, STEEL)
        s.box(x + L * .3, y + h * .25, h * 1.2, x + L * .7, y + h * .75, h * 1.2 + .3, DARK)    # terminal box
    mot(.3, .2, 1, (70, 120, 200), (50, 90, 160)); mot(.3, 2.0, 2, (70, 120, 200), (50, 90, 160)); mot(.3, 4.2, 3, (70, 120, 200), (50, 90, 160))
    # servo: yellow with encoder cap and cable
    s.box(5.0, .3, 0, 6.3, 1.3, 1.0, YEL); s.box(6.3, .5, .25, 6.7, 1.1, .75, STEEL); s.box(4.6, .35, .1, 5.0, 1.25, .9, DARK)
    s.box(4.5, .45, .3, 4.6, .6, .5, GREEN, True)
    # stepper: square flange, NEMA style
    s.box(5.0, 2.4, 0, 6.0, 3.4, 1.0, DARK); s.box(6.0, 2.6, .25, 6.4, 3.2, .75, STEEL)
    for dx, dy in ((5.05, 2.45), (5.8, 2.45), (5.05, 3.2), (5.8, 3.2)): s.box(dx, dy, 1.0, dx + .12, dy + .12, 1.08, STEEL)
    # drivers (DIN rail modules)
    s.box(5.0, 4.4, 0, 7.2, 4.6, .15, STEEL)
    s.box(5.1, 4.45, .15, 5.9, 4.9, 1.5, WHITE); s.box(5.2, 4.9, 1.1, 5.8, 4.95, 1.3, YEL); s.box(5.2, 4.9, .5, 5.8, 4.95, .9, (20, 60, 90), True)
    s.box(6.1, 4.45, .15, 6.9, 4.9, 1.5, BLUE); s.box(6.2, 4.9, 1.1, 6.8, 4.95, 1.3, GREEN, True)
    # MDG W22 reference (large, bluish)
    s.box(.3, 6.6, 0, 3.6, 8.2, 1.2, (60, 100, 170))
    for k in range(14): s.box(.4 + k * .23, 6.55, .25, .5 + k * .23, 8.25, 1.0, (45, 80, 140))
    s.box(3.6, 7.1, .4, 4.2, 7.7, .9, STEEL)
    s.box(4.6, 6.8, 0, 6.3, 7.8, .6, YEL); s.box(4.6, 6.8, .6, 6.3, 7.8, .8, WHITE)   # step reference: block-sized nlx drive
    return s.render(OUT + "/motors.png")

# ---------------------------------------------------------------- 16x16 item icons
def icon(fn, scale=8):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); d = ImageDraw.Draw(im); fn(d)
    return im.resize((16 * scale, 16 * scale), Image.NEAREST)

def pcbbase(d, c, copper=None, holes=False, traces=False):
    d.rectangle([1, 2, 14, 13], fill=c, outline=shade(c, .6))
    if copper: d.rectangle([2, 3, 13, 12], fill=copper)
    if traces:
        for y in (4, 7, 10): d.line([(3, y), (12, y)], fill=COPPER)
        for x in (5, 9): d.line([(x, 4), (x, 11)], fill=COPPER)
    if holes:
        for p in ((3, 4), (12, 4), (3, 11), (12, 11)): d.point(p, fill=(10, 10, 10))

def i_sub(d): pcbbase(d, (120, 160, 110))
def i_clad(d): pcbbase(d, (120, 160, 110), COPPER)
def i_etch(d): pcbbase(d, (30, 120, 70), None, False, True)
def i_drill(d): pcbbase(d, (30, 120, 70), None, True, True)
def i_paste(d):
    d.rectangle([4, 4, 11, 13], fill=(170, 176, 186), outline=(90, 96, 106)); d.rectangle([5, 1, 10, 4], fill=YEL); d.rectangle([6, 6, 9, 9], fill=(60, 70, 90))
def card(d, key):
    pcbbase(d, (30, 120, 70), None, True, True)
    d.rectangle([4, 5, 9, 9], fill=(40, 40, 46)); d.rectangle([10, 5, 12, 6], fill=(220, 200, 90)); d.rectangle([2, 13, 13, 14], fill=(220, 190, 70))
    d.point((11, 8), fill=key); d.point((11, 10), fill=key); d.rectangle([5, 6, 8, 8], fill=key)
def i_cpu(d): card(d, (84, 140, 230))
def i_io(d): card(d, GREEN)
def i_net(d): card(d, YEL)
def i_robot(d): card(d, (240, 240, 244))
def usb(d, c, glyph):
    d.rectangle([1, 5, 4, 10], fill=(190, 196, 204), outline=(100, 106, 116)); d.point((2, 7), fill=(60, 60, 60)); d.point((2, 8), fill=(60, 60, 60))
    d.rectangle([5, 4, 14, 11], fill=c, outline=shade(c, .55)); d.rectangle([7, 6, 12, 9], fill=(235, 238, 242))
    glyph(d)
def g_gear(d):
    for p in ((8, 7), (10, 7), (9, 6), (9, 8), (11, 7), (7, 7)): d.point(p, fill=(40, 40, 50))
def g_wave(d):
    d.line([(7, 8), (8, 6), (9, 8), (10, 6), (11, 8)], fill=(40, 40, 50))
def g_arm(d):
    d.line([(7, 9), (9, 6), (12, 6)], fill=(40, 40, 50))
def i_usb_plc(d): usb(d, (84, 140, 230), g_wave)
def i_usb_rob(d): usb(d, YEL, g_arm)
def i_usb_drv(d): usb(d, GREEN, g_gear)
def i_usb_blank(d): usb(d, (90, 96, 106), lambda d: None)
def i_foil(d):
    d.rectangle([2, 3, 13, 12], fill=COPPER, outline=shade(COPPER, .6)); d.line([(3, 5), (12, 5)], fill=shade(COPPER, 1.25)); d.line([(3, 9), (12, 9)], fill=shade(COPPER, .8))

def pcb():
    items = [("substrate", i_sub), ("copper foil", i_foil), ("clad board", i_clad), ("etched", i_etch), ("drilled", i_drill), ("solder paste", i_paste),
             ("CPU card", i_cpu), ("DI/DO card", i_io), ("NET card", i_net), ("robot ctrl", i_robot),
             ("key blank", i_usb_blank), ("key PLC", i_usb_plc), ("key robot", i_usb_rob), ("key drive", i_usb_drv)]
    cell = 128 + 24; cols = 7
    im = Image.new("RGB", (cols * cell + 20, 2 * (cell + 20) + 40), (36, 42, 54)); d = ImageDraw.Draw(im)
    d.text((8, 6), "PCB chain items and program keys (concept icons, 16x16 style)", fill=(230, 236, 244), font=ImageFont.load_default())
    for i, (n, fn) in enumerate(items):
        x = 10 + (i % cols) * cell; y = 28 + (i // cols) * (cell + 20)
        d.rectangle([x, y, x + cell - 8, y + cell + 8], fill=(52, 60, 76), outline=(80, 92, 112))
        im.paste(icon(fn), (x + 0, y + 0), icon(fn)); d.text((x + 6, y + cell - 4), n, fill=(210, 218, 230), font=ImageFont.load_default())
    im.save(OUT + "/pcb.png"); return im

if __name__ == "__main__":
    ims = [printer(), lathe(), mill(), motors(), pcb()]
    sw, sh = 720, 540
    sheet = Image.new("RGB", (sw * 2, sh * 2 + 520), (20, 24, 32))
    for i, im in enumerate(ims[:4]):
        sheet.paste(im, ((i % 2) * sw, (i // 2) * sh))
    pc = ims[4]; sheet.paste(pc.resize((sw * 2, int(pc.height * sw * 2 / pc.width))), (0, sh * 2))
    sheet.save(OUT + "/sheet.jpg", quality=88)
    print("ok")
