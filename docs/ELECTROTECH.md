# Electrotechnics: hand-wired control panels

> **On hold (0.25.1):** the module is off by default (`electrotech.enabled = false` in `config/mcautomation-electrotech.toml`): not craftable, not in the creative tab, no `/electrotech` command. Blocks already placed keep working. Set it to `true` to try it.

A module of its own (`com.jambonbeurre78.automation.electrotech`, creative tab "Nordlogix Electrotechnics"). It needs nothing of the
PLC but its rack modules, reached through `PlcBridge`. Idea of hand-wired control panels: Ratrix1234 (Discord).

## Enclosures
Wall box 1x1, wall cabinet 1x1 (window door), floor cabinet 1x2 and double-door cabinet 2x2 (placed like doors, the origin is the
lower left block seen from the front). Right click the door to open / close it. The mounting plate is a grid of cells (2 px wide)
and levels (6 px high): wall box 6x2, wall cabinet 7x2, floor cabinet 7x4, double 15x4. Current (any energy cable, any face) fills
the cabinet's FE buffer (100 000 FE); the 24 V supplies and the mains infeed draw from it.

## Devices (items of the tab)
Put a device in your hand and right click the place on the open plate where it should go (the cursor is the middle of the device).
Terminal block, fuse holder, 24 V supply, mains infeed (FE), motor output (FE), start pushbutton (NO), stop pushbutton (NC),
E-stop (NC, latching), 2 / 3-position selector, key switch, pilot lamps (5 colours), relay (2 changeover contacts), contactor
(coil, 3 poles, aux NO + NC), thermal overload relay (95-96 NC, 97-98 NO, manual reset once cooled), motor circuit breaker, timer
relay (on / off delay, dial 1-60 s), potentiometer (analog 0-15). Operators (pushbuttons, E-stop, selectors, key, lamps) show on the
door and work with the door closed. Click an open-door device with an empty hand to operate it (buttons, switches, reset, dial;
Shift = the other way). Shift + click on a device with the wiring tool takes it off.

## PLC cards on the rails
The Nordlogix rack modules (PS, NX-1200 CPU, DI, DQ, AI, AQ) are placed the same way and keep their own item. The program lives on the CPU
item (download it from NX Studio into a CPU in a normal cabinet, then move the CPU). Cards are numbered in rail order (top level first,
left to right): the first DI is I0.0-I0.7, the second I1.x ... and so on for Q, IW, QW (labels shown next to the terminals while the
wiring tool is in hand). Nothing works unless wired: the CPU needs L+ / M on a live supply; a DI card needs 1M on 0 V and an input
terminal on 24 V to read TRUE; a DQ card needs 2L+ on 24 V and 2M on 0 V, and an output terminal is then 24 V while its Q is on (it
acts as a contact from 2L+); AI / AQ channels take + and - (analog level 0-15 between a potentiometer or an AQ and an AI). The PSU
module is a 24 V supply like the plain one. CPU click: RUN / STOP.

## Wiring
Wiring tool (crimping pliers) + wire items (blue control, red / black power, green-yellow earth). Click a terminal, click another:
a wire (it uses a wire item). Right click in the air: next colour. Shift + click on a terminal: cuts the newest wire on it.
Wires run inside a cabinet and between cabinets (up to 32 blocks) and are drawn as lines. Shift + right click in the air switches the
tool to the tester: click a terminal to read live (24 V) / 0 V / floating / short circuit and light every terminal of that circuit.
Jade shows the device under the cursor with its state.

## Solver
Every terminal is a node; wires and closed contacts join nodes. A net holding a supply's L+ is live, one holding M is 0 V; a coil or
lamp is energised between a live and a 0 V net; the relays pull in one tick later, so seal-in, interlocks and timers behave like real
ones. A supply wired onto itself trips (click to reset). Networks (cabinets joined by wires) are cached and evaluated by one member
once a tick, only while something changes (a press, a timer running, a PLC in RUN, FE flowing).

