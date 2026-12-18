# Machine tutorials: the Nordlogix manual, step by step

The same chapters are in game in the **Nordlogix Manual** item (right click). Every program below is plain Structured Text for NX Studio, checked by `ManualTest`; they are the files in `src/main/resources/assets/mcautomation/manual/`.

## Start here

The Nordlogix manual lists every machine and part family in the order you will meet them.

Use the chapter list on the left; the Example button shows a small program for the chapter (Structured Text or a tag table) that you can type into NX Studio on a laptop.

The guided lessons are also available in game: stand on flat ground and type /mca demo for the list. The long version of this manual is docs/TUTORIALS_MACHINES.md.

## Machine plan and PRINT

The eight machining machines are multiblocks. Craft a Machine Plan (2 paper, a PCB board, blue dye).

1. Right click in the air: choose the machine in the list, read the layers (slider or mouse wheel: hollow cells are dark, the blocks and the hatch counts are listed on the right). Click a plated, frame or stainless cell to make it a hatch (see Hatches).

2. Right click a block: the machine is projected as ghost blocks, the controller facing you. Red = wrong or blocked cell. A hollow cell must stay empty.

3. PRINT (button, key B, or right click again): the server places the missing cells block by block from your inventory (free in creative). The controller then forms the multiblock.

4. Right click a controller with the plan: each cell is shown as placed (green), missing (red) or wrong (orange). Sneak + click erases the projection.

## Hatches

A machining multiblock is a hollow room of casing blocks around its controller (see Multiblock structure). Any plated steel, frame column or stainless casing cell may be a hatch instead: the controller forms the machine as soon as every cell holds its block (or a hatch) and the number of each hatch is within the limits of the machine.

Energy hatch (yellow, three contacts): FE. Item input bus (blue, slot grid, line on top) and item output bus (orange, line below): hoppers, pipes, robot arms, AE2 pattern providers. Item bus (violet): both ways, counts as one input and one output. Fluid input hatch (cyan), fluid output hatch (green) and coolant hatch (pale blue, double ring): the coolant tank. Network hatch (white, sockets): ME node and NET card words.

Limits (all machines): 1 to 2 energy hatches, 1 to 4 input buses, 1 to 4 output buses, 0 to 3 fluid hatches, 0 to 1 network hatch. The plan screen shows the count and turns it red when it is out of range. A formed hatch shows its plate on every face that looks out of the machine.

In the plan screen: click a plated, frame or stainless cell to turn it into the next hatch (right click: previous, back to the casing after the last one), and 'Default hatches' puts everything back as designed. PRINT then builds your layout. Hatches can be placed by hand on any of those cells, the plan is only a help. Glass, coils, pipes and the other working blocks cannot be replaced.

The old power, item, fluid and network ports are still valid: they are the energy hatch, the item bus, the coolant hatch and the network hatch. Formed machines keep working.

## Multiblock structure

The eight machining machines are Modern Industrialization style multiblocks: a mostly hollow room (5 x 4 x 4 up to 5 x 5 x 5 blocks) with the controller in the middle of the front face, one block above the floor. Its front shows a big picture of the machine, dark when idle and lit while it runs.

Plated Steel Casing (tier 1) makes the walls, Frame Columns the four vertical edges and Stainless Casing (tier 2) the roof row; Heat-proof Casing (tier 3) stands around the hot processes (printing, sintering, moulding). Working blocks sit in the walls and the room: Pipe Casing (coolant and lubricant), Gearbox Casing (drive), Filter Casing, Muffler Vent Casing (roof), T-slot Bed Block (work table), Copper, Heating and Optics Coil Blocks, Machine Window Glass, and in the FDM cell a Robot Plinth with a Robot Arm Display. The arm is a static model made to look like an RA-6: the printing itself is done by the machine logic, not by the arm.

Every cell is listed in the plan: the layers show hollow cells dark, and PRINT places all the blocks from your inventory. Recipes: Plated Steel Casing is made from iron ingots and steel sheets (4 at a time); every other block upgrades one plated casing with a part or two (see the recipe book or EMI). Hatches replace plated, frame or stainless cells (see Hatches).

