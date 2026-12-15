(* Tutorial: two machines on one NET card. Device 1 = first machine (%QW8/9, %IW8..10), device 2 = second (%QW10/11, %IW11..13).
   The press line is switched on by one HMI button and the second machine only runs while the first one has a part waiting for it. *)
VAR
  run : BOOL;
  a : INT;
  b : INT;
  aready : BOOL;
  bready : BOOL;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF

a := %IW8;
b := %IW11;
aready := (a AND 1) <> 0;
bready := (b AND 1) <> 0;

%QW8 := 0;
IF run AND aready THEN
  %QW8 := 1;
END_IF
%QW9 := 100;

%QW10 := 0;
IF run AND bready THEN
  %QW10 := 1;
END_IF
%QW11 := 100;

"A_Progress" := %IW10;
"B_Progress" := %IW13;
