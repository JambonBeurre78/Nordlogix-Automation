(* LESSON 14 - block SERVO
   A VF-2 drive in position mode (a servo) turns a motor; a rotary encoder on the shaft closes the position loop. The units are degrees
   (360 per revolution). The drive is device 1 on the NET card: the control word is %QW8, the position or distance %QD9 out; the status word
   %IW8, the speed (rpm) %IW9 and the position %ID10 in. A Hall sensor on the shaft is the home switch (input I0.0).
   The MC_ blocks are PLCopen style: each adds its bits to the control word CTRL_IN of the one before and passes the set point on.
   HMI: Power, Reset, Home, Stop, and four buttons that move to 0, 90, 180, 270 degrees. *)
VAR
  pw : MC_POWER;
  rs : MC_RESET;
  hm : MC_HOME;
  mv : MC_MOVEABSOLUTE;
  sp : MC_STOP;
  stt : MC_STATUS;
  pulse : TP;
  press : BOOL;
  target : INT;
END_VAR

press := "HMI_Go0" OR "HMI_Go1" OR "HMI_Go2" OR "HMI_Go3";
IF "HMI_Go0" THEN
  target := 0;
END_IF
IF "HMI_Go1" THEN
  target := 90;
END_IF
IF "HMI_Go2" THEN
  target := 180;
END_IF
IF "HMI_Go3" THEN
  target := 270;
END_IF
(* a move starts on the rising edge of EXECUTE: a short pulse is enough *)
pulse(IN := press, PT := T#150ms);

pw(ENABLE := "HMI_Power", CTRL_IN := 0, STATUS := %IW8);
rs(EXECUTE := "HMI_Reset", CTRL_IN := pw.CTRL, STATUS := %IW8);
hm(EXECUTE := "HMI_Home", CTRL_IN := rs.CTRL, SETPOINT_IN := 0, STATUS := %IW8);
mv(EXECUTE := pulse.Q, POSITION := target, OVERRIDE := 0, CTRL_IN := hm.CTRL, SETPOINT_IN := hm.SETPOINT, STATUS := %IW8);
sp(EXECUTE := "HMI_Stop", CTRL_IN := mv.CTRL, SETPOINT_IN := mv.SETPOINT, STATUS := %IW8);
%QW8 := sp.CTRL;
%QD9 := sp.SETPOINT;

stt(STATUS := %IW8);
"Svo_Ready" := stt.READY;
"Svo_Moving" := stt.BUSY;
"Svo_InPos" := stt.DONE;
"Svo_Fault" := stt.ERROR;
"Svo_Homed" := stt.HOMED;
"Fault_Code" := INT_TO_REAL(stt.ERROR_ID);
"Pos_Deg" := DINT_TO_REAL(%ID10);
"Speed_Rpm" := INT_TO_REAL(%IW9);
"Target_Deg" := INT_TO_REAL(target);
