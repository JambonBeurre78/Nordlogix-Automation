(* Tutorial: a robot (device 1) tends a machine (device 2) on one NET card.
   Robot program 1: 1 PICK P1 (chest of ingots) x1, 2 PLACE P2 (machine input), 3 WAIT_INPUT 1, 4 PICK P3 (machine output), 5 PLACE P4 (chest), 6 JUMP 1.
   Input 1 of the robot is raised by the PLC when the machine reports 'part waiting' (bit 2 of its status word %IW11). *)
VAR
  rob : ROBOT_CTRL;
  run : BOOL;
  m : INT;
  waiting : BOOL;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF

m := %IW11;
waiting := (m AND 4) <> 0;

IF waiting THEN
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 1, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);
ELSE
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);
END_IF
%QW8 := rob.CTRL;
%QW9 := 100;

%QW10 := 1;
%QW11 := 100;

"Rob_Running" := rob.RUNNING;
"Machine_Waiting" := waiting;
