# LAD and FBD in NX Studio (no Structured Text needed)

NX Studio 0.29 (robot boxes: 0.30). LAD (ladder) and FBD (function block diagram) now reach what Structured Text (ST) can do. A box of a network is stored
as ST, so LAD, FBD and ST run the **same code**: the unit test `LadFbdParityTest` runs the same program in the three languages
(latch, TON/TOF/TP, CTU/CTUD, PID, scaling, DRIVE_CTRL, ROBOT_CTRL) and compares outputs and words on every scan.
French version: `LAD_FBD_fr.md`.

## Audit: what ST could do that LAD/FBD could not (before 0.29) and where it stands

| Gap | Status |
|---|---|
| Call any standard block (TON/TOF/TP, CTU/CTD/CTUD, R_TRIG/F_TRIG, SR/RS, PID, BLINK, DRIVE_CTRL, ROBOT_CTRL) | done: block library, pins with names and types |
| Functions: MOVE, ADD/SUB/MUL/DIV/MOD, ABS/SQRT/trig, MIN/MAX/LIMIT/SEL/MUX, conversions, NORM_X/SCALE_X/SCALE/UNSCALE, strings, time | done: library |
| Comparisons (GT GE EQ LE LT NE) | done: condition of a network, with or without the library |
| User FB / FC written in an ST block | done: category "My blocks", pins read from the declaration, named instance |
| Typed values (INT, REAL, TIME, WORD ...) | done on every pin: constants `T#2s`, `INT#5`, `16#FF`, addresses `%MW3` (INT), `%MD3` (DINT), tags (REAL) |
| Arrays / structure elements | through the pins of your own function blocks (the array lives inside the block); direct `arr[2]` operands need an ST block (open) |
| Set / reset coils, edge contacts, parallel branches | already there (palette) |
| Network titles and comments | done: title and comment up to 1000 characters, wrapped |
| Jumps and labels | not in ST either: not planned |
| Online view | done: values on every pin, green power flow, condition lamp; forcing: Values page as before |
| EN / ENO | EN is the power of the network; ENO is drawn on the right rail (box executed) |
| Constants without mouse wheel | done: every pin is a text field |
| Several boxes in series in one network | one box per network (chain them through variables; open) |
| Typed tags (tag with a type other than REAL/BOOL) | done in 0.31: the Data type column of the tag table, see `TAG_TABLE.md` |

## How to use

1. Select a network (click its title) or leave nothing selected (first free network is used).
2. Palette, **Block library...**: type to search (`ton`, `scale`, `latch`), pick a category, click a block.
3. The **pin editor** opens: a row per named pin with its type. Click a field and type (constant, `"Tag name"`, `%I0.0`, any expression).
   `...` opens the tag search. Enter validates, Tab goes to the next pin, Esc closes. Output pins say where the result is written.
4. The block is drawn under the contacts of the network: inputs on the left, outputs on the right. While monitoring the
   current value of each pin is shown next to it, the wires turn green with power.
5. **Condition** (line `IF` under the title of a selected network): a BOOL expression in series with the contacts, e.g.
   `GT(IN1 := Level, IN2 := 50.0)` or `Level > 50.0`. The `f` button picks a comparison from the library.
6. **Comment**: line under the condition, any length.

A block runs only while its network has power (EN). Without contact and without condition it always runs.

## Diagrams (see also `LAD_FBD_fr.md`)

Start / stop latch (LAD, two rows = parallel branch):
```
 |--| |--[ Start ]--|/|--[ Stop ]--+---------------( )-- Run
 |--| |--[ Run   ]--|/|--[ Stop ]--+
```
Timer (box under the contacts):
```
 |--| |-- Enable --+
                   v
           +-------------------------+
       EN -| TON    ton_3            |- ENO
       IN  | Run                     | Q   Lamp
       PT  | T#2s                    | ET  -
           +-------------------------+
```
Counter: `CTU  CU := Pulse, R := Reset, PV := 10, Q => Full, CV => %MW3`.

Scaling (two networks): `Tmp := NORM_X(MIN := 0.0, VALUE := Raw, MAX := 1000.0)` then `Out := SCALE_X(MIN := 0.0, VALUE := Tmp, MAX := 100.0)`.

PID: `PID  PV := Level, SP := 50.0, KP := 2.0, TI := 10.0, MIN := 0.0, MAX := 100.0, OUT => Pump`.

Drive: `DRIVE_CTRL  RUN := Start, PRESET := 3, STATUS := %IW8, CTRL => %QW8, RUNNING => Lamp`.
Robot: `ROBOT_CTRL  RUN := Start, PROGRAM := 0, STATUS := %IW8, STEPW := %IW9, HOME := Go_Home, CTRL => %QW8`.

