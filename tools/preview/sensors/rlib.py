# Minimal software renderer for vanilla block-model JSON (ASCII only). Orthographic 3/4 view, nearest sampling.
import json, math, os
import numpy as np
from PIL import Image

SHADE = {"up": 1.0, "down": 0.5, "north": 0.8, "south": 0.8, "east": 0.6, "west": 0.6}
DIRV = {"up": (0, 1, 0), "down": (0, -1, 0), "north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0)}


def corners(f, t, face):
    x0, y0, z0 = f; x1, y1, z1 = t
    return {
        "north": [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)],
        "south": [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)],
        "east": [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)],
        "west": [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)],
        "up": [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
        "down": [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)],
    }[face]


def default_uv(f, t, face):
    x0, y0, z0 = f; x1, y1, z1 = t
    return {"north": [16 - x1, 16 - y1, 16 - x0, 16 - y0], "south": [x0, 16 - y1, x1, 16 - y0],
            "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0], "west": [z0, 16 - y1, z1, 16 - y0],
            "up": [x0, z0, x1, z1], "down": [x0, 16 - z1, x1, 16 - z0]}[face]


def rot_axis(p, axis, ang, o):
    a = math.radians(ang); c, s = math.cos(a), math.sin(a)
    x, y, z = (p[0] - o[0], p[1] - o[1], p[2] - o[2])
    if axis == "x": y, z = y * c - z * s, y * s + z * c
    elif axis == "y": x, z = x * c + z * s, -x * s + z * c
    else: x, y = x * c - y * s, x * s + y * c
    return (x + o[0], y + o[1], z + o[2])


def block_rot(p, bx, by):
    """vanilla blockstate x / y rotation (degrees) about the block centre."""
    x, y, z = p[0] - 8, p[1] - 8, p[2] - 8
    a = math.radians(bx); c, s = math.cos(a), math.sin(a)
    y, z = y * c + z * s, -y * s + z * c          # x:90 -> front (north) goes down
    a = math.radians(by); c, s = math.cos(a), math.sin(a)
    x, z = x * c - z * s, x * s + z * c            # y:90 -> north goes east
    return (x + 8, y + 8, z + 8)


def load_tex(path):
    return Image.open(path).convert("RGBA")


class Quad:
    def __init__(s, pts, uvs, tex, shade):
        s.pts, s.uvs, s.tex, s.shade = pts, uvs, tex, shade


def model_quads(model, texmap, off=(0, 0, 0), bx=0, by=0):
    """model: dict (json). texmap: key -> PIL image (already resolved)."""
    keys = {}
    for k, v in model["textures"].items(): keys[k] = v
    out = []
    for e in model["elements"]:
        f, t = e["from"], e["to"]
        for face, fd in e["faces"].items():
            tk = fd["texture"].lstrip("#")
            if tk not in texmap: continue
            uv = fd.get("uv") or default_uv(f, t, face)
            u0, v0, u1, v1 = uv
            uvc = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
            r = fd.get("rotation", 0) // 90 % 4
            for _ in range(r): uvc = [uvc[3], uvc[0], uvc[1], uvc[2]]
            pts = corners(f, t, face)
            n = DIRV[face]
            if "rotation" in e:
                ro = e["rotation"]; o = ro["origin"]
                pts = [rot_axis(p, ro["axis"], ro["angle"], o) for p in pts]
                n = rot_axis(n, ro["axis"], ro["angle"], (0, 0, 0))
            pts = [block_rot(p, bx, by) for p in pts]
            n = tuple(np.array(block_rot(tuple(np.array(n) + 8), bx, by)) - 8)
            # shade by nearest axis
            best = max(SHADE, key=lambda d: sum(a * b for a, b in zip(DIRV[d], n)))
            pts = [(p[0] + off[0] * 16, p[1] + off[1] * 16, p[2] + off[2] * 16) for p in pts]
            out.append(Quad(pts, uvc, texmap[tk], SHADE[best]))
    return out


def render(quads, size=(700, 700), scale=7.0, yaw=38, pitch=28, center=None, bg=(0, 0, 0, 0), ss=2):
    W, H = size[0] * ss, size[1] * ss
    az, el = math.radians(yaw), math.radians(pitch)
    c = np.array([math.sin(az) * math.cos(el), math.sin(el), -math.cos(az) * math.cos(el)])
    f = -c
    right = np.cross(f, [0, 1, 0]); right /= np.linalg.norm(right)
    up = np.cross(right, f)
    if center is None:
        allp = np.array([p for q in quads for p in q.pts]); center = (allp.min(0) + allp.max(0)) / 2
    center = np.array(center)
    img = np.zeros((H, W, 4), np.float32); img[:] = bg
    zb = np.full((H, W), 1e9, np.float32)
    sc = scale * ss
    for q in quads:
        P = [np.array(p, float) for p in q.pts]
        n = np.cross(P[1] - P[0], P[3] - P[0])
        if np.dot(n, f) <= 1e-9: continue
        def proj(p):
            d = p - center
            return np.array([W / 2 + np.dot(d, right) * sc, H / 2 - np.dot(d, up) * sc, np.dot(d, f)])
        S = [proj(p) for p in P]
        xs = [s[0] for s in S]; ys = [s[1] for s in S]
        xa, xb = max(0, int(min(xs))), min(W - 1, int(max(xs)) + 1)
        ya, yb = max(0, int(min(ys))), min(H - 1, int(max(ys)) + 1)
        if xb < xa or yb < ya: continue
        ex = S[1][:2] - S[0][:2]; ey = S[3][:2] - S[0][:2]
        det = ex[0] * ey[1] - ex[1] * ey[0]
        if abs(det) < 1e-9: continue
        gx, gy = np.meshgrid(np.arange(xa, xb + 1) + 0.5, np.arange(ya, yb + 1) + 0.5)
        dx, dy = gx - S[0][0], gy - S[0][1]
        s_ = (dx * ey[1] - dy * ey[0]) / det
        t_ = (-dx * ex[1] + dy * ex[0]) / det
        m = (s_ >= 0) & (s_ < 1) & (t_ >= 0) & (t_ < 1)
        if not m.any(): continue
        z = S[0][2] + s_ * (S[1][2] - S[0][2]) + t_ * (S[3][2] - S[0][2])
        (ua, va), (ub, vb), (uc, vc), (ud, vd) = q.uvs
        uu = ua + s_ * (ub - ua) + t_ * (ud - ua)
        vv = va + s_ * (vb - va) + t_ * (vd - va)
        tw, th = q.tex.size
        arr = np.asarray(q.tex)
        ix = np.clip((uu / 16 * tw).astype(int), 0, tw - 1)
        iy = np.clip((vv / 16 * th).astype(int), 0, th - 1)
        px = arr[iy, ix].astype(np.float32)
        ok = m & (px[..., 3] > 127) & (z < zb[ya:yb + 1, xa:xb + 1] + 1e-4)
        sub = img[ya:yb + 1, xa:xb + 1]
        col = px.copy(); col[..., :3] *= q.shade; col[..., 3] = 255
        sub[ok] = col[ok]
        zb[ya:yb + 1, xa:xb + 1][ok] = z[ok]
    im = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGBA")
    if ss > 1: im = im.resize(size, Image.LANCZOS)
    return im
