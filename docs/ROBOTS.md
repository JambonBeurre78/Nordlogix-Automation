# Industrial robot arms (0.27)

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
| `END` | - | stop; the run bit going low and high again (or the keypad) restarts the program |

Filters: empty (any item), `minecraft:iron_ore` or `iron_ore` (minecraft is the default namespace), `#c:ores` (an item tag), `create:*`
(everything of a mod). A non-motion step takes one tick, so a program can never hang the server.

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
| `%QW(8+2n)` | PLC to robot | control word: bit 0 run, 1 reset, bits 4-7 program 0-3 (above 3: fault 7), bit 8 single step (edge), bits 12-15 inputs 1-4 |
| `%QW(9+2n)` | PLC to robot | speed override in percent (10-300); 0 = the speed of the config |
| `%IW(8+3n)` | robot to PLC | status word: bit 0 ready, 1 running, 2 done (program at its end), 3 fault, 4 waiting (input, empty source, full target), 5 holding an item, 6 PLC in control; bits 8-15 fault code |
| `%IW(9+3n)` | robot to PLC | current step, 1-16 (0 = at the end) |
| `%IW(10+3n)` | robot to PLC | items in the gripper |

With drive words for the same slot number the table of `DRIVES.md` applies instead: one slot is either a drive or a robot.

### ST
```iecst
VAR r : ROBOT_CTRL; END_VAR
r(RUN := start, RESET := ack, PROGRAM := 2, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9);
%QW8 := r.CTRL;                          (* control word *)
%QW9 := 100;                             (* speed override % *)
ready := r.READY; fault := r.FAULT; code := r.FAULT_CODE;      (* also RUNNING DONE WAITING HOLDING STEP_NO *)
```
`INPUTS` is a number 0-15 (bit 0 = input 1). `STEP` is the single step command. NX Studio, *Robots*: *Create tags* adds `<Name>_Control`,
`_Override`, `_Status`, `_Step`.

## NX Studio, Robots
One page per robot (device tree, *Robots*), with the live state on top (state or fault text, step, program, carried item, FE, PLC or local):
- **Setup**: name, device number, ticks per move, speed %, control mode, keypad (run / stop, step, reset, next program), process data
  addresses and *Create tags*.
- **Points**: P1..P8 with x, y, z, face (click: next, right click: previous), clear, offset from the base and whether it is in reach.
- **Programs**: the 4 programs (P1-P4 buttons), 16 rows: step type (click cycles), argument, filter and count (click a value, type, Enter);
  the running step is highlighted.

## Jade, ComputerCraft
Jade shows the name, state or fault, program and step, the item held and the FE. The robot is a normal ME node, so it appears in the device
tree of the laptop; the lessons `/mca demo robot` (7), `robot_sort`, `robot_palletize`, `robot_tending` and `robot_cell` (8-11) build robot cells run by a PLC and an HMI (see `TUTORIALS.md`).

## Performance
The server ticks a robot with a few integer operations; item handlers of the taught points are cached (`BlockCapabilityCache`), inventories are
only read when a transfer is tried (waiting retries every 10 ticks), nothing scans the world each tick. The renderer draws about 40 boxes with
the pose stack only (no allocation per frame).
