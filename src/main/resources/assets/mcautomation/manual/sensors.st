(* Tutorial: an inductive sensor (I0.0) in front of a machine output and a level sensor (%IW5 in percent) on its coolant tank.
   The sensor counts parts; the coolant alarm lights below 20 %. *)
VAR
  c : CTU;
  low : BOOL;
END_VAR

c(CU := "I0_0", R := "HMI_Reset", PV := 100);
"Parts" := c.CV;
low := %IW5 < 20;
"Coolant_Low" := low;
