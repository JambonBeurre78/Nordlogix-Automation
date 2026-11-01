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

# ---- lesson 7: robot (the control word is built with the small robot boxes: HOME, FAULT_RESET, START, chained through %MW5)
projects["robot_lad"] = project("robot", [tag("Run", "%M2.0", "run command (latched)"), tag("Was4", "%M2.1", "step 4 on the last scan"),
                                          tag("Carried", "%MW2", "items in the gripper")], "ROBOT1", [
    net("Run latch: Start sets, Stop clears", a=["HMI_Start", "/HMI_Stop"], b=["Run", "/HMI_Stop"], out=coil("Run")),
    net("Reset the count", cond='"HMI_Reset"', out=box('"Parts" := MOVE(IN := 0.0);')),
    net("Control word: HOME on Start", out=box('ROBOT_HOME(HOME := "HMI_Start", CTRL_IN := 0, CTRL => %MW5)'),
        comment="ROBOT_HOME adds the HOME bit to the control word: a rising Start sends the arm home and sets the program back to step 1."),
    net("Control word: fault reset", out=box('ROBOT_FAULT_RESET(RESET := "HMI_Reset", CTRL_IN := %MW5, CTRL => %MW5)')),
    net("Control word: run program 1", out=box('ROBOT_START(START := "Run", PROGRAM := 0, CTRL_IN := %MW5, CTRL => %QW8)'),
        comment="ROBOT_START adds the run bit and the program number (0..3). The result goes to the control word of device 1: %QW8."),
    net("Robot status", out=box('ROBOT_CTRL(STATUS := %IW8, STEPW := %IW9, RUNNING => "Rob_Running", WAITING => "Rob_Waiting", HOLDING => "Rob_Holding", '
                                'FAULT => "Rob_Fault", STEP_NO => %MW4)'),
        comment="Only the status side of ROBOT_CTRL is used here (its control inputs stay at their default, the word is built above)."),
    net("Speed override 100 %", out=box('%QW9 := MOVE(IN := 100);')),
    net("Step 4: remember what the gripper carries", cond='%MW4 = 4', out=box('"Carried" := INT_TO_REAL(%IW10);')),
    net("Step 4 just ended: count the delivery", cond='"Was4" AND %MW4 <> 4', out=box('"Parts" := ADD(IN1 := "Parts", IN2 := "Carried");')),
    net("Remember step 4", out=box('"Was4" := EQ(IN1 := %MW4, IN2 := 4);')),
    net("Step number for the HMI", out=box('"Step_No" := INT_TO_REAL(%MW4);')),
])

def latch(run, start_rows, stop_rows, title="Run latch: Start sets, Stop clears"):
    """Run := (Run OR start) AND NOT stop, as two rows (parallel branch)."""
    return net(title, a=start_rows + stop_rows, b=[run] + stop_rows, out=coil(run))


def ctrl(inst_pins, status, stepw, ctrl_word, extra_out):
    return box("ROBOT_CTRL(%s, STATUS := %%IW%d, STEPW := %%IW%d, HOME := \"HMI_Start\", CTRL => %%QW%d, %s)" % (inst_pins, status, stepw, ctrl_word, extra_out))


ROBOT_OUT = 'RUNNING => "Rob_Running", WAITING => "Rob_Waiting", HOLDING => "Rob_Holding", FAULT => "Rob_Fault"'

