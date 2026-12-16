# Guided demos (`/mca demo`, 0.25, lessons 7-11 in 0.27-0.28, 12-14 in 0.32-0.33)

Eleven small working installations, to be built in this order. Stand on flat ground, face north and type `/mca demo <name>` (op or creative
cheats; `/mca demo` alone lists them with clickable names). Each one is placed north of you, clears only its own footprint (air above, a
floor of smooth stone below), is powered by yellow **Demo Power Source** blocks (infinite FE, demos only), has its PLC already in RUN, a
laptop with the project open in NX Studio, numbered signs ("Step 1", "Step 2"...) along the installation, and prints the lesson in chat
(goal, numbered steps that match the signs, something to try, a clickable link to the next lesson). The text is in English and French.

| # | Demo | You learn |
|---|---|---|
| 1 | `basics` | the rack (PSU, CPU, DI-8, DO-8), inputs and outputs, a ladder start/stop latch, TON timers |
| 2 | `counter` | Structured Text, the CTUD counter, an HMI with buttons, a set point and lamps |
| 3 | `traffic` | a state machine: enumeration, CASE, one TON timer, a pedestrian request, flashing |
| 4 | `analog` | AI-4 / AQ-4, scaling with NORM_X / SCALE_X, an HMI bar and trend, an alarm |
| 5 | `drive_keypad` | the VF-2 drive alone: keypad, presets, ramps, the Drives page |
| 6 | `drive` | the NET card, `DRIVE_CTRL`, drive words `%QW8` / `%IW8`, an HMI, the braking resistor |
| 7 | `robot` | a robot arm on the NET card: taught points, a program with a filter, `ROBOT_CTRL`, furnace tending, an ingot counter |
| 8 | `robot_sort` | sorting by filter with `PICK_SKIP`, counters per bin |
| 9 | `robot_palletize` | palletizing: the PLC chooses the program (pallet), counts, lamp and reset button |
| 10 | `robot_tending` | tending with a hand-shake: `WAIT_INPUT` driven by a PLC timer |
| 11 | `robot_cell` | two robots on one NET card, a buffer interlock, an E-stop |

## 1. basics
Cabinet with PSU, CPU, DI-8, DO-8. Green button I0.0 (Start), red button I0.1 (Stop), lever I0.2 (Enable, on at the start). Q0.0 = lime
lamp (machine running, self-held by `Run` %M0.0), Q0.1 = yellow lamp blinking through two TON timers (rungs 3 to 5). *Try:* both TON presets
to 2 s; a second stop button on I0.3 in series with `/Stop_PB`.

## 2. counter
Program `COUNT_BATCH` (ST): `CTUD` counts the green button (+1), the yellow one (-1, never below 0), the red one resets. The target is the
set point `Target` (%MW1, 5 at first) on the HMI wall, `Count` is %MW0. Q0.0 batch done, Q0.1 filling. *Try:* target 3; an alarm lamp above 10;
automatic reset when the batch is done.

## 3. traffic
Program `TRAFFIC` (ST): `Phase` enumeration, `st` the state, one `TON` restarted when the phase changed, a first CASE for the durations, a
second for the transitions. 8 s green, 2 s yellow, 3 s red (6 s when a pedestrian pressed I0.0, who then gets Q0.4 green), 1 s red + yellow. The
lever I0.1 is night mode (yellow flashes with `BLINK`). *Try:* 12 s green; a flashing green phase; an all-red lever.

## 4. analog
AI-4 channel 0 = a comparator on a hopper (two stacks of cobblestone at the start; more items, stronger signal), channel 1 = a daylight sensor,
lever I0.0 picks one. Program `SCALE` (ST): `NORM_X` then `SCALE_X` give `Level_Pct` 0..100, copied to `%QW0`; the AQ-4 module is in percent
mode so 100 % is redstone 15, and a dust line over 15 lamps shows the level (one lamp per step). Above 80 % the red lamp Q0.0 lights. HMI: bar,
number, trend, lamps. *Try:* threshold 50 %; an inverted bar; the AI-4 in percent mode without scaling.

