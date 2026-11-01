#!/usr/bin/env python3
"""Writes the project files of the /mca demo lessons (src/main/resources/mcautomation_ai/demos/*.json) from the ladder
definitions below and the Structured Text sources in tools/demos/*.st. ASCII only. Run from the repository root."""
import json, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src/main/resources/mcautomation_ai/demos")
SRC = os.path.join(ROOT, "tools/demos")


def st(name):
    with open(os.path.join(SRC, name + ".st")) as f:
        return f.read()


def tag(name, addr, comment=""):
    assert len(name) <= 24 and len(comment) <= 24, (name, comment)
    t = {"name": name, "address": addr}
    if comment:
        t["comment"] = comment
    return t


def net(n, title, a, out, b=None):
    assert len(title) <= 24, title
    r = {"n": n, "title": title, "a": a, "out": out}
    if b:
        r["b"] = b
    return r


def call(block):
    return {"n": 1, "title": "Main: calls " + block, "a": [], "out": {"op": "CALL", "operand": block}}


def block(name, src):
    return {"name": name, "st": src, "stVersion": 2}


projects = {}

projects["basics"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("Start_PB", "%I0.0", "green button"),
        tag("Stop_PB", "%I0.1", "red button"),
        tag("Enable", "%I0.2", "lever, must be ON"),
        tag("Run", "%M0.0", "latch: machine running"),
        tag("Run_Lamp", "%Q0.0", "lime lamp"),
        tag("Blink_A", "%T0", "TON 0.5 s, phase A"),
        tag("Blink_B", "%T1", "TON 0.5 s, phase B"),
        tag("Blink_Lamp", "%Q0.1", "yellow lamp"),
    ],
    "networks": [
        net(1, "Start/stop self-hold", ["Start_PB", "/Stop_PB", "Enable"], {"op": "COIL", "operand": "Run"}, b=["Run", "/Stop_PB", "Enable"]),
        net(2, "Run lamp", ["Run"], "Run_Lamp"),
        net(3, "Blinker A: on-delay", ["Run", "/Blink_B"], {"op": "TON", "operand": "Blink_A", "preset": "0.5s"}),
        net(4, "Blinker B: off phase", ["Blink_A"], {"op": "TON", "operand": "Blink_B", "preset": "0.5s"}),
        net(5, "Blink lamp = phase A", ["Blink_A"], "Blink_Lamp"),
    ],
}

projects["counter"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("Part_PB", "%I0.0", "green: +1 part"),
        tag("Remove_PB", "%I0.1", "yellow: -1 part"),
        tag("Reset_PB", "%I0.2", "red: reset"),
        tag("Batch_Done", "%Q0.0", "lime lamp"),
        tag("Filling", "%Q0.1", "red lamp"),
        tag("HMI_Part", "%M0.0", "HMI button +1"),
        tag("HMI_Remove", "%M0.1", "HMI button -1"),
        tag("HMI_Reset", "%M0.2", "HMI button reset"),
        tag("Count", "%MW0", "parts counted"),
        tag("Target", "%MW1", "batch size (HMI)"),
    ],
    "networks": [call("COUNT_BATCH")],
    "blocks": [block("COUNT_BATCH", st("counter"))],
}

projects["traffic"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("Ped_PB", "%I0.0", "blue: pedestrian"),
        tag("Night", "%I0.1", "lever: night mode"),
        tag("Car_Red", "%Q0.0"),
        tag("Car_Yellow", "%Q0.1"),
        tag("Car_Green", "%Q0.2"),
        tag("Ped_Red", "%Q0.3"),
        tag("Ped_Green", "%Q0.4"),
    ],
    "networks": [call("TRAFFIC")],
    "blocks": [block("TRAFFIC", st("traffic"))],
}

projects["analog"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("Use_Sun", "%I0.0", "lever: daylight"),
        tag("High_Alarm", "%Q0.0", "red lamp, above 80 %"),
        tag("Hopper_Raw", "%IW0", "hopper, 0..15"),
        tag("Sun_Raw", "%IW1", "daylight, 0..15"),
        tag("Out_Pct", "%QW0", "to the AQ-4 lamp bar"),
        tag("Level_Pct", "%MW0", "scaled level, 0..100"),
    ],
    "networks": [call("SCALE")],
    "blocks": [block("SCALE", st("analog"))],
}