# ---- lesson 8: robot_sort (words: previous step %MW10, carried %MW11, bins %MW12..14, step %MW15)
projects["robot_sort_lad"] = project("robot_sort", [tag("Run", "%M3.0", "run command (latched)")], "SORT1", [
    latch("Run", ["HMI_Start"], ["/HMI_Stop"]),
    net("Reset: ores", cond='"HMI_Reset"', out=box('%MW12 := MOVE(IN := 0);')),
    net("Reset: food", cond='"HMI_Reset"', out=box('%MW13 := MOVE(IN := 0);')),
    net("Reset: other", cond='"HMI_Reset"', out=box('%MW14 := MOVE(IN := 0);')),
    net("Robot control word", out=ctrl('RUN := "Run", RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0', 8, 9, 8, ROBOT_OUT + ", STEP_NO => %MW15"),
        comment="Same wiring as lesson 7: device 1, control word %QW8, status %IW8, step %IW9. HOME := Start sends the arm home before each start."),
    net("Speed override 200 %", out=box('%QW9 := MOVE(IN := 200);')),
    net("Moving to a bin: remember the load", cond='%MW15 = 2 OR %MW15 = 5 OR %MW15 = 8', out=box('%MW11 := MOVE(IN := %IW10);')),
    net("Step 2 over: ores in the bin", cond='%MW10 <> %MW15 AND %MW10 = 2', out=box('%MW12 := ADD(IN1 := %MW12, IN2 := %MW11);')),
    net("Step 5 over: food in the bin", cond='%MW10 <> %MW15 AND %MW10 = 5', out=box('%MW13 := ADD(IN1 := %MW13, IN2 := %MW11);')),
    net("Step 8 over: the rest", cond='%MW10 <> %MW15 AND %MW10 = 8', out=box('%MW14 := ADD(IN1 := %MW14, IN2 := %MW11);')),
    net("Remember the step", out=box('%MW10 := MOVE(IN := %MW15);')),
    net("Step number for the HMI", out=box('"Step_No" := INT_TO_REAL(%MW15);')),
    net("Ores for the HMI", out=box('"Bin_Ores" := INT_TO_REAL(%MW12);')),
    net("Food for the HMI", out=box('"Bin_Food" := INT_TO_REAL(%MW13);')),
    net("Other for the HMI", out=box('"Bin_Other" := INT_TO_REAL(%MW14);')),
    net("Total for the HMI", out=box('"Sorted" := INT_TO_REAL(%MW12 + %MW13 + %MW14);')),
])

# ---- lesson 9: robot_palletize (Pallet %MW10, N %MW11, Total %MW12, step %MW13; Full %M3.1, Was2 %M3.2)
PAL = '%MW10'
projects["robot_palletize_lad"] = project("robot_palletize", [tag("Run", "%M3.0", "run command (latched)"), tag("Full", "%M3.1", "all pallets full"),
                                                              tag("Was2", "%M3.2", "step 2 on the last scan")], "PALLET1", [
    net("Run latch (not when full)", a=["HMI_Start", "/Full", "/HMI_Stop"], b=["Run", "/HMI_Stop"], out=coil("Run")),
    net("Reset: first pallet", cond='"HMI_Reset" OR "Reset_PB"', out=box('%MW10 := MOVE(IN := 0);')),
    net("Reset: parts in pallet", cond='"HMI_Reset" OR "Reset_PB"', out=box('%MW11 := MOVE(IN := 0);')),
    net("Reset: total", cond='"HMI_Reset" OR "Reset_PB"', out=box('%MW12 := MOVE(IN := 0);')),
    net("Reset: not full", cond='"HMI_Reset" OR "Reset_PB"', out={"op": "RESET", "operand": "Full"}),
    net("Robot control word (program = pallet)", out=ctrl('RUN := "Run", RESET := "HMI_Reset" OR "Reset_PB", PROGRAM := %MW10, STEP := FALSE, INPUTS := 0', 8, 9, 8,
                                                          'RUNNING => "Rob_Running", WAITING => "Rob_Waiting", FAULT => "Rob_Fault", STEP_NO => %MW13'),
        comment="The program number of the control word is the pallet being filled (0..3): the robot runs program 1..4."),
    net("Speed override 250 %", out=box('%QW9 := MOVE(IN := 250);')),
    net("Part placed: count it", cond='"Was2" AND %MW13 <> 2', out=box('%MW11 := ADD(IN1 := %MW11, IN2 := 1); %MW12 := ADD(IN1 := %MW12, IN2 := 1);')),
    net("Last pallet full: stop", cond='"Was2" AND %MW13 <> 2 AND %MW11 >= 6 AND %MW10 >= 3', out={"op": "SET", "operand": "Full"}),
    net("Last pallet full: robot off", cond='"Was2" AND %MW13 <> 2 AND %MW11 >= 6 AND %MW10 >= 3', out={"op": "RESET", "operand": "Run"}),
    net("Pallet full: next position", cond='"Was2" AND %MW13 <> 2 AND %MW11 >= 6 AND %MW10 < 3', out=box('%MW10 := ADD(IN1 := %MW10, IN2 := 1);')),
    net("Pallet full: count from 0", cond='"Was2" AND %MW13 <> 2 AND %MW11 >= 6', out=box('%MW11 := MOVE(IN := 0);')),
    net("Remember step 2", out=box('"Was2" := EQ(IN1 := %MW13, IN2 := 2);')),
    net("Pallet 1 for the HMI", out=box('"Pal1" := SEL(G := %MW10 > 0, IN0 := INT_TO_REAL(%MW11), IN1 := 6.0);')),
    net("Pallet 2 for the HMI", out=box('"Pal2" := SEL(G := %MW10 > 1, IN0 := SEL(G := %MW10 = 1, IN0 := 0.0, IN1 := INT_TO_REAL(%MW11)), IN1 := 6.0);')),
    net("Pallet 3 for the HMI", out=box('"Pal3" := SEL(G := %MW10 > 2, IN0 := SEL(G := %MW10 = 2, IN0 := 0.0, IN1 := INT_TO_REAL(%MW11)), IN1 := 6.0);')),
    net("Pallet 4 for the HMI", out=box('"Pal4" := SEL(G := "Full", IN0 := SEL(G := %MW10 = 3, IN0 := 0.0, IN1 := INT_TO_REAL(%MW11)), IN1 := 6.0);')),
    net("Pallet full flag", a=["Full"], out=coil("Pallet_Full")),
    net("Pallet full lamp", a=["Full"], out=coil("Full_Lamp")),
    net("Pallet number", out=box('"Pallet_No" := INT_TO_REAL(%MW10 + 1);')),
    net("Total", out=box('"Total" := INT_TO_REAL(%MW12);')),
])

