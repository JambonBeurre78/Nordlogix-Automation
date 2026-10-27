#!/usr/bin/env python3
"""Writes the LAD / FBD versions of the /mca demo lessons (src/main/resources/mcautomation_ai/demos/<name>_lad.json and
analog_fbd.json) next to the Structured Text ones. The tags come from the ST project of the same name (so the HMI pages and the
signs keep working); the logic is rebuilt with contacts, coils, conditions and library boxes. ASCII only. Run from the repository root."""
import json, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src/main/resources/mcautomation_ai/demos")


def base(name):
    with open(os.path.join(OUT, name + ".json")) as f:
        return json.load(f)


def tag(name, addr, comment=""):
    t = {"name": name, "address": addr}
    if comment:
        t["comment"] = comment
    return t


def net(title, a=None, out=None, b=None, cond=None, comment=None, lang="LAD"):
    r = {"title": title, "lang": lang, "a": a or []}
    if b:
        r["b"] = b
    if cond:
        r["cond"] = cond
    if comment:
        r["comment"] = comment
    if out is not None:
        r["out"] = out
    return r


def box(code):
    return {"op": "BOX", "code": code}


def coil(tagname):
    return {"op": "COIL", "operand": tagname}


def number(nets):
    for i, n in enumerate(nets):
        n["n"] = i + 1
    return nets


def project(name, extra_tags, block, nets, lang=None):
    p = base(name)
    p["tags"] = p["tags"] + extra_tags
    if lang:
        for n in nets:
            n["lang"] = lang
    old = p["blocks"][0]["name"]
    p["blocks"] = [{"name": old, "networks": number(nets)}]
    return p


projects = {}

# ---- lesson 2: counter
projects["counter_lad"] = project("counter", [tag("Down", "%M2.0", "count down only above 0"), tag("Cv", "%MW2", "counter value (INT)")], "COUNT_BATCH", [
    net("Default batch: 5 parts", cond='FIRST_SCAN() AND "Target" < 1.0', out=box('"Target" := MOVE(IN := 5.0);'),
        comment="First scan only. Afterwards the HMI set point owns Target."),
    net("Remove a part (only above 0)", a=["Remove_PB"], b=["HMI_Remove"], cond='"Count" > 0.0', out=coil("Down")),
    net("Up / down counter", out=box('CTUD(CU := "Part_PB" OR "HMI_Part", CD := "Down", R := "Reset_PB" OR "HMI_Reset", LD := FALSE, '
                                     'PV := REAL_TO_INT("Target"), QU => "Batch_Done", CV => %MW2)'),
        comment="CU counts up on every rising edge, CD counts down, R resets. QU is TRUE when CV has reached PV: the batch is complete."),
    net("Count for the HMI", out=box('"Count" := INT_TO_REAL(%MW2);'), comment="Tags that hold numbers are REAL, so convert."),
    net("Filling lamp", a=["/Batch_Done"], out=coil("Filling")),
])

# ---- lesson 3: traffic light (state in %MW5: 0 green, 1 yellow, 2 red, 3 red+yellow, 4 night)
ST = "%MW5"
projects["traffic_lad"] = project("traffic", [tag("Req", "%M2.0", "pedestrian request"), tag("TQ", "%M2.1", "phase timer done"),
                                              tag("T3", "%M2.2", "3 s into the phase"), tag("Flash", "%M2.3", "night blinker")], "TRAFFIC", [
    net("Pedestrian request", a=["Ped_PB"], out={"op": "SET", "operand": "Req"}, comment="Remembered until the pedestrians have had their green."),
    net("Night starts", cond='"Night" AND %MW5 <> 4', out=box('%MW5 := MOVE(IN := 4);'), comment="Phase word %MW5: 0 green, 1 yellow, 2 red, 3 red+yellow, 4 night."),
    net("Night ends: red", cond='NOT "Night" AND %MW5 = 4', out=box('%MW5 := MOVE(IN := 2);')),
    net("Phase timer", out=box('TON(IN := %MW5 = %MW6, PT := DINT_TO_TIME(MUX(%MW5, 8000, 2000, SEL("Req", 3000, 6000), 1000, 1000)), Q => "TQ")'),
        comment="Runs while we stay in the same phase (%MW6 is the previous phase). PT depends on the phase: green 8 s, yellow 2 s, red 3 s (6 s with a request), 1 s otherwise."),
    net("3 s into the phase", out=box('TON(IN := %MW5 = %MW6, PT := T#3s, Q => "T3")')),
    net("Remember the phase", out=box('%MW6 := MOVE(IN := %MW5);')),
    net("Green -> yellow", cond='%MW5 = 0 AND %MW5 = %MW6 AND ("TQ" OR ("Req" AND "T3"))', out=box('%MW5 := MOVE(IN := 1);'),
        comment="Green ends after 8 s, or 3 s after a pedestrian pressed the button. %MW5 = %MW6 means the phase did not change yet in this scan: one transition per scan."),
    net("Yellow -> red", cond='%MW5 = 1 AND %MW5 = %MW6 AND "TQ"', out=box('%MW5 := MOVE(IN := 2);')),
    net("Red -> prepare", cond='%MW5 = 2 AND %MW5 = %MW6 AND "TQ"', out=box('%MW5 := MOVE(IN := 3);')),
    net("Prepare -> green", cond='%MW5 = 3 AND %MW5 = %MW6 AND "TQ"', out=box('%MW5 := MOVE(IN := 0);')),
    net("Request served", cond='%MW5 = 3 AND %MW6 = 2', out={"op": "RESET", "operand": "Req"}),
    net("No request at night", cond='%MW5 = 4', out={"op": "RESET", "operand": "Req"}),
    net("Night blinker", out=box('BLINK(ENABLE := %MW5 = 4, TIMEHIGH := T#500ms, TIMELOW := T#500ms, OUT => "Flash")')),
    net("Car red", cond='%MW5 = 2 OR %MW5 = 3', out=coil("Car_Red")),
    net("Car yellow", cond='%MW5 = 1 OR %MW5 = 3 OR (%MW5 = 4 AND "Flash")', out=coil("Car_Yellow")),
    net("Car green", cond='%MW5 = 0', out=coil("Car_Green")),
    net("Pedestrians green", cond='%MW5 = 2 AND "Req"', out=coil("Ped_Green")),
    net("Pedestrians red", cond='NOT ("Req" AND %MW5 = 2) AND %MW5 <> 4', out=coil("Ped_Red")),
])