projects["drive"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("HMI_Start", "%M0.0", "HMI Start button"),
        tag("HMI_Stop", "%M0.1", "HMI Stop button"),
        tag("HMI_Reset", "%M0.2", "HMI fault reset"),
        tag("HMI_Reverse", "%M0.3", "HMI reverse toggle"),
        tag("Drv_Running", "%M1.0", "drive status bit 1"),
        tag("At_Speed", "%M1.1", "drive status bit 2"),
        tag("Drv_Fault", "%M1.2", "drive status bit 3"),
        tag("Drv_Braking", "%M1.3", "drive status bit 4"),
        tag("HMI_Preset", "%MW0", "preset 0..15 (HMI)"),
        tag("Speed_Rpm", "%MW1", "actual speed"),
    ],
    "networks": [call("DRIVE1")],
    "blocks": [block("DRIVE1", st("drive"))],
}

projects["robot"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("HMI_Start", "%M0.0", "HMI Start button"),
        tag("HMI_Stop", "%M0.1", "HMI Stop button"),
        tag("HMI_Reset", "%M0.2", "HMI reset (fault, count)"),
        tag("Rob_Running", "%M1.0", "robot status bit 1"),
        tag("Rob_Waiting", "%M1.1", "robot status bit 4"),
        tag("Rob_Holding", "%M1.2", "robot status bit 5"),
        tag("Rob_Fault", "%M1.3", "robot status bit 3"),
        tag("Step_No", "%MW0", "program step 1..5"),
        tag("Parts", "%MW1", "ingots delivered"),
    ],
    "networks": [call("ROBOT1")],
    "blocks": [block("ROBOT1", st("robot"))],
}

def robot_tags(extra=()):
    return [
        tag("HMI_Start", "%M0.0", "HMI Start button"),
        tag("HMI_Stop", "%M0.1", "HMI Stop button"),
        tag("HMI_Reset", "%M0.2", "HMI reset (fault, count)"),
        tag("Rob_Running", "%M1.0", "robot status bit 1"),
        tag("Rob_Waiting", "%M1.1", "robot status bit 4"),
        tag("Rob_Holding", "%M1.2", "robot status bit 5"),
        tag("Rob_Fault", "%M1.3", "robot status bit 3"),
    ] + list(extra)


projects["robot_sort"] = {
    "format": "nx-studio-2",
    "tags": robot_tags([
        tag("Step_No", "%MW0", "program step 1..11"),
        tag("Bin_Ores", "%MW1", "items in bin A (ores)"),
        tag("Bin_Food", "%MW2", "items in bin B (food)"),
        tag("Bin_Other", "%MW3", "items in bin C (rest)"),
        tag("Sorted", "%MW4", "items sorted in total"),
    ]),
    "networks": [call("SORT1")],
    "blocks": [block("SORT1", st("robot_sort"))],
}

projects["robot_palletize"] = {
    "format": "nx-studio-2",
    "tags": robot_tags([
        tag("Reset_PB", "%I0.0", "red button: new pallet"),
        tag("Full_Lamp", "%Q0.0", "lamp: pallet full"),
        tag("Pallet_Full", "%M1.4", "all four pallets full"),
        tag("Pallet_No", "%MW0", "pallet being filled 1..4"),
        tag("Pal1", "%MW1", "parts in pallet 1"),
        tag("Pal2", "%MW2", "parts in pallet 2"),
        tag("Pal3", "%MW3", "parts in pallet 3"),
        tag("Pal4", "%MW4", "parts in pallet 4"),
        tag("Total", "%MW5", "parts palletized"),
    ]),
    "networks": [call("PALLET1")],
    "blocks": [block("PALLET1", st("robot_palletize"))],
}

projects["robot_tending"] = {
    "format": "nx-studio-2",
    "tags": robot_tags([
        tag("Machine_Done", "%M1.4", "furnace finished"),
        tag("Machine_Busy", "%M1.5", "furnace cooking"),
        tag("Step_No", "%MW0", "program step 1..6"),
        tag("Parts", "%MW1", "ingots delivered"),
    ]),
    "networks": [call("TEND1")],
    "blocks": [block("TEND1", st("robot_tending"))],
}