### A robot cell without Structured Text (0.30)
The small robot boxes (category *motion*) build the control word piece by piece: each ORs its bits into `CTRL_IN`. LAD, one network each:
```
 |--| |-- Start --------[ ROBOT_HOME         HOME := Start,  CTRL_IN := 0,    CTRL => %MW5  ]
 |--| |-- Ack ----------[ ROBOT_FAULT_RESET  RESET := Ack,   CTRL_IN := %MW5, CTRL => %MW5  ]
 |--| |-- Run ----------[ ROBOT_START        START := Run, PROGRAM := 0, CTRL_IN := %MW5, CTRL => %QW8 ]
 |-- (always) -----------[ ROBOT_DONE        STATUS := %IW8,  DONE => Cycle_Done, HOMED => At_Home, FAULT => Rob_Fault ]
 |--| |-- Cycle_Done --|/|-- Run_Latch ------------------------------------( ) Lamp_Idle
```
FBD: the same boxes, wired in a row (the output `CTRL` of one box into the pin `CTRL_IN` of the next, written as the memory word `%MW5`):
```
 Start --> [ROBOT_HOME]--%MW5--> [ROBOT_FAULT_RESET]--%MW5--> [ROBOT_START]--> %QW8      %IW8 --> [ROBOT_DONE] --> DONE / HOMED / FAULT
              HOME                   RESET <-- Ack              START <-- Run
```
A start always goes through HOME (the arm goes home and the program restarts at step 1); `HOME := Start` just makes that visible on the press of the button.
`ROBOT_CTRL` does all of it in one box (`HOME` input, `HOMED` output). Project files: `robot_lad.json` (small boxes), `robot_cell_lad.json` (two robots, interlock).

### PID with analog values (typed tags, 0.31)
`PID` works on REAL values. A word cell is an INT (`%MW`, `%IW`, `%QW`) unless the tag has the data type **Real** (then it is `%MD3`, a REAL cell). In
LAD (one network) or FBD (the same box):
```
 |-- (always) --[ PID  PV := Level, SP := 50.0, KP := 2.0, TI := 10.0, MIN := 0.0, MAX := 100.0, OUT => Pump_Cmd ]
```
with the tags `Level` (Real, `%MD0`, fed by a block `INT_TO_REAL(IN := Raw_Level)` from the analog input `Raw_Level` Int `%IW0`) and `Pump_Cmd`
(Real, `%QD0`). A REAL output can also go straight to a word address: `OUT => %QW8` writes the float view of the cell. Conversion boxes are in the
library (category *convert*): `INT_TO_REAL`, `REAL_TO_INT`, `DINT_TO_REAL`, `REAL_TO_DINT`. A REAL put into an INT pin says
`cannot put a REAL into a INT (use REAL_TO_INT, or a Real tag)`.

Project files: network keys `"cond"` and `"comment"`; a box is `{"op": "BOX", "code": "<ST call>"}`.

## Lessons in LAD / FBD

`/mca demo <lesson> lad` (or `fbd`) builds the lesson with its program in LAD instead of Structured Text: counter, traffic, analog
(also `fbd`), drive, robot, and since 0.30 **robot_sort, robot_palletize, robot_tending, robot_cell and the robot_factory showcase** (basics is LAD
already). The HMI, the tags and the behaviour are the same: `LessonLanguagesTest` runs the ST and the LAD program on the same scripted inputs and
compares every output, the memory bits and the words to the robots; `DemoTests` build each robot lesson in LAD and run the same checks as the ST
version (`demoRobotSortLad` ...). The LAD lessons keep their state in %M3.x bits and %MW10.. words (a block holds 30 networks: the factory is two
blocks, the second called from the first). Only drive_keypad stays ST.
The projects are generated by `tools/gen_lad_lessons.py` (`<name>_lad.json`, `analog_fbd.json`).

## Changing the delay of a timer (0.33.1)

All by keyboard: (1) click the PT of a TON / TOF / TP box (LAD and FBD) and type `T#2s`, `2s`, `1500ms`, `T#1m30s` (Enter applies, Esc cancels; a counter
PV is a whole number); the running controller takes it at once. (2) Type a Time tag name or `%MD10` in that field to bind PT to the tag; change the tag
online in the tag table (Monitor/Modify), in ST or from the HMI. (3) In the pin editor of a library box, type the constant (`2s` becomes `T#2s`) or a tag.
(4) HMI: a Set point element bound to a Time tag; click its middle on the HMI screen, type the time, Enter (step and range are in seconds for Time tags).
