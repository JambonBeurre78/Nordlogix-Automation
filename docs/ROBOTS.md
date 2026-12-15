# Industrial robot arms (0.27; HOME and the graphical sequence in 0.30; RA-12 in 0.31; six axis wrist in 0.31.2)

A robot arm picks items from an inventory (or the ground) and places them in another inventory within its reach, driven by a program
and by the PLC. It does what hoppers do badly: take a chosen item (filter by id or tag) and a chosen count from one inventory, put it into
a chosen face of another one (a furnace input from the top, its output from the bottom), wait for a source to fill, drop a dropped item
onto a Create belt or depot. Typical jobs: **machine tending** (load a furnace, a Create or Mekanism machine, an MDG machine input,
unload its output), **palletizing** (fill chests in order), **sorting by filter**, **feeding a belt**.

## Blocks and items
- **RA-6 robot arm** (`mcautomation:robot_arm`): one block (base), the arm is drawn above it by a block entity renderer (turret, shoulder,
  upper arm, forearm, wrist, two finger gripper, the item it carries) and moves smoothly between points. Takes FE from any energy cable
  (20 000 FE buffer; **40 FE per move** at 100 % speed, server config `robotMoveFe`). It is a node of the ME network like a drive (an ME
  cable against the base). Right click: run / stop (or reset a fault); sneak + right click: next program; a renamed name tag names it.
  Breaking it drops what the gripper holds.
- **Teach pendant** (`mcautomation:teach_pendant`): see below.
- **Reach**: the point's block is within 3 blocks of the base (centre to centre, horizontally) and from 1 block below to 3 above the base
  block. Anything else is out of reach (fault 1). The cell right above the base counts, the base itself does not.

## Taught points P1..P8
A point is a block position and a **face**: the robot uses the inventory (item handler capability) of that block from that face, so furnaces,
hoppers, chests, barrels, Create belts and depots and any modded machine behave as they do with a hopper on that side. The face *ground*
means the cell itself: picking takes a dropped item entity from the cell, placing drops the item there.

Teach with the pendant: right click the robot (selects it, chat feedback), then **sneak + right click a block face** to store the next point
(P1, P2 ... P8, then round again). A block with an inventory on that face stores that inventory; anything else stores the ground of the cell in
front of that face. A point out of reach is refused. Right click the robot with the pendant again: run / stop; right click in the air or on
another block: one program step; sneak + right click in the air: next program. The points can also be typed in NX Studio.

### Six axis wrist and tool roll (0.31.2)
RA-6 and RA-12 are six axis arms: base yaw, shoulder, elbow, **forearm roll, wrist pitch and tool roll**. The gripper arrives **perpendicular to the
face of the point**: from above on a top face and on the ground, from below on a bottom face, horizontally into a side face (a chest picked from its
side, a furnace fed from the side). When the arm cannot take that orientation at that place (the wrist would be out of reach), the tool tilts towards
the vertical just enough, and the fingertip stays on the point. The solver is `RobotKinematics`.
- Each point stores a **tool roll** (degrees, 0 = the default orientation of the face: the jaws open sideways on a vertical approach and horizontally on
  a side one; 90 turns the jaws a quarter turn). Saved as `R` in the point; points saved before 0.31.2 have no `R` and load with roll 0.
- NX Studio, *Points*: the roll field (type any angle) and the `<` `>` buttons (steps of 90). Pendant: **sneak + scroll wheel** turns the roll (0/90/180/270)
  of the points taught next (action bar message).
- The move is interpolated in joint space with an ease in / ease out, the wrist a little behind the arm, so the hand turns during the move. The jaws
  open and close (about 4 ticks) when the item is picked or placed, and the held item turns with the tool. The renderer solves nothing per frame
  (the block entity syncs the six joint angles of both ends of the move) and allocates nothing.

## Programs
Up to **4 programs** of **16 steps**, stored in the block entity. A program with no step runs the **default program**: pick P1, place P2, repeat.