## 5. drive_keypad
A VF-2 with no PLC beside an MDG small motor (or, without MDG, a Create creative motor whose speed the drive sets, with a shaft; without both only
the drive). Right click: run / stop (or reset a fault). Sneak + right click: next preset; P1..P8 are 32..256 rpm. The laptop shows the Drives page.
*Try:* acceleration 200 ticks; setpoint source *Redstone 0-15*.

## 6. drive
Cabinet with PSU, CPU and a NET card; the drive is device 1 and has a braking resistor against it (decel ramp 60 ticks). Program `DRIVE1` (ST): a
`DRIVE_CTRL` packs run / reverse / reset / preset into `%QW8` and unpacks `%IW8`. The HMI wall has Start, Stop, Reset, Rev, a preset set point
(0..15, 3 at the start = 96 rpm), the actual speed and the status lamps. *Try:* decel ramp 20 ticks with braking *None* (overvoltage trip, then
Reset); a second preset button.

## 7. robot
Cabinet with PSU, CPU and a NET card; the RA-6 robot is device 1 (the drive of lesson 6 would take the same slot). A chest of raw iron (and cobblestone, as
junk), a furnace with coal and a second chest are 2 blocks in front of it, taught as P1 (chest 1, top), P2 (furnace, top), P3 (furnace, bottom), P4
(chest 2, top). Program 1: `PICK P1 raw_iron x4`, `PLACE P2`, `PICK P3` (waits for ingots), `PLACE P4`, `JUMP 1`. Program `ROBOT1` (ST): `ROBOT_CTRL` packs
run / reset into `%QW8` and unpacks `%IW8`; a counter adds the items the gripper held at step 4 (`%IW10`) when the step is over. The HMI wall has Start, Stop,
Reset, the step, the ingot count and status lamps. *Try:* change the filter to `#c:ores`, teach P4 on the ground with the pendant, set the speed to 300 %.

## 8. robot_sort
Cabinet with PSU, CPU and a NET card, robot = device 1. A mixed chest (P1: iron and gold ore, bread, apples, cooked beef, cobblestone, sticks, feathers) and three
bins: P2 ores (orange), P3 food (green), P4 the rest (grey). Program 1 is three sweeps of `PICK_SKIP P1 <filter> x8`, `PLACE bin`, `JUMP back` with the filters
`#c:ores`, `#c:foods` and none; `PICK_SKIP` skips the next two steps when nothing matches, so a sweep ends when its kind is exhausted and the last one (no filter)
only sees the rest. Program `SORT1` (ST): as in lesson 7, one counter per bin, added when a place step (2, 5, 8) is over. *Try:* the first filter `coal_ore`, a 64-stack
of cobblestone in the chest, a fourth sweep with P5.

## 9. robot_palletize
Cabinet with PSU, CPU, NET, DI-8 (red button I0.0) and DO-8 (lamp Q0.0). Source chest P1 (28 iron ingots) and a row of four pallet chests P2..P5. Programs 1-4 are the
same cycle (`PICK P1 x1`, `PLACE Pn`, `WAIT_TICKS 5`, `JUMP 1`) with another pallet n. Program `PALLET1` (ST) counts a part when step 2 is over and, after 6 parts,
adds 1 to the pallet number it writes as `PROGRAM` of `ROBOT_CTRL`; after the fourth pallet it stops the robot and lights Q0.0. Reset (button or HMI) starts a new
pallet count (empty the chests first). HMI: four bars, the pallet being filled, the total. *Try:* 10 parts per pallet, 100 % speed, a fifth pallet (P6 + program 5).

## 10. robot_tending
Cabinet with PSU, CPU, NET; a chest of raw iron (and cobblestone), a blast furnace with coal, an ingot chest. Program 1: `PICK P1 raw_iron x2`, `PLACE P2`,
`WAIT_INPUT 1`, `PICK P3`, `PLACE P4`, `JUMP 1`. Program `TEND1` (ST): a `TON` (11 s: 2 items x 5 s plus a margin) runs while the robot is at step 3 and sets `INPUTS := 1`
of `ROBOT_CTRL`; a real plant would read a sensor of the machine. The counter adds the carried items when step 5 is over. HMI: busy / done lamps, step, count, trend.
MDG machines with an item port are not used yet (they are multiblocks fed with water and power). *Try:* 4 s timer (it unloads too early and waits at an empty output), 4 items, a furnace.

