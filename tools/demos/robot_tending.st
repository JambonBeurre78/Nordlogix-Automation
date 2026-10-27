(* LESSON 10 - block TEND1
   Machine tending with a hand-shake. The robot loads a blast furnace from a chest, then WAITS at program step 3 for the
   PLC to say "the machine has finished" (WAIT_INPUT 1: input 1 is bit 12 of the control word, the INPUTS argument below),
   unloads the ingots and puts them in an output chest. The PLC does not guess: it measures the cooking time with a TON
   that starts when the robot reaches step 3 (a real plant would read a sensor or the machine's own "done" signal here).
   Program 1: 1 PICK P1 raw_iron x2, 2 PLACE P2 (furnace top), 3 WAIT_INPUT 1, 4 PICK P3 (furnace bottom), 5 PLACE P4, 6 JUMP 1.
   A blast furnace smelts an item in 5 s, so 2 items take 10 s: the timer is set to 11 s. *)
VAR
  rob : ROBOT_CTRL;
  run : BOOL;
  cook : TON;       (* the machine cycle timer *)
  ready : BOOL;     (* the machine has finished: the robot may unload *)
  was5 : BOOL;
  carried : INT;
  parts : INT;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  parts := 0;
END_IF

(* the timer runs while the robot waits at step 3; leaving the step (the robot unloaded) restarts it *)
cook(IN := (rob.STEP_NO = 3), PT := T#11s);
ready := cook.Q;

(* INPUTS is a number 0..15, bit 0 = input 1: here input 1 = "machine finished" *)
IF ready THEN
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 1, STATUS := %IW8, STEPW := %IW9, HOME := "HMI_Start");
ELSE
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := "HMI_Start");
END_IF
%QW8 := rob.CTRL;
%QW9 := 100;

(* a part is counted when the ingots are in the output chest (step 5 over) *)
IF rob.STEP_NO = 5 THEN
  carried := %IW10;
END_IF
IF was5 AND rob.STEP_NO <> 5 THEN
  parts := parts + carried;
END_IF
was5 := rob.STEP_NO = 5;

"Rob_Running" := rob.RUNNING;
"Rob_Waiting" := rob.WAITING;
"Rob_Holding" := rob.HOLDING;
"Rob_Fault" := rob.FAULT;
"Machine_Done" := ready;
"Machine_Busy" := rob.STEP_NO = 3 AND NOT ready;
"Step_No" := INT_TO_REAL(rob.STEP_NO);
"Parts" := INT_TO_REAL(parts);
