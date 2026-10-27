(* LESSON 11 - block CELL1
   Two robots in one cell, sequenced by one PLC through the NET card. Robot A (device 1) takes parts from the input chest and
   drops them in a buffer barrel, robot B (device 2) takes them out of the buffer and puts them in the output chest. Both can
   reach the buffer, so the PLC is the INTERLOCK: only one robot may be at the buffer at a time.
   Robot A, program 1: PICK P1 x4, WAIT_INPUT 1 ("A may use the buffer"), PLACE P2 (buffer), JUMP 1.
   Robot B, program 1: WAIT_INPUT 1 ("B may use the buffer"), PICK P2 x4 (buffer), PLACE P3 (output), JUMP 1.
   Words: robot A %QW8 %QW9 / %IW8 %IW9 %IW10, robot B %QW10 %QW11 / %IW11 %IW12 %IW13.
   The mutex `owner` is 0 (free), 1 (A) or 2 (B). B is only let in when the buffer holds at least 4 parts, A when it has room.
   E-stop: stops both and holds them still at once (RESET on both robots) until Reset is pressed. *)
VAR
  a : ROBOT_CTRL;
  b : ROBOT_CTRL;
  run : BOOL;
  estop : BOOL;
  owner : INT;      (* who may be at the buffer *)
  a3 : BOOL;        (* A has been seen at step 3 (placing into the buffer) *)
  b2 : BOOL;        (* B has been seen at step 2 (picking from the buffer) *)
  buf : INT;        (* parts in the buffer *)
  moved : INT;      (* parts delivered to the output chest *)
  bcarry : INT;
  bprev : INT;
  inA : BOOL;
  inB : BOOL;
END_VAR

IF "HMI_Start" AND NOT estop THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_EStop" THEN
  estop := TRUE;
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  estop := FALSE;        (* the robots go on exactly where they were; the counters and the interlock are kept *)
END_IF

(* ---- the interlock: grant the buffer to one robot, take it back when that robot is done there *)
IF owner = 0 AND run THEN
  IF b.STEP_NO = 1 AND b.WAITING AND buf >= 4 THEN
    owner := 2;
  ELSIF a.STEP_NO = 2 AND a.WAITING AND buf <= 12 THEN
    owner := 1;
  END_IF
END_IF
IF owner = 1 THEN
  IF a.STEP_NO = 3 THEN
    a3 := TRUE;
  END_IF
  IF a3 AND a.STEP_NO <> 3 THEN       (* the parts are in the buffer *)
    buf := buf + 4;
    a3 := FALSE;
    owner := 0;
  END_IF
END_IF
IF owner = 2 THEN
  IF b.STEP_NO = 2 THEN
    b2 := TRUE;
  END_IF
  IF b2 AND b.STEP_NO <> 2 THEN       (* B has the parts in its gripper *)
    buf := buf - 4;
    b2 := FALSE;
    owner := 0;
  END_IF
END_IF
inA := owner = 1;
inB := owner = 2;

(* ---- the two robots *)
IF inA THEN
  a(RUN := run, RESET := estop OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 1, STATUS := %IW8, STEPW := %IW9, HOME := "HMI_Start");
ELSE
  a(RUN := run, RESET := estop OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := "HMI_Start");
END_IF
IF inB THEN
  b(RUN := run, RESET := estop OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 1, STATUS := %IW11, STEPW := %IW12, HOME := "HMI_Start");
ELSE
  b(RUN := run, RESET := estop OR "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW11, STEPW := %IW12, HOME := "HMI_Start");
END_IF
%QW8 := a.CTRL;
%QW9 := 200;
%QW10 := b.CTRL;
%QW11 := 200;

(* B's parts reach the output chest when its step 3 (place) is over *)
IF b.STEP_NO = 3 THEN
  bcarry := %IW13;
END_IF
IF bprev = 3 AND b.STEP_NO <> 3 THEN
  moved := moved + bcarry;
END_IF
bprev := b.STEP_NO;

"A_Running" := a.RUNNING;
"A_Waiting" := a.WAITING;
"A_Fault" := a.FAULT;
"B_Running" := b.RUNNING;
"B_Waiting" := b.WAITING;
"B_Fault" := b.FAULT;
"Cell_Run" := run AND NOT estop;
"Cell_EStop" := estop;
"A_At_Buffer" := inA;
"B_At_Buffer" := inB;
"Buffer_Count" := INT_TO_REAL(buf);
"Moved" := INT_TO_REAL(moved);