| Step | Argument | Does |
|---|---|---|
| `PICK` | point 1-8, filter, count | move to the point, take up to *count* items (0 = a full stack) that match the filter, only one kind at a time. An empty source is not a fault: the robot waits there and tries again every 10 ticks |
| `PLACE` | point 1-8 | move to the point and put the gripper content there (a full target: it waits and tries again) |
| `PICK_SKIP` | point 1-8, filter, count | like `PICK`, but when nothing matches the filter the robot does not wait: it skips the next two steps (usually `PLACE` and a `JUMP` back) and goes on. Sort loops: lesson 8 |
| `WAIT_INPUT` | input 1-4 | wait until input *n* is on: bit 11 + n of the control word (bits 12-15); input 1 is also on while the base has a redstone signal |
| `WAIT_TICKS` | ticks | wait |
| `JUMP` | step 1-16 | go to that step |
| `HOME` | - | move the arm to its HOME position (no transfer), then go on |
| `END` | - | stop; the run bit going low and high again (or the keypad) restarts the program |

Filters: empty (any item), `minecraft:iron_ore` or `iron_ore` (minecraft is the default namespace), `#c:ores` (an item tag), `create:*`
(everything of a mod). A non-motion step takes one tick, so a program can never hang the server.

## HOME (0.30)
Every robot has a **HOME position**: by default the arm folded upright, or a taught position (a block within reach and a face, like a point; typed
in the *Points* tab, row HOME, or taught with the pendant: **sneak + right click the selected robot**, then **sneak + right click a block**; the
same gesture on the robot again goes back to P1..P8). A restart always begins from HOME:
- after a **stop** (the run bit going low: keypad, PLC stop, E-stop, PLC cold or warm start, which stops the PLC words), a **fault reset**, or a
  **world load**, the next start (run bit, keypad run, single step) first does a **homing move** to HOME, **sets the program back to step 1**, and only
  then runs. An arm that is already at home (never moved, or its last move was home) does not move.
- the **HOME command** (bit 9 of the control word, rising edge; the *HOME* button of the keypad) does the same without running the program.
- while homing the status shows **not READY**; afterwards **HOMED** (status bit 7) is set and READY comes back. A stop clears HOMED.
- the gripper: by default the held item is **kept**, and the PICK steps are skipped until the next PLACE has put it down (so a restart after an E-stop
  finishes the interrupted transfer first). Option *Drop item* (Points tab): the item is dropped at the base when homing ends.
- a homing move costs FE like any move; without energy it waits (fault 3 clears by itself).
- the demos send `HOME := HMI_Start`: pressing Start sends every robot home first.

## Motion, energy, faults
A move takes `ticks per move` (default 20, 4-200) scaled by the speed (percent, default 100, 10-300). The transfer happens when the move ends.
Stopping lets the move in progress finish. Each move costs FE; with less than that in the buffer the robot does not move and shows fault 3,
which clears by itself when energy comes back. The other faults stay until reset (the keypad, the reset bit); the failed step is tried again.

| Code | Fault |
|---|---|
| 1 | point out of reach |
| 2 | no inventory at the point (block missing or no item handler on that face) |
| 3 | no energy (clears by itself) |
| 4 | place with an empty gripper |
| 5 | pick with a full gripper |
| 6 | point not taught |
| 7 | bad program (no such program number, jump out of the program) |

## Control
- **Standalone**: right click the base, the pendant, redstone input 1 for `WAIT_INPUT 1`, or the keypad buttons on the NX Studio page.
- **PLC** through the **NET network card**: while the card reaches the robot (written every PLC scan) the control word rules and the keypad
  is ignored; a stopped PLC sends zeros, so the robot stops. Page option *Control: keypad only* ignores the PLC.

### Shared slots with the drives
Drives and robots take the **same 8 slots** of the NET cards (4 per card, 2 cards). A device takes the slot of its device number (1-8); *auto* =
the next free slot by position. So a drive and a robot never share words, and a robot costs no new address range. Slot *n* (0..7):

