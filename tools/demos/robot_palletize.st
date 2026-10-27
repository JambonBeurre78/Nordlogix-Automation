(* LESSON 9 - block PALLET1
   Palletizing: the robot moves parts one at a time from the source chest into a row of four pallet chests, the first one
   until it holds 6 parts, then the second, and so on. The robot only knows one cycle (pick P1 x1, place Pn); the PLC counts
   the parts and chooses WHICH of the four programs runs: program 0 fills chest 1, program 1 chest 2, program 2 chest 3,
   program 3 chest 4. When the fourth pallet is full the PLC stops the robot and lights "Pallet full".
   Reset (the HMI button or the red push button I0.0) starts a new pallet: empty the four chests first, the PLC counts from 0 again. *)
VAR
  rob : ROBOT_CTRL;
  run : BOOL;
  pallet : INT;     (* the pallet being filled, 0..3 *)
  n : INT;          (* parts in that pallet *)
  total : INT;
  full : BOOL;      (* all four pallets are full *)
  was2 : BOOL;      (* the robot was placing a part (step 2) on the last scan *)
  p1 : INT;
  p2 : INT;
  p3 : INT;
  p4 : INT;
END_VAR

IF "HMI_Start" AND NOT full THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_Reset" OR "Reset_PB" THEN
  pallet := 0;
  n := 0;
  total := 0;
  full := FALSE;
END_IF

(* the program number is the pallet: the control word carries it with the run bit *)
rob(RUN := run, RESET := "HMI_Reset" OR "Reset_PB", PROGRAM := pallet, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := "HMI_Start");
%QW8 := rob.CTRL;
%QW9 := 250;

(* a part is in the pallet when step 2 (place) is over *)
IF was2 AND rob.STEP_NO <> 2 THEN
  n := n + 1;
  total := total + 1;
  IF n >= 6 THEN
    n := 0;
    IF pallet < 3 THEN
      pallet := pallet + 1;      (* next position of the row: the robot restarts on the next program *)
    ELSE
      full := TRUE;              (* the last pallet is full *)
      run := FALSE;
    END_IF
  END_IF
END_IF
was2 := rob.STEP_NO = 2;

(* the parts of each pallet, for the HMI bars *)
p1 := 0;
p2 := 0;
p3 := 0;
p4 := 0;
IF pallet > 0 THEN
  p1 := 6;
ELSE
  p1 := n;
END_IF
IF pallet > 1 THEN
  p2 := 6;
END_IF
IF pallet = 1 THEN
  p2 := n;
END_IF
IF pallet > 2 THEN
  p3 := 6;
END_IF
IF pallet = 2 THEN
  p3 := n;
END_IF
IF full THEN
  p4 := 6;
END_IF
IF pallet = 3 AND NOT full THEN
  p4 := n;
END_IF

"Rob_Running" := rob.RUNNING;
"Rob_Waiting" := rob.WAITING;
"Rob_Fault" := rob.FAULT;
"Pallet_Full" := full;
"Full_Lamp" := full;           (* the lamp on the output module Q0.0 *)
"Pallet_No" := INT_TO_REAL(pallet + 1);
"Pal1" := INT_TO_REAL(p1);
"Pal2" := INT_TO_REAL(p2);
"Pal3" := INT_TO_REAL(p3);
"Pal4" := INT_TO_REAL(p4);
"Total" := INT_TO_REAL(total);