Machines built with the previous layouts (a solid 3 x 2 x 3 box of Machine Casing and hatches) still form and work: the controller accepts both shapes, old blocks, ids and recipes are unchanged. The Machine Casing and the Stainless and Plated casings can all be used in the hatch recipes.

## USB keys and tools

A machine only runs recipes whose part program is on its USB key, and it needs a wearing tool.

Keys come from village chests (toolsmith, weaponsmith, armorer, mason), from a blank key + book + a reference item, or by copying: a key + a blank key give two keys. The blank key is crafted from iron, quartz, copper and redstone.

The tool loses durability per part and breaks; a faster feed wears it faster (wear grows with the square of the feed). Coolant halves the wear (see Using a machine).

## Using a machine

Right click the controller: two input slots, tool, USB key, output, FE bar, progress, status and the process value.

The machine starts by itself when inputs, tool and key match a recipe and the output has room. Inputs are consumed at the end of the cycle. A redstone signal holds it; a comparator reads the output.

Coolant: pipe any fluid into a fluid input or coolant hatch (the tank holds 4000 mB). A cooled cut (fluid present for at least half the cycle) wears the tool half as much.

Items: hoppers, pipes and robots see three slots (input A, input B, output extract-only); an input bus only inserts, an output bus only extracts. The sneak + right click sets the NET device number (0 = automatic).

## NET words and the PLC

Put a NET card in the PLC rack; each machine is a device on it (1 to 8, shared with drives and robots). Device n uses these words:

%QW(8+2n-2) control: bit 0 = enable (a networked machine does nothing without it), bit 1 = reset.

%QW(9+2n-2) feed override in percent, 10 to 150 (0 = 100).

%IW(8+3n-3) status: bit 0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life in percent.

%IW(9+3n-3) process value (rpm, W, C, t, m/min), %IW(10+3n-3) progress in percent.

Device 1 is therefore %QW8/9 and %IW8-10, device 2 is %QW10/11 and %IW11-13. A stopped PLC holds the machine. Example: two machines on one card.

```iecst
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
```

## Network overview

Laptop, tree: Network overview (next to Network). It lists every PLC, Redwell rack, patch cabinet, drive, robot and machining controller of the network, grouped by ME network and sub-network.

Each line: name, address, CPU, state (RUN, STOP, FAULT), scan time and tags used / allowed. Click a line for its MAC, address (auto or fixed), sub-network, fault reason, position, distance, owner and lock.

Filters: state buttons, ME and Sub buttons (click to cycle), a search box. Click a sub-network header to list only its PLCs.

