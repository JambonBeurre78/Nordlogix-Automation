# TikTok of the prototype (vertical 720x1280 window, GUI scale 2): one continuous take driven by RCON + xdotool,
# with the start time of every shot written to <out>.json for the edit (edit.py). Run scene.py first.
#   DISPLAY=:99 XDG_RUNTIME_DIR=/tmp/xdg python3 record.py out_dir
# Never shows command text: sendCommandFeedback false, chat cleared by F3+D. ASCII only.
import json, os, subprocess, sys, time
from rcon import Rcon

OUT = sys.argv[1] if len(sys.argv) > 1 else "clips"
os.makedirs(OUT, exist_ok=True)
R = Rcon()
WIN = subprocess.check_output(["xdotool", "search", "--name", "Minecraft"]).split()[0].decode()
# GUI (scale 2): leftPos 15, topPos 205 in gui pixels for a 330 x 222 panel in a 360 x 640 gui
GL, GT = 15, 209


def gx(x):
    return (GL + x) * 2


def gy(y):
    return (GT + y) * 2


def xd(*a):
    subprocess.run(["xdotool"] + list(a), check=False)


def click(x, y, button=1):
    xd("mousemove", "--window", WIN, str(x), str(y))
    time.sleep(0.15)
    xd("click", "--window", WIN, str(button))


def key(k):
    xd("key", "--window", WIN, k)


def sleep(s):
    time.sleep(s)


marks = []
T0 = None


def mark(name):
    marks.append((name, time.time() - T0))
    print(name, round(marks[-1][1], 1), flush=True)


def lever(on):
    R.cmd("setblock 2 -60 3 lever[face=floor,facing=south,powered=%s]" % ("true" if on else "false"))


if __name__ == "__main__":
    R.cmd("gamerule sendCommandFeedback false")
    R.cmd("time set 6000")
    lever(False)
    # program reset: STOP + cleared, so the take starts from an empty cabinet
    R.cmd("data merge block 0 -60 0 {State:{Run:0b}}")
    R.cmd("tp Dev -1.5 -56.8 14 180 14")
    sleep(3)
    key("F1")
    xd("windowmove", WIN, "0", "0")
    vid = os.path.join(OUT, "take.mkv")
    ff = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "x11grab", "-framerate", "30", "-video_size", "720x1280",
                           "-i", ":99.0+0,0", "-f", "pulse", "-i", "rec.monitor", "-c:v", "libx264", "-preset", "ultrafast",
                           "-crf", "18", "-c:a", "aac", vid], stdin=subprocess.PIPE)
    T0 = time.time()
    sleep(0.5)
    mark("wide")
    sleep(4)
    # walk up to the cabinet and open it
    R.cmd("tp Dev 0 -60 4.2 180 8")
    sleep(1.5)
    mark("open")
    click(360, 640, 3)
    sleep(3)
    mark("edit")
    click(gx(292), gy(24 + 104 + 10 + 4 * 13 + 5))          # Clear
    sleep(1.2)
    # rung 1: contact I0 (NO), then NC: left clicks on the first slot, output coil Q0
    click(gx(6 + 50), gy(23 + 15))
    sleep(0.8)
    click(gx(6 + 50 + 28), gy(23 + 15))
    sleep(0.5)
    click(gx(6 + 50 + 28), gy(23 + 15))
    sleep(0.5)
    click(gx(6 + 50 + 28), gy(23 + 15), 3)
    sleep(0.8)
    click(gx(6 + 224), gy(23 + 15))
    sleep(1.5)
    mark("template")
    click(gx(292), gy(24 + 104 + 10 + 2 * 13 + 5))          # Traffic light
    sleep(2)
    click(gx(278), gy(11))                                  # RUN
    sleep(2.5)
    key("Escape")
    # flip I0: the traffic light starts
    R.cmd("tp Dev -0.5 -58.0 11 180 10")
    sleep(1.5)
    mark("run")
    lever(True)
    sleep(13)
    # the online view while it runs
    R.cmd("tp Dev 0 -60 4.2 180 8")
    sleep(1)
    mark("online")
    click(360, 640, 3)
    sleep(7)
    key("Escape")
    sleep(1)
    mark("end")
    ff.communicate(b"q")
    key("F1")
    with open(os.path.join(OUT, "take.json"), "w") as f:
        json.dump(marks, f)
    print("take ok")
