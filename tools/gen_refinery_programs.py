import json
D='src/main/resources/mcautomation_ai/examples/'
def T(n,a,c=""):
    d={"name":n,"address":a}
    if c: d["comment"]=c
    return d
plc1_st = r'''(* PLC_1 - CRUDE UNIT
   pumpjacks -> crude pump (D0) -> desalter SEP (D1) -> FURNACE -> atmospheric COLUMN -> product tanks
   start / stop sequence with step times, level control with PID, interlocks with hysteresis,
   totals and alarms. Machines are read and driven by name: UNIT.SIGNAL (network couplers). *)
VAR
  step : INT;          (* 0 stopped, 10 crude, 20 desalter, 30 furnace, 40 column, 50 running, 90 stopping *)
  lastStep : INT;
  stepTime : TIME;
  sepPid : PID;        (* desalter rate holds the furnace feed level *)
  furPid : PID;        (* furnace rate holds the column feed level *)
  tankHH : SR;         (* product tanks high-high: the column stops *)
  tankMax : REAL;
  colRate : REAL;
  crudeLow : TON;
  dayLow : TON;
END_VAR

(* ---- operator: start / stop / emergency shutdown (levers on the desk, or the HMI's push buttons) ---- *)
"Plant_Run" := ("Start_PB" OR "HMI_Start" OR "Plant_Run") AND NOT "Stop_PB" AND NOT "HMI_Stop" AND NOT "ESD";
"AL_ESD" := "ESD";

(* ---- step timer ---- *)
IF step <> lastStep THEN
  stepTime := T#0ms;
  lastStep := step;
ELSE
  stepTime := stepTime + T#50ms;
END_IF

(* ---- start / stop sequence ---- *)
IF "ESD" THEN
  step := 0;
ELSIF NOT "Plant_Run" AND step > 0 AND step < 90 THEN
  step := 90;
END_IF

CASE step OF
  0:  (* stopped *)
      IF "Plant_Run" THEN step := 10; END_IF
  10: (* the crude pump fills the desalter *)
      IF SEP.CRUDE_LVL > 20.0 AND stepTime > T#3s THEN step := 20; END_IF
  20: (* desalter at speed: desalted crude to the furnace *)
      IF FURNACE.FEED_LVL > 10.0 AND stepTime > T#5s THEN step := 30; END_IF
  30: (* the furnace heats the crude *)
      IF COLUMN.FEED_LVL > 10.0 AND stepTime > T#5s THEN step := 40; END_IF
  40: (* the column draws its cuts *)
      IF stepTime > T#5s THEN step := 50; END_IF
  50: ; (* running *)
  90: (* controlled stop: feed first, the furnace 10 s later, the column empties 20 s *)
      IF stepTime > T#20s THEN step := 0; END_IF
END_CASE

(* ---- what runs in each step ---- *)
"Crude_Pump" := step >= 10 AND step < 90;
"Separator" := step >= 20 AND step < 90;
SEP.RUN := step >= 20 AND step < 90;
FURNACE.RUN := step >= 30 AND (step < 90 OR stepTime < T#10s);
COLUMN.RUN := step >= 40 AND NOT tankHH.Q1;
"Unit_Running" := step = 50;

(* ---- level control: each unit feeds the next at the rate that holds its feed level ---- *)
sepPid(PV := FURNACE.FEED_LVL, SP := 60.0, KP := 3.0, TI := 20.0, MIN := 10.0, MAX := 100.0, MAN := step < 20, MAN_OUT := 50.0);
SEP.RATE_SP := sepPid.OUT;
furPid(PV := COLUMN.FEED_LVL, SP := 50.0, KP := 3.0, TI := 20.0, MIN := 10.0, MAX := 100.0, MAN := step < 30, MAN_OUT := 50.0);
FURNACE.RATE_SP := furPid.OUT;

(* ---- product tanks: the column slows down above 80 %, stops at 95 %, restarts under 85 % ---- *)
tankMax := MAX(T_KERO.TANK_LVL, T_HEAVY.TANK_LVL, T_DIESEL.TANK_LVL, COLUMN.NAPHTHA_LVL, COLUMN.GAS_OIL_LVL);
tankHH(S1 := tankMax > 95.0, R := tankMax < 85.0);
colRate := LIMIT(20.0, (100.0 - tankMax) * 5.0, 100.0);
COLUMN.RATE_SP := colRate;

(* ---- transfer pumps ---- *)
"Gasoline_Pump" := "Plant_Run" AND T_GASO.TANK_LVL < 95.0;
"Diesel_Pump" := T_DIESEL.TANK_LVL < 95.0;   (* the generators live on the day tank: runs even when stopped *)

(* ---- alarms ---- *)
crudeLow(IN := step >= 10 AND step < 90 AND SEP.CRUDE_LVL < 5.0, PT := T#30s);
"AL_NoCrude" := crudeLow.Q;
"AL_TankHH" := tankHH.Q1;
"AL_FuelGas" := step >= 30 AND step < 90 AND FURNACE.FUEL_GAS_LVL < 1.0;
"AL_MotorTrip" := M_SEP.TRIPPED OR M_SEP_2.TRIPPED OR M_FURNACE.TRIPPED;
dayLow(IN := T_DIESEL.TANK_LVL < 10.0, PT := T#10s);
"AL_DayTank" := dayLow.Q;
"Alarm" := "AL_ESD" OR "AL_NoCrude" OR "AL_TankHH" OR "AL_FuelGas" OR "AL_MotorTrip" OR "AL_DayTank";
"All_Running" := step = 50;

(* ---- figures for the HMI / SCADA ---- *)
"Step" := INT_TO_REAL(step);
"Crude_Total" := "Crude_Total" + SEP.RATE;
"Sep_Rate_SP" := sepPid.OUT;
"Furnace_Rate_SP" := furPid.OUT;
"Column_Rate_SP" := colRate;
"Residue_Level" := COLUMN.RESIDUE_LVL;
'''
plc2_st = r'''(* PLC_2 - CONVERSION
   vacuum column + vacuum pump, coker, FCC, naphtha reformer + hydrogen compressor, hydrotreater, Claus,
   gasoline blending. Each unit starts above a high level and stops under a low level (SR latch = hysteresis),
   its motor follows it over the network (M_UNIT.SPEED). Needs the crude unit PLC (named CRUDE) running: CRUDE.Plant_Run. *)
VAR
  permit : BOOL;
  vacRun, cokRun, fccRun, refRun, compRun, hdtRun, clausRun, blendRun : SR;
  shed : SR;           (* load shedding: day tank low *)
  flareHigh : TON;
  noH2 : TON;
END_VAR

permit := CRUDE.Plant_Run;      (* the other PLC, by its name *)
"Permit" := permit;

(* ---- load shedding: when the day tank runs low, the V16s come first: the big shaft loads stop ---- *)
shed(S1 := T_DIESEL.TANK_LVL < 15.0, R := T_DIESEL.TANK_LVL > 30.0);
"Load_Shed" := shed.Q1;

vacRun(S1 := permit AND VAC.FEED_LVL > 30.0, R := NOT permit OR VAC.FEED_LVL < 5.0);
VAC.RUN := vacRun.Q1;
VACPUMP.RUN := vacRun.Q1 OR VAC.GAS_LVL > 50.0;

cokRun(S1 := NOT shed.Q1 AND COKER.FEED_LVL > 40.0 AND COKER.ITEMS < 60.0, R := shed.Q1 OR COKER.FEED_LVL < 5.0 OR COKER.ITEMS >= 64.0);
COKER.RUN := cokRun.Q1;

fccRun(S1 := permit AND NOT shed.Q1 AND FCC.FEED_LVL > 30.0 AND T_GASO.TANK_LVL < 90.0, R := shed.Q1 OR FCC.FEED_LVL < 5.0 OR T_GASO.TANK_LVL > 95.0);
FCC.RUN := fccRun.Q1;

refRun(S1 := REFORMER.FEED_LVL > 30.0 AND BLEND.REFORMATE_LVL < 90.0, R := REFORMER.FEED_LVL < 5.0 OR BLEND.REFORMATE_LVL > 98.0);
REFORMER.RUN := refRun.Q1;
compRun(S1 := COMP.HYDROGEN_LVL > 20.0, R := COMP.HYDROGEN_LVL < 2.0);
COMP.RUN := compRun.Q1;
hdtRun(S1 := HDT.FEED_LVL > 30.0 AND HDT.HYDROGEN_LVL > 10.0, R := HDT.FEED_LVL < 5.0 OR HDT.HYDROGEN_LVL < 1.0);
HDT.RUN := hdtRun.Q1;
clausRun(S1 := CLAUS.FEED_LVL > 20.0, R := CLAUS.FEED_LVL < 2.0);
CLAUS.RUN := clausRun.Q1;
blendRun(S1 := NOT shed.Q1 AND BLEND.REFORMATE_LVL > 20.0 AND T_GASO.TANK_LVL < 90.0, R := shed.Q1 OR BLEND.REFORMATE_LVL < 2.0 OR T_GASO.TANK_LVL > 95.0);
BLEND.RUN := blendRun.Q1;

(* ---- motors follow their unit (full speed or stopped) ---- *)
M_COKER.SPEED := SEL(cokRun.Q1, 0.0, 256.0);
M_COKER_2.SPEED := SEL(cokRun.Q1, 0.0, 256.0);
M_FCC.SPEED := SEL(fccRun.Q1, 0.0, 256.0);
M_COMP.SPEED := SEL(compRun.Q1, 0.0, 256.0);
M_CLAUS.SPEED := SEL(clausRun.Q1, 0.0, 256.0);
M_BLEND.SPEED := SEL(blendRun.Q1, 0.0, 256.0);
M_VACPUMP.SPEED := SEL(VACPUMP.RUN, 0.0, 256.0);

(* ---- the two V16s stay on: they burn the refinery's own diesel ---- *)
GEN.START := TRUE;
GEN_2.START := TRUE;

(* ---- alarms ---- *)
flareHigh(IN := FLARE.GAS_LVL > 80.0, PT := T#20s);
"AL_Flare" := flareHigh.Q;
noH2(IN := HDT.FEED_LVL > 30.0 AND HDT.HYDROGEN_LVL < 1.0, PT := T#60s);
"AL_H2" := noH2.Q;
"AL_MotorTrip" := M_COKER.TRIPPED OR M_COKER_2.TRIPPED OR M_FCC.TRIPPED OR M_COMP.TRIPPED OR M_CLAUS.TRIPPED
                  OR M_BLEND.TRIPPED OR M_VACPUMP.TRIPPED;
"AL_GenHot" := GEN.TEMP > 100.0 OR GEN_2.TEMP > 100.0;
"AL_Coke" := COKER.ITEMS >= 64.0;
"Alarm" := "AL_Flare" OR "AL_H2" OR "AL_MotorTrip" OR "AL_GenHot" OR "AL_Coke" OR "Load_Shed";
"Running" := vacRun.Q1 OR fccRun.Q1 OR hdtRun.Q1 OR cokRun.Q1;

(* ---- production totals (mB) ---- *)
"Diesel_Made" := "Diesel_Made" + HDT.RATE * 0.95;
"Gasoline_Made" := "Gasoline_Made" + BLEND.RATE * 1.5 + FCC.RATE * 0.6;
"Gen_Load" := (GEN.LOAD + GEN_2.LOAD) / 2.0;
'''
def call(name):
    return [{"n":1,"title":"Process control ("+name+", Structured Text)","a":[],"out":{"op":"CALL","operand":name}}]
