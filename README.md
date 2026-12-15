# Nordlogix Automation

Industrial PLC mod for Minecraft (NeoForge 1.21.1), IEC 61131-3 programmable controllers (ladder, FBD, Structured Text) with an in-game engineering laptop. Requires Applied Energistics 2 (the ME network is the bus). Current version:
**1.0.2** (changelogs: `docs/changelog-1.0.0.md`, `docs/changelog-1.0.1.md`, `docs/changelog-1.0.2.md`; getting started: `docs/QUICKSTART.md`).

## Features

- **PLC cabinets**: modular sections (8 rack slots each, up to 8 sections per cabinet) with a power supply, a CPU that holds
  the program, DI / DQ cards, AI / AQ analog cards and variable speed drives. FE-powered, RUN / STOP, faults, power-loss restart.
- **The bus is the AE2 (ME) network**: cabinets, field modules, the patch cabinet, network couplers, HMI panels and the
  laptop are all nodes of an ME network (AE2 is required). A patch cabinet carries a field network over a controlled ME network.
- **Field modules**: digital input / output (`%I` / `%Q`), analog input / output (`%IW` / `%QW`, redstone 0-15 read raw,
  as percent 0-100 or in an engineering range; redstone dust on the module cycles the scale, `/plc analog range <lo> <hi>`),
  motor terminals (Create speed or analog redstone), a wireless light controller (Mekanism Diesel Generators lights).
- **NX Studio** on the engineering laptop (a project tree, editors and tag table): project tree, LAD / FBD / Structured Text editors, tag table, device view,
  compile / download / upload, online monitoring, IEC-style addressing, project files an AI assistant can write
  (`docs/AI_PROGRAMMING.md`). Numeric words, comparisons, calculations, timers, counters, edge contacts.
- **Network couplers** read and command machines of other mods by name (`UNIT.KEY`), with PoE; a **ComputerCraft** bridge to
  any peripheral (`docs/COMPUTERCRAFT.md`); **ME stock reader**.
- **HMI operator panels** (in-world touch screens, side by side make one screen, with a screen editor) and a SCADA overview
  with trends and an alarm log.
- **Jade** (optional): looking at a cabinet shows its name, RUN / STOP, fault, scan time and ME channels used; a field module
  shows its channel and its value.
- **Standalone drives (0.23)**: the variable speed drive is now its own wall enclosure (keypad and display), set against an MDG motor
  (or a Create machine with a speed setting), fed with FE, run by its keypad (right click run / stop, sneak next preset), by redstone or by
  a PLC through the **NET network card** (4 drives per card, 2 cards). Each drive has its own page in NX Studio (*Drives*): name, device
  number, min / max speed, 16 presets, ramps, setpoint source, braking (none / resistor / regenerative). Cyclic words: control `%QW8+2n`
  (run, reverse, reset, preset bits 4-7), setpoint `%QW9+2n`, status `%IW8+3n`, speed `%IW9+3n`, current `%IW10+3n`; `DRIVE_CTRL` ST
  block; *Create tags* in the page. A short decel ramp trips the drive (overvoltage) unless a **braking resistor** block touches it or
  it is regenerative; with the MDG `MotorBrake` API the real motor is braked. The VF-1 drive card (D0-D7) still works (legacy, no recipe).
  See `docs/DRIVES.md`.
- **Industrial robots (0.27)**: the **RA-6 robot arm** (one block, animated arm) picks items from an inventory or the ground and places them
  in another one within 3 blocks: machine tending (load a furnace or a machine, unload its output), palletizing, sorting by item or tag filter, feeding a
  belt. Up to 8 points taught with the **teach pendant** (right click the robot, sneak + right click a block face) and 4 programs of 16 steps
  (`PICK` with filter and count, `PLACE`, `WAIT_INPUT`, `WAIT_TICKS`, `JUMP`, `END`), a default program (pick P1, place P2). Standalone (base,
  pendant) or by a PLC through the NET card, in the same 8 slots as the drives: control `%QW8+2n` (run, reset, program, step, inputs), speed
  override `%QW9+2n`, status `%IW8+3n`, step `%IW9+3n`, items held `%IW10+3n`; `ROBOT_CTRL` ST block; a *Robots* section in NX Studio. FE per move,
  faults (reach, no inventory, no energy...). See `docs/ROBOTS.md`.
