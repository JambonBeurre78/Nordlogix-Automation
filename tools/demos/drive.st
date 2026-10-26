(* LESSON 6 - block DRIVE1
   The PLC commands a VF-2 drive through the NET network card. The drive is device number 1, so its words are
   %QW8 (control word) and %QW9 (setpoint) going out, %IW8 (status), %IW9 (speed in rpm) and %IW10 (current) coming in.
   DRIVE_CTRL packs the control word (run, reverse, reset, preset 0..15) and unpacks the status word.
   The HMI writes HMI_Start / HMI_Stop / HMI_Reset / HMI_Reverse (bits) and HMI_Preset (a set point 0..15). *)
VAR
  d : DRIVE_CTRL;
  run : BOOL;       (* the run command is remembered here: Start sets it, Stop or a fault clears it *)
  preset : INT;
END_VAR

(* first scan: preset 3 (96 rpm), so Start turns the motor at once *)
IF FIRST_SCAN() THEN
  "HMI_Preset" := 3.0;
END_IF

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" OR d.FAULT THEN
  run := FALSE;
END_IF
preset := REAL_TO_INT("HMI_Preset");

(* inputs of the block: what we want; STATUS is the status word the drive sent back *)
d(RUN := run, REVERSE := "HMI_Reverse", RESET := "HMI_Reset", PRESET := preset, STATUS := %IW8);
%QW8 := d.CTRL;            (* the packed control word goes to the drive *)

(* outputs of the block: what the drive says, for the HMI *)
"Drv_Running" := d.RUNNING;
"At_Speed" := d.AT_SPEED;
"Drv_Fault" := d.FAULT;
"Drv_Braking" := d.BRAKING;
"Speed_Rpm" := INT_TO_REAL(%IW9);
