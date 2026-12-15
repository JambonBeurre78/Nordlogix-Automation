# Sensors, encoders and the HSC card (0.32)

Ideas from Ratrix1234 (see `docs/ideas/RATRIX_ADDITIONS.md`): inductive, capacitive and reflective sensors, linear and rotary encoders, a high speed counter (HSC) module
and HSC blocks in the program. Ten small blocks, one new rack card, and function blocks for the three languages.

## The blocks
Every sensor is a small body that **looks the way you look when you place it** (the front face is the sensing head, the LED on top is lit while the output is on). All of them share one family look with the Network Coupler: its frame plate and neck, a thin collar in the standards colour of the type (blue inductive, white capacitive, yellow photo, brown Hall, orange limit, green level, red temperature, light blue angle, grey rotary / linear) and a detailed bezel face; the rotary encoder has the same stepped body with one short 4 x 4 shaft stub on its front face (it is not a through-shaft device; the ME cable connects on any other face). It is a node of the
ME network like the field modules: touch the cabinet or an ME cable. **Right click**: next channel (sneak: previous); **redstone dust** (blocks with a range): next range; a
renamed **name tag** names it. Everything else is on its page in NX Studio (*Sensors*): name, range, contact, switch point, counts, device number.

| Block | Detects / measures | Gives the PLC |
|---|---|---|
| **IS-1 Inductive** (`inductive_sensor`) | metal in the 1-3 blocks in front: blocks of the `mcautomation:metal` tag (iron, gold, copper, netherite, rails, anvils, hoppers... plus the `c:storage_blocks` of metals), metal items on the ground or held (tag `mcautomation:metal` and `c:ingots/*`), minecarts, iron golems | input bit `I(channel)` |
| **CS-1 Capacitive** (`capacitive_sensor`) | anything in the 1-3 blocks in front: any block (fluids too), item or creature | `I(channel)` |
| **PE-1 Photoelectric** (`photo_sensor`) | a thin beam 1-8 blocks long, stopped by a solid wall: creatures, dropped items, items on **Create belts and depots** break it (through-beam and reflective alike: set the contact to NC for dark-on) | `I(channel)` |
| **HE-1 Hall** (`hall_sensor`) | a permanent magnet (item `mcautomation:magnet`, lodestone: held, dropped, in an item frame) in 1-2 blocks; on a **rotating Create shaft or MDG motor** one pulse per magnet and turn (square wave, 50 % duty) | `I(channel)`, and as an HSC channel when it has a device number |
| **LS-1 Limit switch** (`limit_switch`) | mechanical contact: pressed when a creature or an item touches the block in front, or a piston head (tag `mcautomation:actuators`) is there | `I(channel)` |
| **LV-1 Level** (`level_sensor`) | the tank / cauldron / inventory in front: Mekanism, MDG and Create tanks (fluid handler), MDG `*_LVL` signals, cauldrons, chests (fill percent) | `%IW(channel)` in percent (0-100) and a **high or low switch** bit `I(channel)` at the limit |
| **TS-1 Temperature** (`temperature_sensor`) | the MDG engine (`TEMP`) or motor winding (`WINDING_C`) in front, through the MDG `MachineInfo` API (soft dependency; "nothing to measure" without it) | `%IW(channel)` in degrees C, switch bit `I(channel)` |
| **AS-1 Angle** (`angle_sensor`) | the absolute angle 0-359 degrees of the Create shaft / MDG motor in front (kept in the block, offset in NX Studio) | `%IW(channel)` |
| **RE-100 Rotary encoder** (`rotary_encoder`) | counts the turns of the shaft it is placed against (one stub on the front face only, the cable goes on any other face), counts per revolution configurable (default 100) | an HSC channel (below) |
| **LE-16 Linear encoder** (`linear_encoder`) | how far a Create **rope pulley or mechanical piston** (extension) or a **gantry shaft** (carriage travel) moved, counts per block configurable (default 16) | an HSC channel |