## 11. robot_cell
Cabinet with PSU, CPU, NET; robot A (device 1) and B (device 2), an input chest (copper ingots), a buffer barrel within reach of both and an output chest. A: `PICK P1 x4`,
`WAIT_INPUT 1`, `PLACE P2`, `JUMP 1`. B: `WAIT_INPUT 1`, `PICK P2 x4`, `PLACE P3`, `JUMP 1`. Program `CELL1` (ST): the mutex `owner` (0 free, 1 A, 2 B) grants the buffer
(`INPUTS := 1`) to B when it holds 4 parts, to A when there is room, and releases it when the robot's buffer step is over. E-stop sets RESET on both robots (they stop at
once) until Reset. HMI (4 x 2 panels): Start, Stop, E-STOP, Reset, status lamps of A and B, who is at the buffer, buffer and output counters. Words: A `%QW8/9`, `%IW8-10`; B `%QW10/11`, `%IW11-13`.
*Try:* batches of 8, A at 300 %, remove the interlock.

## 12. sensors (0.32)
Cabinet with PSU, CPU, DI-8, DO-8 and two AI-4. Six sensors on the ME cable row, each with a coloured test tile in front: inductive (I0.0, range 2), capacitive (I0.1), photoelectric beam (I0.2, 3 blocks),
Hall (I0.3), limit switch (I0.4) and a level sensor (I0.5 and `%IW5`, high switch at 60 %) on a cauldron that holds 33 %. A chest has iron and gold ingots, cobblestone, a permanent magnet and a water bucket.
Program `SENSORS` (ST): six lamps copy the six bits, the level goes to `Level_Pct`, a `CTU` counts the beam crossings (`HMI_Reset`). HMI: six lamps, a level bar and trend, the count, Reset.
*Try:* NC contact on the inductive sensor, the level switch as a low switch at 30 %, the beam range 1.

## 13. encoder (0.32)
Cabinet with PSU, CPU, NET, HSC and AI-4. A drive (device 1) and a motor; a rotary encoder on top of the motor (device 2 on the HSC card, 100 counts per turn, compare at 500) and an angle sensor next to it
(`%IW0`). Program `ENCODER` (ST): `DRIVE_CTRL` on `%QW8`, `HSC_CTRL` on `%QW10` (`%QW11` = 1000 is the preset value, status `%IW11`, rpm `%IW12`, count `%ID13`). HMI: Start, Stop, speed preset,
Zero, Load 1000, count, turns, rpm, angle, lamps (running, counting up, count >= 500). Needs a motor (MDG small motor or Create creative motor + shaft) to turn.
*Try:* 400 counts per turn, compare 2000, reversed counting.

## 14. servo (0.33)
Cabinet with PSU, CPU, NET and DI-8. A drive in position mode (device 1, degrees, window 2, 128 rpm, braking resistor) and a motor; an encoder on the motor and a Hall sensor on the shaft as the home switch (I0.0).
Program `SERVO` (ST): `MC_POWER`, `MC_RESET`, `MC_HOME`, `MC_MOVEABSOLUTE`, `MC_STOP` chained into `%QW8` / `%QD9`, `MC_STATUS` for the lamps, a 150 ms `TP` for the EXECUTE edge. HMI: Power, Reset, Home, Stop, buttons
0 / 90 / 180 / 270, position, speed, lamps (ready, moving, in position, homed, fault). Needs Create. *Try:* window 10, `MC_MOVERELATIVE` +45, `OVERRIDE := 50`. Words: `%QW8`, `%QD9`, `%IW8`, `%IW9`, `%ID10`.

