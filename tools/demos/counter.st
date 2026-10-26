(* LESSON 2 - block COUNT_BATCH
   Counts parts with an IEC up/down counter (CTUD) and lights a lamp when the batch is complete.
   Inputs : Part_PB (I0.0) = +1 part, Remove_PB (I0.1) = -1 part, Reset_PB (I0.2) = reset
            (the HMI has the same three buttons: HMI_Part, HMI_Remove, HMI_Reset).
   Outputs: Batch_Done (Q0.0) lime lamp, Filling (Q0.1) red lamp.
   Words  : Count (%MW0) is shown on the HMI, Target (%MW1) is the batch size, a set point on the HMI. *)
VAR
  cnt : CTUD;       (* CU counts up on every rising edge, CD counts down, R resets to 0 *)
  target : INT;     (* the batch size as a whole number *)
  down : BOOL;
END_VAR

(* first scan only: a default batch of 5 parts. Afterwards the HMI set point owns Target. *)
IF FIRST_SCAN() AND "Target" < 1.0 THEN
  "Target" := 5.0;
END_IF
target := REAL_TO_INT("Target");

(* never count below zero: a part can only be removed when there is one *)
down := ("Remove_PB" OR "HMI_Remove") AND cnt.CV > 0;

(* the counter is a function block: call it once per scan with its inputs *)
cnt(CU := "Part_PB" OR "HMI_Part", CD := down, R := "Reset_PB" OR "HMI_Reset", LD := FALSE, PV := target);

"Count" := INT_TO_REAL(cnt.CV);   (* tags that hold numbers are REAL, so convert *)
(* QU is TRUE while the count has reached the target (CV >= PV): the batch is complete *)
"Batch_Done" := cnt.QU;
"Filling" := NOT cnt.QU;
