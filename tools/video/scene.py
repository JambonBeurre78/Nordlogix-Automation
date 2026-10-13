# Demo scene of the prototype on the flat dev world: the cabinet (front south), a traffic light on Q0..Q2, two
# levers on I0 / I1. ASCII only.
from rcon import Rcon

CMDS = [
    "gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000", "weather clear",
    "fill -12 -60 -6 12 -50 10 air", "fill -12 -61 -6 12 -61 10 smooth_stone",
    # traffic light: modules behind the lamps, coloured glass in front
    "setblock -3 -60 0 mcautomation:output_module[facing=south,channel=0]",
    "setblock -3 -59 0 mcautomation:output_module[facing=south,channel=1]",
    "setblock -3 -58 0 mcautomation:output_module[facing=south,channel=2]",
    "setblock -3 -60 1 redstone_lamp", "setblock -3 -59 1 redstone_lamp", "setblock -3 -58 1 redstone_lamp",
    "setblock -3 -60 2 lime_stained_glass", "setblock -3 -59 2 yellow_stained_glass", "setblock -3 -58 2 red_stained_glass",
    "fill -3 -57 0 -3 -57 2 smooth_stone_slab",
    # inputs: I0 = enable, I1 = stop
    "setblock 2 -60 2 mcautomation:input_module[facing=south,channel=0]", "setblock 2 -60 3 lever[face=floor,facing=south]",
    "setblock 4 -60 0 mcautomation:input_module[facing=south,channel=1]", "setblock 4 -60 1 lever[face=floor,facing=south]",
    # the cabinet, last: it links every module around it
    "setblock 0 -60 0 mcautomation:nordlogix_cabinet[facing=south,cell=0]",
    "setblock -1 -60 0 mcautomation:nordlogix_cabinet[facing=south,cell=1]",
    "setblock 0 -59 0 mcautomation:nordlogix_cabinet[facing=south,cell=2]",
    "setblock -1 -59 0 mcautomation:nordlogix_cabinet[facing=south,cell=3]",
]

if __name__ == "__main__":
    r = Rcon()
    for c in CMDS:
        r.cmd(c)
    r.cmd("kill @e[type=item]")
    print("scene ok")