## Showcases: robot_factory, mega_factory, complete_demo
`/mca demo robot_factory` (25 x 9 blocks, vanilla + Nordlogix, always works): a chest of raw iron (8) and raw gold (2); robot 1 (device 1) loads three blast furnaces
round-robin; robot 2 unloads whichever one has finished (`PICK_SKIP` per furnace) onto a transport line; robot 3 sorts at the end of the line by filter (iron bin,
gold bin); robot 4 palletizes the iron, two per pallet, into four chests (the PLC picks the program = the pallet, as in lesson 9). The line is MDG item tubes with glass
(two barrels at the ends, pull side on the first tube) when `mekanismdieselgenerators` is loaded, else Create belts into a depot (creative motor) when `create` is, else
hoppers; everything is looked up in the registries, nothing is a compile dependency. Program `FACTORY1` (ST): `ROBOT_CTRL` x4 on `%QW8..15` / `%IW8..19`, start-up from the end of
the line backwards one second apart, E-stop (HMI or the red button I0.0, RESET on all robots) and Reset, counters when an arm has put an item down, parts per minute, bin
alarms (10 items) and the stack light on DO-8 (Q0.0 red, Q0.1 amber, Q0.2 green). The HMI wall (4 x 3) has an overview page and an alarm page.
`/mca demo mega_factory`: the same with Mekanism (enrichment chamber and energized smelter fed by robot 1, a creative or ultimate energy cube as the power plant), Create (a depot under a
mechanical press on a creative motor, robot 2), and MDG tubes into a palletizing cell (robot 3, three chests), PLC `MEGA1`. Blocks are found with `BuiltInRegistries`; the faces of the
Mekanism machines are probed at build time; what is missing is skipped and listed in chat (without Mekanism the first machine is a blast furnace).
`/mca demo net_demo` (30 x 14 blocks, network level 1, see `NETWORK.md`): four automation sub-networks, each behind its own patch cabinet, on two ME networks. **A** (10.10.1.x): PLC `CMD`, the laptop,
two levers (I0.0, I0.1) and three lamps. **B** (10.20.1.x): PLC `TANK` with an automatic address, reads the machine by name. **C** (10.30.1.x): PLC `MACH` between two patch cabinets (one
on each ME network, like a switch), a formed turning centre with its network port and an FE port fed by a demo source (key, tool and 64 iron ingots loaded). **D** (10.40.1.x): PLC `CELL`, a
capacitive sensor on the pickup chest, a robot (NET device 1) and two chests. ME-1 (controller, drive, interface, energy cell) joins A, B and C and runs above the cabinets (y = 3); ME-2 (interface,
energy cell, no controller) joins C and D. Lever 1 writes `IP_10_30_1_10.Enable` (the machine starts); lever 2 writes `CELL.Go` (two tunnels away: the robot moves the ingots); `TANK` reads `MACH.Running`.
Game test `netDemoWritesAcrossTheTunnels` (namespace `mcanet`, `./gradlew runGameTestServer -Pgt_ns=mcanet`).

`/mca demo complete_demo`: all fourteen lessons, `robot_factory` and (when Create, Mekanism or MDG is loaded) `mega_factory` in numbered plots in rows north of you, each with its
own PLC, HMI and laptop, a title board (plot, command, lesson), smooth stone walkways, built one plot per tick; the chat lists every plot with a clickable `/tp`.

All the programs are plain project files in `src/main/resources/mcautomation_ai/demos/` (generated by `tools/gen_demo_projects.py` from the ST
sources in `tools/demos/`), so they can also be opened from the laptop's files. Rung titles and tag comments are limited to 24 characters; the
explanations live in the ST comments.

**LAD versions (0.30)**: `/mca demo <lesson> lad` for every lesson except `drive_keypad` (robot_sort, robot_palletize, robot_tending, robot_cell and the robot_factory
showcase included; projects generated by `tools/gen_lad_lessons.py`, same behaviour as the ST ones, checked by `LessonLanguagesTest` and `DemoTests`).
In the robot lessons the PLC sends `HOME := HMI_Start`: pressing Start sends the arm(s) to HOME first, and the program restarts at step 1 (see `ROBOTS.md`).

## Machines, robots, sensors and racks: the Nordlogix manual
A right click on the **Nordlogix Manual** item (book + PCB board, shapeless) opens an in-game chapter list with short tutorials and an example program for each of the 8 machining multiblocks, the plan / PRINT workflow, USB keys, coolant, NET words, AE2, robot tending, motors and PCB chain, robot arms, sensors, Redwell racks and PLC basics. The same text with every example program: [TUTORIALS_MACHINES.md](TUTORIALS_MACHINES.md) (French: [TUTORIALS_MACHINES_fr.md](TUTORIALS_MACHINES_fr.md)). Test: `ManualTest`.