- **Multiplayer**: the player who places a cabinet owns the PLC; `/plc lock` restricts RUN / STOP, download, drive and value
  writes and the rack to the owner, the owner's team and operators (others can still look); `/plc unlock`, `/plc owner`. Uploads
  and edits are size checked and rate limited.
- **Server config** (`serverconfig/mcautomation-server.toml`): PLCs per network, FE costs, sync intervals, Structured Text scan
  budget, project size limit, rate limits, lock new PLCs by default. The defaults are the original behaviour.
- **IEC 61131-3 Structured Text** (`docs/ST_LANGUAGE.md`): all elementary types with wrap-around, arrays, structures,
  enumerations, subranges, user functions and function blocks, RETAIN / CONSTANT, warm and cold restarts, the standard library
  (conversions, strings, dates, scaling, TON / TOF / TP / CTU / CTD / CTUD / PID / BLINK ...), faults that stop the CPU, BOX outputs
  that call all of it from ladder / FBD, and a configurable editor size. Old programs run in a compatibility mode.
- **Electrotechnics** (hand-wired control panels): set aside in 0.26 and removed from the mod; the code stays on the `electrotech`
  branch for a later redesign.
- **Guided demos** (`/mca demo`, op): fourteen small working installations placed north of you, to learn in order, each with numbered step
  signs, a chat tutorial (goal, steps, a "try changing" exercise, a clickable link to the next lesson), a commented program already in RUN
  and a laptop with the project open. `/mca demo` lists them; a demo-only *Demo Power Source* block gives them infinite FE.
  1. `basics` - PSU + CPU + DI-8 + DO-8: start/stop latch (self-hold) with a lever, a lamp and a TON blinker (ladder).
  2. `counter` - CTUD counter in ST: part / remove / reset buttons, batch target and count on an HMI, batch done lamp.
  3. `traffic` - traffic light as an ST state machine (enumeration, CASE, TON), pedestrian button, night flashing.
  4. `analog` - AI-4 (hopper + comparator, daylight sensor) scaled 0-15 to 0-100 % with NORM_X / SCALE_X, HMI bar, AQ-4 to a 15 lamp bar.
  5. `drive_keypad` - a VF-2 drive without a PLC: keypad run / stop / presets, an MDG motor (or a Create creative motor), config page.
  6. `drive` - a drive on the PLC through a NET card (`DRIVE_CTRL`), HMI start / stop / reset / preset / speed, braking resistor.

  7. `robot` - an RA-6 robot arm tends a furnace between two chests, run by the PLC through the NET card (`ROBOT_CTRL`), HMI start / stop / reset and an ingot counter.
  8. `robot_sort` - sorting by filter: a mixed chest into three bins (ores `#c:ores`, food `#c:foods`, the rest) with the new `PICK_SKIP` step; the PLC counts each bin.
  9. `robot_palletize` - a row of four pallet chests filled in order, 6 parts each; the PLC counts and chooses the program of the next pallet, "pallet full" lamp, reset button.
  10. `robot_tending` - a blast furnace tended with a hand-shake: the robot waits at `WAIT_INPUT` until a PLC timer says the machine has finished, then unloads; part counter.
  11. `robot_cell` - two robots (devices 1 and 2) share a buffer barrel through a PLC interlock; HMI with Start / Stop / E-stop / Reset and both robots' status.

  12. `sensors` - a test bench of six sensors (inductive, capacitive, photoelectric, Hall, limit switch, level) with lamps, an HMI and a beam counter.
  13. `encoder` - a rotary encoder on a motor shaft read through the HSC card (count, rpm, preset, reset, compare), an angle sensor, `DRIVE_CTRL` + `HSC_CTRL`.
  14. `servo` - a drive in position mode with an encoder: Power, Home on a Hall sensor, 0 / 90 / 180 / 270 degrees from the HMI, a jammed shaft faults (PLCopen `MC_` blocks).

  Showcases: `robot_factory` (vanilla + Nordlogix only: raw chest, 3 blast furnaces, a transport line, sorting by filter and palletizing with four
  robots on one PLC, HMI overview + alarms, stack light, E-stop button, fences and safety stripes; the line is MDG item tubes with glass, else Create
  belts, else hoppers), `mega_factory` (the same idea with Mekanism enrichment chamber + energized smelter, a Create press on a creative motor and MDG
  tubes, built with whatever is loaded and saying in chat what was skipped) and `complete_demo` (all lessons and the showcases in numbered plots with
  walkways, built one per tick, with a clickable teleport list).
  Also `w50_kit` and `refinery_plant` (MDG). The lessons are written up in `docs/TUTORIALS.md`.
