(* LESSON 13 - block ENCODER
   A VF-2 drive turns a motor (NET card, device 1: %QW8, %QW9 out, %IW8.. in). A rotary encoder (device 2 on the HSC card, 100 counts per
   revolution) counts the shaft: its words are the control word %QW10, the preset value %QW11, the status %IW11, the speed in rpm %IW12 and the
   count %IW13 (read as a DINT: %ID13). An angle sensor on the same shaft gives the angle 0..359 degrees as %IW0.
   HSC_CTRL packs ENABLE / RESET / PRESET into the control word and unpacks the status (compare bits, direction).
   HMI: Start, Stop, speed preset 0..15, Reset count, Preset 1000. Compare: the encoder is set to compare at 500 counts. *)
VAR
  d : DRIVE_CTRL;
  h : HSC_CTRL;
  run : BOOL;
END_VAR

IF FIRST_SCAN() THEN
  "HMI_Speed" := 6.0;
END_IF
IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF

d(RUN := run, REVERSE := FALSE, RESET := FALSE, PRESET := REAL_TO_INT("HMI_Speed"), STATUS := %IW8);
%QW8 := d.CTRL;
"Drv_Running" := d.RUNNING;

(* the counter is always enabled; a rising PRESET loads the value in %QW11 *)
h(ENABLE := TRUE, RESET := "HMI_CountReset", PRESET := "HMI_Preset", INVERT := FALSE, STATUS := %IW11, COUNT := %ID13);
%QW10 := h.CTRL;
%QW11 := 1000;

"Count" := DINT_TO_REAL(h.CV);
"Revs" := DINT_TO_REAL(h.CV) / 100.0;        (* 100 counts per revolution *)
"Rpm" := INT_TO_REAL(%IW12);
"Angle" := "Angle_Raw";
"Cmp_Hit" := h.GE;                          (* the count has reached the compare value (500) *)
"Counting_Up" := h.UP;