Actions: Open (its tag table, for PLCs of this laptop's sub-network), Locate (particle column and clickable coordinates in the chat), Run and Stop (only if you may command the PLC: owner, team, operator, or not locked). Devices the world remembers but cannot reach are listed as out of reach with the time since they were last seen.

The page is built when opened and refreshed every few seconds (config network.pageRefreshTicks).

## Network demo: sub-networks and tunnels

/mca demo net_demo builds a small plant: PLC cabinets on four sub-networks, each behind a patch cabinet (lower half = the sub-network, upper half = the ME uplink), two ME networks and two tunnels.

A PLC exports a tag with #shared (read) or #shared:rw (read and write) in its comment; another PLC on any sub-network reaches it as NAME.Tag or IP_10_30_1_10.Tag (Tag_R = the numeric value, Tag_Q = the quality, TRUE = good).

Level 1 has no routing, VLAN or masks: addresses are labels, isolation is one AE2 grid per patch cabinet. Example: the program of the PLC CMD.

```iecst
(* Tutorial: PLC CMD of /mca demo net_demo. Lever 1 starts the machine on another sub-network, by its ADDRESS; lever 2 starts the robot cell two
   tunnels away, by its NAME. The producers export Enable and Go with #shared:rw in the tag comment. _Q is the quality of the link (TRUE = good). *)
VAR
  machine_ok : BOOL;
END_VAR

IP_10_30_1_10.Enable := %I0.0;
CELL.Go := %I0.1;
%Q0.0 := IP_10_30_1_10.Running;
machine_ok := IP_10_30_1_10.Running_Q;
%Q0.1 := machine_ok;
%Q0.2 := CELL.Go_Q;
```

## AE2 pattern provider

Place an AE2 pattern provider next to a machine (or against one of its ports) and encode a processing pattern of one of its recipes, with the inputs as in the recipe.

The machine accepts a job only when it is idle with the key, the tool and room for the part; the part returns to the ME network. A cable on the machine makes it a node (no channel used).

The machine replaces a molecular assembler for these parts. Keep a USB key and a spare tool in the machine.

## Robot tending

A robot arm can feed a machine and unload it. Teach points with the pendant: P1 the input chest, P2 the machine input (top face), P3 the machine output, P4 the output chest. Program: PICK P1, PLACE P2, WAIT_INPUT 1, PICK P3, PLACE P4, JUMP 1.

The PLC raises the robot input 1 when the machine has a part waiting (bit 2 of its status). Robots and machines share the NET card: the robot is device 1, the machine device 2.

The PICK step waits on an empty source, so no timing is guessed.

```iecst
(* Tutorial: a robot (device 1) tends a machine (device 2) on one NET card.
   Robot program 1: 1 PICK P1 (chest of ingots) x1, 2 PLACE P2 (machine input), 3 WAIT_INPUT 1, 4 PICK P3 (machine output), 5 PLACE P4 (chest), 6 JUMP 1.
   Input 1 of the robot is raised by the PLC when the machine reports 'part waiting' (bit 2 of its status word %IW11). *)
VAR
  rob : ROBOT_CTRL;
  run : BOOL;
  m : INT;
  waiting : BOOL;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF

m := %IW11;
waiting := (m AND 4) <> 0;

IF waiting THEN
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 1, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);
ELSE
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);
END_IF
%QW8 := rob.CTRL;
%QW9 := 100;

%QW10 := 1;
%QW11 := 100;

"Rob_Running" := rob.RUNNING;
"Machine_Waiting" := waiting;
```

## CNC Milling Machine

Mills motor housings, heat sinks and routed PCBs from steel and plastic. Tool: end mill (96 uses). Process value: spindle rpm.

Programs on the key: housing, heatsink (key_mill_housing); route (key_mill_pcb).

Structure: 5 x 4 x 5 blocks, hollow inside (11 empty cells), controller in the middle of the front face one block above the floor. Walls of Plated Steel Casing, Frame Columns on the edges, Stainless Casing roof. Working blocks: 14 x Machine Window Glass, 6 x Pipe Casing, 6 x T-slot Bed Block, 3 x Gearbox Casing, 2 x Muffler Vent Casing, 2 x Filter Casing. Default hatches (x left to right seen from the front, y depth, z up): Item Input Bus (0, 0, 0), Item Output Bus (4, 0, 0), Coolant Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 1, 1); any plated, frame or stainless cell may hold a hatch. Machines built with the old 3 x 2 x 3 layout keep working.

Tutorial: build it with the plan, put the key and the tool in, feed the ingots, then try the example: Start enables the machine, the PLC reads status, progress and tool life and counts finished parts. Feed override is 90 % here; lower it to save the tool.

```iecst
(* Tutorial: CNC Milling Machine on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (rpm), %IW10 = progress %. A part is counted when the running bit falls. *)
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
%QW9 := 90;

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
```

## CNC Lathe

Turns steel shafts, rotors and gear sets from ingots. Tool: turning insert (128 uses). Process value: spindle rpm. This is the first machine to build.

Programs on the key: shaft, rotor (key_lathe_shaft); gear (key_lathe_gear).

Structure: 5 x 4 x 4 blocks, hollow inside (6 empty cells), controller in the middle of the front face one block above the floor. Walls of Plated Steel Casing, Frame Columns on the edges, Stainless Casing roof. Working blocks: 9 x Machine Window Glass, 4 x Pipe Casing, 4 x T-slot Bed Block, 2 x Muffler Vent Casing, 1 x Gearbox Casing, 1 x Heat-proof Casing. Default hatches (x left to right seen from the front, y depth, z up): Item Input Bus (0, 0, 0), Item Output Bus (4, 0, 0), Coolant Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 1, 1); any plated, frame or stainless cell may hold a hatch. Machines built with the old 3 x 2 x 2 layout keep working.