- **Sensors and encoders (0.32, ideas by Ratrix1234)**: inductive, capacitive, photoelectric (also sees Create belts), Hall, limit switch, level (tanks, cauldrons, chests; high / low
  switch), temperature (MDG), angle sensor, rotary and linear encoders, a permanent magnet and the **HSC-4 high speed counter card**; input bits, analog words or counter channels
  (count as a DINT, rpm, preset, reset, compare), a *Sensors* page in NX Studio, `HSC_CTRL`. See `docs/SENSORS.md`.
- **Servo (0.33)**: a VF-2 drive with an encoder in *position* mode: closed loop, speed profile, in-position window, homing on a limit switch / Hall sensor, following error fault, PLCopen-style
  `MC_POWER` / `MC_HOME` / `MC_MOVEABSOLUTE` / `MC_MOVERELATIVE` / `MC_MOVEVELOCITY` / `MC_STOP` / `MC_RESET` / `MC_STATUS` blocks in ST, LAD and FBD, a *Servos* page. See `docs/SERVO.md`.
- Shift tooltips on every item (what it does, power draw, channels); English and French.

Optional mods: Create, ComputerCraft: Tweaked, Mekanism Diesel Generators, Mekanism, Jade.

## Build and test

`./gradlew build` (jar in `build/libs`), `./gradlew test` (unit tests of the PLC engine, the scales, the lang files),
`./gradlew runGameTestServer` (add `-Pcreate=true -Pmdg=<mdg jar>` to run the MDG motor tests; game tests: cabinets, I/O, couplers, protection, caches). How to try it in game:
`docs/TEST_GUIDE.md` (`/mca demo` lists the ready installations: eleven lessons, `w50_kit`, `refinery_plant`).

## Documentation

`docs/CONCEPT.md` (game design, in French), `docs/AVIS_CONCEPT.md` (review, in French), `docs/AI_PROGRAMMING.md`, `docs/ST_LANGUAGE.md`,
`docs/COMPUTERCRAFT.md`, `docs/DRIVES.md`, `docs/ROBOTS.md`, `docs/TUTORIALS.md`, `docs/TEST_GUIDE.md`. `preview/` holds early concept renders made by `tools/preview/`.

## Credits

Ideas from the Discord community: Ratrix1234 (tag addressing, hand-wired control panels, handheld HMI). The network coupler is inspired by Sea_Kerman's network adapter (model and textures by Sea_Kerman).
Hand-wired control panels idea: Ratrix1234 (Discord).
Third-party notices (Mekanism, MIT): `THIRD_PARTY_NOTICES.md` (also inside the jar).

## Changelog