# ---- lesson 10: robot_tending (Cnt %MW10, carried %MW11, step %MW12; Ready %M3.1, Was5 %M3.2)
projects["robot_tending_lad"] = project("robot_tending", [tag("Run", "%M3.0", "run command (latched)"), tag("Ready", "%M3.1", "machine finished"),
                                                          tag("Was5", "%M3.2", "step 5 on the last scan")], "TEND1", [
    latch("Run", ["HMI_Start"], ["/HMI_Stop"]),
    net("Reset the count", cond='"HMI_Reset"', out=box('%MW10 := MOVE(IN := 0);')),
    net("Machine cycle timer (11 s at step 3)", out=box('TON(IN := %MW12 = 3, PT := T#11s, Q => "Ready")'),
        comment="Runs while the robot waits at step 3; leaving the step restarts it. A real plant would read a sensor here."),
    net("Robot control word (input 1 = machine done)", out=ctrl('RUN := "Run", RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := BOOL_TO_INT("Ready")', 8, 9, 8,
                                                                ROBOT_OUT + ", STEP_NO => %MW12")),
    net("Speed override 100 %", out=box('%QW9 := MOVE(IN := 100);')),
    net("Step 5: remember the load", cond='%MW12 = 5', out=box('%MW11 := MOVE(IN := %IW10);')),
    net("Step 5 over: count the parts", cond='"Was5" AND %MW12 <> 5', out=box('%MW10 := ADD(IN1 := %MW10, IN2 := %MW11);')),
    net("Remember step 5", out=box('"Was5" := EQ(IN1 := %MW12, IN2 := 5);')),
    net("Machine done lamp", a=["Ready"], out=coil("Machine_Done")),
    net("Machine busy lamp", a=["/Ready"], cond='%MW12 = 3', out=coil("Machine_Busy")),
    net("Step number for the HMI", out=box('"Step_No" := INT_TO_REAL(%MW12);')),
    net("Parts for the HMI", out=box('"Parts" := INT_TO_REAL(%MW10);')),
])