projects["robot_cell"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("HMI_Start", "%M0.0", "HMI Start button"),
        tag("HMI_Stop", "%M0.1", "HMI Stop button"),
        tag("HMI_EStop", "%M0.2", "HMI emergency stop"),
        tag("HMI_Reset", "%M0.3", "HMI reset, E-stop off"),
        tag("A_Running", "%M1.0", "robot A running"),
        tag("A_Waiting", "%M1.1", "robot A waiting"),
        tag("A_Fault", "%M1.2", "robot A fault"),
        tag("B_Running", "%M1.3", "robot B running"),
        tag("B_Waiting", "%M1.4", "robot B waiting"),
        tag("B_Fault", "%M1.5", "robot B fault"),
        tag("Cell_Run", "%M1.6", "cell running"),
        tag("Cell_EStop", "%M1.7", "E-stop latched"),
        tag("A_At_Buffer", "%M2.0", "A holds the buffer"),
        tag("B_At_Buffer", "%M2.1", "B holds the buffer"),
        tag("Buffer_Count", "%MW0", "parts in the buffer"),
        tag("Moved", "%MW1", "parts in the output"),
    ],
    "networks": [call("CELL1")],
    "blocks": [block("CELL1", st("robot_cell"))],
}


def bits(names, first_byte):
    out = []
    for i, (n, c) in enumerate(names):
        out.append(tag(n, "%%M%d.%d" % (first_byte + i // 8, i % 8), c))
    return out


projects["robot_factory"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("HMI_Start", "%M0.0", "HMI Start button"),
        tag("HMI_Stop", "%M0.1", "HMI Stop button"),
        tag("HMI_EStop", "%M0.2", "HMI emergency stop"),
        tag("HMI_Reset", "%M0.3", "HMI reset, E-stop off"),
        tag("EStop_PB", "%I0.0", "red mushroom button"),
        tag("Light_Red", "%Q0.0", "stack light red"),
        tag("Light_Amber", "%Q0.1", "stack light amber"),
        tag("Light_Green", "%Q0.2", "stack light green"),
    ] + bits([
        ("Line_Run", "line running"), ("Al_EStop", "#alarm E-stop"), ("Al_Fault", "#alarm robot fault"),
        ("Al_BinIron", "#alarm iron bin full"), ("Al_BinGold", "#alarm gold bin full"), ("Pallet_Full", "all pallets full"),
        ("R1_Run", "robot 1 running"), ("R1_Wait", "robot 1 waiting"), ("R2_Run", "robot 2 running"), ("R2_Wait", "robot 2 waiting"),
        ("R3_Run", "robot 3 running"), ("R3_Wait", "robot 3 waiting"), ("R4_Run", "robot 4 running"), ("R4_Wait", "robot 4 waiting"),
    ], 1) + [
        tag("Loaded", "%MW0", "raw items in furnaces"),
        tag("Unloaded", "%MW1", "ingots on the line"),
        tag("Iron_Bin", "%MW2", "ingots in the iron bin"),
        tag("Gold_Bin", "%MW3", "ingots in the gold bin"),
        tag("Pallets_Done", "%MW4", "parts palletized"),
        tag("Per_Minute", "%MW5", "parts per minute"),
    ],
    "networks": [call("FACTORY1")],
    "blocks": [block("FACTORY1", st("robot_factory"))],
}

projects["mega_factory"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("HMI_Start", "%M0.0", "HMI Start button"),
        tag("HMI_Stop", "%M0.1", "HMI Stop button"),
        tag("HMI_EStop", "%M0.2", "HMI emergency stop"),
        tag("HMI_Reset", "%M0.3", "HMI reset, E-stop off"),
        tag("EStop_PB", "%I0.0", "red mushroom button"),
        tag("Light_Red", "%Q0.0", "stack light red"),
        tag("Light_Amber", "%Q0.1", "stack light amber"),
        tag("Light_Green", "%Q0.2", "stack light green"),
    ] + bits([
        ("Line_Run", "line running"), ("Al_EStop", "#alarm E-stop"), ("Al_Fault", "#alarm robot fault"),
        ("R1_Run", "robot 1 running"), ("R1_Wait", "robot 1 waiting"), ("R2_Run", "robot 2 running"), ("R2_Wait", "robot 2 waiting"),
        ("R3_Run", "robot 3 running"), ("R3_Wait", "robot 3 waiting"),
    ], 1) + [
        tag("Palletized", "%MW0", "items in the pallets"),
        tag("Per_Minute", "%MW1", "items per minute"),
    ],
    "networks": [call("MEGA1")],
    "blocks": [block("MEGA1", st("mega_factory"))],
}

os.makedirs(OUT, exist_ok=True)
projects["sensors"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("Ind_Det", "%I0.0", "inductive: metal"),
        tag("Cap_Det", "%I0.1", "capacitive: anything"),
        tag("Photo_Det", "%I0.2", "photoelectric beam"),
        tag("Hall_Det", "%I0.3", "Hall: a magnet"),
        tag("Limit_Det", "%I0.4", "limit switch"),
        tag("Level_High", "%I0.5", "level high switch"),
        tag("Lamp_Ind", "%Q0.0", "lamp: inductive"),
        tag("Lamp_Cap", "%Q0.1", "lamp: capacitive"),
        tag("Lamp_Photo", "%Q0.2", "lamp: beam"),
        tag("Lamp_Hall", "%Q0.3", "lamp: Hall"),
        tag("Lamp_Limit", "%Q0.4", "lamp: limit switch"),
        tag("Lamp_Level", "%Q0.5", "lamp: level high"),
        tag("Level_Raw", "%IW5", "level sensor, percent"),
        tag("HMI_Reset", "%M0.0", "HMI: reset the beam coun"),
        tag("Level_Pct", "%MW0", "level of the cauldron, %"),
        tag("Beam_Count", "%MW1", "beam crossings counted"),
    ],
    "networks": [call("SENSORS")],
    "blocks": [block("SENSORS", st("sensors"))],
}

