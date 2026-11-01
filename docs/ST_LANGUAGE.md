# Structured Text reference (IEC 61131-3), NX Studio 0.23

Every ```` ```iecst ```` block below is a complete program: a unit test compiles and runs them (`DocExamplesTest`).

## Modes: IEC types and compatibility

A Structured Text block is either in **IEC mode** (new blocks) or in the **compatibility mode** of 0.21 and before (button at the
top right of the editor, `stVersion` 1 in project files, files without `stVersion` are compatibility). The compatibility mode
keeps old programs working unchanged: `INT` is 32 bits wide, `%MW` / `%IW` / `%QW` are REAL, INT converts to REAL implicitly and a
restart keeps every variable. To migrate: click the button (IEC types); `x := %MW0 * 1.5` then needs `x AT %MD0 : REAL` or
`INT_TO_REAL(%MW0)`. Tags of numbers ("Level") stay REAL in both modes.

## Types

BOOL, SINT / INT / DINT / LINT (signed 8/16/32/64 bits), USINT / UINT / UDINT / ULINT, BYTE / WORD / DWORD / LWORD (bit strings),
REAL (float) / LREAL (double), TIME (32-bit ms), LTIME (ns), DATE / TOD / DT (ms since 1970, UTC), CHAR, STRING / WSTRING (bounded,
default 80, `STRING[20]`). Integers wrap like a real PLC (`SINT` 127 + 1 = -128). Untyped literals (`5`, `2.5`) adapt to their
context; typed ones: `INT#5`, `16#FF`, `2#1010`, `BYTE#16#AB`, `T#1m30s`, `LT#5us`, `D#2024-03-15`, `TOD#12:30:15`,
`DT#2024-03-15-12:30:15`, `'text'` (escapes `$N $' $$ $41`). Only implicit **widening** is allowed (SINT to INT to DINT to LINT,
unsigned to the next wider type, INT to REAL, DINT to LREAL, REAL to LREAL); everything else needs `X_TO_Y`.

```iecst
VAR s : SINT := 127; u : USINT; r : REAL; d : DINT := 70000; i : INT; END_VAR
s := s + 1;            (* -128 *)
u := u - 1;            (* 255 *)
(* r := d; is refused: DINT to REAL needs the conversion *)
r := DINT_TO_REAL(d);
i := DINT_TO_INT(d);   (* wraps: 4464 *)
```

Derived types: `ARRAY[1..5, 0..2] OF T`, `STRUCT`, enumerations, subranges, all inside `TYPE ... END_TYPE` or inline:

```iecst
TYPE Mode : (OFF, MANUAL := 5, AUTO); END_TYPE
TYPE Pump : STRUCT speed : REAL; on : BOOL; END_STRUCT END_TYPE
TYPE Percent : INT(0..100); END_TYPE
VAR pumps : ARRAY[1..3] OF Pump; m : Mode := Mode#AUTO; level : Percent := 50; grid : ARRAY[0..1, 0..1] OF INT := [1, 2, 3, 4]; i : INT; END_VAR
FOR i := 1 TO 3 DO pumps[i].speed := i * 10.0; pumps[i].on := m = AUTO; END_FOR
CASE m OF OFF: level := 0; AUTO: level := level + 10; END_CASE
```

## Blocks

`FUNCTION` (return value, `VAR_INPUT`, `VAR_OUTPUT`, `VAR_IN_OUT`, `VAR_TEMP`, no memory, no recursion), `FUNCTION_BLOCK` (instance
memory) and `PROGRAM`. Calls with positional or formal parameters, `=>` for outputs. Instances are variables, array elements or
structure fields. Types, functions and function blocks of a block are visible in the other Structured Text blocks of the same PLC
and in BOX outputs.

```iecst
FUNCTION Clamp : REAL
VAR_INPUT x, lo, hi : REAL; END_VAR
  Clamp := MAX(lo, MIN(x, hi));
END_FUNCTION
FUNCTION_BLOCK Counter
VAR_INPUT up : BOOL; END_VAR
VAR_OUTPUT n : INT; END_VAR
VAR e : R_TRIG; END_VAR
  e(CLK := up);
  IF e.Q THEN n := n + 1; END_IF
END_FUNCTION_BLOCK
PROGRAM Demo
VAR c : ARRAY[1..2] OF Counter; r : REAL; total : INT; END_VAR
  c[1](up := %I0.0); c[2](up := %I0.1, n => total);
  r := Clamp(x := 150.0, lo := 0.0, hi := 100.0);
END_PROGRAM
```

## Variables

`VAR CONSTANT` (writing is a compile error, constants can size arrays), `VAR RETAIN` (kept by a warm restart), `VAR_GLOBAL`,
`AT %I0.0 : BOOL`. RUN is a **warm restart**: RETAIN variables keep their value, the others get their start value; **RUN cold**
resets everything (and clears the M bits, MW words and counters). A world reload is not a restart: every variable goes on.
Compatibility mode blocks always go on where they stopped.