Digital sensors are also **redstone sources** (15 while lit): they work without any PLC. Analog channels are `%IW0..7`: the sensor's channel must be below the number of analog
inputs of the rack (two AI-4 cards = 8), digital ones below the number of input bits (DI-8 cards). Channel 0-31 is the digital bit, 0-7 the analog word.
*Pressure and flow* sensors are not in this version: the MDG pipe flows can be read through a network coupler (`UNIT.<TANK>_FLOW`).

The shaft sensors read **Create's `KineticBlockEntity` speed** (any shaft, cogwheel, motor, gearbox) and the MDG `RPM` signal of a motor: they integrate it into an angle, like an
incremental encoder that starts counting where it was powered; the position is saved in the block. Without Create they read the MDG motors only.

## HSC: the high speed counter card
Rack card **HSC-4** (`module_hsc`). Like the NET card it gives 4 slots (the two card places are shared: NET + HSC, 2 NET or 2 HSC) with the same cyclic words, so encoders sit in the
slots of their **device number** (1-8, auto = the next free one) next to drives and robots. Drives and robots need a NET card, encoders (and Hall sensors with a device number) an HSC card.

| Address (slot n = 0..7) | Direction | Meaning |
|---|---|---|
| `%QW(8+2n)` | PLC to encoder | control word: bit 0 **enable**, 1 **reset** (holds 0), 2 **preset** (a rising edge loads the preset value), 3 **invert** (count the other way) |
| `%QW(9+2n)` | PLC to encoder | **preset value** (DINT, read it as `%QD(9+2n)`) |
| `%IW(8+3n)` | encoder to PLC | status word: bit 0 enabled, 1 **EQ** (count = compare value), 2 **GE** (count >= compare value), 3 counting up, 4 counting down, 5 overflow, 6 on the card |
| `%IW(9+3n)` | encoder to PLC | speed, rpm (INT; for a linear encoder blocks per minute) |
| `%IW(10+3n)` | encoder to PLC | the **count** as a DINT: `%ID(10+3n)` (exact to +-16 777 215, then it wraps and sets the overflow bit) |

The compare value is set in NX Studio (0 = off); **GE also drives the encoder's redstone output and its input bit `I(channel)`** (a hardware output: it does not wait for the scan).
A PLC that is stopped or faulted sends zeros: the channels stop counting. An encoder with no PLC on the bus (or no HSC card) just counts (standalone), visible on Jade and its page.
*Sensors > Create tags* adds `<Name>_Control`, `_Preset`, `_Status`, `_Rpm`, `_Count` (the preset and count typed DINT).

### HSC_CTRL (ST, LAD, FBD)
```iecst
VAR h : HSC_CTRL; END_VAR
h(ENABLE := TRUE, RESET := zero, PRESET := load, INVERT := FALSE, STATUS := %IW11, COUNT := %ID13);
%QW10 := h.CTRL;            (* control word of slot 2 *)
%QW11 := 1000;              (* the value a rising PRESET loads *)
turns := DINT_TO_REAL(h.CV) / 100.0;       (* 100 counts per revolution *)
at_target := h.GE;                          (* also h.EQ h.UP h.DOWN h.OVERFLOW *)
```

## Lessons
`/mca demo sensors` (lesson 12): a bench of six sensors with lamps, an HMI with the level bar and a CTU beam counter. `/mca demo encoder` (13): a drive and a motor, an encoder on the HSC card
(count, rpm, preset, reset, compare at 500), an angle sensor, `DRIVE_CTRL` + `HSC_CTRL`. LAD versions of both: add `lad`. See `TUTORIALS.md`.

## Tests
`HscLogicTest` (JUnit: count, enable, reset, preset edge, compare, overflow, shaft tracker, rpm), `SensorTests` (each sensor's detection, level, temperature, the shaft sensors, the
PLC words of an HSC channel, Create belts / depots / a real motor when Create is loaded), `DemoTests` (lessons 12 and 13).