## Power side
Mains infeed L1-L3 take FE from the cabinet's buffer; contactor poles, overload relay and breaker are in series on the wires; the motor
output U V W pushes FE (up to 2000 FE/t per phase) into the blocks around the cabinet. The FE that really goes through is the current:
the overload relay heats with the square of (FE per phase / setting) and trips; the breaker trips at once above its setting; a fuse
blows. A direct-on-line starter is: 24 V -> stop -> start (with K1 aux in parallel) -> K1 coil, overload 95-96 in the coil circuit,
mains -> K1 -> overload -> motor output, next to any FE consumer (a Mekanism Diesel Generators motor takes FE by its capability).
Missing phases cut the power by a third each. Not yet: star-delta, soft starter, drive, reversing, pneumatics (the solver has the
extension points: device kinds in `ComponentType`, conduction rules in `Solver.conduct`).

## Faces, cables, redstone
The outer faces of a cabinet (front, back, left, right, top, bottom: they turn with the block) are mapped with the **configurator**
(right click the cabinet; the faces show their colours while it or the wiring tool is in hand). Default: FE in at the back, power
out at the top, control cable at the bottom. Modes: FE in (the only faces that take current), FE out (the motor outputs push
through it; one output or all), control cable, redstone in (power on the face = 24 V on a chosen terminal, and its strength 0-15 as the
analog level of that net: an AI card reads it) and redstone out (a terminal on 24 V gives power 15 on the face).
The multicore **control cable** (3 px, joins like a pipe) runs between control faces: the 8 cores of every cable gland strip on the same
cable are 8 shared wires, so a pushbutton station (a wall box) far away is part of the circuit. The thin **power cable** (4 px) carries
FE from an FE-out face to a motor box or a motor, never back; with Mekanism Diesel Generators loaded its own power cables do the same job
and ours is off by default: config `config/mcautomation-electrotech.toml` (`ownPowerCable` / `ownControlCable` = auto | on | off;
off hides the item from the creative tab / EMI and uncrafts it by a recipe condition `mcautomation:electrotech_cable`).
The AE2 / Nordlogix bus is untouched (the PLC of a wiring cabinet has no ME node: program its CPU in a normal cabinet).

## Motors of Mekanism Diesel Generators
Any MDG motor next to an FE-out face takes its FE through the starter's closed poles (small motors, the W22 and medium three-phase
multiblocks through their FE inlet, the 5 MW motor). The motor output reads speed, winding temperature and trip through MDG's
MachineInfo (see `MdgBridge`); the overload relay trips on the FE per phase (class 10-like curve: 7x the setting in about 3 s) and also
on the winding temperature (thermistor style, 140 degC, before the motor's own 155 degC). Star-delta: the six-terminal motor output
(star = a third of the power, delta = all of it) with three contactors and a timer relay.

## Drive (VFD) extension point, not built yet (see also `docs/DRIVES.md`)
The device kinds and the solver are ready for it: a drive is one more `ComponentType` with parameters min / max speed, acceleration and
deceleration ramps and a setpoint source chosen on it: keypad, a PLC analog output (%QW through an AQ card terminal pair), a wired 0-10 V
analog pair (the solver already carries analog levels 0-15 on nets) or redstone 0-15 on a mapped face (RS in gives exactly that analog
level; 0 = min speed or stop, 15 = max, linear). The speed goes to the motor continuously (-256..256 rpm, both directions) through MDG's
`MotorSpeed.set` (`MdgBridge.setSpeed` is the place for the call; it already goes through `compat.MdgMotors.set`, the same path as the standalone drives of `docs/DRIVES.md`, whose ramps, braking and motor detection (`automation.drive`) a hand-wired VFD should reuse rather than duplicate). A soft starter would use the same 0-15 mapping for its ramp time.

## Files
`tools/gen_electrotech.py` (models, blockstates, icons, loot, recipes, tag; reads the device table of `ComponentType.java`),
`tools/gen_electrotech_lang.py` (en_us / fr_fr texts, every key contains "electrotech"). Game tests: `ElectrotechTests`; unit tests:
`ElectrotechTest`.

The PLC cards wired by hand see the 32-word `%IW` / `%QW` of the controller (the cabinet copies as many words as the cards have terminals); typed addresses and the NET card of `docs/DRIVES.md` work on the rack as before.
