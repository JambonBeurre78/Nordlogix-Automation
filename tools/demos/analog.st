(* LESSON 4 - block SCALE
   Analog inputs are redstone strengths 0..15. Here they are scaled to 0..100 % (what an operator wants to read),
   shown on the HMI, and sent back out through the AQ-4 module as a lamp bar.
   Hopper_Raw (%IW0): comparator on a hopper, Sun_Raw (%IW1): daylight sensor, Use_Sun (I0.0): lever that picks one.
   Level_Pct (%MW0): the scaled value, Out_Pct (%QW0): same value to the AQ-4 module (percent mode: 100 % = redstone 15),
   High_Alarm (Q0.0): red lamp above 80 %. *)
VAR
  raw : REAL;     (* the selected raw value, 0..15 *)
  norm : REAL;    (* the same value as a fraction, 0.0 .. 1.0 *)
END_VAR

IF "Use_Sun" THEN
  raw := "Sun_Raw";
ELSE
  raw := "Hopper_Raw";
END_IF

(* NORM_X turns 0..15 into 0..1, SCALE_X turns 0..1 into 0..100: raw * 100 / 15 *)
norm := NORM_X(MIN := 0.0, VALUE := raw, MAX := 15.0);
"Level_Pct" := SCALE_X(MIN := 0.0, VALUE := norm, MAX := 100.0);

"Out_Pct" := "Level_Pct";                 (* analog output: the lamp bar follows the level *)
"High_Alarm" := "Level_Pct" > 80.0;       (* a comparison gives a BOOL: a digital output *)
