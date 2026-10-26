(* LESSON 3 - block TRAFFIC
   A traffic light as a state machine: one variable (st) says which phase we are in, a CASE decides what the
   lamps do and when the phase ends. One TON timer measures the phase and restarts at every change.
   Inputs : Ped_PB (I0.0) pedestrian push button, Night (I0.1) lever: flashing yellow.
   Outputs: Car_Red / Car_Yellow / Car_Green (Q0.0-Q0.2), Ped_Red / Ped_Green (Q0.3-Q0.4). *)
TYPE Phase : (CARS_GREEN, CARS_YELLOW, CARS_RED, PREPARE, NIGHT); END_TYPE

VAR
  st : Phase := CARS_GREEN;     (* the state machine *)
  prev : Phase := CARS_GREEN;   (* the phase of the previous scan: when it differs, the timer restarts *)
  dur : TIME := T#8s;           (* how long the current phase lasts *)
  tmr : TON;                    (* the phase timer *)
  flash : BLINK;                (* flashing yellow at night *)
  req : BOOL;                   (* a pedestrian asked to cross *)
  pedGo : BOOL;
END_VAR

(* a push button is remembered until the pedestrians have had their green *)
IF "Ped_PB" THEN
  req := TRUE;
END_IF

(* night mode interrupts whatever phase we are in; leaving it restarts with red *)
IF "Night" AND st <> NIGHT THEN
  st := NIGHT;
ELSIF NOT "Night" AND st = NIGHT THEN
  st := CARS_RED;
END_IF

(* 1. how long does this phase last? (red lasts longer when pedestrians are waiting) *)
CASE st OF
  CARS_GREEN:  dur := T#8s;
  CARS_YELLOW: dur := T#2s;
  CARS_RED:
    IF req THEN
      dur := T#6s;
    ELSE
      dur := T#3s;
    END_IF
  PREPARE:     dur := T#1s;      (* red + yellow together, then green *)
  NIGHT:       dur := T#1s;
END_CASE

(* 2. the timer runs while we stay in the same phase, and restarts (IN = FALSE) when the phase changed *)
tmr(IN := (st = prev), PT := dur);
prev := st;

(* 3. when does the phase end, and which one comes next? *)
CASE st OF
  CARS_GREEN:
    (* green ends after 8 s, or 3 s after a pedestrian pressed the button *)
    IF tmr.Q OR (req AND tmr.ET >= T#3s) THEN
      st := CARS_YELLOW;
    END_IF
  CARS_YELLOW:
    IF tmr.Q THEN
      st := CARS_RED;
    END_IF
  CARS_RED:
    IF tmr.Q THEN
      st := PREPARE;
      req := FALSE;               (* the request has been served *)
    END_IF
  PREPARE:
    IF tmr.Q THEN
      st := CARS_GREEN;
    END_IF
  NIGHT:
    req := FALSE;
END_CASE

(* 4. the lamps only depend on the phase *)
flash(ENABLE := (st = NIGHT), TIMEHIGH := T#500ms, TIMELOW := T#500ms);
pedGo := (st = CARS_RED) AND req;
"Car_Red" := (st = CARS_RED) OR (st = PREPARE);
"Car_Yellow" := (st = CARS_YELLOW) OR (st = PREPARE) OR ((st = NIGHT) AND flash.OUT);
"Car_Green" := (st = CARS_GREEN);
"Ped_Green" := pedGo;
"Ped_Red" := NOT pedGo AND (st <> NIGHT);