# ---- lesson 11: robot_cell (owner %MW10, buffer %MW11, moved %MW12, B carry %MW13, B previous step %MW14, steps A %MW15 B %MW16;
#      EStop %M3.1, A3 %M3.2, B2 %M3.3, InA %M3.4, InB %M3.5)
projects["robot_cell_lad"] = project("robot_cell", [tag("Run", "%M3.0", "cell run (latched)"), tag("EStop", "%M3.1", "e-stop (latched)"),
                                                    tag("A3", "%M3.2", "A at step 3"), tag("B2", "%M3.3", "B at step 2"),
                                                    tag("InA", "%M3.4", "A may use the buffer"), tag("InB", "%M3.5", "B may use the buffer")], "CELL1", [
    net("Run latch (not in e-stop)", a=["HMI_Start", "/EStop", "/HMI_Stop", "/HMI_EStop"], b=["Run", "/HMI_Stop", "/HMI_EStop"], out=coil("Run")),
    net("E-stop on", a=["HMI_EStop"], out={"op": "SET", "operand": "EStop"}),
    net("E-stop released by Reset", a=["HMI_Reset"], out={"op": "RESET", "operand": "EStop"}),
    net("Interlock: grant B", a=["Run", "B_Waiting"], cond='%MW10 = 0 AND %MW16 = 1 AND %MW11 >= 4', out=box('%MW10 := MOVE(IN := 2);'),
        comment="Only one robot at the buffer: owner 0 free, 1 = A, 2 = B. B first when the buffer holds 4 parts."),
    net("Interlock: grant A", a=["Run", "A_Waiting"], cond='%MW10 = 0 AND %MW15 = 2 AND %MW11 <= 12', out=box('%MW10 := MOVE(IN := 1);')),
    net("A is placing", cond='%MW10 = 1 AND %MW15 = 3', out={"op": "SET", "operand": "A3"}),
    net("A done: 4 parts in the buffer", cond='%MW10 = 1 AND "A3" AND %MW15 <> 3', out=box('%MW11 := ADD(IN1 := %MW11, IN2 := 4); %M3.2 := FALSE; %MW10 := MOVE(IN := 0);')),
    net("B is picking", cond='%MW10 = 2 AND %MW16 = 2', out={"op": "SET", "operand": "B2"}),
    net("B done: 4 parts out of the buffer", cond='%MW10 = 2 AND "B2" AND %MW16 <> 2', out=box('%MW11 := SUB(IN1 := %MW11, IN2 := 4); %M3.3 := FALSE; %MW10 := MOVE(IN := 0);')),
    net("A may use the buffer", out=box('"InA" := EQ(IN1 := %MW10, IN2 := 1);')),
    net("B may use the buffer", out=box('"InB" := EQ(IN1 := %MW10, IN2 := 2);')),
    net("Robot A (device 1)", out=ctrl('RUN := "Run", RESET := "EStop" OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := BOOL_TO_INT("InA")', 8, 9, 8,
                                       'RUNNING => "A_Running", WAITING => "A_Waiting", FAULT => "A_Fault", STEP_NO => %MW15')),
    net("Robot B (device 2)", out=ctrl('RUN := "Run", RESET := "EStop" OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := BOOL_TO_INT("InB")', 11, 12, 10,
                                       'RUNNING => "B_Running", WAITING => "B_Waiting", FAULT => "B_Fault", STEP_NO => %MW16')),
    net("Speed override A", out=box('%QW9 := MOVE(IN := 200);')),
    net("Speed override B", out=box('%QW11 := MOVE(IN := 200);')),
    net("B placing: remember the load", cond='%MW16 = 3', out=box('%MW13 := MOVE(IN := %IW13);')),
    net("B placed: count the parts", cond='%MW14 = 3 AND %MW16 <> 3', out=box('%MW12 := ADD(IN1 := %MW12, IN2 := %MW13);')),
    net("Remember B step", out=box('%MW14 := MOVE(IN := %MW16);')),
    net("Cell running", a=["Run", "/EStop"], out=coil("Cell_Run")),
    net("Cell e-stop", a=["EStop"], out=coil("Cell_EStop")),
    net("A at the buffer", a=["InA"], out=coil("A_At_Buffer")),
    net("B at the buffer", a=["InB"], out=coil("B_At_Buffer")),
    net("Buffer count", out=box('"Buffer_Count" := INT_TO_REAL(%MW11);')),
    net("Parts moved", out=box('"Moved" := INT_TO_REAL(%MW12);')),
])