# ---- lesson 4: analog
analog = [
    net("Select the raw value", out=box('"Raw" := SEL(G := "Use_Sun", IN0 := "Hopper_Raw", IN1 := "Sun_Raw");'),
        comment="Analog inputs are redstone strengths 0..15. The lever picks the daylight sensor or the hopper."),
    net("Normalise 0..15 to 0..1", out=box('"Norm" := NORM_X(MIN := 0.0, VALUE := "Raw", MAX := 15.0);')),
    net("Scale 0..1 to 0..100 %", out=box('"Level_Pct" := SCALE_X(MIN := 0.0, VALUE := "Norm", MAX := 100.0);')),
    net("Analog output: lamp bar", out=box('"Out_Pct" := MOVE(IN := "Level_Pct");')),
    net("High alarm above 80 %", cond='"Level_Pct" > 80.0', out=coil("High_Alarm"), comment="A comparison gives a BOOL: a digital output."),
]
extra_analog = [tag("Raw", "%MW1", "selected raw value"), tag("Norm", "%MW2", "same, 0.0 .. 1.0")]
projects["analog_lad"] = project("analog", extra_analog, "SCALE", json.loads(json.dumps(analog)))
projects["analog_fbd"] = project("analog", extra_analog, "SCALE", json.loads(json.dumps(analog)), lang="FBD")

# ---- lesson 5/6: drive
projects["drive_lad"] = project("drive", [tag("Run", "%M2.0", "run command (latched)")], "DRIVE1", [
    net("First scan: preset 3 (96 rpm)", cond="FIRST_SCAN()", out=box('"HMI_Preset" := MOVE(IN := 3.0);')),
    net("Run latch: Start sets, Stop or a fault clears", a=["HMI_Start", "/HMI_Stop", "/Drv_Fault"], b=["Run", "/HMI_Stop", "/Drv_Fault"], out=coil("Run")),
    net("Drive control word", out=box('DRIVE_CTRL(RUN := "Run", REVERSE := "HMI_Reverse", RESET := "HMI_Reset", PRESET := REAL_TO_INT("HMI_Preset"), STATUS := %IW8, '
                                      'CTRL => %QW8, RUNNING => "Drv_Running", AT_SPEED => "At_Speed", FAULT => "Drv_Fault", BRAKING => "Drv_Braking")'),
        comment="DRIVE_CTRL packs the control word of the VF-2 drive (device 1: %QW8) and unpacks its status word (%IW8)."),
    net("Actual speed for the HMI", out=box('"Speed_Rpm" := INT_TO_REAL(%IW9);')),
])

# ---- lesson 7: robot
projects["robot_lad"] = project("robot", [tag("Run", "%M2.0", "run command (latched)"), tag("Was4", "%M2.1", "step 4 on the last scan"),
                                          tag("Carried", "%MW2", "items in the gripper")], "ROBOT1", [
    net("Run latch: Start sets, Stop clears", a=["HMI_Start", "/HMI_Stop"], b=["Run", "/HMI_Stop"], out=coil("Run")),
    net("Reset the count", cond='"HMI_Reset"', out=box('"Parts" := MOVE(IN := 0.0);')),
    net("Robot control word", out=box('ROBOT_CTRL(RUN := "Run", RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, '
                                      'CTRL => %QW8, RUNNING => "Rob_Running", WAITING => "Rob_Waiting", HOLDING => "Rob_Holding", FAULT => "Rob_Fault", STEP_NO => %MW4)'),
        comment="ROBOT_CTRL packs the control word of the RA-6 robot (device 1: %QW8) and unpacks its status words (%IW8, %IW9). The step number goes to %MW4."),
    net("Speed override 100 %", out=box('%QW9 := MOVE(IN := 100);')),
    net("Step 4: remember what the gripper carries", cond='%MW4 = 4', out=box('"Carried" := INT_TO_REAL(%IW10);')),
    net("Step 4 just ended: count the delivery", cond='"Was4" AND %MW4 <> 4', out=box('"Parts" := ADD(IN1 := "Parts", IN2 := "Carried");')),
    net("Remember step 4", out=box('"Was4" := EQ(IN1 := %MW4, IN2 := 4);')),
    net("Step number for the HMI", out=box('"Step_No" := INT_TO_REAL(%MW4);')),
])

for name, p in projects.items():
    with open(os.path.join(OUT, name + ".json"), "w") as f:
        json.dump(p, f, indent=2)
        f.write("\n")
    print("wrote", name)