Tutorial: build it with the plan, put the key and the tool in, feed the ingots, then try the example: Start enables the machine, the PLC reads status, progress and tool life and counts finished parts. Feed override is 100 % here; lower it to save the tool.

```iecst
(* Tutorial: CNC Lathe on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (rpm), %IW10 = progress %. A part is counted when the running bit falls. *)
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
%QW9 := 100;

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
```

## Laser Cutter

Cuts lamination stacks and steel blanks from steel sheet. Tool: laser lens (160 uses). Process value: laser power in W.

Programs on the key: lamination, blank (key_laser_sheet).

Structure: 5 x 5 x 4 blocks, hollow inside (9 empty cells), controller in the middle of the front face one block above the floor. Walls of Plated Steel Casing, Frame Columns on the edges, Stainless Casing roof. Working blocks: 13 x Machine Window Glass, 9 x T-slot Bed Block, 6 x Optics Coil Block, 5 x Filter Casing, 2 x Muffler Vent Casing, 1 x Gearbox Casing. Default hatches (x left to right seen from the front, y depth, z up): Item Input Bus (1, 0, 0), Item Output Bus (3, 0, 0), Fluid Input Hatch (4, 1, 0), Coolant Hatch (4, 3, 0), Energy Hatch (4, 1, 1), Network Hatch (4, 1, 3); any plated, frame or stainless cell may hold a hatch. Machines built with the old 3 x 3 x 2 layout keep working.

Tutorial: build it with the plan, put the key and the tool in, feed the ingots, then try the example: Start enables the machine, the PLC reads status, progress and tool life and counts finished parts. Feed override is 100 % here; lower it to save the tool.

```iecst
(* Tutorial: Laser Cutter on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (W), %IW10 = progress %. A part is counted when the running bit falls. *)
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
%QW9 := 100;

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
```

## Filament 3D Printer

Prints plastic casings and printed gears from filament (slow but needs no mould). Tool: print nozzle (256 uses). Process value: nozzle temperature in C (215).

Programs on the key: casing, printed_gear (key_fdm_print).

Structure: 5 x 5 x 5 blocks, hollow inside (22 empty cells), controller in the middle of the front face one block above the floor. Walls of Plated Steel Casing, Frame Columns on the edges, Stainless Casing roof. Working blocks: 23 x Machine Window Glass, 3 x Heat-proof Casing, 2 x T-slot Bed Block, 1 x Muffler Vent Casing, 1 x Robot Plinth, 1 x Robot Arm Display. Default hatches (x left to right seen from the front, y depth, z up): Item Output Bus (0, 0, 0), Item Input Bus (4, 4, 1), Energy Hatch (4, 1, 0), Network Hatch (4, 0, 0); any plated, frame or stainless cell may hold a hatch. Machines built with the old 3 x 2 x 2 layout keep working.

Tutorial: build it with the plan, put the key and the tool in, feed the ingots, then try the example: Start enables the machine, the PLC reads status, progress and tool life and counts finished parts. Feed override is 80 % here; lower it to save the tool.

```iecst
(* Tutorial: Filament 3D Printer on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (C), %IW10 = progress %. A part is counted when the running bit falls. *)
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
%QW9 := 80;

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
```

## Metal SLS Printer

Sinters the precision housing from 4 metal powder and an argon canister (600 ticks, 220 FE/t). No tool. Process value: laser power in W. Feed the argon with the powder.

Programs on the key: precision (key_sls_metal).

Structure: 5 x 4 x 5 blocks, hollow inside (12 empty cells), controller in the middle of the front face one block above the floor. Walls of Plated Steel Casing, Frame Columns on the edges, Stainless Casing roof. Working blocks: 11 x Machine Window Glass, 10 x Heating Coil Block, 6 x T-slot Bed Block, 4 x Heat-proof Casing, 2 x Muffler Vent Casing. Default hatches (x left to right seen from the front, y depth, z up): Item Output Bus (0, 0, 0), Item Input Bus (0, 1, 4), Fluid Input Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 3, 2); any plated, frame or stainless cell may hold a hatch. Machines built with the old 3 x 2 x 2 layout keep working.