p1={"format":"nx-studio-1","tags":[
 T("Start_PB","%I0.0","start the crude unit (lever)"),T("Stop_PB","%I0.1","stop the crude unit (lever)"),
 T("ESD","%I0.2","emergency shutdown lever: on = trip"),
 T("HMI_Start","%M2.0","start push button of the HMI (momentary)"),T("HMI_Stop","%M2.1","stop push button of the HMI (momentary)"),
 T("Plant_Run","%M0.0","#shared crude unit started (PLC_2 reads it)"),T("Unit_Running","%M0.1","#shared crude unit fully running (step 50)"),
 T("AL_ESD","%M1.0","#alarm Emergency shutdown"),T("AL_NoCrude","%M1.1","#alarm No crude: desalter feed empty for 30 s"),
 T("AL_TankHH","%M1.2","#alarm Product tank high-high: column stopped"),T("AL_FuelGas","%M1.3","#alarm Furnace fuel gas low"),
 T("AL_MotorTrip","%M1.4","#alarm Motor heat safety tripped (crude unit)"),T("AL_DayTank","%M1.5","#alarm Diesel day tank low: generators at risk"),
 T("Alarm","%Q0.0","alarm lamp (any alarm of PLC_1)"),T("All_Running","%Q0.1","green lamp: crude unit running"),
 T("Crude_Pump","%D0","W22 on the crude shaft pump"),T("Separator","%D1","W22 under the desalter"),
 T("Gasoline_Pump","%D2","gasoline transfer pump"),T("Diesel_Pump","%D3","diesel pump to the V16 day tank"),
 T("Step","%MW0","sequence step (0 stopped .. 50 running, 90 stopping)"),T("Crude_Total","%MW1","crude desalted since start, mB"),
 T("Sep_Rate_SP","%MW2","desalter rate set by the PID, %"),T("Furnace_Rate_SP","%MW3","furnace rate set by the PID, %"),
 T("Column_Rate_SP","%MW4","column rate (tank levels), %"),T("Residue_Level","%MW5","#shared column residue level, %"),
 ],"networks":call("CRUDE_UNIT"),"blocks":[{"name":"CRUDE_UNIT","st":plc1_st}]}
