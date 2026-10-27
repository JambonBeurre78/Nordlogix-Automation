(* LESSON 7 - block ROBOT1
   The PLC commands an RA-6 robot arm through the NET network card. The robot is device number 1, so its words are
   %QW8 (control word) and %QW9 (speed override %) going out, %IW8 (status), %IW9 (current step) and %IW10 (items in the gripper) coming in.
   ROBOT_CTRL packs the control word (run, reset, program 0..3, single step, input bits) and unpacks the status word.
   The robot runs its program 1: pick raw iron from chest 1, put it in the furnace, take the ingots out, put them in chest 2.
   The HMI writes HMI_Start / HMI_Stop / HMI_Reset. *)
VAR
  rob : ROBOT_CTRL;
  run : BOOL;       (* the run command is remembered here: Start sets it, Stop clears it *)
  was4 : BOOL;      (* the robot was putting ingots in chest 2 (step 4) on the last scan *)
  carried : INT;    (* items in the gripper during step 4 *)
  parts : INT;      (* ingots delivered to chest 2 *)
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

(* inputs of the block: what we want; STATUS and STEPW are the words the robot sent back *)
rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := "HMI_Start");
%QW8 := rob.CTRL;          (* the packed control word goes to the robot *)
%QW9 := 100;               (* speed override: 100 % *)

(* a delivery is counted when step 4 (place into chest 2) is done: add what the gripper carried *)
IF rob.STEP_NO = 4 THEN
  carried := %IW10;
END_IF
IF was4 AND rob.STEP_NO <> 4 THEN
  parts := parts + carried;
END_IF
was4 := rob.STEP_NO = 4;

(* outputs of the block: what the robot says, for the HMI *)
"Rob_Running" := rob.RUNNING;
"Rob_Waiting" := rob.WAITING;
"Rob_Holding" := rob.HOLDING;
"Rob_Fault" := rob.FAULT;
"Step_No" := INT_TO_REAL(rob.STEP_NO);
"Parts" := INT_TO_REAL(parts);
