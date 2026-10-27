(* SHOWCASE - block FACTORY1
   One PLC runs a four-robot production line through the NET card (devices 1-4, words %QW8..%QW15 out, %IW8..%IW19 in).
     Robot 1 loads three blast furnaces in turn from the raw chest      (program: PICK raw, PLACE furnace 1/2/3, repeat)
     Robot 2 unloads the furnaces onto the transport line               (PICK_SKIP furnace output, PLACE line start, next furnace)
     Robot 3 sorts what arrives at the end of the line by filter        (iron ingots to the iron bin, gold ingots to the gold bin)
     Robot 4 palletizes the iron ingots, 2 per pallet, into four chests  (programs 1-4: the PLC picks the pallet, as in lesson 9)
   Start-up is sequenced from the end of the line backwards (4, 3, 2, 1, one second apart) so that nothing arrives where nobody listens.
   E-stop: RESET on all four robots, they stop at once; Reset releases it. Alarms: a bin with 10 or more items, a robot fault, the E-stop.
   Stack light (DO-8): Q0.0 red, Q0.1 amber, Q0.2 green. Physical E-stop button: I0.0. *)
VAR
  r1 : ROBOT_CTRL;
  r2 : ROBOT_CTRL;
  r3 : ROBOT_CTRL;
  r4 : ROBOT_CTRL;
  run : BOOL;
  estop : BOOL;
  stage : INT;          (* how many robots have been started, 0..4 *)
  stageT : TON;
  sec : TON;            (* one-second tick for the throughput *)
  secs : INT;
  p1 : INT;             (* step of the previous scan, per robot *)
  p2 : INT;
  p3 : INT;
  p4 : INT;
  c1 : INT;             (* items in the gripper while the arm is putting them down *)
  c2 : INT;
  c3 : INT;
  c4 : INT;
  loaded : INT;
  unloaded : INT;
  iron : INT;
  gold : INT;
  pallets : INT;        (* the pallet being filled 0..3 *)
  palletsDone : INT;
  inPallet : INT;       (* parts in the pallet being filled *)
  full : BOOL;
  alarm : BOOL;
  r1on : BOOL;
  r2on : BOOL;
  r3on : BOOL;
  r4on : BOOL;
  prog4 : INT;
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
  IF full THEN
    full := FALSE;        (* new pallets: empty the four chests first *)
    pallets := 0;
    inPallet := 0;
  END_IF
END_IF

(* ---- start-up sequence: one more robot every second, downstream first; stopping drops everything *)
stageT(IN := run AND stage < 4, PT := T#1s);
IF stageT.Q THEN
  stage := stage + 1;
END_IF
IF NOT run THEN
  stage := 0;
END_IF
r4on := run AND stage >= 1 AND NOT full;   (* the palletizer stops when the four pallets are full, the others finish their work *)
r3on := run AND stage >= 2;
r2on := run AND stage >= 3;
r1on := run AND stage >= 4;

(* ---- the four robots *)
r1(RUN := r1on, RESET := estop OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := "HMI_Start");
r2(RUN := r2on, RESET := estop OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW11, STEPW := %IW12, HOME := "HMI_Start");
r3(RUN := r3on, RESET := estop OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW14, STEPW := %IW15, HOME := "HMI_Start");
prog4 := pallets;
r4(RUN := r4on, RESET := estop OR "HMI_Reset", PROGRAM := prog4, STEP := FALSE, INPUTS := 0, STATUS := %IW17, STEPW := %IW18, HOME := "HMI_Start");
%QW8 := r1.CTRL;
%QW9 := 200;
%QW10 := r2.CTRL;
%QW11 := 200;
%QW12 := r3.CTRL;
%QW13 := 200;
%QW14 := r4.CTRL;
%QW15 := 200;

(* ---- counters (the program moving on to the next step after the PLACE counts; a restart through HOME goes back to step 1 and counts nothing): an item is counted when the arm has put it down (the PLACE step has just ended) *)
IF r1.STEP_NO = 2 OR r1.STEP_NO = 4 OR r1.STEP_NO = 6 THEN
  c1 := %IW10;
END_IF
IF r1.STEP_NO = p1 + 1 AND (p1 = 2 OR p1 = 4 OR p1 = 6) THEN
  loaded := loaded + c1;
END_IF
p1 := r1.STEP_NO;

IF r2.STEP_NO = 2 OR r2.STEP_NO = 5 OR r2.STEP_NO = 8 THEN
  c2 := %IW13;
END_IF
IF r2.STEP_NO = p2 + 1 AND (p2 = 2 OR p2 = 5 OR p2 = 8) THEN
  unloaded := unloaded + c2;
END_IF
p2 := r2.STEP_NO;

IF r3.STEP_NO = 2 OR r3.STEP_NO = 5 THEN
  c3 := %IW16;
END_IF
IF r3.STEP_NO = p3 + 1 THEN
  IF p3 = 2 THEN
    iron := iron + c3;
  END_IF
  IF p3 = 5 THEN
    gold := gold + c3;
  END_IF
END_IF
p3 := r3.STEP_NO;

(* pallets: a part is in its chest when step 2 of robot 4 is over; two parts fill a pallet, the PLC then picks the next program *)
IF p4 = 2 AND r4.STEP_NO = 3 THEN
  palletsDone := palletsDone + 1;
  inPallet := inPallet + 1;
  IF inPallet >= 2 THEN
    inPallet := 0;
    IF pallets < 3 THEN
      pallets := pallets + 1;
    ELSE
      full := TRUE;
    END_IF
  END_IF
END_IF
p4 := r4.STEP_NO;
(* ---- throughput: finished pallets per minute since the start *)
sec(IN := run AND NOT sec.Q, PT := T#1s);
IF sec.Q THEN
  secs := secs + 1;
END_IF
IF secs > 0 THEN
  rate := INT_TO_REAL(palletsDone) * 60.0 / INT_TO_REAL(secs);
ELSE
  rate := 0.0;
END_IF

(* ---- alarms and stack light *)
alarm := estop OR r1.FAULT OR r2.FAULT OR r3.FAULT OR r4.FAULT OR (iron - palletsDone >= 10) OR (gold >= 10);
"Light_Red" := alarm;
"Light_Amber" := NOT alarm AND (NOT run OR full);
"Light_Green" := NOT alarm AND run AND NOT full;

"Line_Run" := run AND NOT estop;
"Al_EStop" := estop;
"Al_Fault" := r1.FAULT OR r2.FAULT OR r3.FAULT OR r4.FAULT;
"Al_BinIron" := iron - palletsDone >= 10;
"Al_BinGold" := gold >= 10;
"Pallet_Full" := full;
"R1_Run" := r1.RUNNING;
"R1_Wait" := r1.WAITING;
"R2_Run" := r2.RUNNING;
"R2_Wait" := r2.WAITING;
"R3_Run" := r3.RUNNING;
"R3_Wait" := r3.WAITING;
"R4_Run" := r4.RUNNING;
"R4_Wait" := r4.WAITING;
"Loaded" := INT_TO_REAL(loaded);
"Unloaded" := INT_TO_REAL(unloaded);
"Iron_Bin" := INT_TO_REAL(iron - palletsDone);
"Gold_Bin" := INT_TO_REAL(gold);
"Pallets_Done" := INT_TO_REAL(palletsDone);
"Per_Minute" := rate;
