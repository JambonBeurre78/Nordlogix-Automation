# Electrotechnics: hand-wired control panels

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

## Files
`tools/gen_electrotech.py` (models, blockstates, icons, loot, recipes, tag; reads the device table of `ComponentType.java`),
`tools/gen_electrotech_lang.py` (en_us / fr_fr texts, every key contains "electrotech"). Game tests: `ElectrotechTests`; unit tests:
`ElectrotechTest`.
