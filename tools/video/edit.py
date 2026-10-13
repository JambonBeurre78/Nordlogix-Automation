# Edit of the prototype TikTok: concept renders as intro / outro, the shots of record.py with captions, a PROTOTYPE
# banner, 1080 x 1920, -14 LUFS. python3 edit.py <clips dir (take.mkv + take.json)> <preview dir> <out.mp4>. ASCII only.
import json, os, subprocess, sys
from PIL import Image, ImageDraw, ImageFont

CLIPS, PREV, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
TMP = os.path.join(CLIPS, "edit")
os.makedirs(TMP, exist_ok=True)
W, H = 1080, 1920
FB = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FR = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"


def ff(*a):
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error"] + list(a), check=True)


def wrap(d, text, font, width):
    lines, cur = [], ""
    for w in text.split():
        t = (cur + " " + w).strip()
        if d.textlength(t, font=font) > width and cur:
            lines.append(cur)
            cur = w
        else:
            cur = t
    return lines + [cur]


def overlay(name, title=None, sub=None, y=1440, banner=True):
    """Transparent 1080 x 1920 PNG: the PROTOTYPE banner and a caption box."""
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    if banner:
        f = ImageFont.truetype(FB, 34)
        t = "PROTOTYPE  -  MOD CONCEPT"
        tw = d.textlength(t, font=f)
        d.rounded_rectangle([(W - tw) / 2 - 24, 70, (W + tw) / 2 + 24, 130], 14, fill=(0, 150, 160, 230))
        d.text(((W - tw) / 2, 80), t, font=f, fill=(255, 255, 255, 255))
    if title:
        f1 = ImageFont.truetype(FB, 70)
        f2 = ImageFont.truetype(FR, 42)
        l1 = wrap(d, title, f1, W - 140)
        l2 = wrap(d, sub, f2, W - 140) if sub else []
        hgt = 84 * len(l1) + 54 * len(l2) + 50
        d.rounded_rectangle([40, y, W - 40, y + hgt], 26, fill=(16, 18, 22, 215))
        yy = y + 22
        for ln in l1:
            d.text(((W - d.textlength(ln, font=f1)) / 2, yy), ln, font=f1, fill=(255, 255, 255, 255))
            yy += 84
        for ln in l2:
            d.text(((W - d.textlength(ln, font=f2)) / 2, yy), ln, font=f2, fill=(120, 230, 150, 255))
            yy += 54
    p = os.path.join(TMP, name + ".png")
    im.save(p)
    return p


def still(name, img, secs, title, sub, y=1440, crop_top=0):
    """A concept image fitted in the frame with a slow zoom, a caption, silent audio."""
    src = Image.open(img).convert("RGB")
    if crop_top:
        src = src.crop((0, crop_top, src.width, src.height))
    bg = Image.new("RGB", (W, H), (236, 238, 240))
    s = min((W - 40) / src.width, 1100 / src.height)
    src = src.resize((int(src.width * s), int(src.height * s)), Image.LANCZOS)
    bg.paste(src, ((W - src.width) // 2, 280 + (1100 - src.height) // 2))
    base = os.path.join(TMP, name + "_bg.png")
    bg.save(base)
    ov = overlay(name, title, sub, y)
    out = os.path.join(TMP, name + ".mp4")
    n = int(secs * 30)
    ff("-loop", "1", "-i", base, "-i", ov, "-f", "lavfi", "-i", "anullsrc=r=48000:cl=stereo",
       "-filter_complex", "[0]zoompan=z='1+0.0008*on':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':d=%d:s=%dx%d:fps=30[v];[v][1]overlay[o]" % (n, W, H),
       "-map", "[o]", "-map", "2", "-t", str(secs), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-r", "30",
       "-c:a", "aac", "-ar", "48000", out)
    return out


def shot(name, t0, t1, title, sub=None, y=1440):
    ov = overlay(name, title, sub, y)
    out = os.path.join(TMP, name + ".mp4")
    ff("-ss", str(t0), "-to", str(t1), "-i", os.path.join(CLIPS, "take.mkv"), "-i", ov,
       "-filter_complex", "[0:v]scale=%d:%d:flags=neighbor,fps=30[v];[v][1]overlay[o]" % (W, H),
       "-map", "[o]", "-map", "0:a", "-c:v", "libx264", "-pix_fmt", "yuv420p", "-r", "30", "-c:a", "aac", "-ar", "48000",
       "-af", "aresample=48000", out)
    return out


if __name__ == "__main__":
    M = dict(json.load(open(os.path.join(CLIPS, "take.json"))))
    parts = [
        still("intro", os.path.join(PREV, "cabinet_closed_a.png"), 2.6, "Industrial PLCs in Minecraft", "a real control cabinet", 1350, 110),
        shot("wide", M["wide"] + 0.8, M["open"] - 1.7, "Nordlogix NX-1200", "cabinet + redstone I/O"),
        shot("open", M["open"] + 0.2, M["edit"], "Open the doors...", None, 1500),
        shot("edit", M["edit"], M["template"], "...and program it in ladder", "click to place contacts and coils", 1500),
        shot("template", M["template"], M["run"] - 0.6, "Templates for beginners", "traffic light, blinker, start / stop...", 1500),
        shot("run", M["run"] + 0.3, M["online"] - 1.2, "RUN: it drives your world", "lever on I0, lamps on Q0 Q1 Q2"),
        shot("online", M["online"] + 0.5, M["end"] - 0.6, "Live online view", "power flow and timers, like a real PLC", 1500),
        still("next", os.path.join(PREV, "architecture.png"), 3.6, "Next: ComputerCraft tags, Create links, cabinet cooling",
              "Nordlogix vs Redwell", 1300, 100),
        still("outro", os.path.join(PREV, "gui_ide.png"), 3.2, "Would you play it?", "tell me in the comments", 1300),
    ]
    lst = os.path.join(TMP, "list.txt")
    with open(lst, "w") as f:
        for p in parts:
            f.write("file '%s'\n" % os.path.abspath(p))
    ff("-f", "concat", "-safe", "0", "-i", lst, "-c:v", "libx264", "-crf", "20", "-preset", "medium", "-pix_fmt", "yuv420p",
       "-af", "loudnorm=I=-14:TP=-1.5:LRA=11", "-c:a", "aac", "-b:a", "160k", "-movflags", "+faststart", OUT)
    print("edit ok", OUT)