projects["encoder"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("HMI_Start", "%M0.0", "HMI Start button"),
        tag("HMI_Stop", "%M0.1", "HMI Stop button"),
        tag("HMI_CountReset", "%M0.2", "HMI: count to 0"),
        tag("HMI_Preset", "%M0.3", "HMI: load 1000"),
        tag("Drv_Running", "%M1.0", "drive running"),
        tag("Cmp_Hit", "%M1.1", "count >= compare"),
        tag("Counting_Up", "%M1.2", "counting up"),
        tag("Angle_Raw", "%IW0", "angle sensor, degrees"),
        tag("HMI_Speed", "%MW0", "speed preset 0..15 (HMI)"),
        tag("Count", "%MW1", "encoder count"),
        tag("Rpm", "%MW2", "shaft speed, rpm"),
        tag("Revs", "%MW3", "revolutions"),
        tag("Angle", "%MW4", "shaft angle, degrees"),
    ],
    "networks": [call("ENCODER")],
    "blocks": [block("ENCODER", st("encoder"))],
}

projects["servo"] = {
    "format": "nx-studio-2",
    "tags": [
        tag("Home_Switch", "%I0.0", "Hall sensor: home"),
        tag("HMI_Power", "%M0.0", "HMI Power (toggle)"),
        tag("HMI_Reset", "%M0.1", "HMI fault reset"),
        tag("HMI_Home", "%M0.2", "HMI Home"),
        tag("HMI_Stop", "%M0.3", "HMI Stop"),
        tag("HMI_Go0", "%M0.4", "HMI: go to 0"),
        tag("HMI_Go1", "%M0.5", "HMI: go to 90"),
        tag("HMI_Go2", "%M0.6", "HMI: go to 180"),
        tag("HMI_Go3", "%M0.7", "HMI: go to 270"),
        tag("Svo_Ready", "%M1.0", "servo ready"),
        tag("Svo_Moving", "%M1.1", "servo moving"),
        tag("Svo_InPos", "%M1.2", "in position"),
        tag("Svo_Fault", "%M1.3", "servo fault"),
        tag("Svo_Homed", "%M1.4", "homed"),
        tag("Pos_Deg", "%MW0", "position, degrees"),
        tag("Speed_Rpm", "%MW1", "speed, rpm"),
        tag("Target_Deg", "%MW2", "last target, degrees"),
        tag("Fault_Code", "%MW3", "servo fault code"),
    ],
    "networks": [call("SERVO")],
    "blocks": [block("SERVO", st("servo"))],
}

for name, p in projects.items():
    with open(os.path.join(OUT, name + ".json"), "w") as f:
        json.dump(p, f, indent=2)
        f.write("\n")
    print("wrote", name)
