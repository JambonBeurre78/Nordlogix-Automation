(* Tutorial: Wire Drawing Machine on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (m/min), %IW10 = progress %. A part is counted when the running bit falls. *)
VAR
  run : BOOL;
  st : INT;
  running : BOOL;
  fault : BOOL;
  nokey : BOOL;
  notool : BOOL;
  full : BOOL;
  life : INT;
  parts : INT;
  done : F_TRIG;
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

IF run THEN
  %QW8 := 1;
ELSE
  %QW8 := 0;
END_IF
%QW9 := 120;

st := %IW8;
running := (st AND 2) <> 0;
fault := (st AND 8) <> 0;
nokey := (st AND 16) <> 0;
notool := (st AND 32) <> 0;
full := (st AND 128) <> 0;
life := SHR(st, 8) AND 255;

done(CLK := running);
IF done.Q THEN
  parts := parts + 1;
END_IF

"Lamp_Running" := running;
"Lamp_Alarm" := fault OR nokey OR notool OR full OR (life < 10);
"Process_Value" := %IW9;
"Progress_Pct" := %IW10;
"Parts" := parts;