```iecst
VAR CONSTANT size : INT := 4; END_VAR
VAR RETAIN total : DINT; END_VAR
VAR hist : ARRAY[1..size] OF INT; END_VAR
total := total + 1;
hist[1] := hist[1] + 1;
```

Addresses in IEC mode: `%IX0.0` / `%I0.0` (BOOL), `%IB0` (BYTE, bits 0..7; `%QB`, `%MB` too, 4 bytes each), `%IW0` / `%QW0` / `%MW0`
(INT, the word areas), `%ID0` / `%QD0` / `%MD0` (DINT, same cells). A word cell is a float: `x AT %MD3 : REAL` gives its real value.

Tags (the tag table of NX Studio, 0.31) have the **data type** chosen there: `Int` / `UInt` / `Word` / `Char` (16 bit, `%MW`), `DInt` / `UDInt` / `DWord` / `Real` / `Time`
(`%MD`), `Byte` (`%MB`), `Bool`. `Count := Count + 1` on an Int tag wraps like an INT; a Real tag is a REAL; a REAL output pin can be bound to a word address
(`pid(..., OUT => %QW8)`). See `TAG_TABLE.md`.

## Standard library

Conversions `X_TO_Y` (every pair of elementary types, plus `TO_Y`, `INT_TO_<enumeration>`), `TRUNC FLOOR CEIL ROUND`; `ABS SQRT LN LOG
EXP SIN COS TAN ASIN ACOS ATAN ATAN2 EXPT **`; `SHL SHR ROL ROR` (width of the type); `AND OR XOR NOT` on BOOL, bit strings and
integers; `SEL MAX MIN LIMIT MUX`; comparison operators and the chains `GT GE EQ LE LT(a, b, c)`, `NE`; `ADD SUB MUL DIV MOD MOVE`;
strings `LEN LEFT RIGHT MID CONCAT INSERT DELETE REPLACE FIND UPPER LOWER` and `+`; time `+ - * /` on TIME / DT / TOD,
`CONCAT_DATE_TOD DAY_OF_WEEK`; clocks `DT_NOW() GAME_TOD() GAME_DAY()` (real UTC time, and the time of day / day number of the
Minecraft world, 06:00 at tick 0); `FIRST_SCAN() SCAN_TIME()`; `LOWER_BOUND UPPER_BOUND`; scaling `NORM_X SCALE_X SCALE UNSCALE`.

Blocks: `TON TOF TP`, `CTU CTD CTUD` (+ `_DINT _LINT _UDINT _ULINT`), `R_TRIG F_TRIG`, `SR RS`, `PID` (manual / auto, anti-windup,
REVERSE), `BLINK`, `DRIVE_CTRL` (packs the control word of a drive on the network card and unpacks its status word, see `DRIVES.md`). Timing is IEC: the scan where IN rises is time 0, Q follows exactly PT later.

```iecst
VAR go : BOOL := TRUE; t : TON; blink : BLINK; pid : PID; lvl : REAL := 40.0; pump : REAL; s : STRING; k : REAL; END_VAR
t(IN := go, PT := T#1s);
blink(ENABLE := go, TIMEHIGH := T#200ms, TIMELOW := T#800ms);
pid(PV := lvl, SP := 50.0, KP := 2.0, TI := 10.0, MIN := 0.0, MAX := 100.0);
pump := pid.OUT;
s := CONCAT('pump ', REAL_TO_STRING(pump));
k := NORM_X(MIN := 0.0, VALUE := lvl, MAX := 100.0);
```

## Statements

`:=`, `IF / ELSIF / ELSE`, `CASE` (lists `1, 3` and ranges `10..19`, ELSE), `FOR ... BY`, `WHILE`, `REPEAT ... UNTIL`, `EXIT`,
`CONTINUE`, `RETURN`. Comments `(* *)`, `//`, `/* */`; pragmas `{ ... }` are ignored.

## Errors and faults

Compile errors give the line and column in the game language. A runtime fault (array index out of range, division by zero, value
outside a subrange, endless loop) puts the **CPU to STOP** with the fault, the block and the line shown in the cabinet and in NX Studio;
RUN clears it.

## Ladder / FBD

The size of the editor is in the server config (`ladderNetworks` 30..255, `ladderColumns` 6..10, `maxProgramBlocks` 11..64); saved
programs keep their size and load into any size. The **BOX** output (palette, group Call) runs Structured Text while the network
has power, for example `TON(IN := %I0.0, PT := T#2s, Q => %Q0.0)`, `Lamp(on := %I0.1, lit => %Q0.1)` (a function block of another
ST block) or `%MD0 := Twice(%MD1)`. The box keeps its own instances; with no contact it always runs. Project files:
`"out": {"op": "BOX", "code": "..."}`, `"stVersion": 2` on ST blocks, format `nx-studio-2` (`nx-studio-1` is still read).

LAD / FBD boxes with named pins (block library, conditions, comments): see `LAD_FBD.md`.

## Not supported

Methods, inheritance (EXTENDS), pointers / REF_TO, WCHAR, `VAR_ACCESS`, `%IL` addresses, EN / ENO, action blocks (SFC), time zones.