| Address | Direction | Robot meaning |
|---|---|---|
| `%QW(8+2n)` | PLC to robot | control word: bit 0 run, 1 reset, bits 4-7 program 0-3 (above 3: fault 7), bit 8 single step (edge), bit 9 HOME (edge), bits 12-15 inputs 1-4 |
| `%QW(9+2n)` | PLC to robot | speed override in percent (10-300); 0 = the speed of the config |
| `%IW(8+3n)` | robot to PLC | status word: bit 0 ready, 1 running, 2 done (program at its end), 3 fault, 4 waiting (input, empty source, full target), 5 holding an item, 6 PLC in control, **7 HOMED** (at HOME, program at step 1); bits 8-15 fault code. READY (bit 0) is low while a homing move is under way |
| `%IW(9+3n)` | robot to PLC | current step, 1-16 (0 = at the end) |
| `%IW(10+3n)` | robot to PLC | items in the gripper |

With drive words for the same slot number the table of `DRIVES.md` applies instead: one slot is either a drive or a robot.

### ST
```iecst
VAR r : ROBOT_CTRL; END_VAR
r(RUN := start, RESET := ack, PROGRAM := 2, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := go_home);
%QW8 := r.CTRL;                          (* control word *)
%QW9 := 100;                             (* speed override % *)
ready := r.READY; fault := r.FAULT; code := r.FAULT_CODE;      (* also RUNNING DONE WAITING HOLDING STEP_NO HOMED *)
```
`INPUTS` is a number 0-15 (bit 0 = input 1). `STEP` is the single step command. NX Studio, *Robots*: *Create tags* adds `<Name>_Control`,
`_Override`, `_Status`, `_Step`.

### LAD and FBD
No Structured Text is needed to drive a robot. `ROBOT_CTRL` is in the block library (category *motion*) with a `HOME` input and a `HOMED` output, and
four small boxes build the control word piece by piece (each one ORs its bits into the word `CTRL_IN`, so they chain):

| Box | Inputs | Output |
|---|---|---|
| `ROBOT_HOME` | `HOME` (rising edge), `CTRL_IN` | `CTRL` |
| `ROBOT_FAULT_RESET` | `RESET`, `CTRL_IN` | `CTRL` |
| `ROBOT_START` | `START`, `PROGRAM` 0-3, `CTRL_IN` | `CTRL` (run bit + program) |
| `ROBOT_DONE` | `STATUS` (the word `%IW8`) | `DONE` `READY` `FAULT` `HOMED` `FAULT_CODE` |

Example (three networks, then the word goes to the robot of device 1):
`ROBOT_HOME(HOME := Start, CTRL_IN := 0, CTRL => %MW5)`, `ROBOT_FAULT_RESET(RESET := Ack, CTRL_IN := %MW5, CTRL => %MW5)`,
`ROBOT_START(START := Run, PROGRAM := 0, CTRL_IN := %MW5, CTRL => %QW8)`; the status with `ROBOT_DONE(STATUS := %IW8, DONE => Cycle_Done, HOMED => At_Home)`.
See `LAD_FBD.md`. All the robot lessons (7 to 11) and the factory showcase exist in LAD: `/mca demo robot_sort lad`.

## NX Studio, Robots
One page per robot (device tree, *Robots*), with the live state on top (state or fault text, step, program, carried item, FE, PLC or local):
- **Setup**: name, device number, ticks per move, speed %, control mode, keypad (run / stop, step, reset, next program), process data
  addresses and *Create tags*.
- **Points**: P1..P8 with x, y, z, face (click: next, right click: previous), clear, offset from the base and whether it is in reach.
- **Programs**: the 4 programs (P1-P4 buttons), 16 rows: step type (click cycles), argument, filter and count (click a value, type, Enter);
  the running step is highlighted.
