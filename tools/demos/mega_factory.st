(* SHOWCASE - block MEGA1
   Mega factory: three robots on the NET card (devices 1-3) run a production line that mixes Mekanism, Create and MDG machines,
   built with whatever mods are loaded.
     Robot 1 feeds the first machine from the ore chest and carries the dust from the enrichment chamber to the energized smelter
     Robot 2 unloads the smelter, through the Create press when there is one (PICK_SKIP loops), and puts the product on the line (MDG item tubes, belts or hoppers)
     Robot 3 palletizes what arrives at the end of the line into three chests, one after the other
   The PLC only sequences: Start / Stop / E-stop / Reset from the HMI or the red button I0.0, a start-up one robot per second from the pallets
   backwards, counters (an item is counted when the arm has put it down) and the stack light on DO-8: Q0.0 red, Q0.1 amber, Q0.2 green. *)
VAR
  r1 : ROBOT_CTRL;
  r2 : ROBOT_CTRL;
  r3 : ROBOT_CTRL;
  run : BOOL;
  estop : BOOL;
  stage : INT;
  stageT : TON;
  sec : TON;
  secs : INT;
  p3 : INT;
  c3 : INT;
  pallets : INT;
  alarm : BOOL;
  rate : REAL;
END_VAR

IF "HMI_Start" AND NOT estop THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_EStop" OR "EStop_PB" THEN
  estop := TRUE;
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  estop := FALSE;
END_IF

stageT(IN := run AND stage < 3, PT := T#1s);
IF stageT.Q THEN
  stage := stage + 1;
END_IF
IF NOT run THEN
  stage := 0;
END_IF

r1(RUN := run AND stage >= 3, RESET := estop OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := "HMI_Start");
r2(RUN := run AND stage >= 2, RESET := estop OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW11, STEPW := %IW12, HOME := "HMI_Start");
r3(RUN := run AND stage >= 1, RESET := estop OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW14, STEPW := %IW15, HOME := "HMI_Start");
%QW8 := r1.CTRL;
%QW9 := 200;
%QW10 := r2.CTRL;
%QW11 := 200;
%QW12 := r3.CTRL;
%QW13 := 200;

(* robot 3 has put a part in a pallet when its step 2, 4 or 6 ends *)
IF p3 <> r3.STEP_NO AND (p3 = 2 OR p3 = 4 OR p3 = 6) THEN
  pallets := pallets + c3;
END_IF
IF r3.STEP_NO = 2 OR r3.STEP_NO = 4 OR r3.STEP_NO = 6 THEN
  c3 := %IW16;
END_IF
p3 := r3.STEP_NO;

sec(IN := run AND NOT sec.Q, PT := T#1s);
IF sec.Q THEN
  secs := secs + 1;
END_IF
IF secs > 0 THEN
  rate := INT_TO_REAL(pallets) * 60.0 / INT_TO_REAL(secs);
ELSE
  rate := 0.0;
END_IF

alarm := estop OR r1.FAULT OR r2.FAULT OR r3.FAULT;
"Light_Red" := alarm;
"Light_Amber" := NOT alarm AND NOT run;
"Light_Green" := NOT alarm AND run;
"Line_Run" := run AND NOT estop;
"Al_EStop" := estop;
"Al_Fault" := r1.FAULT OR r2.FAULT OR r3.FAULT;
"R1_Run" := r1.RUNNING;
"R1_Wait" := r1.WAITING;
"R2_Run" := r2.RUNNING;
"R2_Wait" := r2.WAITING;
"R3_Run" := r3.RUNNING;
"R3_Wait" := r3.WAITING;
"Palletized" := INT_TO_REAL(pallets);
"Per_Minute" := rate;
