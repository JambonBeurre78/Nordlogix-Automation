# Test scene of the modular cabinet: 3 sections (front south), rack filled, inputs I0 start / I1 stop / I2 fast,
# Q0 running lamp, drive D0 on a motor terminal next to a Create creative motor turning a shaft and a fan. ASCII only.
from rcon import Rcon

import os
SEC = "mcautomation:cabinet_section[facing=south,half=%s,left=%s,right=%s" + (",open=true" if os.environ.get("OPEN") else "") + "]"


def slots(*ids):
    items = ",".join('{Slot:%d,id:"mcautomation:module_%s",count:1}' % (i, k) for i, k in enumerate(ids) if k)
    return "{Slots:{Size:8,Items:[%s]}}" % items


CMDS = [
    "gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000", "weather clear",
    "fill -12 -60 -6 12 -50 10 air", "fill -12 -61 -6 12 -61 10 smooth_stone",
]
for i, x in enumerate((-2, -1, 0)):
    left, right = ("true" if i > 0 else "false"), ("true" if i < 2 else "false")
    CMDS.append("setblock %d -60 0 %s" % (x, SEC % ("lower", left, right)))
    CMDS.append("setblock %d -59 0 %s" % (x, SEC % ("upper", left, right)))
CMDS += [
    "data merge block -2 -60 0 " + slots("psu", "cpu", "di8", "do8"),
    "data merge block -1 -60 0 " + slots("vfd", "vfd"),
    "data merge block 0 -60 0 " + slots("psu"),
    # inputs on the right, lamp on the left
    "setblock 2 -60 2 mcautomation:input_module[facing=south,channel=0]", "setblock 2 -60 3 lever[face=floor,facing=south]",
    "setblock 3 -60 2 mcautomation:input_module[facing=south,channel=1]", "setblock 3 -60 3 lever[face=floor,facing=south]",
    "setblock 4 -60 2 mcautomation:input_module[facing=south,channel=2]", "setblock 4 -60 3 lever[face=floor,facing=south]",
    "setblock -4 -60 1 mcautomation:output_module[facing=south,channel=0]", "setblock -4 -59 1 redstone_lamp",
    # the motor: terminal box on a Create creative motor, shaft, fan
    "setblock -7 -60 3 mcautomation:motor_terminal[facing=south,channel=0]",
    "setblock -7 -60 4 create:creative_motor[facing=west]",
    "fill -8 -60 4 -10 -60 4 create:shaft[axis=x]",
    "setblock -11 -60 4 create:encased_fan[facing=west]",
    "kill @e[type=item]",
]

if __name__ == "__main__":
    r = Rcon()
    for c in CMDS:
        out = r.cmd(c)
        if "rror" in out or "nknown" in out or "nvalid" in out:
            print(c, "->", out)
    print("scene ok")
