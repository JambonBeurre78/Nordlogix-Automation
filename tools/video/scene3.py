# Cable network scene: 3-section cabinet (front south) fed by a creative power feed through field cables, cables to
# the inputs, the lamp and the motor terminal (with a riser up and over), two wireless modems bridging a far input.
import os
from rcon import Rcon

SEC = "mcautomation:cabinet_section[facing=south,half=%s,left=%s,right=%s" + (",open=true" if os.environ.get("OPEN") else "") + "]"


def slots(*ids):
    items = ",".join('{Slot:%d,id:"mcautomation:module_%s",count:1}' % (i, k) for i, k in enumerate(ids) if k)
    return "{Slots:{Size:8,Items:[%s]}}" % items


C = "mcautomation:field_cable"
CMDS = [
    "gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000", "weather clear",
    "fill -14 -60 -6 14 -50 12 air", "fill -14 -61 -6 14 -61 12 smooth_stone",
]
for i, x in enumerate((-2, -1, 0)):
    left, right = ("true" if i > 0 else "false"), ("true" if i < 2 else "false")
    CMDS.append("setblock %d -60 0 %s" % (x, SEC % ("lower", left, right)))
    CMDS.append("setblock %d -59 0 %s" % (x, SEC % ("upper", left, right)))
CMDS += [
    "data merge block -2 -60 0 " + slots("psu", "cpu", "di8", "do8"),
    "data merge block -1 -60 0 " + slots("vfd", "vfd"),
    "data merge block 0 -60 0 " + slots("psu"),
    # main cable along the front, power feed at its west end
    "fill -9 -60 1 4 -60 1 " + C,
    "setblock -10 -60 1 mcautomation:creative_power_feed",
    # inputs on a branch to the east
    "fill 4 -60 2 4 -60 3 " + C,
    "setblock 5 -60 3 mcautomation:input_module[facing=south,channel=0]", "setblock 5 -60 4 lever[face=floor,facing=south]",
    "setblock 3 -60 3 mcautomation:input_module[facing=south,channel=1]", "setblock 3 -60 4 lever[face=floor,facing=south]",
    "setblock 4 -60 4 mcautomation:input_module[facing=south,channel=2]", "setblock 4 -60 5 lever[face=floor,facing=south]",
    # lamp output, on a riser
    "fill -5 -60 2 -5 -58 2 " + C, "setblock -5 -57 2 mcautomation:output_module[facing=south,channel=0]", "setblock -5 -56 2 redstone_lamp",
    # motor terminal on the Create motor
    "fill -8 -60 2 -8 -60 3 " + C,
    "setblock -8 -60 4 mcautomation:motor_terminal[facing=south,channel=0]",
    "setblock -8 -60 5 create:creative_motor[facing=west]",
    "fill -9 -60 5 -11 -60 5 create:shaft[axis=x]",
    "setblock -12 -60 5 create:encased_fan[facing=west]",
    # wireless: a modem on the main cable, another far away with its own cable and an input
    "setblock 1 -60 2 mcautomation:wireless_modem[facing=south]",
    "fill 1 -60 3 1 -60 3 air",
    "fill 10 -60 8 12 -60 8 " + C,
    "setblock 10 -60 9 mcautomation:wireless_modem[facing=south]",
    "setblock 12 -60 9 mcautomation:input_module[facing=south,channel=3]", "setblock 12 -60 10 lever[face=floor,facing=south]",
    "kill @e[type=item]",
]

if __name__ == "__main__":
    r = Rcon()
    for c in CMDS:
        out = r.cmd(c)
        if "rror" in out or "nknown" in out or "nvalid" in out:
            print(c, "->", out)
    print("scene ok")