# ---- showcase: robot_factory. Words: stage %MW10, secs %MW11, pallet %MW12, in pallet %MW13, pallets done %MW14, loaded %MW15, unloaded %MW16,
#      iron %MW17, gold %MW18, steps of the robots %MW19..22, previous steps %MW23..26, carried %MW27..30.
#      Bits: Run %M2.6, EStop %M2.7, Full %M3.0, Alarm %M3.1, StageQ %M3.2, SecQ %M3.3, faults F1..F4 %M3.4..%M3.7
def counted(title, cur, prev, carry_word, places, total):
    cond = " OR ".join("%%MW%d = %d" % (prev, n) for n in places)
    return [net(title + ": carried", cond=" OR ".join("%%MW%d = %d" % (cur, n) for n in places), out=box("%%MW%d := MOVE(IN := %%IW%d);" % (carry_word[0], carry_word[1]))),
            net(title + ": counted", cond="%%MW%d = %%MW%d + 1 AND (%s)" % (cur, prev, cond), out=box("%%MW%d := ADD(IN1 := %%MW%d, IN2 := %%MW%d);" % (total, total, carry_word[0]))),
            net(title + ": remember", out=box("%%MW%d := MOVE(IN := %%MW%d);" % (prev, cur)))]


fact_tags = [tag("Run", "%M2.6", "line run (latched)"), tag("EStop", "%M2.7", "e-stop (latched)"), tag("Full", "%M3.0", "pallets full"),
             tag("Alarm", "%M3.1", "any alarm"), tag("StageQ", "%M3.2", "start-up timer"), tag("SecQ", "%M3.3", "one second tick"),
             tag("F1", "%M3.4", "robot 1 fault"), tag("F2", "%M3.5", "robot 2 fault"), tag("F3", "%M3.6", "robot 3 fault"), tag("F4", "%M3.7", "robot 4 fault")]