- **0.31.0-proto**: **data types in the tag table** (Bool, Byte, Word, DWord, Int, DInt, UInt, UDInt, Real, Time, Char; address checked against the type,
  next free address of the size, overlap warning, Retain, sort / filter, keyboard entry, no wheel editing; analog IW / QW tags can be created by hand). The type is used by
  Structured Text, LAD / FBD pickers (clear error), online monitoring, HMI and SCADA values and project files; old projects infer the type from the address. A REAL output pin
  (PID `OUT`) can be bound to `%QW`/`%MW` addresses. See `docs/TAG_TABLE.md`. Tests: `TagTypesTest`, game test `laptopTagTypes`. Tag table idea: Ratrix1234.
  Fixes (reports by Ratrix1234): **fail-safe** of the links to the PLC (a network coupler whose PLC stops / faults, whose cable is cut or which is broken takes its
  commands back to 0, so a motor driven by `SPEED` stops; a broken VF-2 drive releases its motor; output modules and motor terminals nobody drives any more switch
  off after 1 s); the NX Studio project tree **scrolls** (Drives / Robots / Files fell out of the panel with many blocks, so a hand-placed robot looked missing);
  analog `IW` / `QW` tags can be created by hand; PID with REAL outputs on word addresses and a clearer REAL / INT message. Tests: `couplerFailSafe`,
  `outputModuleFailSafe`, `handPlacedRobotAndDriveAreSeen`.
  **RA-12 large robot arm**: reach 6 blocks (2 down to 5 up), arm 2 times bigger, 3 times the FE per move, 1.5 times slower; the reach is a per-model property
  (`RobotModel`) used by the renderer, the checks, the pendant, NX Studio and Jade; the RA-6 is unchanged. Tests: `RobotModelTest`, `largeRobotReachesSixBlocks`.
- **0.30.0-proto**: robot programs as a **graphical sequence** in NX Studio (Robots > Sequence: a chain of blocks with palette, drag and drop, pickers,
  keyboard entry, live highlight; same data as the step list); **HOME** for robots (a restart always goes through a HOME position, new step `HOME`, control
  bit 9, status bit HOMED, `ROBOT_CTRL` HOME / HOMED, taught with the pendant); LAD/FBD robot boxes `ROBOT_START`, `ROBOT_HOME`, `ROBOT_FAULT_RESET`,
  `ROBOT_DONE`; the robot lessons 8-11 and `robot_factory` in LAD (`/mca demo <name> lad`); the demos send HOME on Start; fixed the flaky game test
  `robotUsesGroundPoints` (the spawned item entity hopped out of its cell: test fix). Tests: `RobotSequenceTest`, `RobotLogicTest` (HOME), `LessonLanguagesTest`
  (ST = LAD for the robot lessons), game tests for HOME and the LAD lessons.

- **0.29.0-proto**: showcase demos `/mca demo robot_factory` (four robots + one PLC, line of MDG tubes / Create belts / hoppers, HMI, stack light) and
  `/mca demo mega_factory` (Mekanism + Create + MDG, soft dependencies by registry lookup), and `/mca demo complete_demo` (every demo in plots with
  walkways, titles and teleports); game tests for all three; `docs/TUTORIALS.md` updated.
  Also in 0.29: LAD/FBD parity with Structured Text (network conditions, long comments, box library with named typed pins, LAD/FBD lesson variants,
  editor work in the laptop; see `docs/LAD_FBD.md`).
- **0.28.0-proto**: four more robot lessons (`/mca demo robot_sort`, `robot_palletize`, `robot_tending`, `robot_cell`, lessons 8-11) with signs, chat tutorial, ST programs, HMI
  pages, laptop and a game test each; new robot step `PICK_SKIP` (like PICK, but when nothing matches the filter it skips the next two steps instead of waiting),
  with a JUnit test; `docs/TUTORIALS.md` and `docs/ROBOTS.md` updated.

- **0.27.0-proto**: industrial robots (lot 1): RA-6 robot arm block with an animated renderer, teach pendant, 8 taught points, 4 programs of 16 steps
  (pick with filter / count, place, waits, jump, end), FE per move and faults, control by the base / pendant or by a PLC through the NET card (shared
  slots with the drives, `ROBOT_CTRL`), *Robots* pages in NX Studio, Jade, recipes, lesson 7 `/mca demo robot`, `docs/ROBOTS.md`. The network card now serves
  drives and robots through a common `BusDevice`.
- **0.26.0-proto**: hand-wired control panels (electrotech) set aside: code kept on the `electrotech` branch, removed from main.
- **0.25.0-proto**: `/mca demo` tutorial lessons (`basics`, `counter`, `traffic`, `analog`, `drive_keypad`, `drive`) with step signs, chat tutorial,
  commented programs, HMI pages and a laptop; demo-only Demo Power Source block; `/mca demo` without argument lists the demos (translated).