Tutorial: build it with the plan, put the key and the tool in, feed the ingots, then try the example: Start enables the machine, the PLC reads status, progress and tool life and counts finished parts. Feed override is 100 % here; lower it to save the tool.

```iecst
(* Tutorial: Metal SLS Printer on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (W), %IW10 = progress %. A part is counted when the running bit falls. *)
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
%QW9 := 100;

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
```

## Press Brake

Bends enclosure shells from steel sheet. Tool: bending die (200 uses). Process value: bending force in tonnes (40 t).

Programs on the key: enclosure (key_brake_bend).

Structure: 5 x 4 x 4 blocks, hollow inside (6 empty cells), controller in the middle of the front face one block above the floor. Walls of Plated Steel Casing, Frame Columns on the edges, Stainless Casing roof. Working blocks: 9 x Machine Window Glass, 6 x Pipe Casing, 6 x T-slot Bed Block, 1 x Muffler Vent Casing. Default hatches (x left to right seen from the front, y depth, z up): Item Input Bus (0, 0, 0), Item Output Bus (4, 0, 0), Coolant Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 1, 1); any plated, frame or stainless cell may hold a hatch. Machines built with the old 3 x 2 x 2 layout keep working.

Tutorial: build it with the plan, put the key and the tool in, feed the ingots, then try the example: Start enables the machine, the PLC reads status, progress and tool life and counts finished parts. Feed override is 100 % here; lower it to save the tool.

```iecst
(* Tutorial: Press Brake on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (t), %IW10 = progress %. A part is counted when the running bit falls. *)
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
%QW9 := 100;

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
```

## Wire Drawing Machine

Draws copper into 6 winding wires per ingot (2 by hand). Tool: drawing die (256 uses). Process value: line speed in m/min.

Programs on the key: copper_wire (key_wire_draw).

Structure: 5 x 4 x 4 blocks, hollow inside (3 empty cells), controller in the middle of the front face one block above the floor. Walls of Plated Steel Casing, Frame Columns on the edges, Stainless Casing roof. Working blocks: 9 x Machine Window Glass, 6 x Copper Coil Block, 4 x Pipe Casing, 2 x Muffler Vent Casing, 2 x Gearbox Casing, 1 x T-slot Bed Block. Default hatches (x left to right seen from the front, y depth, z up): Item Input Bus (0, 0, 0), Item Output Bus (4, 0, 0), Fluid Input Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 1, 1); any plated, frame or stainless cell may hold a hatch. Machines built with the old 3 x 2 x 2 layout keep working.

Tutorial: build it with the plan, put the key and the tool in, feed the ingots, then try the example: Start enables the machine, the PLC reads status, progress and tool life and counts finished parts. Feed override is 120 % here; lower it to save the tool.

```iecst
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
```

## Injection Moulding Press

Moulds 4 plastic casings from 2 feed in one cycle, much faster than the printer. Tool: mould (512 uses). Process value: melt temperature in C.

Programs on the key: casing_mould (key_inject_mould).

Structure: 5 x 4 x 4 blocks, hollow inside (2 empty cells), controller in the middle of the front face one block above the floor. Walls of Plated Steel Casing, Frame Columns on the edges, Stainless Casing roof. Working blocks: 9 x Machine Window Glass, 4 x Pipe Casing, 4 x T-slot Bed Block, 3 x Heat-proof Casing, 2 x Heating Coil Block, 1 x Muffler Vent Casing, 1 x Gearbox Casing. Default hatches (x left to right seen from the front, y depth, z up): Item Output Bus (0, 0, 0), Item Input Bus (1, 1, 3), Coolant Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 1, 1); any plated, frame or stainless cell may hold a hatch. Machines built with the old 3 x 2 x 2 layout keep working.