fact = [
    net("Run latch (not in e-stop)", a=["HMI_Start", "/EStop", "/HMI_Stop", "/HMI_EStop", "/EStop_PB"], b=["Run", "/HMI_Stop", "/HMI_EStop", "/EStop_PB"], out=coil("Run")),
    net("E-stop on", a=["HMI_EStop"], b=["EStop_PB"], out={"op": "SET", "operand": "EStop"}),
    net("Reset: release the e-stop", a=["HMI_Reset"], out={"op": "RESET", "operand": "EStop"}),
    net("Reset: new pallets", a=["HMI_Reset", "Full"], out=box('%MW12 := MOVE(IN := 0); %MW13 := MOVE(IN := 0);')),
    net("Reset: not full", a=["HMI_Reset", "Full"], out={"op": "RESET", "operand": "Full"}),
    net("Start-up timer (1 s)", out=box('TON(IN := "Run" AND %MW10 < 4, PT := T#1s, Q => "StageQ")')),
    net("Next robot", a=["StageQ"], out=box('%MW10 := ADD(IN1 := %MW10, IN2 := 1);')),
    net("Stopped: stage 0", a=["/Run"], out=box('%MW10 := MOVE(IN := 0);')),
    net("Robot 1: loads furnaces", out=ctrl('RUN := "Run" AND %MW10 >= 4, RESET := "EStop" OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0', 8, 9, 8,
                                            'RUNNING => "R1_Run", WAITING => "R1_Wait", FAULT => "F1", STEP_NO => %MW19')),
    net("Robot 2: unloads furnaces", out=ctrl('RUN := "Run" AND %MW10 >= 3, RESET := "EStop" OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0', 11, 12, 10,
                                              'RUNNING => "R2_Run", WAITING => "R2_Wait", FAULT => "F2", STEP_NO => %MW20')),
    net("Robot 3: sorts", out=ctrl('RUN := "Run" AND %MW10 >= 2, RESET := "EStop" OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0', 14, 15, 12,
                                   'RUNNING => "R3_Run", WAITING => "R3_Wait", FAULT => "F3", STEP_NO => %MW21')),
    net("Robot 4: palletizes (program = pallet)", out=ctrl('RUN := "Run" AND %MW10 >= 1 AND NOT "Full", RESET := "EStop" OR "HMI_Reset", PROGRAM := %MW12, STEP := FALSE, INPUTS := 0',
                                                           17, 18, 14, 'RUNNING => "R4_Run", WAITING => "R4_Wait", FAULT => "F4", STEP_NO => %MW22')),
    net("Speed override 1", out=box('%QW9 := MOVE(IN := 200);')),
    net("Speed override 2", out=box('%QW11 := MOVE(IN := 200);')),
    net("Speed override 3", out=box('%QW13 := MOVE(IN := 200);')),
    net("Speed override 4", out=box('%QW15 := MOVE(IN := 200);')),
]
fact += counted("Robot 1 loaded", 19, 23, (27, 10), (2, 4, 6), 15)
fact += counted("Robot 2 unloaded", 20, 24, (28, 13), (2, 5, 8), 16)
fact += [
    net("Robot 3: carried", cond='%MW21 = 2 OR %MW21 = 5', out=box('%MW29 := MOVE(IN := %IW16);')),
    net("Robot 3: iron counted", cond='%MW21 = %MW25 + 1 AND %MW25 = 2', out=box('%MW17 := ADD(IN1 := %MW17, IN2 := %MW29);')),
    net("Robot 3: gold counted", cond='%MW21 = %MW25 + 1 AND %MW25 = 5', out=box('%MW18 := ADD(IN1 := %MW18, IN2 := %MW29);')),
    net("Robot 3: remember", out=box('%MW25 := MOVE(IN := %MW21);')),
    net("Pallet part placed", cond='%MW26 = 2 AND %MW22 = 3',
        out=box('%MW14 := ADD(IN1 := %MW14, IN2 := 1); %MW13 := ADD(IN1 := %MW13, IN2 := 1); '
                'IF %MW13 >= 2 THEN %MW13 := 0; IF %MW12 < 3 THEN %MW12 := %MW12 + 1; ELSE %M3.0 := TRUE; END_IF END_IF'),
        comment="Two parts fill a pallet; the PLC then picks the next program (pallet), the last one sets Full."),
    net("Robot 4: remember", out=box('%MW26 := MOVE(IN := %MW22);')),
    net("One second tick", out=box('TON(IN := "Run" AND NOT "SecQ", PT := T#1s, Q => "SecQ")')),
    net("Seconds", a=["SecQ"], out=box('%MW11 := ADD(IN1 := %MW11, IN2 := 1);')),
    net("Pallets per minute", out=box('IF %MW11 > 0 THEN "Per_Minute" := INT_TO_REAL(%MW14) * 60.0 / INT_TO_REAL(%MW11); ELSE "Per_Minute" := 0.0; END_IF')),
    net("Alarm", cond='"EStop" OR "F1" OR "F2" OR "F3" OR "F4" OR (%MW17 - %MW14 >= 10) OR (%MW18 >= 10)', out=coil("Alarm")),
    net("Light red", a=["Alarm"], out=coil("Light_Red")),
    net("Light amber", a=["/Alarm"], cond='NOT "Run" OR "Full"', out=coil("Light_Amber")),
    net("Light green", a=["/Alarm", "Run", "/Full"], out=coil("Light_Green")),
    net("Line running", a=["Run", "/EStop"], out=coil("Line_Run")),
    net("Alarm: e-stop", a=["EStop"], out=coil("Al_EStop")),
    net("Alarm: robot fault", cond='"F1" OR "F2" OR "F3" OR "F4"', out=coil("Al_Fault")),
    net("Alarm: iron bin", cond='%MW17 - %MW14 >= 10', out=coil("Al_BinIron")),
    net("Alarm: gold bin", cond='%MW18 >= 10', out=coil("Al_BinGold")),
    net("Pallets full", a=["Full"], out=coil("Pallet_Full")),
    net("Loaded", out=box('"Loaded" := INT_TO_REAL(%MW15);')),
    net("Unloaded", out=box('"Unloaded" := INT_TO_REAL(%MW16);')),
    net("Iron in the bin", out=box('"Iron_Bin" := INT_TO_REAL(%MW17 - %MW14);')),
    net("Gold in the bin", out=box('"Gold_Bin" := INT_TO_REAL(%MW18);')),
    net("Pallets done", out=box('"Pallets_Done" := INT_TO_REAL(%MW14);')),
]
# a block holds 30 networks: the second half of the line logic is a block called from the first one (block 0 is the program entry)
half = 27
p_fact = project("robot_factory", fact_tags, "FACTORY1", fact[:half] + [{"title": "Calls FACTORY2", "lang": "LAD", "a": [], "out": {"op": "CALL", "operand": "FACTORY2"}}])
p_fact["blocks"].append({"name": "FACTORY2", "networks": number([dict(n) for n in fact[half:]])})
projects["robot_factory_lad"] = p_fact

