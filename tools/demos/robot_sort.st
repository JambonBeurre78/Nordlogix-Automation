(* LESSON 8 - block SORT1
   A robot sorts a mixed chest by filter: ores into bin A, food into bin B, everything else into bin C. The PLC starts and
   stops it and counts what lands in each bin. Same wiring as lesson 7 (NET card, robot = device number 1).
   The robot runs its program 1, three sweeps of the same shape:
     PICK_SKIP P1 <filter>   take what matches; if nothing matches, skip the next two steps
     PLACE <bin>             drop it into the bin
     JUMP <back>             and try the same filter again until the chest has no more of it
   so the last sweep (no filter) only sees what the first two left behind: the rest.
   Steps 2, 5 and 8 are the three PLACE steps: that is where the counters grow. *)
VAR
  rob : ROBOT_CTRL;
  run : BOOL;
  prev : INT;       (* the program step of the previous scan *)
  carried : INT;    (* items in the gripper while it is on its way to a bin *)
  ores : INT;
  food : INT;
  other : INT;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  ores := 0;
  food := 0;
  other := 0;
END_IF

rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := "HMI_Start");
%QW8 := rob.CTRL;
%QW9 := 200;               (* a lively 200 % *)

(* while the arm moves towards a bin, remember how many items it holds *)
IF rob.STEP_NO = 2 OR rob.STEP_NO = 5 OR rob.STEP_NO = 8 THEN
  carried := %IW10;
END_IF
(* the step changed: a place step just finished, the carried items are in the bin *)
IF prev <> rob.STEP_NO THEN
  IF prev = 2 THEN
    ores := ores + carried;
  END_IF
  IF prev = 5 THEN
    food := food + carried;
  END_IF
  IF prev = 8 THEN
    other := other + carried;
  END_IF
END_IF
prev := rob.STEP_NO;

"Rob_Running" := rob.RUNNING;
"Rob_Waiting" := rob.WAITING;
"Rob_Holding" := rob.HOLDING;
"Rob_Fault" := rob.FAULT;
"Step_No" := INT_TO_REAL(rob.STEP_NO);
"Bin_Ores" := INT_TO_REAL(ores);
"Bin_Food" := INT_TO_REAL(food);
"Bin_Other" := INT_TO_REAL(other);
"Sorted" := INT_TO_REAL(ores + food + other);
