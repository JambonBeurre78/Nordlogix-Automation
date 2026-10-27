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

os.makedirs(OUT, exist_ok=True)
for name, p in projects.items():
    with open(os.path.join(OUT, name + ".json"), "w") as f:
        json.dump(p, f, indent=2)
        f.write("\n")
    print("wrote", name)