# ---- lesson 12: sensors
sens = []
for lamp, det, title in (("Lamp_Ind", "Ind_Det", "Inductive sensor lamp"), ("Lamp_Cap", "Cap_Det", "Capacitive sensor lamp"), ("Lamp_Photo", "Photo_Det", "Photoelectric beam lamp"),
                         ("Lamp_Hall", "Hall_Det", "Hall sensor lamp"), ("Lamp_Limit", "Limit_Det", "Limit switch lamp"), ("Lamp_Level", "Level_High", "Level high lamp")):
    sens.append(net(title, a=[det], out=coil(lamp)))
sens += [
    net("Level in percent", out=box('"Level_Pct" := MOVE(IN := "Level_Raw");'), comment="The level sensor delivers percent already: no scaling needed."),
    net("Count the beam crossings", out=box('CTU(CU := "Photo_Det", R := "HMI_Reset", PV := 999, CV => %MW2)'),
        comment="CU counts every rising edge of the beam bit; R clears the count."),
    net("Count for the HMI", out=box('"Beam_Count" := INT_TO_REAL(%MW2);')),
]
projects["sensors_lad"] = project("sensors", [tag("Cv", "%MW2", "beam counter value (INT)")], "SENSORS", sens)

# ---- lesson 13: encoder
enc = [
    net("First scan: speed preset 6", cond="FIRST_SCAN()", out=box('"HMI_Speed" := MOVE(IN := 6.0);')),
    net("Run latch: Start sets, Stop clears", a=["HMI_Start", "/HMI_Stop"], b=["Run", "/HMI_Stop"], out=coil("Run")),
    net("Drive control word", out=box('DRIVE_CTRL(RUN := "Run", REVERSE := FALSE, RESET := FALSE, PRESET := REAL_TO_INT("HMI_Speed"), STATUS := %IW8, '
                                      'CTRL => %QW8, RUNNING => "Drv_Running")'),
        comment="The drive is device 1 on the NET card: %QW8 out, %IW8 in."),
    net("Counter control word", out=box('HSC_CTRL(ENABLE := TRUE, RESET := "HMI_CountReset", PRESET := "HMI_Preset", INVERT := FALSE, STATUS := %IW11, COUNT := %ID13, '
                                        'CTRL => %QW10, GE => "Cmp_Hit", UP => "Counting_Up")'),
        comment="The encoder is device 2 on the HSC card: control %QW10, preset value %QW11, status %IW11, rpm %IW12, count %ID13."),
    net("Preset value", out=box('%QW11 := MOVE(IN := 1000);'), comment="The value a rising PRESET loads into the counter."),
    net("Count for the HMI", out=box('"Count" := DINT_TO_REAL(%ID13);')),
    net("Revolutions", out=box('"Revs" := DINT_TO_REAL(%ID13) / 100.0;'), comment="100 counts per revolution."),
    net("Speed", out=box('"Rpm" := INT_TO_REAL(%IW12);')),
    net("Angle", out=box('"Angle" := MOVE(IN := "Angle_Raw");')),
]
projects["encoder_lad"] = project("encoder", [tag("Run", "%M2.0", "run command (latched)")], "ENCODER", enc)