- **Sequence** (0.30): the same program as a chain of blocks, top to bottom (a Grafcet / FBD style sequence), in 1 to 3 columns. It is the same data
  as the *Programs* list (same save format, same server message): edit in either view, the other shows it at once. Each block is one step with its
  argument (`PICK P1 iron_ingot x3`, `WAIT_INPUT 2`, `JUMP 1`, `HOME`, `END`...); arrows join a block to the next one, the block a selected `JUMP` goes to
  is outlined in purple, a red `!` marks a jump to nothing or a `PICK_SKIP` not followed by `PLACE` and `JUMP`.
  - *Palette* (top row): click a type to add a block after the selected one, or drag it onto the chain (it is inserted above the block you drop on).
  - *Drag a block* onto another to move it; `^` `v` buttons move the selected block, `x` deletes it. Inserting, deleting and moving keep every `JUMP`
    pointing at the same block.
  - *Details* of the selected block (strip at the bottom): a point picker `P1..P8` (green frame = taught and in reach, orange = out of reach, red = not
    taught), the input bit picker `in1..in4` (bits 12-15), preset times, a step picker for `JUMP`, and the filter and count fields.
  - *Keyboard*: arrows select, Alt + arrows move the block, Delete removes it, Enter (or right click) types the step as a line of text
    (`pick 1 iron_ingot 3`, `place 2`, `in 1`, `wait 40`, `jump 1`, `home`, `end`; Enter adds it, Insert adds a new line after the selection), the letters
    `P S L I W J H E` add a block (pick, pick-skip, place, wait input, wait, jump, home, end) and `1`-`9` set the number of the selected block.
  - *Online*: the active step is filled green (running), orange (waiting) or red (fault); the line above the chain shows the fault, the held item and
    `at HOME`.

## Jade, ComputerCraft
Jade shows the name, state or fault, program and step, the item held and the FE. The robot is a normal ME node, so it appears in the device
tree of the laptop; the lessons `/mca demo robot` (7), `robot_sort`, `robot_palletize`, `robot_tending` and `robot_cell` (8-11) build robot cells run by a PLC and an HMI (see `TUTORIALS.md`).

## Performance
The server ticks a robot with a few integer operations; item handlers of the taught points are cached (`BlockCapabilityCache`), inventories are
only read when a transfer is tried (waiting retries every 10 ticks), nothing scans the world each tick. The renderer draws about 40 boxes with
the pose stack only (no allocation per frame).

## Models: RA-6 and RA-12 (0.31)
The reach is a property of the **model** (`RobotModel`), read by the arm animation, the reach checks (fault code 1), the teach pendant, NX Studio (in reach / out of reach)
and Jade.

| | RA-6 (`robot_arm`) | RA-12 (`robot_arm_large`) |
|---|---|---|
| Reach | 3 blocks around the base, 1 down to 3 up | 6 blocks around the base, 2 down to 5 up |
| Arm | medium | the same arm drawn 2 times bigger |
| FE per move | `robotMoveFe` (40) | 3 x `robotMoveFe` (120) |
| Move time | the configured ticks | 1.5 x the configured ticks (slower) |

Same points P1-P8, programs, HOME, NET card slot and control words. Recipe RA-12: 4 iron blocks, 2 copper blocks, a piston, a drive and an RA-6 (`IPI / CRC / IDI`).

## The range (0.34): looks and models
Six models in three families, all with the same taught points P1-P8, programs, HOME, NET card slots and control words (the id of the RA-6 and RA-12 blocks is unchanged, saves keep working):

| Model | Block | Family | Reach (around / down / up) | FE per move | Speed |
|---|---|---|---|---|---|
| RA-3 | `robot_arm_mini` | industrial: white, blue-grey joints, yellow marks | 2 / 1 / 2 | x1 | quick (0.8 x ticks) |
| RA-6 | `robot_arm` | industrial | 3 / 1 / 3 | x1 | configured |
| RA-12 | `robot_arm_large` | industrial | 6 / 2 / 5 | x3 | 1.5 x ticks |
| CX-3 | `cobot_arm_small` | cobot: white, round blue rings, no rear motor | 2 / 1 / 2 | x1 | 1.3 x ticks |
| CX-6 | `cobot_arm` | cobot | 3 / 1 / 3 | x1 | 1.3 x ticks |
| GA-8 | `robot_arm_general` | generic: blue-grey body, white joints, yellow marks | 4 / 1 / 4 | x2 | 1.2 x ticks |

The look comes from one geometry table (`RobotParts`: boxes per joint frame, colours from a 16 x 16 swatch texture per family) shared by the renderer,
the unit tests (`RobotPartsTest`: in every pose of every model, no box floats, every motor / gland / clamp sinks into its support, no cable hangs)
and the asset generator (`tools/gen_robots.py`, previews: `tools/preview/robot_range.py`). The RA-12 is no longer a plain x2: its arm is slimmer
(0.7 x the width) and it stands on a full block plinth. The rest pose is the arm upright with the tool pointing forward.