p2={"format":"nx-studio-1","tags":[
 T("Permit","%M0.0","crude unit running (CRUDE.Plant_Run)"),T("Running","%M0.1","#shared conversion running"),
 T("AL_Flare","%M1.0","#alarm Flare overload: gas above 80 % for 20 s"),T("AL_H2","%M1.1","#alarm Hydrotreater without hydrogen"),
 T("AL_MotorTrip","%M1.2","#alarm Motor heat safety tripped (conversion)"),T("AL_GenHot","%M1.3","#alarm Generator hot (above 100 C)"),
 T("AL_Coke","%M1.4","#alarm Coke drum full: take the coke out"),T("Alarm","%Q0.0","any alarm of PLC_2"),
 T("Diesel_Made","%MW0","diesel from the hydrotreater, mB"),T("Gasoline_Made","%MW1","gasoline from blending and FCC, mB"),
 T("Gen_Load","%MW2","mean load of the two V16, %"),
 T("Load_Shed","%M1.5","#alarm Load shedding: diesel day tank low, coker / FCC / blending stopped"),
 ],"networks":call("CONVERSION"),"blocks":[{"name":"CONVERSION","st":plc2_st}]}
for f,d in (("refinery_plc1_crude.json",p1),("refinery_plc2_conversion.json",p2)):
    open(D+f,'w').write(json.dumps(d,indent=2)+"\n")
print("ok")