# ---- lesson 14: servo (the control word chains through %MW10; the set point through %MD11, %MD12)
servo = [
    net("A go button is pressed", cond='"HMI_Go0" OR "HMI_Go1" OR "HMI_Go2" OR "HMI_Go3"', out=coil("Go_Press")),
    net("Target 0 degrees", a=["HMI_Go0"], out=box('"Target_Deg" := MOVE(IN := 0.0);')),
    net("Target 90 degrees", a=["HMI_Go1"], out=box('"Target_Deg" := MOVE(IN := 90.0);')),
    net("Target 180 degrees", a=["HMI_Go2"], out=box('"Target_Deg" := MOVE(IN := 180.0);')),
    net("Target 270 degrees", a=["HMI_Go3"], out=box('"Target_Deg" := MOVE(IN := 270.0);')),
    net("Execute pulse", out=box('TP(IN := "Go_Press", PT := T#150ms, Q => "Go_Pulse")'),
        comment="A move starts on the rising edge of EXECUTE: a short pulse is enough."),
    net("Power", out=box('MC_POWER(ENABLE := "HMI_Power", CTRL_IN := 0, STATUS := %IW8, CTRL => %MW10)'),
        comment="MC_ blocks (PLCopen style) add their bits to CTRL_IN and pass the set point on."),
    net("Fault reset", out=box('MC_RESET(EXECUTE := "HMI_Reset", CTRL_IN := %MW10, STATUS := %IW8, CTRL => %MW10)')),
    net("Home", out=box('MC_HOME(EXECUTE := "HMI_Home", CTRL_IN := %MW10, SETPOINT_IN := 0, STATUS := %IW8, CTRL => %MW10, SETPOINT => %MD11)')),
    net("Move to the target", out=box('MC_MOVEABSOLUTE(EXECUTE := "Go_Pulse", POSITION := REAL_TO_INT("Target_Deg"), OVERRIDE := 0, CTRL_IN := %MW10, '
                                      'SETPOINT_IN := %MD11, STATUS := %IW8, CTRL => %MW10, SETPOINT => %MD11)')),
    net("Stop and send the words", out=box('MC_STOP(EXECUTE := "HMI_Stop", CTRL_IN := %MW10, SETPOINT_IN := %MD11, STATUS := %IW8, CTRL => %QW8, SETPOINT => %QD9)'),
        comment="Device 1 on the NET card: control word %QW8, position set point %QD9."),
    net("Status", out=box('MC_STATUS(STATUS := %IW8, READY => "Svo_Ready", BUSY => "Svo_Moving", DONE => "Svo_InPos", ERROR => "Svo_Fault", HOMED => "Svo_Homed", '
                          'ERROR_ID => %MW13)')),
    net("Fault code", out=box('"Fault_Code" := INT_TO_REAL(%MW13);')),
    net("Position and speed", out=box('"Pos_Deg" := DINT_TO_REAL(%ID10);')),
    net("Speed", out=box('"Speed_Rpm" := INT_TO_REAL(%IW9);')),
]
projects["servo_lad"] = project("servo", [tag("Go_Press", "%M2.0", "a go button is pressed"), tag("Go_Pulse", "%M2.1", "execute pulse")], "SERVO", servo)

for name, p in projects.items():
    with open(os.path.join(OUT, name + ".json"), "w") as f:
        json.dump(p, f, indent=2)
        f.write("\n")
    print("wrote", name)