Tutorial: build it with the plan, put the key and the tool in, feed the ingots, then try the example: Start enables the machine, the PLC reads status, progress and tool life and counts finished parts. Feed override is 100 % here; lower it to save the tool.

```iecst
(* Tutorial: Injection Moulding Press on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (C), %IW10 = progress %. A part is counted when the running bit falls. *)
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
%QW9 := 100;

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
```

## Motors and PCB chain

Motors are components crafted from machined parts: micro motor, small motor, medium motor (rotor + housing + laminations + winding wire + gears), servo motor (small motor + rotary encoder + servo driver + precision housing) and stepper motor (micro motor + stepper driver).

PCB chain: PCB press (substrate + copper) makes a clad board, the mill routes it, the reflow oven populates it with an SMD kit (245 C peak), and a populated board is the heart of every driver.

Order: lathe, mill, laser cutter, then filament printer, wire drawer, SLS, press brake, injection press, PCB press, reflow oven.

## Robot arms

RA-3 (reach 2), RA-6 (reach 3), GA-8 (reach 4) and RA-12 (reach 6) are the same machine in four sizes: up to 8 taught points, 4 programs of 16 steps (PICK, PLACE, PICK_SKIP, WAIT_INPUT, WAIT_TICKS, JUMP, HOME, END).

Teach with the pendant: right click the robot, then sneak + right click a block face to store P1, P2... Filters: an id, a #tag or a mod:*.

Place an energy cable against the base (40 FE per move) and, for the PLC, a NET card: ROBOT_CTRL packs run, reset, program and inputs into one word.

Example: the tending program of the previous chapter.

```iecst
(* Tutorial: a robot (device 1) tends a machine (device 2) on one NET card.
   Robot program 1: 1 PICK P1 (chest of ingots) x1, 2 PLACE P2 (machine input), 3 WAIT_INPUT 1, 4 PICK P3 (machine output), 5 PLACE P4 (chest), 6 JUMP 1.
   Input 1 of the robot is raised by the PLC when the machine reports 'part waiting' (bit 2 of its status word %IW11). *)
VAR
  rob : ROBOT_CTRL;
  run : BOOL;
  m : INT;
  waiting : BOOL;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF

m := %IW11;
waiting := (m AND 4) <> 0;

IF waiting THEN
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 1, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);
ELSE
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);
END_IF
%QW8 := rob.CTRL;
%QW9 := 100;

%QW10 := 1;
%QW11 := 100;

"Rob_Running" := rob.RUNNING;
"Machine_Waiting" := waiting;
```

## Sensors

Inductive IS-1 (metal), capacitive CS-1 (any block), photoelectric PE-1 (beam, 3 blocks), Hall HE-1 (magnet), level LV-1 (percent of a tank or cauldron), temperature TS-1 and angle AS-1.

Place a sensor on the ME cable row of the cabinet; each feeds a DI input bit or an analog word (level: %IW5 in the lesson). A sensor in front of a machine output counts the parts; a level sensor on the coolant tank warns before the tool wears.

The example counts parts and watches the coolant level.

```iecst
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
```

## Redwell racks

Redwell RX chassis: one block with 8 card slots on its front. Chassis side by side join like cabinet sections; a cabinet is a chassis behind a window, up to 8 sections side by side. The leftmost section runs the controller. Only Redwell cards fit.

Start with PSU + CPU, add DI-8 / DO-8 for contacts and lamps, AI-4 / AQ-4 for analog, a NET card for machines, drives and robots, and an HSC card for encoders.

The lessons 1 to 4 (/mca demo basics) build exactly this rack.

## PLC basics

The PLC runs in the rack: put the CPU in RUN, open NX Studio on the laptop and write a program in Structured Text or ladder. Addresses: %I / %Q bits, %IW / %QW words, %M memory. Tags give names to addresses (tag table).

Every guided lesson is a small project: /mca demo basics, counter, traffic, analog, drive, robot, sensors, encoder, servo. See docs/ST_LANGUAGE.md and docs/TAG_TABLE.md.

A machine needs the NET card and its enable bit; nothing else.

